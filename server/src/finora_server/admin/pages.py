"""The admin's page. Its own port, its own password, no script. Nothing of a user's records gets here."""

import asyncio
import ipaddress
import secrets
from datetime import date
from pathlib import Path
from typing import Annotated
from urllib.parse import urlsplit

from fastapi import Depends, FastAPI, Form, Request
from fastapi.exceptions import RequestValidationError
from fastapi.responses import HTMLResponse, RedirectResponse, Response
from fastapi.staticfiles import StaticFiles
from jinja2 import Environment, PackageLoader, StrictUndefined
from pydantic import BaseModel, ValidationError
from sqlalchemy import select
from starlette.exceptions import HTTPException
from starlette.types import ASGIApp, Receive, Scope, Send

from finora_server import __version__, accounts, crypto
from finora_server.admin import figures
from finora_server.admin.chart import chart_of
from finora_server.admin.texts import say
from finora_server.database import DATABASE_AWAY, SupersededError
from finora_server.languages import Language, language_of
from finora_server.limits import Rule, TooManyError
from finora_server.records import User
from finora_server.server import Server
from finora_server.web import MB, Doorway, moment

HERE = Path(__file__).parent
COOKIE = "finora_admin"
MINUTE = 60
HOUR = 60 * MINUTE
DAY = 24 * HOUR
SESSION_SECONDS = 12 * HOUR
GUESSES = Rule("admin-guess", 300, HOUR)
LATE_SECONDS = 6 * HOUR
LONGEST_IN_SECONDS = 90
STOPPED = "This server has stopped: another one was started with the same records. Switch this one off."
POLICY = "default-src 'none'; style-src 'self'; font-src 'self'; img-src 'self'; form-action 'self'; base-uri 'none'; frame-ancestors 'none'"


class Admin:
    """Sessions live in memory: a restart signs the admin out."""

    def __init__(self, server: Server) -> None:
        self.server = server
        self.started_at = server.now()
        self._sessions: dict[bytes, tuple[float, str]] = {}

    def sign_in(self, password: str, address: str) -> str:
        """The cookie's value. Raises [WrongPasswordError], or [TooManyError] after a few failures."""
        limits, subject = self.server.limits, f"admin {address}"
        limits.check_wait(subject)
        limits.check(GUESSES, "everybody")
        expected = self.server.settings.admin_password
        right = secrets.token_hex() if expected is None else expected.get_secret_value()
        if not crypto.same(password.strip().encode(), right.encode()):
            limits.fail(subject)
            limits.hit(GUESSES, "everybody")
            raise WrongPasswordError
        limits.succeed(subject)
        token = crypto.to_text(crypto.new_key())
        now = self.server.clock()
        self._sessions = {k: v for k, v in self._sessions.items() if v[0] > now}
        self._sessions[crypto.fingerprint(token.encode())] = (now + SESSION_SECONDS, secrets.token_hex(16))
        return token

    def form_key(self, request: Request) -> str | None:
        """Of the session, to be sent back with every form. None when nobody is signed in."""
        expires, key = self._sessions.get(crypto.fingerprint(request.cookies.get(COOKIE, "").encode()), (0.0, ""))
        return key if expires > self.server.clock() else None

    def sign_out(self, request: Request) -> None:
        self._sessions.pop(crypto.fingerprint(request.cookies.get(COOKIE, "").encode()), None)


class WrongPasswordError(Exception):
    pass


class SignedOutError(Exception):
    pass


def _language(request: Request) -> Language:
    return language_of(request.query_params.get("lang") or request.cookies.get("lang") or request.headers.get("accept-language"))


