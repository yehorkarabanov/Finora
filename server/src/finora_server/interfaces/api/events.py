"""Events that several people fill in."""

from typing import Annotated

from fastapi import APIRouter, Query

from finora_server.domains.events import entries as event_entries
from finora_server.domains.events import service
from finora_server.domains.events.schemas import EntryInfo, EventInfo, Invitation, Join, NewEntry, NewEvent
from finora_server.domains.guests.service import events_with_guests
from finora_server.interfaces.api.dependencies import User
from finora_server.interfaces.web.dependencies import Ctx

router = APIRouter(prefix="/v1/events", tags=["events"])


@router.post("", status_code=201)
async def create(body: NewEvent, who: User, ctx: Ctx) -> None:
    await service.create(ctx, who.user_id, body)


@router.get("")
async def events(who: User, ctx: Ctx) -> list[EventInfo]:
    return await service.events(ctx, who.user_id, await events_with_guests(ctx, who.user_id))


@router.post("/{event_id}/invite", status_code=202)
async def invite(event_id: str, body: Invitation, who: User, ctx: Ctx) -> None:
    """A friend of the owner. They see the event after they accept it in the app."""
    await service.invite(ctx, who.user_id, event_id, body)


@router.post("/{event_id}/join", status_code=204)
async def join(event_id: str, body: Join, who: User, ctx: Ctx) -> None:
    """The key is encrypted again with the member's own account key, so that their next phone can open it."""
    await service.join(ctx, who.user_id, event_id, body.sealed_key)


@router.delete("/{event_id}/members/{user_id}", status_code=204)
async def remove_member(event_id: str, user_id: str, who: User, ctx: Ctx) -> None:
    """Oneself, or anybody by the owner. What they added stays, and so does what they have on their phone."""
    await service.remove_member(ctx, who.user_id, event_id, user_id)


@router.delete("/{event_id}", status_code=204)
async def delete(event_id: str, who: User, ctx: Ctx) -> None:
    await service.delete(ctx, who.user_id, event_id)


@router.get("/{event_id}/entries")
async def entries(
    event_id: str,
    who: User,
    ctx: Ctx,
    after: Annotated[int, Query(ge=0)] = 0,
    limit: Annotated[int, Query(ge=1, le=1000)] = 500,
) -> list[EntryInfo]:
    return await event_entries.entries(ctx, who.user_id, event_id, after, limit)


@router.post("/{event_id}/entries", status_code=201)
async def add_entry(event_id: str, body: NewEntry, who: User, ctx: Ctx) -> int:
    """Returns the entry's number. The phone chooses the id, so sending it again adds nothing."""
    return await event_entries.add(ctx, who.user_id, event_id, body)
