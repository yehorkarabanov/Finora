"""Listens to Telegram, hands every message and button to a [Talk], and tells guests what the others have added."""

import asyncio
import logging
import traceback

from finora_server import events, guests
from finora_server.contract.event import Paid, Purchase
from finora_server.languages import language_of
from finora_server.limits import Rule, TooMany
from finora_server.server import News, Server
from finora_server.telegram.client import Message, Query, Telegram, TelegramAway, Update
from finora_server.telegram.memory import Memory
from finora_server.telegram.talk import Talk, line, title_of

log = logging.getLogger(__name__)


class Bot:
    def __init__(self, server: Server, telegram: Telegram) -> None:
        self._server = server
        self._telegram = telegram
        self._memory = Memory(server.clock)
        self._news: asyncio.Queue[News] = asyncio.Queue(1000)
        server.listeners.append(self._note)

    async def run(self) -> None:
        """Asks Telegram for messages until cancelled."""
        async with asyncio.TaskGroup() as tasks:
            tasks.create_task(self.tell_news())
            tasks.create_task(self.listen())

    async def listen(self) -> None:
        after, pause = 0, 1.0
        while True:
            try:
                if self._server.telegram_name is None:
                    self._server.telegram_name = await self._telegram.name()
                    log.info("The Telegram bot answers as @%s", self._server.telegram_name)
                for update in await self._telegram.updates(after):
                    after = max(after, update.update_id + 1)
                    if not self._server.mirror.superseded:
                        await self.handle(update)
                pause = 1.0
            except TelegramAway as error:
                log.warning("Telegram: %s", error)
                await asyncio.sleep(pause)
                pause = min(pause * 2, 300)

    async def handle(self, update: Update) -> None:
        """One message or button. A failure is written down without what was in it, and the bot goes on."""
        query = update.callback_query
        message = query.message if query else update.message
        sender = query.sender if query else message.sender if message else None
        if message is None or sender is None or sender.is_bot or message.chat.type != "private":
            return
        talk = Talk(self._server, self._telegram, self._memory, message.chat.id, language_of(sender.language_code))
        try:
            await self._answer(talk, query, message)
        except TelegramAway as error:
            log.warning("Telegram: %s", error)
        except Exception as error:  # noqa: BLE001 - whatever it is, the next message has to be answered
            place = traceback.extract_tb(error.__traceback__)[-1]
            log.error("%s in %s:%s", type(error).__name__, place.name, place.lineno)  # noqa: TRY400 - its text may quote somebody
            await _try_to_send(talk, talk.say("Something went wrong. Try again a little later."))

    async def _answer(self, talk: Talk, query: Query | None, message: Message) -> None:
        if query:
            await self._telegram.answer(query.id)
        try:
            self._server.limits.hit(Rule("guest", 40, 60), str(talk.chat))
        except TooMany:
            await talk.send(talk.say("Too fast. Wait a minute."))
            return
        if query:
            await talk.pressed(query.data, message.message_id)
        else:
            await talk.wrote(message.text)

    # What others added.

    def _note(self, news: News) -> None:
        if not self._news.full():
            self._news.put_nowait(news)

    async def tell_news(self) -> None:
        while True:
            news = await self._news.get()
            try:
                await self._tell(news)
            except Exception as error:  # noqa: BLE001 - one lost message must not be the end of all
                log.warning("News for guests were lost: %s", type(error).__name__)

    async def _tell(self, news: News) -> None:
        """Every guest but the author hears about a new purchase or payment."""
        listeners = await guests.listeners(self._server, news.event_id)
        if not listeners:
            return
        entries = await events.read_entries(self._server, news.event_id, news.event_key)
        new = next((e for e in entries if e.seq == news.seq), None)
        if new is None or not isinstance(new.content, Purchase | Paid) or new.content.removed:
            return
        event = events.shared_event(entries)
        for guest in listeners:
            if new.author == guests.author_of(guest.person_id):
                continue
            talk = Talk(self._server, self._telegram, self._memory, guest.chat, guest.language)
            await _try_to_send(talk, f"{title_of(event, guest.language)}\n{line(event, new.content, guest.language)}")


async def _try_to_send(talk: Talk, text: str) -> None:
    try:
        await talk.send(text)
    except TelegramAway as error:
        log.warning("Telegram: %s", error)
