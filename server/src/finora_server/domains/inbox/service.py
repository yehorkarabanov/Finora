"""What people wait for: friends' messages, invitations, Claude's suggestions. Once the phone has it, the server forgets what was in it.

Bodies are encrypted: a suggestion with a key that Claude's own key opens, everything else for the friend it is for.
"""

from dataclasses import dataclass

from sqlalchemy import delete, func, select
from sqlalchemy.ext.asyncio import AsyncSession

from finora_server.context import Context
from finora_server.domains.accounts.models import User
from finora_server.domains.common.errors import FullError
from finora_server.domains.common.schemas import moment
from finora_server.domains.inbox.models import InboxItem, State
from finora_server.domains.inbox.schemas import Closed, Item, Kind
from finora_server.infrastructure.limits import DAY

KEEP_DAYS = 30
MOST_WAITING = 500


@dataclass(frozen=True, slots=True, kw_only=True)
class ToDeliver:
    user_id: str
    kind: Kind
    id: str
    body: bytes
    from_user: str | None = None
    key_id: str | None = None


async def add(db: AsyncSession, ctx: Context, new: ToDeliver) -> int | None:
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
        key_id=new.key_id,
        body=new.body,
        created_at=ctx.now(),
    )
    db.add(item)
    await db.flush()
    return item.seq


async def waiting(ctx: Context, user_id: str, after: int, limit: int) -> list[Item]:
    of_mine = (
        select(InboxItem, User.name)
        .outerjoin(User, User.id == InboxItem.from_user)
        .where(InboxItem.user_id == user_id, InboxItem.state == "waiting", InboxItem.seq > after)
    )
    async with ctx.db.read() as db:
        return [
            Item(
                seq=i.seq,
                id=i.id,
                kind=i.kind,
                from_user=i.from_user,
                from_name=None if i.from_user is None else ctx.vault.show("name", i.from_user, name),
                key_id=i.key_id,
                body=i.body,
                created_at=moment(i.created_at),
            )
            for i, name in await db.execute(of_mine.order_by(InboxItem.seq).limit(limit))
        ]


async def close(ctx: Context, user_id: str, items: list[Closed]) -> None:
    """What isn't there or doesn't wait any more is left as it is: the phone may say it twice, or not have heard the latest."""
    results = {item.seq: item.result for item in items}
    mine = select(InboxItem).where(InboxItem.user_id == user_id, InboxItem.state == "waiting", InboxItem.seq.in_(results))
    async with ctx.db.tx() as db:
        for item in await db.scalars(mine):
            shut(item, results[item.seq], ctx)


def shut(item: InboxItem, state: State, ctx: Context) -> None:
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
