"""One person's private chat with the bot, and an event as they see it."""

import contextlib
import re
from collections.abc import Iterable, Mapping, Sequence
from dataclasses import dataclass, field
from typing import Any, Final

from telegram import InlineKeyboardButton, InlineKeyboardMarkup
from telegram.error import BadRequest
from telegram.ext import ExtBot

from finora_server.context import Context
from finora_server.contract.event import Paid, Purchase
from finora_server.domains.common.money import Currency, plain
from finora_server.domains.common.text import one_line
from finora_server.domains.events.entries import read_entries, shared_event
from finora_server.domains.events.shared_event import SharedEvent
from finora_server.domains.guests import service as guests
from finora_server.domains.guests.service import Seat
from finora_server.infrastructure import crypto
from finora_server.infrastructure.i18n import gettext as _
from finora_server.interfaces.telegram.steps import Step, Steps

NAME: Final = 40
LONGEST_TEXT: Final = 4000
"""Telegram takes 4096."""
LONGEST_LABEL: Final = 60
INVITATION, EVENT = "i", "e"
"""What a button's first letter says about the 22 characters after it."""
TICKET: Final = r"([\w-]{22})"
_SYMBOLS: Final[Mapping[str, str]] = {
    "zł": "PLN",
    "zl": "PLN",
    "€": "EUR",
    "$": "USD",
    "£": "GBP",
    "₴": "UAH",
    "грн": "UAH",
    "kč": "CZK",
    "₽": "RUB",
    "¥": "JPY",
}

type Buttons = Sequence[Sequence[InlineKeyboardButton]]
type AnyBot = ExtBot[Any]


@dataclass(frozen=True, slots=True)
class Chat:
    """For as long as one answer takes."""

    ctx: Context
    bot: AnyBot
    steps: Steps
    id: int
    message: int = 0
    """The number of the message whose button was pressed."""
    text: str = ""
    """What the person wrote."""

    async def send(self, text: str, buttons: Buttons = ()) -> int:
        """As plain text, so nothing in a name or a note can become formatting or a hidden link. Returns the message's number."""
        markup = InlineKeyboardMarkup(buttons) if buttons else None
        return (await self.bot.send_message(self.id, text[:LONGEST_TEXT], reply_markup=markup)).message_id

    async def edit(self, text: str, buttons: Buttons) -> None:
        """The message whose button was pressed."""
        try:
            await self.bot.edit_message_text(
                text[:LONGEST_TEXT], self.id, self.message, reply_markup=InlineKeyboardMarkup(buttons)
            )
        except BadRequest as error:
            if "not modified" not in error.message:
                raise

    @property
    def step(self) -> Step | None:
        return self.steps.get(self.id)

    def remember(self, step: Step) -> None:
        self.steps[self.id] = step

    def forget(self) -> None:
        self.steps.pop(self.id, None)


@dataclass(frozen=True, slots=True)
class View:
    """An event as one guest sees it."""

    seat: Seat
    event: SharedEvent = field(repr=False)

    @property
    def me(self) -> str:
        return self.seat.person_id

    @property
    def name(self) -> str:
        return one_line(self.event.about.name, NAME)

    @property
    def is_open(self) -> bool:
        return not self.event.about.settled

    def button(self, label: str, action: str, value: str = "") -> InlineKeyboardButton:
        return button(label, EVENT, self.seat.ticket, action, value)

    def back(self) -> list[list[InlineKeyboardButton]]:
        return [[self.button(_("Menu"), "menu")]]

    def or_cancel(self) -> list[list[InlineKeyboardButton]]:
        return [[self.button(_("Cancel"), "cancel")]]

    def entries(self) -> list[Purchase | Paid]:
        """The newest first."""
        everything = [e for e in (*self.event.purchases.values(), *self.event.payments.values()) if not e.removed]
        return sorted(everything, key=lambda e: e.at, reverse=True)

    def is_mine(self, entry: Purchase | Paid) -> bool:
        return self.event.authors.get(entry.id) == guests.author_of(self.me)


async def event_of(ctx: Context, event_id: str, event_key: bytes) -> SharedEvent:
    return shared_event(await read_entries(ctx, event_id, event_key))


async def view_of(chat: Chat, seat: Seat) -> View:
    return View(seat, await event_of(chat.ctx, seat.event_id, seat.event_key))


async def open_view(chat: Chat, ticket: bytes) -> View | None:
    seat = await guests.find_seat(chat.ctx, ticket, chat.id)
    return await view_of(chat, seat) if seat else None


def button(label: str, kind: str, ticket: bytes, action: str, value: str = "") -> InlineKeyboardButton:
    """What it sends has at most 63 of the 64 characters there is room for: 1 + 22 + 7 + 1 + 32."""
    data = f"{kind}{crypto.to_text(ticket)}{action}" + (f":{value}" if value else "")
    return InlineKeyboardButton(label[:LONGEST_LABEL], callback_data=data)


def ticket_of(text: str) -> bytes | None:
    with contextlib.suppress(ValueError):
        ticket = crypto.from_text(text)
        return ticket if len(ticket) == guests.TICKET_SIZE else None
    return None


# How an event is put into words.


def title_of(event: SharedEvent) -> str:
    return _("“%(event)s”", event=one_line(event.about.name, NAME))


def line(event: SharedEvent, entry: Purchase | Paid) -> str:
    payer, amount = event.name_of(entry.payer), money(event, entry.minor, entry.currency)
    if isinstance(entry, Paid):
        receiver = event.name_of(entry.receiver)
        return _("%(payer)s gave %(receiver)s %(amount)s", payer=payer, receiver=receiver, amount=amount)
    return _("%(payer)s paid %(amount)s", payer=payer, amount=amount) + after(one_line(entry.note, 80))


def money(event: SharedEvent, minor: int, code: str) -> str:
    return f"{plain(minor, Currency(code, event.about.currencies.get(code, 2)))} {code}"


def after(note: str) -> str:
    return f" · {note}" if note else ""


def currency_in(word: str, known: Iterable[str]) -> str:
    """The code that [word] is or stands for. Empty when it is no currency but the beginning of a note."""
    for code in known:
        if code.casefold() == word.casefold():
            return code
    return _SYMBOLS.get(word.casefold(), word if re.fullmatch(r"[A-Z]{3}", word) else "")
