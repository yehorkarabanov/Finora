"""Counts requests in memory: there is one process, and a restart may forget."""

import math
import time
from collections import OrderedDict
from collections.abc import Callable
from dataclasses import dataclass


@dataclass(frozen=True, slots=True)
class Rule:
    """At most [count] in [seconds]. They come back evenly, one by one."""

    name: str
    count: int
    seconds: float


class TooManyError(Exception):
    def __init__(self, retry_after: float) -> None:
        super().__init__("Too many requests")
        self.retry_after = max(1, math.ceil(retry_after))


class Limits:
    """One moment is kept per rule and subject: when its allowance will be full again."""

    MAX_SUBJECTS = 20_000

    def __init__(self, clock: Callable[[], float] = time.monotonic) -> None:
        self._clock = clock
        self._full_at: OrderedDict[tuple[str, str], float] = OrderedDict()
        self._failures: OrderedDict[str, tuple[int, float]] = OrderedDict()

    def hit(self, rule: Rule, subject: str) -> None:
        """Counts a request. Raises [TooManyError], and doesn't count it, when there were too many."""
        key = (rule.name, subject)
        self._full_at[key] = self.check(rule, subject)
        self._full_at.move_to_end(key)
        while len(self._full_at) > self.MAX_SUBJECTS:
            self._full_at.popitem(last=False)

    def check(self, rule: Rule, subject: str) -> float:
        """Raises [TooManyError] when one more would be too many, and counts nothing."""
        now = self._clock()
        full_at = max(self._full_at.get((rule.name, subject), now), now) + rule.seconds / rule.count
        if full_at - now > rule.seconds + 1e-9:
            raise TooManyError(full_at - now - rule.seconds)
        return full_at

    FREE_FAILURES = 5
    LONGEST_WAIT = 15 * 60.0

    def check_wait(self, subject: str) -> None:
        """Raises [TooManyError] while [subject] has to wait because of its failures."""
        count, last = self._failures.get(subject, (0, 0.0))
        left = last + self._wait(count) - self._clock()
        if left > 0:
            raise TooManyError(left)

    def fail(self, subject: str) -> None:
        count, last = self._failures.get(subject, (0, 0.0))
        now = self._clock()
        if now - last > 24 * 3600:
            count = 0
        self._failures[subject] = (count + 1, now)
        self._failures.move_to_end(subject)
        while len(self._failures) > self.MAX_SUBJECTS:
            self._failures.popitem(last=False)

    def succeed(self, subject: str) -> None:
        self._failures.pop(subject, None)

    def _wait(self, failures: int) -> float:
        if failures < self.FREE_FAILURES:
            return 0
        return min(self.LONGEST_WAIT, 10.0 * 2 ** min(failures - self.FREE_FAILURES, 10))
