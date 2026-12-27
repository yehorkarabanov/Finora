"""What can be asked without signing in: whether the server is well, what it can do, and the page behind an invitation."""

import secrets

from fastapi import APIRouter, Request
from fastapi.responses import JSONResponse, Response
from pydantic import BaseModel

from finora_server import __version__
from finora_server.interfaces.api.dependencies import Ctx
from finora_server.interfaces.web.middleware import HEALTH
from finora_server.interfaces.web.templating import open_templates

API_VERSION = 1

router = APIRouter()
templates = open_templates("finora_server.interfaces.api")


class About(BaseModel):
    """What the app has to know before it signs in."""

    server: str
    api: int
    registration: bool
    mcp: bool
    telegram: bool
    max_copy_mb: int


@router.get(HEALTH)
async def health(ctx: Ctx) -> JSONResponse:
    """For Docker and the update script: whether this server should be running at all."""
    good = not ctx.mirror.superseded
    return JSONResponse({"status": "ok" if good else "stopped", "version": __version__}, 200 if good else 503)


@router.get("/v1/server")
async def about(ctx: Ctx) -> About:
    settings = ctx.settings
    return About(
        server=__version__,
        api=API_VERSION,
        registration=settings.registration,
        mcp=settings.mcp,
        telegram=settings.telegram_token is not None,
        max_copy_mb=settings.max_copy_mb,
    )


@router.get("/i/{code}", include_in_schema=False)
async def invitation(code: str, request: Request) -> Response:  # noqa: ARG001 - it has to be in the address, and nothing is said about it
    """For somebody who opened a friend's link in a browser. The same page whether the code is right or not."""
    nonce = secrets.token_urlsafe(16)
    page = templates.TemplateResponse(request, "invitation.html", {"nonce": nonce})
    page.headers["Content-Security-Policy"] = f"default-src 'none'; style-src 'nonce-{nonce}'; frame-ancestors 'none'"
    return page
