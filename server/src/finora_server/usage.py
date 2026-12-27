"""How often Claude is used. Kept in memory and written down every few minutes, so that reading doesn't write to the disk."""

from collections import Counter
from datetime import UTC, datetime

from sqlalchemy import update
from sqlalchemy.ext.asyncio import AsyncSession

from finora_server.database import Database
from finora_server.records import AiDay, AiKey, User


def day_of(now: float) -> str:
    return datetime.fromtimestamp(now, UTC).date().isoformat()


async def ai_day(db: AsyncSession, user_id: str, now: float) -> AiDay:
    """The user's row for today, to count in."""
    day = day_of(now)
    row = await db.get(AiDay, (user_id, day))
    if row is None:
        row = AiDay(user_id=user_id, day=day, requests=0, suggestions=0)
        db.add(row)
    return row


class Usage:
    def __init__(self) -> None:
        self._requests: Counter[tuple[str, int]] = Counter()
        self._used: dict[str, int] = {}

    def note(self, user_id: str, key_id: str, now: int) -> None:
        self._requests[user_id, now // 86400] += 1
        self._used[key_id] = now

    async def flush(self, database: Database) -> None:
        requests, used = self._requests, self._used
        if not requests:
            return
        self._requests, self._used = Counter(), {}
        try:
            async with database.tx(quiet=True) as db:
                for (user_id, day), count in requests.items():
                    if await db.get(User, user_id) is not None:
                        (await ai_day(db, user_id, day * 86400)).requests += count
                for key_id, at in used.items():
                    await db.execute(update(AiKey).where(AiKey.id == key_id).values(used_at=at))
        except BaseException:
            self._requests += requests
            self._used = used | self._used
            raise
