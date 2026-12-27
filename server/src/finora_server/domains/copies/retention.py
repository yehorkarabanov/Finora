"""Which backups are kept."""

from collections.abc import Callable, Iterable
from datetime import UTC, date, datetime
from typing import Final

DAILY: Final = 7
WEEKLY: Final = 4
MONTHLY: Final = 6
BY_HAND: Final = 5


def kept_backups(made: Iterable[tuple[str, bool, int]]) -> set[str]:
    """Which of (id, by hand, when) stay: the newest of each of the last days, weeks and months that have one, and the last ones
    made by hand. Counted in days that have a backup, so a phone that was away for a month loses nothing by coming back.
    """
    newest = sorted(made, key=lambda b: (b[2], b[0]), reverse=True)
    by_itself = [b for b in newest if not b[1]]
    keep = {b[0] for b in [b for b in newest if b[1]][:BY_HAND]}

    def period(count: int, of: Callable[[date], object]) -> None:
        first: dict[object, str] = {}
        for backup_id, _, when in by_itself:
            first.setdefault(of(datetime.fromtimestamp(when, UTC).date()), backup_id)
        keep.update(list(first.values())[:count])

    period(DAILY, lambda day: day)
    period(WEEKLY, lambda day: day.isocalendar()[:2])
    period(MONTHLY, lambda day: (day.year, day.month))
    return keep
