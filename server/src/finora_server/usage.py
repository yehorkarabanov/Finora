"""How often Claude is used. Kept in memory and written down every few minutes, so that reading doesn't write to the disk."""

from collections import Counter
from datetime import UTC, datetime

from finora_server.database import Database


def day_of(now: float) -> str:
    return datetime.fromtimestamp(now, UTC).date().isoformat()


class Usage:
    def __init__(self) -> None:
        self._requests: Counter[tuple[str, str]] = Counter()
        self._used: dict[str, int] = {}

    def note(self, user_id: str, key_id: str, now: int) -> None:
        self._requests[user_id, day_of(now)] += 1
        self._used[key_id] = now

    def flush(self, db: Database) -> None:
        requests, used = self._requests, self._used
        if not requests:
            return
        self._requests, self._used = Counter(), {}
        with db.tx(quiet=True):
            for (user_id, day), count in requests.items():
                db.run(
                    "INSERT INTO ai_day (user_id, day, requests) SELECT id, ?, ? FROM user WHERE id = ? "
                    "ON CONFLICT DO UPDATE SET requests = requests + excluded.requests",
                    day,
                    count,
                    user_id,
                )
            for key_id, at in used.items():
                db.run("UPDATE ai_key SET used_at = ? WHERE id = ?", at, key_id)
