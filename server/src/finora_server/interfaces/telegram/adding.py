"""What a guest adds to an event that isn't settled: a purchase, money paid back; and taking either of them back."""

import re
from collections.abc import Awaitable
from dataclasses import replace

from telegram import InlineKeyboardButton

from finora_server.contract.event import Shared
from finora_server.domains.common.errors import RefusedError
from finora_server.domains.common.money import NotAnAmountError, parse_amount
from finora_server.domains.common.text import one_line
from finora_server.domains.events.shared_event import SharedEvent
from finora_server.domains.guests import taking_part
from finora_server.domains.guests.taking_part import NewPayment, NewPurchase
from finora_server.infrastructure.i18n import gettext as _
from finora_server.infrastructure.limits import TooManyError
from finora_server.interfaces.telegram.chat import NAME, Chat, View, after, currency_in, line, money
from finora_server.interfaces.telegram.looking import menu
from finora_server.interfaces.telegram.steps import Looking, PayingBack, Sharing

MOST_PEOPLE = 60
MOST_MINE = 10


# A purchase.


async def ask_purchase(chat: Chat, view: View) -> None:
    chat.remember(Looking(view.seat.ticket))
    await chat.send(_("How much did you pay, and for what? Such as: 45.50 pizza"), view.or_cancel())


async def purchase(chat: Chat, view: View, text: str) -> None:
    read = await _read_amount(chat, view.event, text)
    if read is None:
        return
    minor, currency, note = read
    step = Sharing(view.seat.ticket, minor, currency, note, tuple(p.id for p in view.event.present))
    chat.remember(step)
    await chat.send(_who_text(view, step), _who_buttons(view, step))


def _who_text(view: View, step: Sharing) -> str:
    amount = money(view.event, step.minor, step.currency)
    return amount + after(step.note) + "\n" + _("Who shares it? Everybody pays the same.")


def _who_buttons(view: View, step: Sharing) -> list[list[InlineKeyboardButton]]:
    people = [
        view.button(f"{'☑' if p.id in step.who else '☐'} {one_line(p.name, 25)}", "who", p.id)
        for p in view.event.present[:MOST_PEOPLE]
    ]
    rows = [people[i : i + 2] for i in range(0, len(people), 2)]
    return [*rows, [view.button(_("Save"), "save"), view.button(_("Cancel"), "cancel")]]


async def toggle(chat: Chat, view: View, person_id: str) -> None:
    step = chat.step
    if not isinstance(step, Sharing) or step.ticket != view.seat.ticket or person_id not in view.event.people:
        await menu(chat, view)
        return
    left = tuple(w for w in step.who if w != person_id)
    step = replace(step, who=left if len(left) < len(step.who) else (*left, person_id))
    chat.remember(step)
    await chat.edit(_who_text(view, step), _who_buttons(view, step))


async def save_purchase(chat: Chat, view: View) -> None:
    step = chat.step
    if not isinstance(step, Sharing) or step.ticket != view.seat.ticket:
        await menu(chat, view)
        return
    who = [p.id for p in view.event.present if p.id in step.who]
    if not who:
        await chat.send(_("Choose at least one person."))
        return
    # Named, also when it is everybody: somebody who joins later didn't eat this pizza.
    new = NewPurchase(step.minor, step.currency, step.note, [Shared(people=dict.fromkeys(who, 1.0))])
    if await _did(chat, taking_part.buy(chat.ctx, view, new)):
        what = money(view.event, step.minor, step.currency) + after(step.note)
        await menu(chat, view, _("Saved: %(what)s", what=what))


# Paying back.


async def ask_payment(chat: Chat, view: View) -> None:
    others = [[view.button(one_line(p.name, NAME), "to", p.id)] for p in view.event.present if p.id != view.me]
    await chat.send(_("Whom did you pay back?"), [*others[:MOST_PEOPLE], *view.or_cancel()])


async def payment_to(chat: Chat, view: View, person_id: str) -> None:
    if person_id not in view.event.people or person_id == view.me:
        await menu(chat, view)
        return
    chat.remember(PayingBack(view.seat.ticket, person_id))
    text = _("How much did you give %(name)s? Such as: 45.50", name=view.event.name_of(person_id))
    await chat.send(text, view.or_cancel())


async def payment(chat: Chat, view: View, receiver: str, text: str) -> None:
    read = await _read_amount(chat, view.event, text)
    if read is None:
        return
    minor, currency, _note = read
    if await _did(chat, taking_part.pay_back(chat.ctx, view, NewPayment(view.me, receiver, minor, currency))):
        name, amount = view.event.name_of(receiver), money(view.event, minor, currency)
        await menu(chat, view, _("Saved: you gave %(name)s %(amount)s", name=name, amount=amount))


# Taking back.


async def mine(chat: Chat, view: View) -> None:
    own = [e for e in view.entries() if view.is_mine(e)][:MOST_MINE]
    if not own:
        await chat.send(_("You have added nothing yet."), view.back())
        return
    rows = [[view.button(line(view.event, e), "drop", e.id)] for e in own]
    await chat.send(_("Which one is wrong?"), [*rows, *view.back()])


async def drop(chat: Chat, view: View, entry_id: str) -> None:
    entry = next((e for e in view.entries() if e.id == entry_id), None)
    if entry is None or not view.is_mine(entry):
        await menu(chat, view)
    elif await _did(chat, taking_part.take_back(chat.ctx, view, entry_id)):
        await menu(chat, view, _("Deleted: %(what)s", what=line(view.event, entry)))


# Shared parts.


async def _read_amount(chat: Chat, event: SharedEvent, text: str) -> tuple[int, str, str] | None:
    """Such as "45.50 pizza", "45.50 EUR pizza" or "45,50€ pizza"."""
    problem = _("I don't understand the amount. Write it like this: 45.50 pizza")
    found = re.fullmatch(r"\s*(\d[\d.,]*)\s*([^\s\d]\S*)?\s*(.*)", text, re.DOTALL)
    if not found:
        await chat.send(problem)
        return None
    number, word, rest = str(found[1]).rstrip(".,"), str(found[2] or ""), str(found[3])
    known = event.currencies
    code = currency_in(word, known)
    if code and code not in known:
        there_are = ", ".join(known)
        await chat.send(_("This event has no currency %(currency)s. There are: %(known)s", currency=code, known=there_are))
        return None
    currency = code or event.main_currency
    note = rest if code else f"{word} {rest}"
    try:
        return parse_amount(number, event.currency(currency)), currency, one_line(note, taking_part.LONGEST_NOTE)
    except NotAnAmountError:
        await chat.send(problem)
        return None


async def _did(chat: Chat, adding: Awaitable[object]) -> bool:
    try:
        await adding
    except TooManyError, RefusedError:
        await chat.send(_("Something went wrong. Try again a little later."))
        return False
    return True
