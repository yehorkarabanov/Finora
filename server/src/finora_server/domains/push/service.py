"""Wakes the phones for which something is new. A push only says where to look: the phone asks the server itself.

Nothing depends on it. A phone that can't be woken looks when it is opened and now and then by itself.
"""

import asyncio
import logging
from typing import Final, Literal

import httpx
from sqlalchemy import select
from tenacity import AsyncRetrying, RetryCallState, retry_if_exception_type, stop_after_attempt, wait_exponential

from finora_server.context import Context, NewEntry, News
from finora_server.domains.accounts.models import User
from finora_server.domains.accounts.service import get_user
from finora_server.domains.common.errors import InvalidError
from finora_server.domains.events.service import members_but
from finora_server.domains.journal import service as journal
from finora_server.domains.push.schemas import PushAddress
from finora_server.infrastructure.limits import HOUR
from finora_server.infrastructure.webpush import AwayError, Destination, GoneError, Push, RefusedError, WebPush, is_allowed

log = logging.getLogger(__name__)

SOON: Final = 1.0
"""Seconds. Several things at once, such as five suggestions of Claude, wake a phone once."""
TRIES: Final = 6

type Look = Literal["inbox", "events"]


async def set_address(ctx: Context, user_id: str, address: PushAddress) -> None:
    if not is_allowed(address.endpoint, ctx.settings.push_hosts):
        raise InvalidError("push_host", "This push service isn't on the server's list, see FINORA_PUSH_HOSTS")
    async with ctx.db.tx() as db:
        user = await get_user(db, user_id)
        user.push = ctx.vault.hide("push", user_id, address.model_dump_json())


async def forget_address(ctx: Context, user_id: str) -> None:
    async with ctx.db.tx() as db:
        (await get_user(db, user_id)).push = None


class Waker:
    def __init__(self, ctx: Context, web_push: WebPush, http: httpx.AsyncClient) -> None:
        self._ctx, self._web_push, self._http = ctx, web_push, http
        self._news: asyncio.Queue[News] = asyncio.Queue()
        self._soon: set[tuple[str, Look]] = set()

    async def run(self) -> None:
        """Until it is cancelled. What wasn't sent by then the phone finds by itself."""
        self._ctx.listeners.append(self._news.put_nowait)
        try:
            async with asyncio.TaskGroup() as tasks:
                while True:
                    news = await self._news.get()
                    look: Look = "events" if isinstance(news, NewEntry) else "inbox"
                    for user_id in await self._whom(news):
                        if (user_id, look) not in self._soon:
                            self._soon.add((user_id, look))
                            tasks.create_task(self._wake(user_id, look))
                    self._news.task_done()
        finally:
            self._ctx.listeners.remove(self._news.put_nowait)

    async def _whom(self, news: News) -> list[str]:
        if isinstance(news, NewEntry):
            return await members_but(self._ctx, news.event_id, news.author)
        return [news.user_id]

    async def _wake(self, user_id: str, look: Look) -> None:
        await _a_moment()
        self._soon.discard((user_id, look))
        try:
            await self._try(user_id, look)
        except AwayError as error:
            log.warning("A push service doesn't answer: %s", error)
        except RefusedError as error:
            log.warning("A push service refused a push: %s", error)
        except Exception:
            # The others go on.
            log.exception("A push couldn't be sent")

    async def _try(self, user_id: str, look: Look) -> None:
        retrying = AsyncRetrying(
            retry=retry_if_exception_type(AwayError),
            stop=stop_after_attempt(TRIES),
            wait=_pause,
            reraise=True,
            sleep=asyncio.sleep,
        )
        async for attempt in retrying:
            with attempt:
                # Each time anew: the phone may have got another address meanwhile.
                async with self._ctx.db.read() as db:
                    hidden = await db.scalar(select(User.push).where(User.id == user_id, User.state != "blocked"))
                if hidden is None:
                    return
                address = PushAddress.model_validate_json(self._ctx.vault.show("push", user_id, hidden))
                if not is_allowed(address.endpoint, self._ctx.settings.push_hosts):
                    return
                await self._send(user_id, hidden, Destination(address.endpoint, address.p256dh, address.auth), look)

    async def _send(self, user_id: str, hidden: bytes, to: Destination, look: Look) -> None:
        # What friends and Claude ask the user sees at once. An event's news can wait until the phone is awake.
        push = Push(b'{"look":"%s"}' % look.encode(), topic=look, urgency="high" if look == "inbox" else "normal")
        try:
            await self._web_push.send(self._http, to, push)
        except GoneError:
            async with self._ctx.db.tx() as db:
                user = await db.get(User, user_id)
                if user is not None and user.push == hidden:
                    user.push = None
            return
        async with self._ctx.db.tx() as db:
            if await db.get(User, user_id) is not None:
                await journal.count(db, self._ctx, user_id, "push")


async def _a_moment() -> None:
    await asyncio.sleep(SOON)


_growing = wait_exponential(multiplier=5, max=HOUR)


def _pause(state: RetryCallState) -> float:
    """As long as the push service asks for, or longer every time."""
    error = state.outcome.exception() if state.outcome else None
    asked = error.wait if isinstance(error, AwayError) else None
    return min(asked, HOUR) if asked is not None else _growing(state)
