"""The key for AI assistants, and what it opens."""

from typing import Annotated

from fastapi import APIRouter, Body, Query

from finora_server.domains.assistants import service
from finora_server.domains.assistants.schemas import AiKeyInfo, NewAiKey
from finora_server.interfaces.api.dependencies import User
from finora_server.interfaces.web.dependencies import Ctx

router = APIRouter(prefix="/v1/ai-key", tags=["claude"])
uploads = APIRouter(prefix="/v1/extract", tags=["claude"])
"""Takes a larger body than the rest."""


@router.get("")
async def ai_key(who: User, ctx: Ctx) -> AiKeyInfo | None:
    return await service.ai_key(ctx, who.user_id)


@router.put("", status_code=204)
async def set_key(body: NewAiKey, who: User, ctx: Ctx) -> None:
    """The one before stops working at once, and the extract it opened is deleted. The phone sends a new one."""
    await service.set_key(ctx, who.user_id, body)


@router.delete("", status_code=204)
async def remove_key(who: User, ctx: Ctx) -> None:
    await service.remove_key(ctx, who.user_id)


@uploads.put("", status_code=204)
async def save_extract(
    who: User,
    ctx: Ctx,
    key_id: Annotated[str, Query(max_length=32)],
    extract: Annotated[bytes, Body(media_type="application/octet-stream")],
) -> None:
    """The body is the encrypted extract, as it is. In place of the one before."""
    await service.save_extract(ctx, who.user_id, key_id, extract)
