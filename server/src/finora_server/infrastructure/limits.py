"""How often somebody may ask for something. The library `limits` counts, in memory: there is one process, and a restart may forget."""

import math
import time

from limits import RateLimitItem, RateLimitItemPerSecond
from limits.aio.storage import MemoryStorage
from limits.aio.strategies import SlidingWindowCounterRateLimiter

HOUR = 3600
DAY = 24 * HOUR

type Rule = RateLimitItem


def rule(name: str, count: int, seconds: int) -> Rule:
    """At most [count] in any [seconds]."""
    return RateLimitItemPerSecond(count, seconds, namespace=name)


class TooManyError(Exception):
    def __init__(self, retry_after: float) -> None:
        super().__init__("Too many requests")
        self.retry_after = max(1, math.ceil(retry_after))


class Limits:
    def __init__(self) -> None:
        self._limiter = SlidingWindowCounterRateLimiter(MemoryStorage())

    async def hit(self, rule: Rule, subject: str) -> None:
        """Counts a request. Raises [TooManyError], and doesn't count it, when there were too many."""
        if not await self._limiter.hit(rule, subject):
            free_at, _ = await self._limiter.get_window_stats(rule, subject)
            raise TooManyError(free_at - time.time())

    async def forget(self, rule: Rule, subject: str) -> None:
        await self._limiter.clear(rule, subject)
