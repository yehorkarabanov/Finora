"""One person's private chat with the bot.

A link adds them to an event for good. From then on they see its sums and history, also after it is settled, and add what they paid.
Every button carries what opens the event it belongs to, see [finora_server.guests], so one person can be in several events: the
pinned message of each has its buttons.
"""

import contextlib
import re
from collections.abc import Awaitable, Callable, Iterable, Mapping
from dataclasses import dataclass, field, replace
from typing import Final

from finora_server import crypto, events, guests
from finora_server.contract.event import Paid, Person, Purchase, Shared, SharedEvent
from finora_server.guests import Seat
from finora_server.languages import Language
from finora_server.limits import Rule, TooManyError
from finora_server.money import Currency, NotAnAmountError, parse_amount, plain
from finora_server.server import Server
from finora_server.telegram.client import Buttons, Telegram, TelegramAwayError
from finora_server.telegram.memory import Looking, Memory, Naming, PayingBack, Sharing
from finora_server.telegram.texts import say
from finora_server.text import key_of, new_id, one_line
from finora_server.web import ApiError

NAME: Final = 40
NOTE: Final = 200
HISTORY: Final = 15
_INVITATION, _EVENT = "i", "e"
"""What a button's first letter says about the 22 characters after it."""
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


@dataclass(frozen=True, slots=True)
class View:
    """An event as one guest sees it, for as long as one answer takes."""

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

    def data(self, action: str, value: str = "") -> str:
        """For a button."""
        return _data(_EVENT, self.seat.ticket, action, value)

    def entries(self) -> list[Purchase | Paid]:
        """The newest first."""
        everything = [e for e in (*self.event.purchases.values(), *self.event.payments.values()) if not e.removed]
        return sorted(everything, key=lambda e: e.at, reverse=True)

    def is_mine(self, entry: Purchase | Paid) -> bool:
        return self.event.authors.get(entry.id) == guests.author_of(self.me)


