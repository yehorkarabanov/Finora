"""The queue in front of every user's records: what Claude suggests and what friends send waits here until the phone has asked its user.

Bodies are encrypted: a suggestion with the user's sync key, a friend's message for the user's identity key.
"""

from dataclasses import dataclass
from typing import Literal

from sqlalchemy import delete, func, select, update
from sqlalchemy.ext.asyncio import AsyncSession

from finora_server.context import Context
from finora_server.domains.common.errors import ConflictError, FullError, NotFoundError
from finora_server.domains.common.schemas import moment
from finora_server.domains.inbox.models import InboxItem
from finora_server.domains.inbox.schemas import Item, Kind
from finora_server.infrastructure.limits import DAY
from finora_server.infrastructure.vault import Vault

KEEP_DAYS = 30
MOST_WAITING = 500


@dataclass(frozen=True, slots=True, kw_only=True)
class NewItem:
    user_id: str
    kind: Kind
    id: str
    body: bytes
    from_name: str
    from_user: str | None = None
    key_id: str | None = None


def _sender_of(user_id: str, item_id: str) -> str:
    """What the sender's name in the records is bound to."""
    return f"{user_id}/{item_id}"


async def add(db: AsyncSession, ctx: Context, new: NewItem) -> int | None:
    """The item's number. None when it is already there: whoever sent it didn't get our answer the first time."""
    same = select(InboxItem.seq).where(
        InboxItem.user_id == new.user_id, InboxItem.from_user.is_not_distinct_from(new.from_user), InboxItem.id == new.id
    )
    if await db.scalar(same) is not None:
        return None
    waiting = select(func.count()).where(InboxItem.user_id == new.user_id, InboxItem.state == "waiting")
    if (await db.scalar(waiting) or 0) >= MOST_WAITING:
        raise FullError("inbox_full", "Too much waits for an answer already")
    item = InboxItem(
        id=new.id,
        user_id=new.user_id,
        kind=new.kind,
        from_user=new.from_user,
        from_name=ctx.vault.hide("sender", _sender_of(new.user_id, new.id), new.from_name),
        key_id=new.key_id,
        body=new.body,
        created_at=ctx.now(),
    )
    db.add(item)
    await db.flush()
    return item.seq


async def waiting(ctx: Context, user_id: str, after: int, limit: int) -> list[Item]:
    of_mine = select(InboxItem).where(InboxItem.user_id == user_id, InboxItem.state == "waiting", InboxItem.seq > after)
    async with ctx.db.read() as db:
        return [
            Item(
                seq=i.seq,
                id=i.id,
                kind=i.kind,
                from_user=i.from_user,
                from_name=ctx.vault.show("sender", _sender_of(i.user_id, i.id), i.from_name),
                key_id=i.key_id,
                body=i.body,
                created_at=moment(i.created_at),
            )
            for i in await db.scalars(of_mine.order_by(InboxItem.seq).limit(limit))
        ]


async def close(ctx: Context, user_id: str, seq: int, result: Literal["accepted", "declined"]) -> None:
    """Saying it twice is fine."""
    async with ctx.db.tx() as db:
        item = await db.get(InboxItem, seq)
        if item is None or item.user_id != user_id:
            raise NotFoundError("not_found", "No such item")
        if item.state == "waiting":
            shut(item, result, ctx)
        elif item.state != result:
            raise ConflictError("already_closed", f"It was already {item.state}")


def shut(item: InboxItem, state: Literal["accepted", "declined", "withdrawn"], ctx: Context) -> None:
    """Nobody needs the content any more."""
    item.state, item.closed_at, item.body = state, ctx.now(), b""


async def forget_from(db: AsyncSession, user_id: str, sender_id: str) -> None:
    """What still waits from somebody who is no friend any more."""
    await db.execute(
        delete(InboxItem).where(InboxItem.user_id == user_id, InboxItem.from_user == sender_id, InboxItem.state == "waiting")
    )


# What the server does by itself.


async def expire(db: AsyncSession, ctx: Context) -> None:
    await db.execute(delete(InboxItem).where(InboxItem.created_at < ctx.now() - KEEP_DAYS * DAY))


async def rekey(db: AsyncSession, vault: Vault) -> None:
    # Without the bodies, which can be large.
    items = await db.execute(select(InboxItem.seq, InboxItem.user_id, InboxItem.id, InboxItem.from_name))
    for seq, user_id, item_id, hidden in items.all():
        whose = _sender_of(user_id, item_id)
        name = vault.hide("sender", whose, vault.show("sender", whose, hidden))
        await db.execute(update(InboxItem).where(InboxItem.seq == seq).values(from_name=name))
