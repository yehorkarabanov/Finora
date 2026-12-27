"""The keys for AI assistants, as their owner manages them in the app."""

from fastapi import APIRouter

from finora_server.domains.assistants import service
from finora_server.domains.assistants.schemas import AiKeyInfo, NewAiKey
from finora_server.interfaces.api.dependencies import User
from finora_server.interfaces.web.dependencies import Ctx

router = APIRouter(prefix="/v1/ai-keys", tags=["claude"])


@router.get("")
async def ai_keys(who: User, ctx: Ctx) -> list[AiKeyInfo]:
    return await service.ai_keys(ctx, who.user_id)


@router.post("", status_code=201)
async def add_key(body: NewAiKey, who: User, ctx: Ctx) -> None:
    await service.add_key(ctx, who.user_id, body)


@router.delete("/{key_id}", status_code=204)
async def remove_key(key_id: str, who: User, ctx: Ctx) -> None:
    """Stops working at once. The phone then makes a new sync key, because the removed one may still know the old."""
    await service.remove_key(ctx, who.user_id, key_id)
