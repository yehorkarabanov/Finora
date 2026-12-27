"""The admin's page. Its own port, its own password, no script. Nothing of a user's records gets here."""

from pathlib import Path
from urllib.parse import urlsplit

from fastapi import FastAPI, Request
from fastapi.exceptions import RequestValidationError
from fastapi.responses import Response
from fastapi.staticfiles import StaticFiles
from starlette.exceptions import HTTPException
from starlette.middleware.sessions import SessionMiddleware
from starlette.middleware.trustedhost import TrustedHostMiddleware

from finora_server.context import Context
from finora_server.infrastructure import crypto
from finora_server.infrastructure.config import MB
from finora_server.infrastructure.database.engine import DATABASE_AWAY
from finora_server.infrastructure.i18n import gettext as _
from finora_server.infrastructure.i18n import gettext_noop as N_
from finora_server.interfaces.admin.pages import router
from finora_server.interfaces.admin.site import COOKIE, SESSION_SECONDS, TOO_OLD, NotSignedInError, Site
from finora_server.interfaces.web.middleware import add_middleware

NOT_FOUND = N_("Not Found")


def create_admin(ctx: Context, prefix: str = "") -> FastAPI:
    """[prefix] is where it is mounted on the public address, if it is."""
    settings = ctx.settings
    app = FastAPI(title="Finora admin", docs_url=None, redoc_url=None, openapi_url=None, max_body_size=MB)
    site = app.state.site = Site(ctx, prefix)
    app.include_router(router)
    app.mount("/static", StaticFiles(directory=Path(__file__).parent / "static"))
    _add_problems(app, site)
    app.add_middleware(
        SessionMiddleware,
        secret_key=crypto.to_text(crypto.derive(settings.key, "server/admin-session")),
        session_cookie=COOKIE,
        max_age=SESSION_SECONDS,
        path=prefix or "/",
        same_site="strict",
        https_only=settings.admin_public and settings.is_https,
    )
    # A foreign site can point its own name at this machine and let the admin's browser talk to it. Then the name gives it away.
    own_names = ["localhost", "127.0.0.1", "[::1]", urlsplit(settings.public_url).hostname or "localhost"]
    app.add_middleware(TrustedHostMiddleware, allowed_hosts=own_names)
    if not prefix:
        # On the public address its middleware is in front already. A replaced server still shows its page, which says so.
        add_middleware(app, ctx, closes=False)
    return app


def _add_problems(app: FastAPI, site: Site) -> None:
    async def database_away(request: Request, _error: Exception) -> Response:
        return site.page(request, "problem.html", 503, problem=_("The database can't be reached. Try again in a minute."))

    for kind in DATABASE_AWAY:
        app.add_exception_handler(kind, database_away)

    @app.exception_handler(NotSignedInError)
    async def _not_signed_in(_request: Request, _error: NotSignedInError) -> Response:
        return site.back("/sign-in")

    @app.exception_handler(RequestValidationError)
    async def _invalid(request: Request, _error: RequestValidationError) -> Response:
        return site.page(request, "problem.html", 422, problem=_(TOO_OLD))

    @app.exception_handler(HTTPException)
    async def _refused(request: Request, error: HTTPException) -> Response:
        return site.page(request, "problem.html", error.status_code, problem=_(str(error.detail)))
