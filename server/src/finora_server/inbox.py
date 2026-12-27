"""The queue in front of every user's records: what Claude suggests and what friends send waits here until the phone has asked its user.

Bodies are encrypted: a suggestion with the user's sync key, a friend's message for the user's identity key.
"""

from dataclasses import dataclass
from datetime import datetime
from typing import Annotated, Literal

from fastapi import APIRouter, Query
from pydantic import BaseModel
from sqlalchemy import delete, func, select
from sqlalchemy.ext.asyncio import AsyncSession

from finora_server.accounts import Body, User
from finora_server.records import InboxItem
from finora_server.server import Ctx, Server
from finora_server.web import ApiError, SealedText, moment

router = APIRouter(prefix="/v1/inbox", tags=["inbox"])

KEEP_DAYS = 30
MOST_WAITING = 500

type Kind = Literal["suggestion", "message", "friend", "event"]


class Item(BaseModel):
    seq: int
    id: str
    kind: Kind
    from_user: str | None
    from_name: str
    key_id: str | None
    body: SealedText
    created_at: datetime


class Decision(Body):
    result: Literal["accepted", "declined"]


@dataclass(frozen=True, slots=True, kw_only=True)
class NewItem:
    user_id: str
    kind: Kind
    id: str
    body: bytes
    from_name: str
    from_user: str | None = None
    key_id: str | None = None


def sender_of(user_id: str, item_id: str) -> str:
    """What the sender's name in the records is bound to."""
    return f"{user_id}/{item_id}"


async def add(db: AsyncSession, server: Server, new: NewItem) -> int | None:
    """The item's number. None when it is already there: whoever sent it didn't get our answer the first time."""
    same = select(InboxItem.seq).where(
        InboxItem.user_id == new.user_id, InboxItem.from_user.is_not_distinct_from(new.from_user), InboxItem.id == new.id
    )
    if await db.scalar(same) is not None:
        return None
    waiting = select(func.count()).where(InboxItem.user_id == new.user_id, InboxItem.state == "waiting")
    if (await db.scalar(waiting) or 0) >= MOST_WAITING:
        raise ApiError(429, "inbox_full", "Too much waits for an answer already")
    item = InboxItem(
        id=new.id,
        user_id=new.user_id,
        kind=new.kind,
        from_user=new.from_user,
        from_name=server.vault.hide("sender", sender_of(new.user_id, new.id), new.from_name),
        key_id=new.key_id,
        body=new.body,
        created_at=server.now(),
    )
    db.add(item)
    await db.flush()
    return item.seq


@router.get("")
async def waiting(
    who: User,
    server: Ctx,
    after: Annotated[int, Query(ge=0)] = 0,
    limit: Annotated[int, Query(ge=1, le=200)] = 100,
) -> list[Item]:
    """Everything that still waits, the oldest first. What is no longer here was withdrawn or answered on another device."""
    of_mine = select(InboxItem).where(InboxItem.user_id == who.user_id, InboxItem.state == "waiting", InboxItem.seq > after)
    async with server.db.read() as db:
        items = await db.scalars(of_mine.order_by(InboxItem.seq).limit(limit))
        return [
            Item(
                seq=i.seq,
                id=i.id,
                kind=i.kind,
                from_user=i.from_user,
                from_name=server.vault.show("sender", sender_of(i.user_id, i.id), i.from_name),
                key_id=i.key_id,
                body=i.body,
                created_at=moment(i.created_at),
            )
            for i in items
        ]


@router.post("/{seq}/close", status_code=204)
async def close(seq: int, body: Decision, who: User, server: Ctx) -> None:
    """The user has decided, and the phone has written it down. Saying it twice is fine."""
    async with server.db.tx() as db:
        item = await db.get(InboxItem, seq)
        if item is None or item.user_id != who.user_id:
            raise ApiError(404, "not_found", "No such item")
        if item.state == "waiting":
            shut(item, body.result, server)
        elif item.state != body.result:
            raise ApiError(409, "already_closed", f"It was already {item.state}")


def shut(item: InboxItem, state: Literal["accepted", "declined", "withdrawn"], server: Server) -> None:
    """Nobody needs the content any more."""
    item.state, item.closed_at, item.body = state, server.now(), b""


async def expire(server: Server) -> None:
    async with server.db.tx() as db:
        await db.execute(delete(InboxItem).where(InboxItem.created_at < server.now() - KEEP_DAYS * 86400))
