"""The admin's page. Its own port, its own password, no script. Nothing of a user's records gets here."""

import ipaddress
import json
import secrets
from datetime import UTC, date, datetime, timedelta
from pathlib import Path
from typing import Annotated, Any
from urllib.parse import urlsplit

from fastapi import Depends, FastAPI, Form, Request
from fastapi.exceptions import RequestValidationError
from fastapi.responses import HTMLResponse, RedirectResponse, Response
from fastapi.staticfiles import StaticFiles
from jinja2 import Environment, PackageLoader, StrictUndefined
from starlette.exceptions import HTTPException
from starlette.types import ASGIApp, Receive, Scope, Send

from finora_server import __version__, accounts, copies, crypto
from finora_server.admin.texts import say
from finora_server.limits import Rule, TooMany
from finora_server.server import Server
from finora_server.usage import day_of
from finora_server.web import MB, Doorway, moment

HERE = Path(__file__).parent
COOKIE = "finora_admin"
SESSION_SECONDS = 12 * 3600
GUESSES = Rule("admin-guess", 300, 3600)
DAYS = 30
POLICY = "default-src 'none'; style-src 'self'; font-src 'self'; img-src 'self'; form-action 'self'; base-uri 'none'; frame-ancestors 'none'"


class Admin:
    """Sessions live in memory: a restart signs the admin out."""

    def __init__(self, server: Server) -> None:
        self.server = server
        self.started_at = server.now()
        self._sessions: dict[bytes, tuple[float, str]] = {}

    def sign_in(self, password: str, address: str) -> str:
        """The cookie's value. Raises [Wrong], or [TooMany] after a few failures."""
        limits, subject = self.server.limits, f"admin {address}"
        limits.check_wait(subject)
        limits.check(GUESSES, "everybody")
        expected = self.server.settings.admin_password
        right = expected.get_secret_value() if expected else secrets.token_hex()
        if not crypto.same(password.strip().encode(), right.strip().encode()):
            limits.fail(subject)
            limits.hit(GUESSES, "everybody")
            raise Wrong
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


class Wrong(Exception):
    pass


class SignedOut(Exception):
    pass


def language_of(request: Request) -> str:
    chosen = request.query_params.get("lang") or request.cookies.get("lang") or request.headers.get("accept-language", "")
    return "ru" if chosen.lower().startswith("ru") else "en"


