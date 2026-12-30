"""The Telegram bot for an event's guests, on the library `python-telegram-bot`: it asks Telegram for messages, tries again and keeps
to Telegram's limits. Here is which message goes where.

A link adds a person to an event for good. From then on they see its sums and history, also after it is settled, and add what they
paid. Every button carries what opens the event it belongs to, see [finora_server.domains.guests.service], so one person can be in
several events: the pinned message of each has its buttons.
"""

import logging
import re
from collections.abc import Awaitable, Callable, Coroutine, Mapping
from typing import Any, Final

from telegram import LinkPreviewOptions, Update
from telegram.constants import ChatType
from telegram.error import InvalidToken, TelegramError
from telegram.ext import (
    AIORateLimiter,
    Application,
    CallbackContext,
    CallbackQueryHandler,
    CommandHandler,
    Defaults,
    MessageHandler,
    TypeHandler,
    filters,
)
from telegram.request import BaseRequest
from tenacity import AsyncRetrying, RetryCallState, retry_if_exception, wait_exponential

from finora_server.context import Context, NewEntry, News
from finora_server.contract.event import Paid, Purchase
from finora_server.domains.events.entries import read_entries, shared_event
from finora_server.domains.guests import service as guests
from finora_server.infrastructure.i18n import gettext as _
from finora_server.infrastructure.i18n import language_of, speaking
from finora_server.infrastructure.limits import TooManyError, rule
from finora_server.interfaces.telegram import adding, coming_in, looking
from finora_server.interfaces.telegram.chat import EVENT, INVITATION, TICKET, Chat, View, line, open_view, ticket_of, title_of
from finora_server.interfaces.telegram.steps import Looking, Naming, PayingBack, no_steps

log = logging.getLogger(__name__)
# Telegram has the token in the address, and these write down addresses or what people wrote.
for _name in ("httpx", "httpcore", "telegram"):
    logging.getLogger(_name).setLevel(logging.WARNING)

MESSAGES: Final = rule("guest", 40, 60)
POLL_SECONDS: Final = 50
LONGEST_PAUSE: Final = 300

type AnyContext = CallbackContext[Any, Any, Any, Any]
type Answer = Callable[[Chat, AnyContext], Awaitable[object]]

LOOKING: Final[Mapping[str, Callable[[Chat, View], Awaitable[object]]]] = {
    "menu": looking.menu,
    "summary": looking.summary,
    "balance": looking.balance,
    "history": looking.history,
    "leave": looking.ask_leave,
    "left": looking.leave,
    "cancel": looking.cancel,
}
ADDING: Final[Mapping[str, Callable[[Chat, View], Awaitable[object]]]] = {
    "buy": adding.ask_purchase,
    "save": adding.save_purchase,
    "pay": adding.ask_payment,
    "wrong": adding.mine,
}
"""Only while the event isn't settled, like the next ones, whose buttons also say whom or what."""
ADDING_ONE: Final[Mapping[str, Callable[[Chat, View, str], Awaitable[object]]]] = {
    "who": adding.toggle,
    "to": adding.payment_to,
    "drop": adding.drop,
}


