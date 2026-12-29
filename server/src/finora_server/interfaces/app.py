"""The public address: the app's API, Claude's tools, and the admin's page if it is let out there."""

from fastapi import FastAPI
from starlette.routing import Route

from finora_server import __version__
from finora_server.context import Context
from finora_server.domains.assistants.service import EXTRACT_BYTES
from finora_server.infrastructure.config import MB
from finora_server.interfaces.admin.app import create_admin
from finora_server.interfaces.api import about, accounts, assistants, events, friends, guests, inbox
from finora_server.interfaces.mcp.server import ADDRESS, create_mcp
from finora_server.interfaces.miniapp.app import create_mini_app
from finora_server.interfaces.web.addresses import MINI_APP
from finora_server.interfaces.web.errors import add_error_handlers
from finora_server.interfaces.web.middleware import add_middleware


def create_app(ctx: Context) -> FastAPI:
    settings = ctx.settings
    mcp = create_mcp(ctx) if settings.mcp else None
    app = FastAPI(
        title="Finora server",
        version=__version__,
        docs_url=None,
        redoc_url=None,
        openapi_url=None,
        lifespan=None if mcp is None else mcp.lifespan,
        max_body_size=MB,
    )
    app.state.context = ctx
    add_error_handlers(app)
    for domain in (accounts, inbox, assistants, friends, events, guests, about):
        app.include_router(domain.router)
    app.include_router(assistants.uploads, max_body_size=EXTRACT_BYTES)
    if mcp is not None:
        app.router.routes.append(Route(ADDRESS, mcp))
    app.mount(MINI_APP, create_mini_app(ctx))
    if settings.admin_public and settings.admin_password is not None:
        app.mount("/admin", create_admin(ctx, "/admin"))
    add_middleware(app, ctx)
    return app
