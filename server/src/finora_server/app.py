"""Puts the features together."""

import logging
from collections.abc import AsyncIterator, Callable
from contextlib import asynccontextmanager

from fastapi import FastAPI
from fastapi.responses import JSONResponse
from pydantic import BaseModel
from sqlalchemy import delete
from starlette.routing import Route

from finora_server import __version__, accounts, copies, events, friends, guests, inbox
from finora_server.admin.pages import create_admin
from finora_server.ai import keys as ai_keys
from finora_server.ai.gate import ADDRESS, Gate
from finora_server.ai.tools import create_mcp
from finora_server.records import AiDay, Device, FriendInvite, GuestInvite
from finora_server.server import Ctx, Server
from finora_server.usage import day_of
from finora_server.web import STOPPED, Doorway, add_error_handlers

log = logging.getLogger(__name__)

API_VERSION = 1
USE_DAYS = 90
"""How long the numbers for the admin's chart are kept."""


class About(BaseModel):
    """What the app has to know before it signs in."""

    server: str
    api: int
    registration: bool
    mcp: bool
    telegram: bool
    max_copy_mb: int


def stopped(server: Server) -> Callable[[], str | None]:
    return lambda: STOPPED if server.mirror.superseded else None


def create_app(server: Server) -> FastAPI:
    mcp = create_mcp(server).http_app(path=ADDRESS, json_response=True, stateless_http=True, host_origin_protection=False)

    @asynccontextmanager
    async def lifespan(_: FastAPI) -> AsyncIterator[None]:
        async with mcp.lifespan(mcp):
            yield

    app = FastAPI(title="Finora server", version=__version__, docs_url=None, redoc_url=None, openapi_url=None, lifespan=lifespan)
    app.state.server = server
    add_error_handlers(app)
    for feature in (accounts, copies, inbox, ai_keys, friends, events, guests):
        app.include_router(feature.router)
    app.include_router(friends.page)

    @app.get("/health")
    async def health() -> JSONResponse:
        """For Docker and the update script: whether this server should be running at all."""
        good = not server.mirror.superseded
        return JSONResponse({"status": "ok" if good else "stopped", "version": __version__}, 200 if good else 503)

    @app.get("/v1/server")
    async def about(server: Ctx) -> About:
        settings = server.settings
        return About(
            server=__version__,
            api=API_VERSION,
            registration=settings.registration,
            mcp=settings.mcp,
            telegram=settings.telegram_token is not None,
            max_copy_mb=settings.max_copy_mb,
        )

    if server.settings.mcp:
        gate = Gate(server, mcp)
        # Both, because a redirect would lose the key or the request on the way.
        app.router.routes += [Route(ADDRESS, gate), Route(f"{ADDRESS}/", gate)]
    if server.settings.admin_public and server.settings.admin_password:
        app.mount("/admin", create_admin(server, "/admin"))
    app.add_middleware(Doorway, settings=server.settings, limits=server.limits, stopped=stopped(server), large=copies.is_large)
    return app


async def housekeeping(server: Server) -> None:
    """Once a day: what has expired and what was left behind."""
    settings, now = server.settings, server.now()
    async with server.db.tx() as db:
        await accounts.forget_waiting(db, server)
        await db.execute(delete(Device).where(Device.seen_at < now - settings.session_days * 86400))
        await db.execute(delete(FriendInvite).where(FriendInvite.expires_at < now))
        await db.execute(delete(GuestInvite).where(GuestInvite.expires_at < now))
        await db.execute(delete(AiDay).where(AiDay.day < day_of(now - USE_DAYS * 86400)))
    await inbox.expire(server)
    await copies.expire_all_backups(server)
    if swept := await copies.sweep_storage(server):
        log.info("Deleted %d objects that belonged to nobody", swept)
