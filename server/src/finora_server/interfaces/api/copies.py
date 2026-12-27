"""The two copies of a user's data: the backups, and the current state for AI assistants. Their bytes come and go as they are."""

from collections.abc import AsyncIterator
from typing import Annotated

from fastapi import APIRouter, Query, Request
from fastapi.responses import Response, StreamingResponse
from starlette.requests import ClientDisconnect

from finora_server.domains.common.errors import TooSlowError
from finora_server.domains.copies import service
from finora_server.domains.copies.schemas import BackupInfo, BackupQuery, Space, SyncInfo, SyncQuery
from finora_server.infrastructure.storage import Stream
from finora_server.interfaces.api.dependencies import User
from finora_server.interfaces.web.dependencies import Ctx

router = APIRouter(prefix="/v1", tags=["copies"])
uploads = APIRouter(prefix="/v1", tags=["copies"])
"""These take larger bodies than the rest."""


async def _pieces(request: Request) -> AsyncIterator[bytes]:
    try:
        async for piece in request.stream():
            yield piece
    except ClientDisconnect:
        raise TooSlowError("too_slow", "The upload was broken off") from None


def _download(found: Stream) -> Response:
    return StreamingResponse(found.pieces, media_type="application/octet-stream", headers={"Content-Length": str(found.size)})


@router.get("/space")
async def space(who: User, ctx: Ctx) -> Space:
    return await service.space(ctx, who.user_id)


@uploads.put("/sync", status_code=204)
async def save_sync(request: Request, who: User, ctx: Ctx, about: Annotated[SyncQuery, Query()]) -> None:
    """One phone sends it. When another one takes over, the first one learns it at its next try."""
    await service.save_sync(ctx, who, about, _pieces(request))


@router.get("/sync/info")
async def sync_info(who: User, ctx: Ctx) -> SyncInfo:
    return await service.sync_info(ctx, who)


@router.get("/sync", response_class=Response)
async def get_sync(who: User, ctx: Ctx) -> Response:
    return _download(await service.open_sync(ctx, who.user_id))


@uploads.post("/backups", status_code=201)
async def add_backup(request: Request, who: User, ctx: Ctx, about: Annotated[BackupQuery, Query()]) -> BackupInfo:
    return await service.add_backup(ctx, who.user_id, about, _pieces(request))


@router.get("/backups")
async def backups(who: User, ctx: Ctx) -> list[BackupInfo]:
    return await service.backups(ctx, who.user_id)


@router.get("/backups/{backup_id}", response_class=Response)
async def get_backup(backup_id: str, who: User, ctx: Ctx) -> Response:
    return _download(await service.open_backup(ctx, who.user_id, backup_id))


@router.delete("/backups/{backup_id}", status_code=204)
async def delete_backup(backup_id: str, who: User, ctx: Ctx) -> None:
    await service.delete_backup(ctx, who.user_id, backup_id)
