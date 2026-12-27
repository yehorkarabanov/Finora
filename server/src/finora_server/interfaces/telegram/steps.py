"""What people are in the middle of: they have pressed "Add a purchase", and now they write how much it was.

What they write carries no key, unlike a button. So the key of the last button is remembered with it. That is why this lives only in
memory and only for half an hour: after that, or after a restart, they press a button again.
"""

import time
from dataclasses import dataclass, field
from typing import Final

from cachetools import TTLCache

KEEP_SECONDS: Final = 1800
MOST: Final = 1000


@dataclass(frozen=True, slots=True)
class Naming:
    """Is asked for their name, to come in with [code]."""

    code: bytes = field(repr=False)


@dataclass(frozen=True, slots=True)
class Looking:
    """Nothing in particular. "45.50 pizza" is then a purchase in the event they looked at last."""

    ticket: bytes = field(repr=False)


@dataclass(frozen=True, slots=True)
class Sharing:
    """A purchase that still needs to know who shares it."""

    ticket: bytes = field(repr=False)
    minor: int
    currency: str
    note: str
    who: tuple[str, ...]


@dataclass(frozen=True, slots=True)
class PayingBack:
    ticket: bytes = field(repr=False)
    receiver: str


type Step = Naming | Looking | Sharing | PayingBack
type Steps = TTLCache[int, Step]
"""By chat."""


def no_steps() -> Steps:
    return TTLCache(MOST, KEEP_SECONDS, timer=time.time)