class Words:
    """What a template needs to say something: texts, sizes and times in the page's language."""

    def __init__(self, language: Language, now: int) -> None:
        self.language, self._now = language, now

    def __call__(self, text: str, **values: object) -> str:
        return say(self.language, text, **values)

    def ago(self, at: float | None) -> str:
        if at is None:
            return self("Not saved yet")
        passed = max(0, self._now - int(at))
        if passed >= 2 * DAY:
            return self("{count} days ago", count=passed // DAY)
        if passed >= HOUR:
            return self("{count} h ago", count=passed // HOUR)
        return self("{count} min ago", count=passed // MINUTE) if passed >= MINUTE else self("just now")

    def wait(self, seconds: int) -> str:
        """Rounded up: whoever comes back after it isn't early."""
        in_seconds = seconds <= LONGEST_IN_SECONDS
        return self("{count} s", count=seconds) if in_seconds else self("{count} min", count=-(-seconds // MINUTE))

    def size(self, count: int) -> str:
        text = f"{count / MB:.1f} MB" if count >= MB else f"{-(-count // 1024)} KB"
        return text if self.language == "en" else text.replace("MB", "МБ").replace("KB", "КБ").replace(".", ",")

    def time(self, at: float) -> str:
        return f"{moment(at):%Y-%m-%d %H:%M} UTC"

    def day(self, day: date) -> str:
        return f"{day:%b} {day.day}" if self.language == "en" else f"{day:%d.%m}"


def create_admin(server: Server, prefix: str = "") -> ASGIApp:
    """[prefix] is where it is mounted on the public address, if it is."""
    app = FastAPI(title="Finora admin", docs_url=None, redoc_url=None, openapi_url=None)
    site = Site(server, prefix)
    _add_problems(app, site)
    _add_sign_in(app, site)
    _add_looking(app, site)
    _add_changes(app, site)
    app.mount("/static", StaticFiles(directory=HERE / "static"))
    app.add_middleware(OwnName, hosts={"localhost", urlsplit(server.settings.public_url).hostname or ""})
    if not prefix:
        # On the public address the public door is in front already. A replaced server still shows its page, which says so.
        app.add_middleware(Doorway, server=server, closes=False)
    return app


class Site:
    """What every page needs: the templates, and who may see and send what."""

    def __init__(self, server: Server, prefix: str) -> None:
        self.server, self.prefix, self.admin = server, prefix, Admin(server)
        self._templates = Environment(
            loader=PackageLoader("finora_server.admin"),
            autoescape=True,
            undefined=StrictUndefined,
            trim_blocks=True,
            lstrip_blocks=True,
        )

    def words(self, request: Request) -> Words:
        return Words(_language(request), self.server.now())

    def page(self, request: Request, name: str, status: int = 200, **values: object) -> HTMLResponse:
        words = self.words(request)
        text = self._templates.get_template(name).render(
            say=words,
            prefix=self.prefix,
            version=__version__,
            form_key=self.admin.form_key(request),
            path=request.url.path,
            **values,
        )
        response = HTMLResponse(text, status, {"Content-Security-Policy": POLICY})
        if "lang" in request.query_params:
            response.set_cookie("lang", words.language, max_age=31536000, httponly=True, samesite="strict")
        return response

    def back(self, path: str) -> RedirectResponse:
        # Added, not formatted: this way CodeQL sees that nobody else chooses where the address begins.
        return RedirectResponse(self.prefix + path, 303)

    def signed_in(self, request: Request) -> None:
        if self.admin.form_key(request) is None:
            raise SignedOutError

    def own_form(self, request: Request, form_key: Annotated[str, Form()] = "") -> None:
        """Only a form of this page, sent by this browser."""
        self.signed_in(request)
        if self.server.mirror.superseded:
            raise HTTPException(503, STOPPED)
        if not crypto.same(form_key.encode(), (self.admin.form_key(request) or "").encode()):
            raise HTTPException(403, "The page is too old. Try again.")

    async def known(self, user_id: str) -> str:
        """The id as the records have it, not as the address does."""
        async with self.server.db.read() as db:
            found = await db.scalar(select(User.id).where(User.id == user_id))
        if found is None:
            raise HTTPException(404)
        return found

    async def count(self) -> None:
        """What was asked for in the last minutes isn't in the records yet."""
        try:
            await self.server.usage.flush(self.server.db)
        except SupersededError:
            self.server.mirror.superseded = True


def _add_problems(app: FastAPI, site: Site) -> None:
    async def database_away(request: Request, _: Exception) -> Response:
        return site.page(request, "problem.html", 503, problem="The database can't be reached. Try again in a minute.")

    for kind in DATABASE_AWAY:
        app.add_exception_handler(kind, database_away)

    @app.exception_handler(SignedOutError)
    async def _(_: Request, __: SignedOutError) -> Response:
        return site.back("/sign-in")

    @app.exception_handler(RequestValidationError)
    async def _(request: Request, _: RequestValidationError) -> Response:
        return site.page(request, "problem.html", 422, problem="The page is too old. Try again.")

    @app.exception_handler(HTTPException)
    async def _(request: Request, error: HTTPException) -> Response:
        return site.page(request, "problem.html", error.status_code, problem=str(error.detail))


def _add_sign_in(app: FastAPI, site: Site) -> None:
    @app.get("/sign-in")
    async def sign_in_page(request: Request) -> Response:
        signed_in = site.admin.form_key(request) is not None
        return site.back("/") if signed_in else site.page(request, "sign_in.html", problem=None)

    @app.post("/sign-in")
    async def sign_in(request: Request, password: Annotated[str, Form(max_length=1000)] = "") -> Response:
        say = site.words(request)
        try:
            token = site.admin.sign_in(password, request.scope["state"]["address"])
        except WrongPasswordError:
            return site.page(request, "sign_in.html", 401, problem=say("The password is wrong."))
        except TooManyError as error:
            problem = say("Too many tries. Wait {wait}.", wait=say.wait(error.retry_after))
            return site.page(request, "sign_in.html", 429, problem=problem)
        response = site.back("/")
        response.set_cookie(
            COOKIE,
            token,
            max_age=SESSION_SECONDS,
            httponly=True,
            samesite="strict",
            secure=site.server.settings.admin_public and site.server.settings.is_https,
            path=site.prefix or "/",
        )
        return response

    @app.post("/sign-out", dependencies=[Depends(site.own_form)])
    async def sign_out(request: Request) -> Response:
        site.admin.sign_out(request)
        return site.back("/sign-in")


def _add_looking(app: FastAPI, site: Site) -> None:
    server = site.server

    @app.get("/", dependencies=[Depends(site.signed_in)])
    async def overview(request: Request) -> Response:
        await site.count()
        people, days = await figures.people(server), await figures.days(server)
        return site.page(
            request,
            "overview.html",
            waiting=[p for p in people if p.state == "waiting"],
            people=[p for p in people if p.state != "waiting"],
            used=sum(p.used for p in people),
            limit=server.settings.max_user_mb * MB,
            days=days,
            chart=chart_of(days),
            mirror=server.mirror,
            in_postgres=not server.db.is_sqlite,
            settings=server.settings,
            telegram_name=server.telegram_name,
            update=await asyncio.to_thread(_last_update, server),
            started_at=site.admin.started_at,
        )

    @app.get("/users/{user_id}", dependencies=[Depends(site.signed_in)])
    async def user(user_id: str, request: Request, problem: str = "") -> Response:
        await site.count()
        person = next((p for p in await figures.people(server) if p.id == user_id), None)
        if person is None:
            raise HTTPException(404)
        days = await figures.days(server, user_id)
        return site.page(
            request,
            "user.html",
            person=person,
            limit=server.settings.max_user_mb * MB,
            details=await figures.details(server, user_id),
            days=days,
            chart=chart_of(days),
            mismatch=problem == "login",
        )


def _add_changes(app: FastAPI, site: Site) -> None:
    server, own = site.server, [Depends(site.own_form)]

    @app.post("/users/{user_id}/approve", dependencies=own)
    async def approve(user_id: str) -> Response:
        await accounts.approve(server, user_id)
        return site.back("/")

    @app.post("/users/{user_id}/decline", dependencies=own)
    async def decline(user_id: str) -> Response:
        await accounts.delete_user(server, user_id, only="waiting")
        return site.back("/")

    @app.post("/users/{user_id}/block", dependencies=own)
    async def block(user_id: Annotated[str, Depends(site.known)]) -> Response:
        await accounts.set_blocked(server, user_id, blocked=True)
        return site.back(f"/users/{user_id}")

    @app.post("/users/{user_id}/unblock", dependencies=own)
    async def unblock(user_id: Annotated[str, Depends(site.known)]) -> Response:
        await accounts.set_blocked(server, user_id, blocked=False)
        return site.back(f"/users/{user_id}")

    @app.post("/users/{user_id}/devices/{device_id}/disconnect", dependencies=own)
    async def disconnect(user_id: Annotated[str, Depends(site.known)], device_id: str) -> Response:
        await accounts.disconnect(server, user_id, device_id)
        return site.back(f"/users/{user_id}")

    @app.post("/users/{user_id}/delete", dependencies=own)
    async def delete(user_id: Annotated[str, Depends(site.known)], login: Annotated[str, Form()] = "") -> Response:
        if login.strip().lower() != await accounts.login_of(server, user_id):
            return site.back(f"/users/{user_id}?problem=login")
        await accounts.delete_user(server, user_id)
        return site.back("/")


class OwnName:
    """A foreign site can point its own name at this machine and let the admin's browser talk to it. Then the name gives it away."""

    def __init__(self, app: ASGIApp, hosts: set[str]) -> None:
        self._app, self._hosts = app, hosts

    async def __call__(self, scope: Scope, receive: Receive, send: Send) -> None:
        if scope["type"] == "http" and not self._is_own(dict(scope["headers"]).get(b"host", b"").decode("latin-1")):
            await Response("Unknown address", 421)(scope, receive, send)
        else:
            await self._app(scope, receive, send)

    def _is_own(self, host: str) -> bool:
        name = urlsplit(f"//{host}").hostname or ""
        try:
            return bool(ipaddress.ip_address(name))
        except ValueError:
            return name in self._hosts


class LastUpdate(BaseModel):
    """What the update script on the machine wrote down last."""

    result: str
    checked_at: float
    updated_at: float | None = None
    late: bool = False


def _last_update(server: Server) -> LastUpdate | None:
    try:
        found = LastUpdate.model_validate_json((server.settings.status_dir / "update.json").read_bytes())
    except OSError, ValidationError:
        return None
    return found.model_copy(update={"late": server.now() - found.checked_at > LATE_SECONDS})