class TelegramBot:
    def __init__(self, ctx: Context, token: str, api: str, request: BaseRequest | None = None) -> None:
        """[request] is for tests and the demo, which have a Telegram of their own."""
        self._ctx, self._steps = ctx, no_steps()
        builder = (
            Application.builder()
            .token(token)
            .base_url(f"{api}/bot")
            .rate_limiter(AIORateLimiter(max_retries=3))
            .defaults(Defaults(link_preview_options=LinkPreviewOptions(is_disabled=True)))
            .job_queue(None)
        )
        if request is not None:
            builder = builder.request(request).get_updates_request(request)
        self.application = builder.build()
        self._add_handlers()

    async def start(self) -> None:
        """Goes on trying for as long as Telegram can't be reached."""
        retrying = AsyncRetrying(
            wait=wait_exponential(max=LONGEST_PAUSE), retry=retry_if_exception(_may_pass), before_sleep=_note, reraise=True
        )
        try:
            await retrying(self.application.initialize)
        except InvalidToken:
            # The error's own words have the token in them.
            log.error("Telegram doesn't know this token. Correct FINORA_TELEGRAM_TOKEN and start the server again.")  # noqa: TRY400
            return
        await self.application.start()
        updater = self.application.updater
        if updater is not None:
            await updater.start_polling(
                timeout=POLL_SECONDS,
                bootstrap_retries=-1,
                allowed_updates=[Update.MESSAGE, Update.CALLBACK_QUERY],
                error_callback=_away,
            )
        self._ctx.listeners.append(self._hear)
        self._ctx.telegram_name = self.application.bot.username
        log.info("The Telegram bot answers as @%s", self._ctx.telegram_name)

    def _hear(self, news: News) -> None:
        """Without the event's key there is nothing to say to the guests."""
        if isinstance(news, NewEntry) and news.event_key is not None:
            self.application.update_queue.put_nowait(news)

    async def stop(self) -> None:
        application = self.application
        if application.updater is not None and application.updater.running:
            await application.updater.stop()
        if application.running:
            await application.stop()
        await application.shutdown()

    def _add_handlers(self) -> None:
        """The first one that fits gets the message."""

        def button(kind: str, action: str, value: str, answer: Answer) -> None:
            self.application.add_handler(
                CallbackQueryHandler(self._answering(answer), pattern=rf"(?a:^{kind}{TICKET}{action}{value}$)")
            )

        for action, look in LOOKING.items():
            button(EVENT, action, "", _in_event(look))
        for action, add in ADDING.items():
            button(EVENT, action, "", _in_event(add, only_open=True))
        for action, add_one in ADDING_ONE.items():
            button(EVENT, action, r":([\w-]+)", _in_event_about(add_one))
        button(INVITATION, "am", r":([\w-]+)", _i_am)
        button(INVITATION, "new", "", _somebody_else)
        self.application.add_handler(CallbackQueryHandler(self._answering(_unknown_button)))
        private = filters.UpdateType.MESSAGE & filters.ChatType.PRIVATE
        self.application.add_handler(CommandHandler("start", self._answering(_start), filters=private))
        self.application.add_handler(MessageHandler(private, self._answering(_wrote)))
        self.application.add_handler(TypeHandler(NewEntry, self._tell))
        self.application.add_error_handler(self._failed)

    def _answering(self, answer: Answer) -> Callable[[Update, AnyContext], Coroutine[Any, Any, None]]:
        """Around every answer: who asks, in which language, and not too often."""

        async def callback(update: Update, context: AnyContext) -> None:
            chat, user, query = update.effective_chat, update.effective_user, update.callback_query
            if chat is None or user is None or user.is_bot or chat.type != ChatType.PRIVATE:
                return
            if query is not None:
                await query.answer()
            own = Chat(
                self._ctx,
                self.application.bot,
                self._steps,
                chat.id,
                message=0 if query is None or query.message is None else query.message.message_id,
                text="" if update.message is None else update.message.text or "",
            )
            with speaking(language_of(user.language_code)):
                try:
                    await self._ctx.limits.hit(MESSAGES, str(chat.id))
                except TooManyError:
                    await own.send(_("Too fast. Wait a minute."))
                    return
                await answer(own, context)

        return callback

    async def _failed(self, update: object, context: AnyContext) -> None:
        """Written down without what was in the message. The person hears of it, and the bot goes on."""
        error = context.error
        if isinstance(error, TelegramError):
            _away(error)
            return
        log.error("A message couldn't be answered", exc_info=error)
        if isinstance(update, Update) and update.effective_chat is not None and update.effective_user is not None:
            with speaking(language_of(update.effective_user.language_code)):
                text = _("Something went wrong. Try again a little later.")
            try:
                await self.application.bot.send_message(update.effective_chat.id, text)
            except TelegramError as another:
                _away(another)

    async def _tell(self, news: NewEntry, _context: AnyContext) -> None:
        """Every guest but the author hears about a new purchase or payment."""
        listeners = await guests.listeners(self._ctx, news.event_id)
        if not listeners or news.event_key is None:
            return
        entries = await read_entries(self._ctx, news.event_id, news.event_key)
        new = next((e for e in entries if e.seq == news.seq), None)
        if new is None or not isinstance(new.content, Purchase | Paid) or new.content.removed:
            return
        event = shared_event(entries)
        for guest in listeners:
            if new.author == guests.author_of(guest.person_id):
                continue
            chat = Chat(self._ctx, self.application.bot, self._steps, guest.chat)
            with speaking(guest.language):
                text = f"{title_of(event)}\n{line(event, new.content)}"
            try:
                await chat.send(text)
            except TelegramError as error:
                # One who has blocked the bot must not keep the news from the others.
                _away(error)


