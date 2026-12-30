"""The numbers on the admin's page: who uses the server, how much, and what went wrong. Never contents, amounts, or who writes to whom."""

from collections.abc import Sequence
from dataclasses import dataclass, field
from datetime import date
from typing import Final

from sqlalchemy import func, select

from finora_server.context import Context
from finora_server.domains.accounts.models import User
from finora_server.domains.accounts.service import code_of
from finora_server.domains.assistants.models import AiKey, Extract
from finora_server.domains.friends.models import Friendship
from finora_server.domains.inbox.models import InboxItem
from finora_server.domains.journal import service as journal
from finora_server.infrastructure.i18n import gettext_noop as N_

DAYS: Final = 30
LATEST: Final = 12
STATES: Final = {"waiting": N_("waiting"), "active": N_("active"), "blocked": N_("blocked")}
KINDS: Final = {
    "message": N_("To a friend"),
    "friend": N_("New friend"),
    "event": N_("Invitation to an event"),
    "suggestion": N_("Claude's suggestion"),
}
OUTCOMES: Final = {
    "waiting": N_("waits"),
    "delivered": N_("delivered"),
    "accepted": N_("accepted"),
    "declined": N_("declined"),
    "withdrawn": N_("withdrawn"),
}


@dataclass(frozen=True, slots=True)
class Person:
    id: str
    code: str
    """What their phone shows as well."""
    name: str
    state: str
    created_at: int
    seen_at: int
    push: bool


@dataclass(frozen=True, slots=True)
class Details:
    friends: int
    waiting: int
    has_key: bool
    key_used_at: int | None
    extract_at: int | None
    extract_size: int


@dataclass(frozen=True, slots=True)
class Day:
    day: date
    counts: dict[str, int] = field(default_factory=dict)

    def __getitem__(self, what: str) -> int:
        return self.counts.get(what, 0)


@dataclass(frozen=True, slots=True)
class Traffic:
    """What went through the queue. Without anybody's name."""

    kind: str
    state: str
    created_at: int
    closed_at: int | None


@dataclass(frozen=True, slots=True)
class Queue:
    waiting: int
    oldest_at: int | None
    latest: Sequence[Traffic]


async def people(ctx: Context) -> list[Person]:
    """The newest first."""
    async with ctx.db.read() as db:
        users = (await db.scalars(select(User).order_by(User.created_at.desc(), User.id))).all()
    return [
        Person(
            id=u.id,
            code=code_of(u.id),
            name=ctx.vault.show("name", u.id, u.name),
            state=u.state,
            created_at=u.created_at,
            seen_at=u.seen_at,
            push=u.push is not None,
        )
        for u in users
    ]


async def details(ctx: Context, user_id: str) -> Details:
    async with ctx.db.read() as db:
        friends = await db.scalar(select(func.count()).where(Friendship.user_id == user_id))
        waiting = await db.scalar(select(func.count()).where(InboxItem.user_id == user_id, InboxItem.state == "waiting"))
        key = await db.get(AiKey, user_id)
        extract = (
            await db.execute(
                select(Extract.saved_at, func.length(Extract.data))
                .join(AiKey, AiKey.id == Extract.key_id)
                .where(AiKey.user_id == user_id)
            )
        ).one_or_none()
    saved_at, size = extract or (None, 0)
    return Details(friends or 0, waiting or 0, key is not None, key.used_at if key else None, saved_at, size)


async def queue(ctx: Context) -> Queue:
    latest = select(InboxItem.kind, InboxItem.state, InboxItem.created_at, InboxItem.closed_at)
    async with ctx.db.read() as db:
        waiting, oldest = (
            await db.execute(select(func.count(), func.min(InboxItem.created_at)).where(InboxItem.state == "waiting"))
        ).one()
        rows = await db.execute(latest.order_by(InboxItem.seq.desc()).limit(LATEST))
        return Queue(waiting, oldest, [Traffic(*row) for row in rows])


async def days(ctx: Context, user_id: str | None = None) -> list[Day]:
    """The last days, also those on which nothing happened."""
    return [Day(day, counts) for day, counts in (await journal.by_day(ctx, DAYS, user_id)).items()]