class Talk:
    def __init__(self, server: Server, telegram: Telegram, memory: Memory, chat: int, language: Language) -> None:
        self._server, self._telegram, self._memory = server, telegram, memory
        self.chat, self._language = chat, language

    def say(self, text: str, **values: object) -> str:
        return say(self._language, text, **values)

    async def send(self, text: str, buttons: Buttons | None = None) -> int:
        return await self._telegram.send(self.chat, text, buttons)

    async def wrote(self, text: str) -> None:
        command, _, rest = text.strip().partition(" ")
        if command == "/start" and rest:
            await self._invited(_ticket(rest.strip()))
            return
        step = self._memory.get(self.chat)
        if isinstance(step, Naming):
            await self._new_person(step.code, text)
            return
        view = await self._open(step.ticket) if step else None
        if view is None or step is None:
            await self._lost()
        elif command.startswith("/"):
            await self._menu(view)
        elif isinstance(step, PayingBack):
            await self._payment(view, step, text)
        elif isinstance(step, Looking) and (view.is_open and text.strip()):
            await self._purchase(view, text)
        else:
            await self._menu(view)

    async def pressed(self, data: str, message: int) -> None:
        found = re.fullmatch(rf"([{_INVITATION}{_EVENT}])([\w-]{{22}})([a-z]+)(?::([\w-]+))?", data, re.ASCII)
        ticket = _ticket(found[2]) if found else None
        if found is None or ticket is None:
            await self._lost()
        elif found[1] == _INVITATION:
            await self._who_am_i(ticket, found[4])
        elif (view := await self._open(ticket)) is None:
            await self._lost(old_button=True)
        else:
            await self._act(view, found[3], found[4] or "", message)

    async def _act(self, view: View, action: str, value: str, message: int) -> None:
        looking: dict[str, Callable[[View], Awaitable[None]]] = {
            "summary": self._summary,
            "balance": self._balance,
            "history": self._history,
            "leave": self._ask_leave,
            "left": self._leave,
            "cancel": self._cancel,
        }
        adding: dict[str, Callable[[], Awaitable[None]]] = {
            "buy": lambda: self._ask_purchase(view),
            "who": lambda: self._toggle(view, value, message),
            "save": lambda: self._save_purchase(view),
            "pay": lambda: self._ask_payment(view),
            "to": lambda: self._payment_to(view, value),
            "wrong": lambda: self._mine(view),
            "drop": lambda: self._drop(view, value),
        }
        if action in adding and view.is_open:
            await adding[action]()
        else:
            await looking.get(action, self._menu)(view)

    async def _open(self, ticket: bytes) -> View | None:
        seat = await guests.find_seat(self._server, ticket, self.chat)
        return await self._view(seat) if seat else None

    async def _view(self, seat: Seat) -> View:
        entries = await events.read_entries(self._server, seat.event_id, seat.event_key)
        return View(seat, events.shared_event(entries))

    async def _lost(self, *, old_button: bool = False) -> None:
        """Without a key there is nothing to show."""
        self._memory.forget(self.chat)
        if not await guests.is_guest(self._server, self.chat):
            hello = "Hello! I keep track of what friends spend together. Ask the one who made the event for an invitation link."
            await self.send(self.say(hello))
        elif old_button:
            await self.send(self.say("This button is too old. Use the newest message, or open the invitation link again."))
        else:
            await self.send(self.say("Every event has a pinned message at the top of this chat. Press a button there first."))

    # Coming in.

    async def _invited(self, code: bytes | None) -> None:
        self._memory.forget(self.chat)
        invite = None if code is None else await guests.open_invite(self._server, code, self.chat)
        if code is None or invite is None:
            await self._no_invitation()
            return
        event = events.shared_event(await events.read_entries(self._server, invite.event_id, invite.event_key))
        if invite.mine is not None:
            await self._come_in(code, invite.mine)
            return
        free = [p for p in event.present if p.id not in invite.taken and p.user is None and invite.only in {None, p.id}]
        if not free and invite.only is not None:
            await self._no_invitation()
            return
        buttons: Buttons = [[(one_line(p.name, NAME), _data(_INVITATION, code, "am", p.id))] for p in free[:50]]
        if invite.only is None:
            buttons.append([(self.say("Somebody else"), _data(_INVITATION, code, "new"))])
        name = one_line(event.about.name, NAME)
        await self.send(self.say("You are invited to “{event}”. Who are you?", event=name), buttons)

    async def _no_invitation(self) -> None:
        await self.send(self.say("This invitation doesn't work any more. Ask for a new one."))

    async def _who_am_i(self, code: bytes, person_id: str | None) -> None:
        if person_id is not None:
            await self._come_in(code, person_id)
            return
        invite = await guests.open_invite(self._server, code, self.chat)
        if invite is None or invite.only is not None or invite.mine is not None:
            await self._invited(code)
            return
        self._memory.put(self.chat, Naming(code))
        await self.send(self.say("What is your name? Others in the event will see it."))

    async def _new_person(self, code: bytes, text: str) -> None:
        invite = await guests.open_invite(self._server, code, self.chat)
        if invite is None:
            await self._invited(code)
            return
        event = events.shared_event(await events.read_entries(self._server, invite.event_id, invite.event_key))
        name = one_line(text, NAME)
        if not name or name.startswith("/"):
            await self.send(self.say("What is your name? Others in the event will see it."))
        elif any(key_of(p.name) == key_of(name) for p in event.present):
            await self.send(self.say("Somebody has this name already. Write another one."))
        else:
            await self._come_in(code, Person(id=new_id(), name=name))

    async def _come_in(self, code: bytes, who: str | Person) -> None:
        invite = await guests.open_invite(self._server, code, self.chat)
        if invite is not None and isinstance(who, str):
            event = events.shared_event(await events.read_entries(self._server, invite.event_id, invite.event_key))
            found = event.people.get(who)
            if found is None or found.removed or found.user is not None:
                invite = None
        seat = await guests.take_seat(self._server, code, self.chat, who, self._language) if invite else None
        if invite is None or seat is None:
            # Somebody else was faster: who is still free?
            await (self._invited(code) if invite and invite.only is None else self._no_invitation())
            return
        view = await self._view(seat)
        text = (
            "You are in “{event}” already, as {name}."
            if invite.mine is not None
            else "Welcome, {name}! You are in “{event}” now. Everything you add here, the others see."
        )
        name = one_line(view.event.name_of(seat.person_id), NAME)
        number = await self._menu(view, self.say(text, name=name, event=view.name))
        # So that its buttons can be found later. Without it everything works as well.
        with contextlib.suppress(TelegramAwayError):
            await self._telegram.pin(self.chat, number)

    # Looking.

    async def _menu(self, view: View, before: str = "") -> int:
        self._memory.put(self.chat, Looking(view.seat.ticket))
        title = title_of(view.event, self._language)
        if not view.is_open:
            title = self.say("“{event}” is settled. You can still look at it.", event=view.name)
        buttons: Buttons = [
            [(self.say("My balance"), view.data("balance")), (self.say("Summary"), view.data("summary"))],
            [(self.say("History"), view.data("history"))],
        ]
        if view.is_open:
            buttons.insert(0, [(self.say("I paid somebody back"), view.data("pay"))])
            buttons.insert(0, [(self.say("Add a purchase"), view.data("buy"))])
        return await self.send(before or title, buttons)

    async def _summary(self, view: View) -> None:
        event = view.event
        lines = [title_of(event, self._language)]
        totals: dict[str, int] = {}
        for p in event.purchases.values():
            if not p.removed:
                totals[p.currency] = totals.get(p.currency, 0) + p.minor
        if totals:
            lines.append(self.say("Spent together") + ": " + ", ".join(money(event, m, c) for c, m in totals.items()))
        payments = [(c, p) for c, some in event.to_be_even().items() for p in some]
        if payments:
            lines += ["", self.say("To be even") + ":"]
            lines += [f"{event.name_of(p.payer)} → {event.name_of(p.receiver)}: {money(event, p.minor, c)}" for c, p in payments]
        else:
            lines.append(self.say("Everybody is even.") if totals else self.say("Nothing is spent yet."))
        await self.send("\n".join(lines), self._back(view))

    async def _balance(self, view: View) -> None:
        event, me = view.event, view.me
        lines: list[str] = []
        for currency in event.balances():
            bought = [p for p in event.purchases.values() if not p.removed and p.currency == currency]
            paid = sum(p.minor for p in bought if p.payer == me)
            had = sum(event.shares(p).get(me, 0) for p in bought)
            if paid or had:
                sums = {"paid": money(event, paid, currency), "had": money(event, had, currency)}
                lines.append(self.say("You paid {paid} and had {had}.", **sums))
        before = len(lines)
        for currency, payments in event.to_be_even().items():
            for p in payments:
                amount = money(event, p.minor, currency)
                if p.receiver == me:
                    lines.append(self.say("You get {amount} from {name}", amount=amount, name=event.name_of(p.payer)))
                elif p.payer == me:
                    lines.append(self.say("You give {amount} to {name}", amount=amount, name=event.name_of(p.receiver)))
        if len(lines) == before:
            lines.append(self.say("You are even with everybody."))
        await self.send("\n".join(lines), self._back(view))

    async def _history(self, view: View) -> None:
        entries = view.entries()[:HISTORY]
        text = "\n".join(line(view.event, e, self._language) for e in entries) or self.say("Nothing is spent yet.")
        buttons = [[(self.say("Leave the event"), view.data("leave"))], *self._back(view)]
        if view.is_open and any(view.is_mine(e) for e in entries):
            buttons.insert(0, [(self.say("Delete my last ones"), view.data("wrong"))])
        await self.send(text, buttons)

    # Adding a purchase.

    async def _ask_purchase(self, view: View) -> None:
        self._memory.put(self.chat, Looking(view.seat.ticket))
        await self.send(self.say("How much did you pay, and for what? Such as: 45.50 pizza"), self._or_cancel(view))

    async def _purchase(self, view: View, text: str) -> None:
        read = await self._read_amount(view.event, text)
        if read is None:
            return
        minor, currency, note = read
        step = Sharing(view.seat.ticket, minor, currency, note, tuple(p.id for p in view.event.present))
        self._memory.put(self.chat, step)
        await self.send(self._who_text(view, step), self._who_buttons(view, step))

    def _who_text(self, view: View, step: Sharing) -> str:
        amount = money(view.event, step.minor, step.currency)
        return self.say("{amount}{note}\nWho shares it? Everybody pays the same.", amount=amount, note=_after(step.note))

    def _who_buttons(self, view: View, step: Sharing) -> Buttons:
        people = [
            (f"{'☑' if p.id in step.who else '☐'} {one_line(p.name, 25)}", view.data("who", p.id))
            for p in view.event.present[:60]
        ]
        rows = [people[i : i + 2] for i in range(0, len(people), 2)]
        return [*rows, [(self.say("Save"), view.data("save")), (self.say("Cancel"), view.data("cancel"))]]

    async def _toggle(self, view: View, person_id: str, message: int) -> None:
        step = self._memory.get(self.chat)
        if not isinstance(step, Sharing) or step.ticket != view.seat.ticket or person_id not in view.event.people:
            await self._menu(view)
            return
        left = tuple(w for w in step.who if w != person_id)
        step = replace(step, who=left if len(left) < len(step.who) else (*left, person_id))
        self._memory.put(self.chat, step)
        await self._telegram.edit(self.chat, message, self._who_text(view, step), self._who_buttons(view, step))

    async def _save_purchase(self, view: View) -> None:
        step = self._memory.get(self.chat)
        if not isinstance(step, Sharing) or step.ticket != view.seat.ticket:
            await self._menu(view)
            return
        who = [p.id for p in view.event.present if p.id in step.who]
        if not who:
            await self.send(self.say("Choose at least one person."))
            return
        entry = Purchase(
            id=new_id(),
            payer=view.me,
            minor=step.minor,
            currency=step.currency,
            at=self._server.now() * 1000,
            note=step.note,
            # Named, also when it is everybody: somebody who joins later didn't eat this pizza.
            parts=[Shared(people=dict.fromkeys(who, 1.0))],
        )
        if await self._write(view, entry):
            amount = money(view.event, entry.minor, entry.currency)
            await self._menu(view, self.say("Saved: {amount}{note}", amount=amount, note=_after(entry.note)))

    # Paying back.

    async def _ask_payment(self, view: View) -> None:
        others = [[(one_line(p.name, NAME), view.data("to", p.id))] for p in view.event.present if p.id != view.me]
        await self.send(self.say("Whom did you pay back?"), [*others[:60], *self._or_cancel(view)])

    async def _payment_to(self, view: View, person_id: str) -> None:
        if person_id not in view.event.people or person_id == view.me:
            await self._menu(view)
            return
        self._memory.put(self.chat, PayingBack(view.seat.ticket, person_id))
        name = view.event.name_of(person_id)
        await self.send(self.say("How much did you give {name}? Such as: 45.50", name=name), self._or_cancel(view))

    async def _payment(self, view: View, step: PayingBack, text: str) -> None:
        if not view.is_open:
            await self._menu(view)
            return
        read = await self._read_amount(view.event, text)
        if read is None:
            return
        minor, currency, _ = read
        at = self._server.now() * 1000
        entry = Paid(id=new_id(), payer=view.me, receiver=step.receiver, minor=minor, currency=currency, at=at)
        if await self._write(view, entry):
            name, amount = view.event.name_of(step.receiver), money(view.event, minor, currency)
            await self._menu(view, self.say("Saved: you gave {name} {amount}", name=name, amount=amount))

    # Taking back.

    async def _mine(self, view: View) -> None:
        mine = [e for e in view.entries() if view.is_mine(e)][:10]
        if not mine:
            await self.send(self.say("You have added nothing yet."), self._back(view))
            return
        rows: Buttons = [[(line(view.event, e, self._language), view.data("drop", e.id))] for e in mine]
        await self.send(self.say("Which one is wrong?"), [*rows, *self._back(view)])

    async def _drop(self, view: View, entry_id: str) -> None:
        entry = next((e for e in view.entries() if e.id == entry_id and view.is_mine(e)), None)
        if entry is None:
            await self._menu(view)
        elif await self._write(view, entry.model_copy(update={"removed": True})):
            await self._menu(view, self.say("Deleted: {what}", what=line(view.event, entry, self._language)))

    async def _ask_leave(self, view: View) -> None:
        text = self.say("You will not see “{event}” any more. What you added stays. Leave?", event=view.name)
        await self.send(text, [[(self.say("Yes, leave"), view.data("left"))], *self._back(view)])

    async def _leave(self, view: View) -> None:
        await guests.leave(self._server, view.seat)
        self._memory.forget(self.chat)
        await self.send(self.say("You have left “{event}”.", event=view.name))

    async def _cancel(self, view: View) -> None:
        await self._menu(view, self.say("Cancelled."))

    # Shared parts.

    def _back(self, view: View) -> Buttons:
        return [[(self.say("Menu"), view.data("menu"))]]

    def _or_cancel(self, view: View) -> Buttons:
        return [[(self.say("Cancel"), view.data("cancel"))]]

    async def _read_amount(self, event: SharedEvent, text: str) -> tuple[int, str, str] | None:
        """Such as "45.50 pizza", "45.50 EUR pizza" or "45,50€ pizza"."""
        problem = "I don't understand the amount. Write it like this: 45.50 pizza"
        found = re.fullmatch(r"\s*(\d[\d.,]*)\s*([^\s\d]\S*)?\s*(.*)", text, re.DOTALL)
        if not found:
            await self.send(self.say(problem))
            return None
        number, word, rest = str(found[1]).rstrip(".,"), str(found[2] or ""), str(found[3])
        known = event.about.currencies or {event.about.currency or "EUR": 2}
        code = _currency_in(word, known)
        if code and code not in known:
            unknown = "This event has no currency {currency}. There are: {known}"
            await self.send(self.say(unknown, currency=code, known=", ".join(known)))
            return None
        currency = code or event.about.currency or next(iter(known))
        note = rest if code else f"{word} {rest}"
        try:
            return parse_amount(number, Currency(currency, known.get(currency, 2))), currency, one_line(note, NOTE)
        except NotAnAmountError:
            await self.send(self.say(problem))
            return None

    async def _write(self, view: View, entry: Purchase | Paid) -> bool:
        try:
            self._server.limits.hit(Rule("guest-entry", 100, 86400), str(self.chat))
            await guests.write(self._server, view.seat, entry)
        except TooManyError, ApiError:
            await self.send(self.say("Something went wrong. Try again a little later."))
            return False
        return True


