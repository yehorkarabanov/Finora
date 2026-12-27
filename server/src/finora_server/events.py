"""Events that several people fill in. The server keeps a list of encrypted entries and who may read it.

App users have the event's key. Telegram guests have it too, in a way of their own: see [finora_server.guests].
"""

import contextlib
from collections import defaultdict
from collections.abc import Iterable
from dataclasses import dataclass
from datetime import datetime
from typing import Annotated

from fastapi import APIRouter, Query
from pydantic import BaseModel, ValidationError
from sqlalchemy import func, select
from sqlalchemy.ext.asyncio import AsyncSession

from finora_server import crypto, inbox, records
from finora_server.accounts import Body, Id, User
from finora_server.contract.event import ENTRY, About, Paid, Person, Purchase, SharedEvent
from finora_server.friends import check_friend, name_of
from finora_server.limits import Rule
from finora_server.records import EventEntry, EventMember, Guest, GuestInvite
from finora_server.server import Ctx, News, Server
from finora_server.text import new_id
from finora_server.web import ApiError, Key32, SealedText, moment

router = APIRouter(prefix="/v1/events", tags=["events"])

MOST_ENTRIES = 5000
MOST_EVENTS = 200
MOST_PEOPLE = 100
ENTRY_BYTES = 16 * 1024


class NewEvent(Body):
    id: Id
    sealed_key: SealedText
    """The event's key, encrypted with the creator's account key."""


class Member(BaseModel):
    id: str
    name: str
    joined: bool


class Event(BaseModel):
    id: str
    mine: bool
    joined: bool
    sealed_key: SealedText
    members: list[Member]
    latest: int
    """The number of the last entry, to see whether there is something new."""
    guests: bool
    """Whether there are Telegram guests, or invitations for them: then a new entry should come with the event's key."""


class Invitation(Body):
    friend_id: str
    id: Id
    body: SealedText
    """An `EventInvitation` for the friend."""


class Join(Body):
    sealed_key: SealedText


class NewEntry(Body):
    id: Id
    body: SealedText
    event_key: Key32 | None = None
    """Only for an event with Telegram guests, so that the bot can tell them what is new. Forgotten as soon as it has."""


class Entry(BaseModel):
    seq: int
    id: str
    author: str
    """A user's id, or `guest:` with the person's id in the event."""
    body: SealedText
    created_at: datetime


@router.post("", status_code=201)
async def create(body: NewEvent, who: User, server: Ctx) -> None:
    async with server.db.tx() as db:
        before = await db.get(records.Event, body.id)
        if before is not None:
            if before.owner_id == who.user_id:
                return
            raise ApiError(409, "id_taken", "Choose another id")
        if (await db.scalar(select(func.count()).where(records.Event.owner_id == who.user_id)) or 0) >= MOST_EVENTS:
            raise ApiError(409, "too_many_events", "Too many events")
        db.add(records.Event(id=body.id, owner_id=who.user_id, created_at=server.now()))
        await db.flush()
        db.add(EventMember(event_id=body.id, user_id=who.user_id, sealed_key=body.sealed_key, joined=True))


@router.get("")
async def events(who: User, server: Ctx) -> list[Event]:
    mine = select(EventMember.event_id).where(EventMember.user_id == who.user_id)
    async with server.db.read() as db:
        found = (
            await db.execute(
                select(records.Event, EventMember)
                .join(EventMember, EventMember.event_id == records.Event.id)
                .where(EventMember.user_id == who.user_id)
                .order_by(records.Event.created_at, records.Event.id)
            )
        ).all()
        last = select(EventEntry.event_id, func.max(EventEntry.seq)).where(EventEntry.event_id.in_(mine))
        latest = {event_id: seq for event_id, seq in await db.execute(last.group_by(EventEntry.event_id))}
        guests = select(Guest.event_id).where(Guest.event_id.in_(mine))
        invites = select(GuestInvite.event_id).where(GuestInvite.event_id.in_(mine), GuestInvite.expires_at >= server.now())
        with_guests = set(await db.scalars(guests.union(invites)))
        members = defaultdict[str, list[Member]](list)
        for event_id, joined, user_id, name in await db.execute(
            select(EventMember.event_id, EventMember.joined, records.User.id, records.User.name)
            .join(records.User, records.User.id == EventMember.user_id)
            .where(EventMember.event_id.in_(mine))
        ):
            members[event_id].append(Member(id=user_id, name=server.vault.show("name", user_id, name), joined=joined))
    return [
        Event(
            id=event.id,
            mine=event.owner_id == who.user_id,
            joined=member.joined,
            sealed_key=member.sealed_key,
            members=sorted(members[event.id], key=lambda m: (m.name.casefold(), m.id)),
            latest=latest.get(event.id, 0),
            guests=event.id in with_guests,
        )
        for event, member in found
    ]


async def check_member(db: AsyncSession, event_id: str, user_id: str, *, joined: bool = True) -> EventMember:
    member = await db.get(EventMember, (event_id, user_id))
    if member is None or (joined and not member.joined):
        raise ApiError(404, "not_found", "No such event")
    return member


async def check_owner(db: AsyncSession, event_id: str, user_id: str) -> records.Event:
    await check_member(db, event_id, user_id)
    event = await db.get(records.Event, event_id)
    if event is None or event.owner_id != user_id:
        raise ApiError(403, "not_yours", "Only the one who made the event can do this")
    return event


