"""Where the bars of the chart stand. The template only draws them."""

from dataclasses import dataclass
from datetime import date
from typing import Final

from finora_server.interfaces.admin.figures import Day

WIDTH: Final = 720
HEIGHT: Final = 120
STEP: Final = 24
_DAYS_IN_A_WEEK: Final = 7


@dataclass(frozen=True, slots=True)
class Bar:
    day: date
    requests: int
    x: int
    height: float
    label: bool


@dataclass(frozen=True, slots=True)
class Chart:
    bars: list[Bar]
    top: int
    any: bool
    width: int = WIDTH
    height: int = HEIGHT
    step: int = STEP


def chart_of(days: list[Day]) -> Chart:
    """The scale ends at a round number above the highest day."""
    most = max(d.requests for d in days)
    top = next((n * 10**p for p in range(9) for n in (4, 6, 8, 10, 20, 30) if n * 10**p >= most), most)
    bars = [
        Bar(
            day=d.day,
            requests=d.requests,
            x=i * STEP,
            height=max(round(d.requests / top * HEIGHT, 1), 2) if d.requests else 0,
            label=(len(days) - 1 - i) % _DAYS_IN_A_WEEK == 0,
        )
        for i, d in enumerate(days)
    ]
    return Chart(bars, top, any=most > 0)