def _may_pass(error: BaseException) -> bool:
    return isinstance(error, TelegramError) and not isinstance(error, InvalidToken)


def _note(state: RetryCallState) -> None:
    error = state.outcome.exception() if state.outcome else None
    _away(error)


def _away(error: BaseException | None) -> None:
    """Only what kind of error it is: its words can have the token or somebody's message in them."""
    log.warning("Telegram: %s", type(error).__name__)


# From a message to its answer.


def _in_event(answer: Callable[[Chat, View], Awaitable[object]], *, only_open: bool = False) -> Answer:
    async def on_button(chat: Chat, context: AnyContext) -> None:
        view = await _view(chat, context)
        if view is not None:
            await (looking.menu if only_open and not view.is_open else answer)(chat, view)

    return on_button


def _in_event_about(answer: Callable[[Chat, View, str], Awaitable[object]]) -> Answer:
    async def on_button(chat: Chat, context: AnyContext) -> None:
        view = await _view(chat, context)
        if view is not None:
            await (answer(chat, view, _part(context, 2)) if view.is_open else looking.menu(chat, view))

    return on_button


async def _view(chat: Chat, context: AnyContext) -> View | None:
    """The event of the pressed button. When it doesn't open one any more, the person hears it here."""
    ticket = ticket_of(_part(context, 1))
    view = None if ticket is None else await open_view(chat, ticket)
    if view is None:
        await _lost(chat, old_button=True)
    return view


def _part(context: AnyContext, number: int) -> str:
    """Of what the button sent."""
    match = context.match
    # Without anything in the button the library gives True instead.
    return str(match[number]) if isinstance(match, re.Match) else ""


async def _i_am(chat: Chat, context: AnyContext) -> None:
    code = ticket_of(_part(context, 1))
    await (_lost(chat) if code is None else coming_in.come_in(chat, code, _part(context, 2)))


async def _somebody_else(chat: Chat, context: AnyContext) -> None:
    code = ticket_of(_part(context, 1))
    await (_lost(chat) if code is None else coming_in.somebody_else(chat, code))


async def _unknown_button(chat: Chat, _context: AnyContext) -> None:
    await _lost(chat, old_button=True)


async def _start(chat: Chat, context: AnyContext) -> None:
    """With a code when somebody opened an invitation link."""
    match context.args:
        case [code, *_rest]:
            await coming_in.invited(chat, ticket_of(code))
        case _nothing:
            await _wrote(chat, context)


async def _wrote(chat: Chat, _context: AnyContext) -> None:
    step = chat.step
    if isinstance(step, Naming):
        await coming_in.named(chat, step.code, chat.text)
        return
    view = await open_view(chat, step.ticket) if step else None
    if view is None:
        await _lost(chat)
    elif not view.is_open or not chat.text.strip() or chat.text.startswith("/"):
        await looking.menu(chat, view)
    elif isinstance(step, PayingBack):
        await adding.payment(chat, view, step.receiver, chat.text)
    elif isinstance(step, Looking):
        await adding.purchase(chat, view, chat.text)
    else:
        await looking.menu(chat, view)


async def _lost(chat: Chat, *, old_button: bool = False) -> None:
    """Without a key there is nothing to show."""
    chat.forget()
    if not await guests.is_guest(chat.ctx, chat.id):
        text = _("Hello! I keep track of what friends spend together. Ask the one who made the event for an invitation link.")
    elif old_button:
        text = _("This button is too old. Use the newest message, or open the invitation link again.")
    else:
        text = _("Every event has a pinned message at the top of this chat. Press a button there first.")
    await chat.send(text)
