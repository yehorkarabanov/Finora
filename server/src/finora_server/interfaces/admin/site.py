"""What every page of the admin needs: the templates, and who may see and send what."""

import secrets
import time
from typing import Annotated, Final, cast

from cachetools import TTLCache
from fastapi import Depends, Form, Request
from fastapi.responses import HTMLResponse, RedirectResponse
from starlette.exceptions import HTTPException

from finora_server import __version__
from finora_server.context import Context
from finora_server.infrastructure import crypto
from finora_server.infrastructure.i18n import current_language
from finora_server.infrastructure.i18n import gettext_noop as N_
from finora_server.infrastructure.limits import HOUR, rule
from finora_server.interfaces.web.templating import open_templates

COOKIE: Final = "finora_admin"
SESSION_SECONDS: Final = 12 * HOUR
A_YEAR: Final = 365 * 24 * HOUR
FAILURES = rule("admin-failure", 5, 15 * 60)
"""From one address."""
GUESSES = rule("admin-guess", 300, HOUR)
"""From everywhere."""
POLICY: Final = (
    "default-src 'none'; style-src 'self'; font-src 'self'; img-src 'self'; form-action 'self'; base-uri 'none'; "
    "frame-ancestors 'none'"
)

PACKAGE: Final = "finora_server.interfaces.admin"
templates = open_templates(PACKAGE)


class WrongPasswordError(Exception):
    pass


class NotSignedInError(Exception):
    pass


class Site:
    """The cookie is signed and says which session it is. Which sessions are open is known only here: signing out ends one for good, and
    a restart ends them all.
    """

    def __init__(self, ctx: Context, prefix: str) -> None:
        self.ctx, self.prefix = ctx, prefix
        self.started_at = ctx.now()
        self._open: TTLCache[str, bool] = TTLCache(100, SESSION_SECONDS, timer=time.time)

    async def sign_in(self, request: Request, password: str, address: str) -> None:
        """Raises [WrongPasswordError], or [TooManyError] after a few failures."""
        limits = self.ctx.limits
        # Counted before the comparison, or many tries at the same moment would all get through.
        await limits.hit(FAILURES, address)
        await limits.hit(GUESSES, "everybody")
        expected = self.ctx.settings.admin_password
        right = secrets.token_hex() if expected is None else expected.get_secret_value()
        if not crypto.same(password.strip().encode(), right.encode()):
            raise WrongPasswordError
        await limits.forget(FAILURES, address)
        session_id = secrets.token_urlsafe()
        self._open[session_id] = True
        request.session.update(id=session_id, form_key=secrets.token_hex(16))

    def form_key(self, request: Request) -> str | None:
        """Of the session, to be sent back with every form. None when nobody is signed in."""
        return str(request.session["form_key"]) if request.session.get("id") in self._open else None

    def sign_out(self, request: Request) -> None:
        self._open.pop(request.session.get("id", ""), None)
        request.session.clear()

    def page(self, request: Request, name: str, status: int = 200, **values: object) -> HTMLResponse:
        response = templates.TemplateResponse(
            request,
            name,
            {
                "prefix": self.prefix,
                "version": __version__,
                "form_key": self.form_key(request),
                "now": self.ctx.now(),
                **values,
            },
            status,
            {"Content-Security-Policy": POLICY},
        )
        if "lang" in request.query_params:
            response.set_cookie("lang", current_language(), max_age=A_YEAR, httponly=True, samesite="strict")
        return response

    def back(self, path: str) -> RedirectResponse:
        # Added, not formatted: this way CodeQL sees that nobody else chooses where the address begins.
        return RedirectResponse(self.prefix + path, 303)


def get_site(request: Request) -> Site:
    return cast("Site", request.app.state.site)


type OwnSite = Annotated[Site, Depends(get_site)]


def signed_in(request: Request, site: OwnSite) -> None:
    if site.form_key(request) is None:
        raise NotSignedInError


def own_form(request: Request, site: OwnSite, form_key: Annotated[str, Form()] = "") -> None:
    """Only a form of this page, sent by this browser."""
    expected = site.form_key(request)
    if expected is None:
        raise NotSignedInError
    if site.ctx.mirror.superseded:
        raise HTTPException(503, STOPPED)
    if not crypto.same(form_key.encode(), expected.encode()):
        raise HTTPException(403, TOO_OLD)


STOPPED: Final = N_("This server has stopped: another one was started with the same records. Switch this one off.")
TOO_OLD: Final = N_("The page is too old. Try again.")
