"""What waits for a phone."""

from typing import Annotated

from fastapi import APIRouter, Query

from finora_server.domains.inbox import service
from finora_server.domains.inbox.schemas import Closing, Item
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
    """Everything that still waits, the oldest first. What is no longer here was withdrawn."""
    return await service.waiting(ctx, who.user_id, after, limit)


@router.post("/close", status_code=204)
async def close(body: Closing, who: User, ctx: Ctx) -> None:
    """The phone has kept it, or the user has decided. Several at once, so that the phone sends one request. Saying it twice is fine."""
    await service.close(ctx, who.user_id, body.items)
