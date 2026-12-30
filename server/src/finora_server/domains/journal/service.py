"""Numbers and errors for the admin. Never contents, amounts, or who writes to whom."""

from collections.abc import Sequence
from datetime import UTC, date, datetime, timedelta
from typing import Final, Literal

from sqlalchemy import delete, func, select
from sqlalchemy.dialects.sqlite import insert
from sqlalchemy.ext.asyncio import AsyncSession

from finora_server.context import Context
from finora_server.domains.journal.models import DayCount, DayProblem
from finora_server.infrastructure.limits import DAY

type What = Literal["message", "entry", "request", "suggestion", "push"]
"""To a friend; in an event, which counts for its owner; of Claude, and what it suggested; to wake the phone."""

COUNT_DAYS: Final = 90
PROBLEM_DAYS: Final = 30


def day_of(now: float) -> str:
    return datetime.fromtimestamp(now, UTC).date().isoformat()


async def count(db: AsyncSession, ctx: Context, user_id: str, what: What) -> None:
    one = insert(DayCount).values(user_id=user_id, day=day_of(ctx.now()), what=what, times=1)
    await db.execute(one.on_conflict_do_update(index_elements=["user_id", "day", "what"], set_={"times": DayCount.times + 1}))


async def today(db: AsyncSession, ctx: Context, user_id: str, what: What) -> int:
    row = await db.get(DayCount, (user_id, day_of(ctx.now()), what))
    return 0 if row is None else row.times


async def by_day(ctx: Context, days: int, user_id: str | None = None) -> dict[date, dict[str, int]]:
    """Of the last [days], also those on which nothing happened."""
    now = datetime.fromtimestamp(ctx.now(), UTC).date()
    found: dict[date, dict[str, int]] = {now - timedelta(days=back): {} for back in range(days - 1, -1, -1)}
    counted = (
        select(DayCount.day, DayCount.what, func.sum(DayCount.times))
        .where(DayCount.day >= min(found).isoformat())
        .group_by(DayCount.day, DayCount.what)
    )
    if user_id is not None:
        counted = counted.where(DayCount.user_id == user_id)
    async with ctx.db.read() as db:
        for day, what, times in await db.execute(counted):
            found.setdefault(date.fromisoformat(day), {})[what] = int(times)
    return found


async def problems(ctx: Context, limit: int) -> Sequence[DayProblem]:
    """The latest first."""
    async with ctx.db.read() as db:
        return (await db.scalars(select(DayProblem).order_by(DayProblem.last_at.desc(), DayProblem.what).limit(limit))).all()


async def write_problems_down(ctx: Context) -> None:
    """Those that went to the log since the last time."""
    if not (new := ctx.problems.take()):
        return
    async with ctx.db.tx() as db:
        for problem, (times, last_at) in new.items():
            one = insert(DayProblem).values(
                day=day_of(last_at), place=problem.place, what=problem.what, times=times, last_at=int(last_at)
            )
            again = {"times": DayProblem.times + times, "last_at": int(last_at)}
            await db.execute(one.on_conflict_do_update(index_elements=["day", "place", "what"], set_=again))


# What the server does by itself.


async def forget_old(db: AsyncSession, ctx: Context) -> None:
    await db.execute(delete(DayCount).where(DayCount.day < day_of(ctx.now() - COUNT_DAYS * DAY)))
    await db.execute(delete(DayProblem).where(DayProblem.day < day_of(ctx.now() - PROBLEM_DAYS * DAY)))
