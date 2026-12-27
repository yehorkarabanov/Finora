"""The bot's side of a shared event.

A link adds a person to an event for good. From then on they see its sums and history, also after it is settled, and add what they paid.
One person can be in several events and chooses which one the buttons are about.
"""

import asyncio
import json
import logging
import re
import traceback
from collections.abc import Callable
from typing import Any

from finora_server import crypto, events
from finora_server.contract.event import Paid, Person, Purchase, Shared, SharedEvent
from finora_server.limits import Rule, TooMany
from finora_server.money import Currency, NotAnAmount, parse_amount, plain
from finora_server.server import Server
from finora_server.telegram.client import Buttons, Telegram, TelegramAway
from finora_server.telegram.texts import language_of, say
from finora_server.text import key_of, new_id, one_line
from finora_server.web import ApiError

log = logging.getLogger(__name__)

NAME = 40
NOTE = 200
HISTORY = 15


class Bot:
    def __init__(self, server: Server, telegram: Telegram) -> None:
        self._server = server
        self._telegram = telegram
        self._news: asyncio.Queue[tuple[str, int]] = asyncio.Queue(1000)
        server.entry_added.append(self._note_news)

    async def run(self) -> None:
        """Asks Telegram for messages until cancelled."""
        async with asyncio.TaskGroup() as tasks:
            tasks.create_task(self._tell_news())
            tasks.create_task(self._listen())

    async def _listen(self) -> None:
        after, pause = 0, 1.0
        while True:
            try:
                if self._server.telegram_name is None:
                    self._server.telegram_name = await self._telegram.name()
                    log.info("The Telegram bot answers as @%s", self._server.telegram_name)
                for update in await self._telegram.updates(after):
                    after = max(after, update["update_id"] + 1)
                    if not self._server.mirror.superseded:
                        await self.handle(update)
                pause = 1.0
            except TelegramAway as error:
                log.warning("Telegram: %s", error)
                await asyncio.sleep(pause)
                pause = min(pause * 2, 300)

    async def handle(self, update: dict[str, Any]) -> None:
        """One message or button. A failure is written down without what was in it, and the bot goes on."""
        message = update.get("message") or (update.get("callback_query") or {}).get("message") or {}
        chat = message.get("chat") or {}
        sender = (update.get("callback_query") or update.get("message") or {}).get("from") or {}
        if chat.get("type") != "private" or not sender.get("id") or sender.get("is_bot"):
            return
        talk = Talk(self._server, self._telegram, sender["id"], language_of(sender.get("language_code")))
        try:
            query = update.get("callback_query")
            if query:
                await self._telegram.answer(query["id"])
            self._server.limits.hit(Rule("guest", 40, 60), str(sender["id"]))
            if query:
                await talk.pressed(str(query.get("data") or ""), message.get("message_id"))
            else:
                await talk.wrote(str(message.get("text") or ""))
        except TooMany:
            await talk.send(talk.say("Too fast. Wait a minute."))
        except TelegramAway as error:
            log.warning("Telegram: %s", error)
        except Exception as error:
            place = traceback.extract_tb(error.__traceback__)[-1]
            log.error("%s in %s:%s", type(error).__name__, place.name, place.lineno)
            await self._try_to_send(talk, talk.say("Something went wrong. Try again a little later."))

    async def _try_to_send(self, talk: Talk, text: str) -> None:
        try:
            await talk.send(text)
        except TelegramAway as error:
            log.warning("Telegram: %s", error)

    # What others added.

    def _note_news(self, event_id: str, seq: int) -> None:
        if not self._news.full():
            self._news.put_nowait((event_id, seq))

    async def _tell_news(self) -> None:
        while True:
            event_id, seq = await self._news.get()
            await self.tell(event_id, seq)

    async def tell(self, event_id: str, seq: int) -> None:
        """Every guest but the author hears about a new purchase or payment."""
        db = self._server.db
        event = events.read_event(self._server, event_id)
        entry = events.read_entry(self._server, event_id, seq)
        if event is None or entry is None:
            return
        author, added = entry
        if not isinstance(added, Purchase | Paid) or added.removed:
            return
        for row in db.all(
            "SELECT g.telegram_id, g.person_id, c.language FROM guest g JOIN telegram_chat c USING (telegram_id) WHERE g.event_id = ?",
            event_id,
        ):
            if author == f"guest:{row['person_id']}":
                continue
            talk = Talk(self._server, self._telegram, row["telegram_id"], row["language"])
            title = talk.say("“{event}”", event=one_line(event.about.name, NAME))
            await self._try_to_send(talk, f"{title}\n{talk.line(event, added)}")


