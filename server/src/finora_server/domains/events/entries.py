"""What is in an event: a list of encrypted entries that only grows."""

import contextlib
from collections.abc import Iterable
from dataclasses import dataclass

from pydantic import ValidationError
from sqlalchemy import func, select
from sqlalchemy.ext.asyncio import AsyncSession

from finora_server.context import Context, NewEntry
from finora_server.contract.event import ENTRY, Content
from finora_server.domains.common.errors import ConflictError, TooLargeError
from finora_server.domains.common.schemas import moment
from finora_server.domains.common.text import new_id
from finora_server.domains.events.models import Event, EventEntry
from finora_server.domains.events.schemas import EntryInfo, EntryToAdd
from finora_server.domains.events.service import check_member
from finora_server.domains.events.shared_event import SharedEvent
from finora_server.domains.journal import service as journal
from finora_server.infrastructure import crypto
from finora_server.infrastructure.limits import DAY, rule

MOST_ENTRIES = 5000
ENTRY_BYTES = 16 * 1024
NEW_ENTRIES = rule("entry", 1000, DAY)


@dataclass(frozen=True, slots=True)
class SealedEntry:
    id: str
    author: str
    body: bytes


@dataclass(frozen=True, slots=True)
class Added:
    seq: int
    is_new: bool


async def entries(ctx: Context, user_id: str, event_id: str, after: int, limit: int) -> list[EntryInfo]:
    newer = select(EventEntry).where(EventEntry.event_id == event_id, EventEntry.seq > after)
    async with ctx.db.read() as db:
        await check_member(db, event_id, user_id)
        return [
            EntryInfo(seq=e.seq, id=e.id, author=e.author, body=e.body, created_at=moment(e.created_at))
            for e in await db.scalars(newer.order_by(EventEntry.seq).limit(limit))
        ]


async def add(ctx: Context, user_id: str, event_id: str, new: EntryToAdd) -> int:
    """Its number. The others in the event hear about it, and with the event's key the guests as well."""
    async with ctx.db.tx() as db:
        await check_member(db, event_id, user_id)
        await ctx.limits.hit(NEW_ENTRIES, user_id)
        added = await append(db, ctx, event_id, SealedEntry(new.id, user_id, new.body))
    if added.is_new:
        ctx.tell(NewEntry(event_id, added.seq, user_id, new.event_key))
    return added.seq


async def append(db: AsyncSession, ctx: Context, event_id: str, entry: SealedEntry) -> Added:
    """The same entry again changes nothing: whoever sends it didn't get our answer the first time."""
    if len(entry.body) > ENTRY_BYTES:
        raise TooLargeError("too_large", f"At most {ENTRY_BYTES // 1024} KB")
    before = await db.scalar(select(EventEntry).where(EventEntry.event_id == event_id, EventEntry.id == entry.id))
    if before is not None:
        if before.author != entry.author:
            raise ConflictError("id_taken", "Choose another id")
        return Added(before.seq, is_new=False)
    seq = (await db.scalar(select(func.max(EventEntry.seq)).where(EventEntry.event_id == event_id)) or 0) + 1
    if seq > MOST_ENTRIES:
        raise ConflictError("event_full", "The event has too many entries")
    db.add(EventEntry(event_id=event_id, seq=seq, id=entry.id, author=entry.author, body=entry.body, created_at=ctx.now()))
    owner = await db.scalar(select(Event.owner_id).where(Event.id == event_id))
    if owner is not None:
        await journal.count(db, ctx, owner, "entry")
    return Added(seq, is_new=True)


# For whoever has the key: a guest's button, or a phone that has just added something.


@dataclass(frozen=True, slots=True)
class OpenEntry:
    seq: int
    author: str
    content: Content


def entry_context(event_id: str, entry_id: str) -> str:
    return f"event/{event_id}/{entry_id}"


def seal_entry(event_id: str, key: bytes, author: str, content: Content) -> SealedEntry:
    entry_id = new_id()
    return SealedEntry(entry_id, author, crypto.seal(key, content.model_dump_json().encode(), entry_context(event_id, entry_id)))


async def read_entries(ctx: Context, event_id: str, key: bytes) -> list[OpenEntry]:
    """Without those of a newer app and broken ones. The others still count."""
    async with ctx.db.read() as db:
        rows = (await db.scalars(select(EventEntry).where(EventEntry.event_id == event_id).order_by(EventEntry.seq))).all()
    opened: list[OpenEntry] = []
    for row in rows:
        with contextlib.suppress(crypto.UnsealableError, ValidationError):
            plain = crypto.unseal(key, row.body, entry_context(event_id, row.id))
            opened.append(OpenEntry(row.seq, row.author, ENTRY.validate_json(plain)))
    return opened


def shared_event(entries: Iterable[OpenEntry]) -> SharedEvent:
    return SharedEvent.of((e.author, e.content) for e in entries)
