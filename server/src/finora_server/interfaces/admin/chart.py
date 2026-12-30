"""Where the bars of the charts stand. The template only draws them."""

from collections.abc import Sequence
from dataclasses import dataclass
from datetime import date
from typing import Final

from finora_server.interfaces.admin.figures import Day

WIDTH: Final = 360
HEIGHT: Final = 72
STEP: Final = 12
_DAYS_IN_A_WEEK: Final = 7


@dataclass(frozen=True, slots=True)
class Bar:
    day: date
    number: int
    x: int
    height: float
    label: bool


@dataclass(frozen=True, slots=True)
class Chart:
    what: str
    bars: list[Bar]
    top: int
    total: int
    width: int = WIDTH
    height: int = HEIGHT
    step: int = STEP


def chart_of(days: Sequence[Day], what: str) -> Chart:
    """The scale ends at a round number above the highest day."""
    most = max(d[what] for d in days)
    top = next((n * 10**p for p in range(9) for n in (4, 6, 8, 10, 20, 30) if n * 10**p >= most), most)
    bars = [
        Bar(
            day=d.day,
            number=d[what],
            x=i * STEP,
            height=max(round(d[what] / top * HEIGHT, 1), 2) if d[what] else 0,
            label=(len(days) - 1 - i) % _DAYS_IN_A_WEEK == 0,
        )
        for i, d in enumerate(days)
    ]
    return Chart(what, bars, top, total=sum(d[what] for d in days))