class Talk:
    """One person's private chat."""

    def __init__(self, server: Server, telegram: Telegram, person: int, language: str) -> None:
        self._server, self._db, self._telegram = server, server.db, telegram
        self._id, self._language = person, language

    def say(self, text: str, **values: object) -> str:
        return say(self._language, text, **values)

    async def send(self, text: str, buttons: Buttons | None = None) -> None:
        await self._telegram.send(self._id, text, buttons)

    async def wrote(self, text: str) -> None:
        command, _, rest = text.strip().partition(" ")
        if command == "/start" and rest:
            return await self._invited(rest.strip())
        if command.startswith("/"):
            self._save_draft(None)
            return await self._menu()
        draft = self._draft() or {}
        match draft.get("step"):
            case "name":
                await self._join(draft["event"], None, text)
            case "purchase":
                await self._purchase_amount(draft, text)
            case "payment":
                await self._payment_amount(draft, text)
            case _:
                # "45.50 pizza" without pressing anything first.
                if self._current() and text.strip()[:1].isdigit():
                    await self._purchase_amount({"event": self._current()}, text)
                else:
                    await self._menu()

    async def pressed(self, data: str, message: int | None) -> None:
        action, _, value = data.partition(":")
        actions: dict[str, Callable[[], Any]] = {
            "menu": self._menu,
            "summary": self._summary,
            "balance": self._balance,
            "history": self._history,
            "events": self._events,
            "event": lambda: self._choose(value),
            "am": lambda: self._am(value),
            "new": self._new_person,
            "buy": self._ask_purchase,
            "who": lambda: self._toggle(value, message),
            "save": self._save_purchase,
            "pay": self._ask_payment,
            "to": lambda: self._payment_to(value),
            "wrong": self._mine,
            "drop": lambda: self._drop(value),
            "leave": self._ask_leave,
            "left": self._leave,
            "cancel": self._cancel,
        }
        await actions.get(action, self._menu)()

    # Coming in.

    async def _invited(self, code: str) -> None:
        invite = self._db.one(
            "SELECT i.* FROM guest_invite i JOIN event e ON e.id = i.event_id WHERE i.code = ? AND i.expires_at >= ? AND e.guest_key IS NOT NULL",
            crypto.fingerprint(code.encode()),
            self._server.now(),
        )
        event = events.read_event(self._server, invite["event_id"]) if invite else None
        if invite is None or event is None:
            return await self.send(self.say("This invitation doesn't work any more. Ask for a new one."))
        event_id, name = invite["event_id"], one_line(event.about.name, NAME)
        if mine := self._person_in(event_id):
            self._go_to(event_id)
            return await self._menu(self.say("You are in “{event}” already, as {name}.", event=name, name=event.name_of(mine)))
        taken = {r["person_id"] for r in self._db.all("SELECT person_id FROM guest WHERE event_id = ?", event_id)}
        free = [p for p in event.present if p.id not in taken and not p.user]
        if invite["person_id"]:
            free = [p for p in free if p.id == invite["person_id"]]
            if not free:
                return await self.send(self.say("This invitation doesn't work any more. Ask for a new one."))
        self._go_to(None)
        self._save_draft({"step": "who am I", "event": event_id, "code": code})
        buttons: Buttons = [[(one_line(p.name, NAME), f"am:{p.id}")] for p in free[:50]]
        if not invite["person_id"]:
            buttons.append([(self.say("Somebody else"), "new")])
        await self.send(self.say("You are invited to “{event}”. Who are you?", event=name), buttons)

    def _open_invitation(self) -> dict[str, Any] | None:
        """The invitation may have been withdrawn or used while they were thinking."""
        draft = self._draft() or {}
        good = draft.get("code") and self._db.one(
            "SELECT 1 FROM guest_invite WHERE code = ? AND event_id = ? AND expires_at >= ?",
            crypto.fingerprint(str(draft["code"]).encode()),
            draft["event"],
            self._server.now(),
        )
        return draft if good else None

    async def _am(self, person_id: str) -> None:
        if draft := self._open_invitation():
            await self._join(draft["event"], person_id, "")
        else:
            await self._menu()

    async def _new_person(self) -> None:
        if draft := self._open_invitation():
            self._save_draft(draft | {"step": "name"})
            await self.send(self.say("What is your name? Others in the event will see it."))
        else:
            await self._menu()

    async def _join(self, event_id: str, person_id: str | None, new_name: str) -> None:
        draft, event = self._open_invitation(), events.read_event(self._server, event_id)
        if draft is None or event is None:
            return await self.send(self.say("This invitation doesn't work any more. Ask for a new one."))
        code = crypto.fingerprint(str(draft["code"]).encode())
        only = self._db.value("SELECT person_id FROM guest_invite WHERE code = ?", code)
        if only and person_id != only:
            return await self._menu()
        if person_id is None:
            name = one_line(new_name, NAME)
            if not name:
                return await self.send(self.say("What is your name? Others in the event will see it."))
            if any(key_of(p.name) == key_of(name) for p in event.present):
                return await self.send(self.say("Somebody has this name already. Write another one."))
            person = Person(id=new_id(), name=name)
        else:
            found = event.people.get(person_id)
            if found is None or found.removed or found.user:
                return await self._menu()
            person = found
        with self._db.tx() as db:
            if not db.run("INSERT OR IGNORE INTO guest VALUES (?, ?, ?, ?)", event_id, self._id, person.id, self._server.now()):
                taken = True
            else:
                taken = False
                if only:
                    db.run("DELETE FROM guest_invite WHERE code = ?", code)
        if taken:
            return await self.wrote(f"/start {draft['code']}")
        if person_id is None:
            events.write_as_guest(self._server, event_id, person.id, person)
        self._save_draft(None)
        self._go_to(event_id)
        welcome = "Welcome, {name}! You are in “{event}” now. Everything you add here, the others see."
        await self._menu(self.say(welcome, name=person.name, event=one_line(event.about.name, NAME)))

    # Looking.

    async def _menu(self, before: str = "") -> None:
        event = self._event()
        if event is None:
            return await self._events()
        title = self.say(
            "“{event}” is settled. You can still look at it." if event.about.settled else "“{event}”",
            event=one_line(event.about.name, NAME),
        )
        writing: Buttons = (
            []
            if event.about.settled
            else [
                [(self.say("Add a purchase"), "buy")],
                [(self.say("I paid somebody back"), "pay")],
            ]
        )
        buttons: Buttons = [
            *writing,
            [(self.say("My balance"), "balance"), (self.say("Summary"), "summary")],
            [(self.say("History"), "history"), (self.say("Other events"), "events")],
        ]
        await self.send(before or title, buttons)

    async def _events(self) -> None:
        rows = self._db.all("SELECT event_id FROM guest WHERE telegram_id = ? ORDER BY joined_at DESC", self._id)
        buttons: Buttons = []
        for row in rows[:50]:
            if event := events.read_event(self._server, row["event_id"]):
                settled = f" ({self.say('settled')})" if event.about.settled else ""
                buttons.append([(f"{one_line(event.about.name, NAME)}{settled}", f"event:{row['event_id']}")])
        if buttons:
            return await self.send(self.say("Your events"), buttons)
        hello = "Hello! I keep track of what friends spend together. Ask the one who made the event for an invitation link."
        await self.send(self.say(hello))

    async def _choose(self, event_id: str) -> None:
        self._save_draft(None)
        if self._person_in(event_id):
            self._go_to(event_id)
        await self._menu()

    async def _summary(self) -> None:
        event = self._event()
        if event is None:
            return await self._menu()
        lines = [self.say("“{event}”", event=one_line(event.about.name, NAME))]
        totals: dict[str, int] = {}
        for p in event.purchases.values():
            if not p.removed:
                totals[p.currency] = totals.get(p.currency, 0) + p.minor
        if totals:
            lines.append(f"{self.say('Spent together')}: " + ", ".join(self._money(event, m, c) for c, m in totals.items()))
        payments = [(c, p) for c, some in event.to_be_even().items() for p in some]
        if payments:
            lines += ["", f"{self.say('To be even')}:"]
            lines += [
                f"{event.name_of(p.payer)} → {event.name_of(p.receiver)}: {self._money(event, p.minor, c)}" for c, p in payments
            ]
        else:
            lines.append(self.say("Everybody is even.") if totals else self.say("Nothing is spent yet."))
        await self.send("\n".join(lines), self._back())

    async def _balance(self) -> None:
        event, me = self._event(), self._me()
        if event is None or me is None:
            return await self._menu()
        lines: list[str] = []
        for currency in event.balances():
            bought = [p for p in event.purchases.values() if not p.removed and p.currency == currency]
            paid = sum(p.minor for p in bought if p.payer == me)
            had = sum(event.shares(p).get(me, 0) for p in bought)
            if paid or had:
                lines.append(
                    self.say(
                        "You paid {paid} and had {had}.",
                        paid=self._money(event, paid, currency),
                        had=self._money(event, had, currency),
                    )
                )
        before = len(lines)
        for currency, payments in event.to_be_even().items():
            for p in payments:
                amount = self._money(event, p.minor, currency)
                if p.receiver == me:
                    lines.append(self.say("You get {amount} from {name}", amount=amount, name=event.name_of(p.payer)))
                elif p.payer == me:
                    lines.append(self.say("You give {amount} to {name}", amount=amount, name=event.name_of(p.receiver)))
        if len(lines) == before:
            lines.append(self.say("You are even with everybody."))
        await self.send("\n".join(lines), self._back())

    async def _history(self) -> None:
        event = self._event()
        if event is None:
            return await self._menu()
        entries = self._entries(event)[:HISTORY]
        text = "\n".join(self.line(event, e) for e in entries) or self.say("Nothing is spent yet.")
        more: Buttons = (
            [[(self.say("Delete my last ones"), "wrong")]]
            if any(self._is_mine(event, e) for e in entries) and not event.about.settled
            else []
        )
        await self.send(text, [*more, [(self.say("Leave the event"), "leave")], *self._back()])

    def line(self, event: SharedEvent, entry: Purchase | Paid) -> str:
        amount = self._money(event, entry.minor, entry.currency)
        if isinstance(entry, Paid):
            return self.say(
                "{payer} gave {receiver} {amount}",
                payer=event.name_of(entry.payer),
                receiver=event.name_of(entry.receiver),
                amount=amount,
            )
        text = self.say("{payer} paid {amount}", payer=event.name_of(entry.payer), amount=amount)
        return f"{text} · {one_line(entry.note, 80)}" if entry.note else text

    # Adding a purchase.

    async def _ask_purchase(self) -> None:
        if self._may_write():
            self._save_draft({"step": "purchase", "event": self._current()})
            await self.send(
                self.say("How much did you pay, and for what? Such as: 45.50 pizza"), [[(self.say("Cancel"), "cancel")]]
            )
        else:
            await self._menu()

    async def _purchase_amount(self, draft: dict[str, Any], text: str) -> None:
        event = events.read_event(self._server, draft["event"])
        if event is None or not self._may_write():
            return await self._menu()
        read = await self._read_amount(event, text, "I don't understand the amount. Write it like this: 45.50 pizza")
        if read is None:
            return
        minor, currency, note = read
        everybody = [p.id for p in event.present]
        draft = {"step": "who", "event": draft["event"], "minor": minor, "currency": currency, "note": note, "who": everybody}
        self._save_draft(draft)
        await self.send(self._who_text(event, draft), self._who_buttons(event, draft))

    def _who_text(self, event: SharedEvent, draft: dict[str, Any]) -> str:
        note = f" · {draft['note']}" if draft["note"] else ""
        amount = self._money(event, draft["minor"], draft["currency"])
        return self.say("{amount}{note}\nWho shares it? Everybody pays the same.", amount=amount, note=note)

    def _who_buttons(self, event: SharedEvent, draft: dict[str, Any]) -> Buttons:
        people = [(f"{'☑' if p.id in draft['who'] else '☐'} {one_line(p.name, 25)}", f"who:{p.id}") for p in event.present[:60]]
        rows = [people[i : i + 2] for i in range(0, len(people), 2)]
        return [*rows, [(self.say("Save"), "save"), (self.say("Cancel"), "cancel")]]

    async def _toggle(self, person_id: str, message: int | None) -> None:
        draft, event = self._draft() or {}, self._event()
        if draft.get("step") != "who" or event is None or person_id not in event.people or message is None:
            return await self._menu()
        chosen = [w for w in draft["who"] if w != person_id]
        draft["who"] = chosen if len(chosen) < len(draft["who"]) else [*chosen, person_id]
        self._save_draft(draft)
        await self._telegram.edit(self._id, message, self._who_text(event, draft), self._who_buttons(event, draft))

    async def _save_purchase(self) -> None:
        draft, me, event = self._draft() or {}, self._me(), self._event()
        if draft.get("step") != "who" or me is None or event is None or not self._may_write():
            return await self._menu()
        who = [p.id for p in event.present if p.id in draft["who"]]
        if not who:
            return await self.send(self.say("Choose at least one person."))
        entry = Purchase(
            id=new_id(),
            payer=me,
            minor=draft["minor"],
            currency=draft["currency"],
            at=self._server.now() * 1000,
            note=draft["note"],
            # Named, also when it is everybody: somebody who joins later didn't eat this pizza.
            parts=[Shared(people=dict.fromkeys(who, 1.0))],
        )
        if await self._write(draft["event"], entry):
            note = f" · {entry.note}" if entry.note else ""
            await self._menu(self.say("Saved: {amount}{note}", amount=self._money(event, entry.minor, entry.currency), note=note))

    # Paying back.

    async def _ask_payment(self) -> None:
        event, me = self._event(), self._me()
        if event is None or not self._may_write():
            return await self._menu()
        self._save_draft({"step": "to", "event": self._current()})
        others = [[(one_line(p.name, NAME), f"to:{p.id}")] for p in event.present if p.id != me]
        await self.send(self.say("Whom did you pay back?"), [*others[:60], [(self.say("Cancel"), "cancel")]])

    async def _payment_to(self, person_id: str) -> None:
        draft, event = self._draft() or {}, self._event()
        if draft.get("step") != "to" or event is None or person_id not in event.people or person_id == self._me():
            return await self._menu()
        self._save_draft(draft | {"step": "payment", "to": person_id})
        await self.send(
            self.say("How much did you give {name}? Such as: 45.50", name=event.name_of(person_id)),
            [[(self.say("Cancel"), "cancel")]],
        )

    async def _payment_amount(self, draft: dict[str, Any], text: str) -> None:
        event, me = events.read_event(self._server, draft["event"]), self._me()
        if event is None or me is None or not self._may_write():
            return await self._menu()
        read = await self._read_amount(event, text, "I don't understand the amount. Write it like this: 45.50 pizza")
        if read is None:
            return
        minor, currency, _ = read
        entry = Paid(id=new_id(), payer=me, receiver=draft["to"], minor=minor, currency=currency, at=self._server.now() * 1000)
        if await self._write(draft["event"], entry):
            name = event.name_of(draft["to"])
            await self._menu(self.say("Saved: you gave {name} {amount}", name=name, amount=self._money(event, minor, currency)))

    # Taking back.

    async def _mine(self) -> None:
        event = self._event()
        mine = [e for e in self._entries(event) if self._is_mine(event, e)][:10] if event else []
        if event is None or not mine:
            return await self.send(self.say("You have added nothing yet."), self._back())
        await self.send(
            self.say("Which one is wrong?"), [*([(self.line(event, e), f"drop:{e.id}")] for e in mine), *self._back()]
        )

    async def _drop(self, entry_id: str) -> None:
        event, current = self._event(), self._current()
        entry = (event.purchases.get(entry_id) or event.payments.get(entry_id)) if event else None
        if (
            event is None
            or current is None
            or entry is None
            or entry.removed
            or not self._is_mine(event, entry)
            or not self._may_write()
        ):
            return await self._menu()
        if await self._write(current, entry.model_copy(update={"removed": True})):
            await self._menu(self.say("Deleted: {what}", what=self.line(event, entry)))

    async def _ask_leave(self) -> None:
        if event := self._event():
            text = self.say(
                "You will not see “{event}” any more. What you added stays. Leave?", event=one_line(event.about.name, NAME)
            )
            await self.send(text, [[(self.say("Yes, leave"), "left")], *self._back()])
        else:
            await self._menu()

    async def _leave(self) -> None:
        event, current = self._event(), self._current()
        with self._db.tx() as db:
            db.run("DELETE FROM guest WHERE event_id = ? AND telegram_id = ?", current, self._id)
        self._go_to(None)
        self._save_draft(None)
        if event:
            await self.send(self.say("You have left “{event}”.", event=one_line(event.about.name, NAME)))
        await self._events()

    async def _cancel(self) -> None:
        self._save_draft(None)
        await self._menu(self.say("Cancelled."))

    # Shared parts.

    def _back(self) -> Buttons:
        return [[(self.say("Menu"), "menu")]]

    async def _read_amount(self, event: SharedEvent, text: str, problem: str) -> tuple[int, str, str] | None:
        """ "45.50 pizza", "45.50 EUR pizza" or "45,50€ pizza"."""
        found = re.fullmatch(r"\s*(\d[\d.,]*)\s*([^\s\d]\S*)?\s*(.*)", text, re.DOTALL)
        if not found:
            await self.send(self.say(problem))
            return None
        number, word, rest = found[1].rstrip(".,"), found[2] or "", found[3]
        known = event.about.currencies or {event.about.currency or "EUR": 2}
        code = next((c for c in known if c.casefold() == word.casefold()), None) or _SYMBOLS.get(word.casefold())
        if not code and re.fullmatch(r"[A-Z]{3}", word):
            code = word
        if code and code not in known:
            await self.send(
                self.say("This event has no currency {currency}. There are: {known}", currency=code, known=", ".join(known))
            )
            return None
        currency = code or event.about.currency or next(iter(known))
        note = rest if code else f"{word} {rest}"
        try:
            return parse_amount(number, Currency(currency, known.get(currency, 2))), currency, one_line(note, NOTE)
        except NotAnAmount:
            await self.send(self.say(problem))
            return None

    async def _write(self, event_id: str, entry: Purchase | Paid) -> bool:
        me = self._person_in(event_id)
        if me is None:
            await self._menu()
            return False
        try:
            self._server.limits.hit(Rule("guest-entry", 100, 86400), str(self._id))
            events.write_as_guest(self._server, event_id, me, entry)
        except TooMany, ApiError:
            await self.send(self.say("Something went wrong. Try again a little later."))
            return False
        self._save_draft(None)
        return True

    def _entries(self, event: SharedEvent) -> list[Purchase | Paid]:
        """The newest first."""
        everything = [e for e in (*event.purchases.values(), *event.payments.values()) if not e.removed]
        return sorted(everything, key=lambda e: e.at, reverse=True)

    def _is_mine(self, event: SharedEvent, entry: Purchase | Paid) -> bool:
        return event.authors.get(entry.id) == f"guest:{self._me()}"

    def _money(self, event: SharedEvent, minor: int, code: str) -> str:
        return f"{plain(minor, Currency(code, event.about.currencies.get(code, 2)))} {code}"

    def _person_in(self, event_id: str) -> str | None:
        return self._db.value("SELECT person_id FROM guest WHERE event_id = ? AND telegram_id = ?", event_id, self._id)

    def _current(self) -> str | None:
        """The event the buttons are about: the chosen one, or the only one."""
        chosen = self._db.value(
            "SELECT c.event_id FROM telegram_chat c JOIN guest g ON g.event_id = c.event_id AND g.telegram_id = c.telegram_id "
            "WHERE c.telegram_id = ?",
            self._id,
        )
        if chosen:
            return chosen
        rows = self._db.all("SELECT event_id FROM guest WHERE telegram_id = ? LIMIT 2", self._id)
        return rows[0]["event_id"] if len(rows) == 1 else None

    def _me(self) -> str | None:
        current = self._current()
        return self._person_in(current) if current else None

    def _event(self) -> SharedEvent | None:
        current = self._current()
        return events.read_event(self._server, current) if current else None

    def _may_write(self) -> bool:
        event = self._event()
        return event is not None and not event.about.settled

    def _go_to(self, event_id: str | None) -> None:
        with self._db.tx() as db:
            db.run(
                "INSERT INTO telegram_chat (telegram_id, event_id, language) VALUES (?, ?, ?) "
                "ON CONFLICT DO UPDATE SET event_id = excluded.event_id, language = excluded.language",
                self._id,
                event_id,
                self._language,
            )

    def _draft(self) -> dict[str, Any] | None:
        """What this person is in the middle of. Survives a restart, encrypted like everything readable."""
        sealed = self._db.value("SELECT draft FROM telegram_chat WHERE telegram_id = ?", self._id)
        if not sealed:
            return None
        try:
            return json.loads(crypto.unseal(self._server.settings.key, sealed, self._draft_context))
        except crypto.Unsealable:
            return None

    def _save_draft(self, draft: dict[str, Any] | None) -> None:
        sealed = crypto.seal(self._server.settings.key, json.dumps(draft).encode(), self._draft_context) if draft else None
        with self._db.tx(quiet=True) as db:
            db.run(
                "INSERT INTO telegram_chat (telegram_id, language, draft) VALUES (?, ?, ?) ON CONFLICT DO UPDATE SET draft = excluded.draft",
                self._id,
                self._language,
                sealed,
            )

    @property
    def _draft_context(self) -> str:
        return f"server/telegram/{self._id}"


_SYMBOLS = {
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
