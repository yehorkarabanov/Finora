"""What can be asked without a token: whether the server is well, what it can do, and the page behind an invitation."""

import secrets

from fastapi import APIRouter, Request
from fastapi.responses import JSONResponse, Response
from pydantic import BaseModel
from sqlalchemy import text

from finora_server import __version__
from finora_server.infrastructure.webpush import WebPush
from finora_server.interfaces.web.dependencies import Ctx
from finora_server.interfaces.web.middleware import HEALTH
from finora_server.interfaces.web.templating import open_templates

API_VERSION = 1

router = APIRouter()
templates = open_templates("finora_server.interfaces.api")


class About(BaseModel):
    """What the app has to know before it connects."""

    server: str
    api: int
    registration: bool
    mcp: bool
    telegram: bool
    push_key: str
    """For the phone's push service: it lets only the server with this key wake the phone. It changes with the server's own key."""


@router.get(HEALTH)
async def health(ctx: Ctx) -> JSONResponse:
    """For Docker and the update script: whether the server answers and can read its records."""
    async with ctx.db.read() as db:
        await db.execute(text("SELECT 1 FROM users LIMIT 1"))
    return JSONResponse({"status": "ok", "version": __version__})


@router.get("/v1/server")
async def about(ctx: Ctx) -> About:
    settings = ctx.settings
    return About(
        server=__version__,
        api=API_VERSION,
        registration=settings.registration,
        mcp=settings.mcp,
        telegram=settings.telegram_token is not None,
        push_key=WebPush(settings.key, settings.public_url).public_key,
    )


@router.get("/i/{code}", include_in_schema=False)
async def invitation(code: str, request: Request) -> Response:  # noqa: ARG001 - it has to be in the address, and nothing is said about it
    """For somebody who opened a friend's link in a browser. The same page whether the code is right or not."""
    nonce = secrets.token_urlsafe(16)
    page = templates.TemplateResponse(request, "invitation.html", {"nonce": nonce})
    page.headers["Content-Security-Policy"] = f"default-src 'none'; style-src 'nonce-{nonce}'; frame-ancestors 'none'"
    return page
