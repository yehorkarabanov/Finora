"""What people are in the middle of: they have pressed "Add a purchase", and now they write how much it was.

What they write carries no key, unlike a button. So the key of the last button is remembered with it. That is why this lives only in
memory and only for half an hour: after that, or after a restart, they press a button again.
"""

from collections import OrderedDict
from collections.abc import Callable
from dataclasses import dataclass, field
from typing import Final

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


class Memory:
    def __init__(self, clock: Callable[[], float]) -> None:
        self._clock = clock
        self._steps: OrderedDict[int, tuple[float, Step]] = OrderedDict()

    def get(self, chat: int) -> Step | None:
        at, step = self._steps.get(chat, (0.0, None))
        return step if self._clock() - at < KEEP_SECONDS else None

    def put(self, chat: int, step: Step) -> None:
        now = self._clock()
        self._steps[chat] = (now, step)
        self._steps.move_to_end(chat)
        # The oldest are at the front.
        while self._steps and (len(self._steps) > MOST or now - next(iter(self._steps.values()))[0] >= KEEP_SECONDS):
            self._steps.popitem(last=False)

    def forget(self, chat: int) -> None:
        self._steps.pop(chat, None)