class Words:
    """What a template needs to say something: texts, sizes and times in the page's language."""

    def __init__(self, language: str, now: int) -> None:
        self.language, self._now = language, now

    def __call__(self, text: str, **values: object) -> str:
        return say(self.language, text, **values)

    def ago(self, at: float | None) -> str:
        if at is None:
            return self("Not saved yet")
        passed = max(0, self._now - int(at))
        for size, text in ((86400 * 2, "{count} days ago"), (3600, "{count} h ago"), (60, "{count} min ago")):
            if passed >= size:
                return self(text, count=passed // (86400 if size > 3600 else size))
        return self("just now")

    def size(self, count: int) -> str:
        text = f"{count / MB:.1f} MB" if count >= MB else f"{-(-count // 1024)} KB"
        return text.replace("MB", "МБ").replace("KB", "КБ").replace(".", ",") if self.language == "ru" else text

    def time(self, at: float) -> str:
        return f"{moment(at):%Y-%m-%d %H:%M} UTC"

    def day(self, day: date) -> str:
        return f"{day:%d.%m}" if self.language == "ru" else f"{day:%b} {day.day}"


def create_admin(server: Server, prefix: str = "") -> ASGIApp:
    """[prefix] is where it is mounted on the public address, if it is."""
    admin = Admin(server)
    templates = Environment(
        loader=PackageLoader("finora_server.admin"),
        autoescape=True,
        undefined=StrictUndefined,
        trim_blocks=True,
        lstrip_blocks=True,
    )
    app = FastAPI(title="Finora admin", docs_url=None, redoc_url=None, openapi_url=None)

    def page(request: Request, name: str, status: int = 200, **values: Any) -> HTMLResponse:
        words = Words(language_of(request), server.now())
        text = templates.get_template(name).render(
            say=words, prefix=prefix, version=__version__, form_key=admin.form_key(request), path=request.url.path, **values
        )
        response = HTMLResponse(text, status, {"Content-Security-Policy": POLICY})
        if "lang" in request.query_params:
            response.set_cookie("lang", words.language, max_age=31536000, httponly=True, samesite="strict")
        return response

    def back(path: str) -> RedirectResponse:
        # Added, not formatted: this way CodeQL sees that nobody else chooses where the address begins.
        return RedirectResponse(prefix + path, 303)

    def signed_in(request: Request) -> None:
        if admin.form_key(request) is None:
            raise SignedOut

    def own_form(request: Request, form_key: Annotated[str, Form()] = "") -> None:
        """Only a form of this page, sent by this browser."""
        signed_in(request)
        if server.mirror.superseded:
            raise HTTPException(
                503, "This server has stopped: another one was started with the same storage. Switch this one off."
            )
        if not crypto.same(form_key.encode(), (admin.form_key(request) or "").encode()):
            raise HTTPException(403, "The page is too old. Try again.")

    async def known(user_id: str) -> str:
        """The id as the records have it, not as the address does."""
        found = server.db.value("SELECT id FROM user WHERE id = ?", user_id)
        if found is None:
            raise HTTPException(404)
        return found

    @app.exception_handler(SignedOut)
    async def _(_: Request, __: SignedOut) -> Response:
        return back("/sign-in")

    @app.exception_handler(RequestValidationError)
    async def _(request: Request, _: RequestValidationError) -> Response:
        return page(request, "problem.html", 422, problem="The page is too old. Try again.")

    @app.exception_handler(HTTPException)
    async def _(request: Request, error: HTTPException) -> Response:
        return page(request, "problem.html", error.status_code, problem=str(error.detail))

    @app.get("/sign-in")
    async def sign_in_page(request: Request) -> Response:
        return back("/") if admin.form_key(request) else page(request, "sign_in.html", problem=None)

    @app.post("/sign-in")
    async def sign_in(request: Request, password: Annotated[str, Form(max_length=1000)] = "") -> Response:
        words = Words(language_of(request), server.now())
        try:
            token = admin.sign_in(password, request.scope["state"]["address"])
        except Wrong:
            return page(request, "sign_in.html", 401, problem=words("The password is wrong."))
        except TooMany as error:
            wait = (
                words("{count} min", count=-(-error.retry_after // 60))
                if error.retry_after > 90
                else words("{count} s", count=error.retry_after)
            )
            return page(request, "sign_in.html", 429, problem=words("Too many tries. Wait {wait}.", wait=wait))
        response = back("/")
        secure = server.settings.admin_public and server.settings.is_https
        response.set_cookie(
            COOKIE, token, max_age=SESSION_SECONDS, httponly=True, samesite="strict", secure=secure, path=prefix or "/"
        )
        return response

    @app.post("/sign-out", dependencies=[Depends(own_form)])
    async def sign_out(request: Request) -> Response:
        admin.sign_out(request)
        return back("/sign-in")

    @app.get("/", dependencies=[Depends(signed_in)])
    async def overview(request: Request) -> Response:
        server.usage.flush(server.db)
        people = _people(server)
        days = _days(server)
        return page(
            request,
            "overview.html",
            waiting=[p for p in people if p["state"] == "waiting"],
            people=[p for p in people if p["state"] != "waiting"],
            used=sum(p["used"] for p in people),
            limit=server.settings.max_user_mb * MB,
            days=days,
            chart=_chart(days),
            mirror=server.mirror,
            settings=server.settings,
            telegram_name=server.telegram_name,
            update=_update(server),
            started_at=admin.started_at,
        )

    @app.get("/users/{user_id}", dependencies=[Depends(signed_in)])
    async def user(user_id: str, request: Request, problem: str = "") -> Response:
        server.usage.flush(server.db)
        person = next((p for p in _people(server) if p["id"] == user_id), None)
        if person is None:
            raise HTTPException(404)
        db, days = server.db, _days(server, user_id)
        return page(
            request,
            "user.html",
            person=person,
            limit=server.settings.max_user_mb * MB,
            devices=db.all("SELECT id, name, created_at, seen_at FROM device WHERE user_id = ? ORDER BY seen_at DESC", user_id),
            backups=db.one("SELECT count(*) AS count, max(made_at) AS latest FROM backup WHERE user_id = ?", user_id),
            sync=db.value("SELECT saved_at FROM sync_copy WHERE user_id = ?", user_id),
            keys=db.value("SELECT count(*) FROM ai_key WHERE user_id = ?", user_id),
            friends=db.value("SELECT count(*) FROM friendship WHERE user_id = ?", user_id),
            days=days,
            chart=_chart(days),
            mismatch=problem == "login",
        )

    @app.post("/users/{user_id}/approve", dependencies=[Depends(own_form)])
    async def approve(user_id: str) -> Response:
        accounts.approve(server, user_id)
        return back("/")

    @app.post("/users/{user_id}/decline", dependencies=[Depends(own_form)])
    async def decline(user_id: str) -> Response:
        if server.db.value("SELECT state FROM user WHERE id = ?", user_id) == "waiting":
            await accounts.delete_user(server, user_id)
        return back("/")

    @app.post("/users/{user_id}/block", dependencies=[Depends(own_form)])
    async def block(user_id: Annotated[str, Depends(known)]) -> Response:
        accounts.set_blocked(server, user_id, True)
        return back(f"/users/{user_id}")

    @app.post("/users/{user_id}/unblock", dependencies=[Depends(own_form)])
    async def unblock(user_id: Annotated[str, Depends(known)]) -> Response:
        accounts.set_blocked(server, user_id, False)
        return back(f"/users/{user_id}")

    @app.post("/users/{user_id}/devices/{device_id}/disconnect", dependencies=[Depends(own_form)])
    async def disconnect(user_id: Annotated[str, Depends(known)], device_id: str) -> Response:
        accounts.disconnect(server, user_id, device_id)
        return back(f"/users/{user_id}")

    @app.post("/users/{user_id}/delete", dependencies=[Depends(own_form)])
    async def delete(user_id: Annotated[str, Depends(known)], login: Annotated[str, Form()] = "") -> Response:
        if login.strip().lower() != server.db.value("SELECT login FROM user WHERE id = ?", user_id):
            return back(f"/users/{user_id}?problem=login")
        await accounts.delete_user(server, user_id)
        return back("/")

    app.mount("/static", StaticFiles(directory=HERE / "static"))
    app.add_middleware(OwnName, hosts={"localhost", urlsplit(server.settings.public_url).hostname or ""})
    if not prefix:
        # On the public address the public door is in front already. A replaced server still shows its page, which says so.
        app.add_middleware(Doorway, settings=server.settings, limits=server.limits, stopped=lambda: None, large=lambda _: False)
    return app


class OwnName:
    """A foreign site can point its own name at this machine and let the admin's browser talk to it. Then the name gives it away."""

    def __init__(self, app: ASGIApp, hosts: set[str]) -> None:
        self._app, self._hosts = app, hosts

    async def __call__(self, scope: Scope, receive: Receive, send: Send) -> None:
        if scope["type"] == "http" and not self._is_own(dict(scope["headers"]).get(b"host", b"").decode("latin-1")):
            return await Response("Unknown address", 421)(scope, receive, send)
        await self._app(scope, receive, send)

    def _is_own(self, host: str) -> bool:
        name = urlsplit(f"//{host}").hostname or ""
        try:
            return bool(ipaddress.ip_address(name))
        except ValueError:
            return name in self._hosts


def _people(server: Server) -> list[dict[str, Any]]:
    since = (datetime.fromtimestamp(server.now(), UTC).date() - timedelta(days=DAYS - 1)).isoformat()
    rows = server.db.all(
        "SELECT u.id, u.login, u.name, u.state, u.created_at, "
        "(SELECT max(seen_at) FROM device WHERE user_id = u.id) AS seen_at, "
        "(SELECT coalesce(sum(requests), 0) FROM ai_day WHERE user_id = u.id AND day >= ?) AS requests "
        "FROM user u ORDER BY u.created_at DESC, u.id",
        since,
    )
    return [dict(r) | {"used": copies.used_bytes(server, r["id"])} for r in rows]


def _days(server: Server, user_id: str | None = None) -> list[dict[str, Any]]:
    """The last days, also those without a request."""
    today = date.fromisoformat(day_of(server.now()))
    rows = server.db.all(
        "SELECT day, sum(requests) AS requests, sum(suggestions) AS suggestions FROM ai_day WHERE (?1 IS NULL OR user_id = ?1) GROUP BY day",
        user_id,
    )
    found = {r["day"]: r for r in rows}
    result = []
    for back in range(DAYS - 1, -1, -1):
        day = today - timedelta(days=back)
        row = found.get(day.isoformat())
        result.append({"day": day, "requests": row["requests"] if row else 0, "suggestions": row["suggestions"] if row else 0})
    return result


CHART_WIDTH, CHART_HEIGHT, STEP = 720, 120, 24


def _chart(days: list[dict[str, Any]]) -> dict[str, Any]:
    """Where the bars stand. The scale ends at a round number above the highest day."""
    most = max(d["requests"] for d in days)
    top = next((n * 10**p for p in range(9) for n in (4, 6, 8, 10, 20, 30) if n * 10**p >= most), most)
    bars = []
    for i, d in enumerate(days):
        height = round(d["requests"] / top * CHART_HEIGHT, 1)
        bars.append(d | {"x": i * STEP, "height": max(height, 2) if d["requests"] else 0, "label": (len(days) - 1 - i) % 7 == 0})
    return {"bars": bars, "top": top, "any": most > 0, "width": CHART_WIDTH, "height": CHART_HEIGHT, "step": STEP}


def _update(server: Server) -> dict[str, Any] | None:
    """What the update script on the machine wrote down last."""
    try:
        found = json.loads((server.settings.status_dir / "update.json").read_text(encoding="utf-8"))
        checked, updated = float(found["checked_at"]), found.get("updated_at")
        return {
            "result": str(found["result"]),
            "checked_at": checked,
            "updated_at": float(updated) if updated else None,
            "late": server.now() - checked > 6 * 3600,
        }
    except OSError, ValueError, KeyError, TypeError:
        return None