def title_of(event: SharedEvent, language: Language) -> str:
    return say(language, "“{event}”", event=one_line(event.about.name, NAME))


def line(event: SharedEvent, entry: Purchase | Paid, language: Language) -> str:
    payer, amount = event.name_of(entry.payer), money(event, entry.minor, entry.currency)
    if isinstance(entry, Paid):
        receiver = event.name_of(entry.receiver)
        return say(language, "{payer} gave {receiver} {amount}", payer=payer, receiver=receiver, amount=amount)
    return say(language, "{payer} paid {amount}", payer=payer, amount=amount) + _after(one_line(entry.note, 80))


def money(event: SharedEvent, minor: int, code: str) -> str:
    return f"{plain(minor, Currency(code, event.about.currencies.get(code, 2)))} {code}"


def _currency_in(word: str, known: Iterable[str]) -> str:
    """The code that [word] is or stands for. Empty when it is no currency but the beginning of a note."""
    for code in known:
        if code.casefold() == word.casefold():
            return code
    return _SYMBOLS.get(word.casefold(), word if re.fullmatch(r"[A-Z]{3}", word) else "")


def _after(note: str) -> str:
    return f" · {note}" if note else ""


def _data(kind: str, ticket: bytes, action: str, value: str = "") -> str:
    """At most 60 of the 64 characters there is room for: 1 + 22 + 5 + 32."""
    return f"{kind}{crypto.to_text(ticket)}{action}" + (f":{value}" if value else "")


def _ticket(text: str) -> bytes | None:
    with contextlib.suppress(ValueError):
        ticket = crypto.from_text(text)
        return ticket if len(ticket) == guests.TICKET_SIZE else None
    return None