@router.post("/{event_id}/invite", status_code=202)
async def invite(event_id: str, body: Invitation, who: User, server: Ctx) -> None:
    """A friend of the owner. They see the event after they accept it in the app."""
    async with server.db.tx() as db:
        await check_owner(db, event_id, who.user_id)
        await check_friend(db, who.user_id, body.friend_id)
        if (await db.scalar(select(func.count()).where(EventMember.event_id == event_id)) or 0) >= MOST_PEOPLE:
            raise ApiError(409, "too_many_people", "Too many people")
        if await db.get(EventMember, (event_id, body.friend_id)) is None:
            db.add(EventMember(event_id=event_id, user_id=body.friend_id, sealed_key=body.body, joined=False))
        note = inbox.NewItem(
            user_id=body.friend_id,
            kind="event",
            id=body.id,
            body=body.body,
            from_name=await name_of(db, server, who.user_id),
            from_user=who.user_id,
        )
        await inbox.add(db, server, note)


@router.post("/{event_id}/join", status_code=204)
async def join(event_id: str, body: Join, who: User, server: Ctx) -> None:
    """The key is encrypted again with the member's own account key, so that their next phone can open it."""
    async with server.db.tx() as db:
        member = await check_member(db, event_id, who.user_id, joined=False)
        member.joined, member.sealed_key = True, body.sealed_key


@router.delete("/{event_id}/members/{user_id}", status_code=204)
async def remove_member(event_id: str, user_id: str, who: User, server: Ctx) -> None:
    """Oneself, or anybody by the owner. What they added stays, and so does what they have on their phone."""
    async with server.db.tx() as db:
        if user_id != who.user_id:
            await check_owner(db, event_id, who.user_id)
        member = await check_member(db, event_id, user_id, joined=False)
        if await db.scalar(select(records.Event.owner_id).where(records.Event.id == event_id)) == user_id:
            raise ApiError(409, "owner_stays", "Delete the event instead")
        await db.delete(member)


@router.delete("/{event_id}", status_code=204)
async def delete(event_id: str, who: User, server: Ctx) -> None:
    async with server.db.tx() as db:
        await db.delete(await check_owner(db, event_id, who.user_id))


@router.get("/{event_id}/entries")
async def entries(
    event_id: str,
    who: User,
    server: Ctx,
    after: Annotated[int, Query(ge=0)] = 0,
    limit: Annotated[int, Query(ge=1, le=1000)] = 500,
) -> list[Entry]:
    newer = select(EventEntry).where(EventEntry.event_id == event_id, EventEntry.seq > after)
    async with server.db.read() as db:
        await check_member(db, event_id, who.user_id)
        return [
            Entry(seq=e.seq, id=e.id, author=e.author, body=e.body, created_at=moment(e.created_at))
            for e in await db.scalars(newer.order_by(EventEntry.seq).limit(limit))
        ]


@router.post("/{event_id}/entries", status_code=201)
async def add_entry(event_id: str, body: NewEntry, who: User, server: Ctx) -> int:
    """Returns the entry's number. The phone chooses the id, so sending it again adds nothing."""
    async with server.db.tx() as db:
        await check_member(db, event_id, who.user_id)
        server.limits.hit(Rule("entry", 1000, 86400), who.user_id)
        added = await append(db, server, event_id, SealedEntry(body.id, who.user_id, body.body))
    if added.is_new and body.event_key is not None:
        server.tell(News(event_id, added.seq, body.event_key))
    return added.seq


@dataclass(frozen=True, slots=True)
class SealedEntry:
    id: str
    author: str
    body: bytes


@dataclass(frozen=True, slots=True)
class Added:
    seq: int
    is_new: bool


async def append(db: AsyncSession, server: Server, event_id: str, entry: SealedEntry) -> Added:
    if len(entry.body) > ENTRY_BYTES:
        raise ApiError(413, "too_large", f"At most {ENTRY_BYTES // 1024} KB")
    before = await db.scalar(select(EventEntry).where(EventEntry.event_id == event_id, EventEntry.id == entry.id))
    if before is not None:
        if before.author != entry.author:
            raise ApiError(409, "id_taken", "Choose another id")
        return Added(before.seq, is_new=False)
    seq = (await db.scalar(select(func.max(EventEntry.seq)).where(EventEntry.event_id == event_id)) or 0) + 1
    if seq > MOST_ENTRIES:
        raise ApiError(409, "event_full", "The event has too many entries")
    db.add(
        EventEntry(event_id=event_id, seq=seq, id=entry.id, author=entry.author, body=entry.body, created_at=server.now())
    )
    return Added(seq, is_new=True)


# For whoever has the key: a guest's button, or a phone that has just added something.

type Content = About | Person | Purchase | Paid


@dataclass(frozen=True, slots=True)
class OpenEntry:
    seq: int
    author: str
    content: Content


def entry_context(event_id: str, entry_id: str) -> str:
    return f"event/{event_id}/{entry_id}"


def seal_entry(event_id: str, key: bytes, author: str, content: Content) -> SealedEntry:
    entry_id = new_id()
    return SealedEntry(
        entry_id, author, crypto.seal(key, content.model_dump_json().encode(), entry_context(event_id, entry_id))
    )


async def read_entries(server: Server, event_id: str, key: bytes) -> list[OpenEntry]:
    """Without those of a newer app and broken ones. The others still count."""
    async with server.db.read() as db:
        rows = (await db.scalars(select(EventEntry).where(EventEntry.event_id == event_id).order_by(EventEntry.seq))).all()
    opened: list[OpenEntry] = []
    for row in rows:
        with contextlib.suppress(crypto.Unsealable, ValidationError):
            plain = crypto.unseal(key, row.body, entry_context(event_id, row.id))
            opened.append(OpenEntry(row.seq, row.author, ENTRY.validate_json(plain)))
    return opened


def shared_event(entries: Iterable[OpenEntry]) -> SharedEvent:
    return SharedEvent.of((e.author, e.content) for e in entries)
