"""What waits for the user's yes or no."""

from typing import Annotated

from fastapi import APIRouter, Query

from finora_server.domains.inbox import service
from finora_server.domains.inbox.schemas import Decision, Item
from finora_server.interfaces.api.dependencies import User
from finora_server.interfaces.web.dependencies import Ctx

router = APIRouter(prefix="/v1/inbox", tags=["inbox"])


@router.get("")
async def waiting(
    who: User,
    ctx: Ctx,
    after: Annotated[int, Query(ge=0)] = 0,
    limit: Annotated[int, Query(ge=1, le=200)] = 100,
) -> list[Item]:
    """Everything that still waits, the oldest first. What is no longer here was withdrawn or answered on another device."""
    return await service.waiting(ctx, who.user_id, after, limit)


@router.post("/{seq}/close", status_code=204)
async def close(seq: int, body: Decision, who: User, ctx: Ctx) -> None:
    """The user has decided, and the phone has written it down. Saying it twice is fine."""
    await service.close(ctx, who.user_id, seq, body.result)
