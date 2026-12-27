"""An event's Telegram guests, as its owner manages them in the app."""

from fastapi import APIRouter

from finora_server.domains.guests import service
from finora_server.domains.guests.schemas import GuestInfo, GuestInviteLink, NewGuestInvite
from finora_server.interfaces.api.dependencies import User
from finora_server.interfaces.web.dependencies import Ctx

router = APIRouter(prefix="/v1/events/{event_id}/guests", tags=["events"])


@router.get("")
async def guests(event_id: str, who: User, ctx: Ctx) -> list[GuestInfo]:
    return await service.guests(ctx, who.user_id, event_id)


@router.post("/invites", status_code=201)
async def invite(event_id: str, body: NewGuestInvite, who: User, ctx: Ctx) -> GuestInviteLink:
    return await service.invite(ctx, who.user_id, event_id, body)


@router.delete("", status_code=204)
async def stop(event_id: str, who: User, ctx: Ctx) -> None:
    """The guests lose the event, and the invitations stop working. What the guests added stays."""
    await service.stop(ctx, who.user_id, event_id)


@router.delete("/{person_id}", status_code=204)
async def remove(event_id: str, person_id: str, who: User, ctx: Ctx) -> None:
    """What they added stays."""
    await service.remove(ctx, who.user_id, event_id, person_id)
