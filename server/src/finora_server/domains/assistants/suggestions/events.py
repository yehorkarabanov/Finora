"""Shared events: what others paid, and who had what."""

import re
from collections.abc import Mapping
from dataclasses import dataclass
from decimal import Decimal

from finora_server.contract.extract import Event, EventShare, Person, Purchase
from finora_server.contract.suggestion import EventData, EventPortion, PurchaseData
from finora_server.domains.assistants.records import render
from finora_server.domains.assistants.records.book import ME, Book, Id, UnclearError, is_me
from finora_server.domains.assistants.suggestions.drafting import (
    NOTE,
    Draft,
    NewPurchase,
    clean_name,
    named_currency,
    read_amount,
    read_parts,
    ref,
    rule_of,
    share_out,
    target_of,
)
from finora_server.domains.common.money import plain
from finora_server.domains.common.text import key_of, one_line
from finora_server.domains.events.bill import Part, divide, is_equal


@dataclass(frozen=True, slots=True, kw_only=True)
class Given:
    name: str
    create: bool
    rename: str
    people: list[str]
    remove: list[str]
    purchases: list[NewPurchase]
    to_debts: bool | None
    fewest_transfers: bool | None


def event(book: Book, given: Given) -> Draft:
    """What others paid, and who had what of anything in it."""
    if given.create and any(key_of(e.name) == key_of(given.name) for e in book.records.events):
        raise UnclearError("There is an event with this name already. Leave out `create`, or choose another name")
    found = None if given.create else book.event(given.name)
    people = _People(found, given.people)
    fields: dict[str, object] = {}
    lines = [f"e{found.id} {render.quoted(found.name)}" if found else f"new event {render.quoted(given.name)}"]
    if found is None:
        fields["name"] = clean_name(given.name)
    elif given.rename.strip():
        fields["name"] = clean_name(given.rename)
        lines.append(f"new name {render.quoted(given.rename)}")
    if people.added:
        fields["add_people"] = people.added
        lines.append(f"add {', '.join(people.added)}")
    if given.remove:
        fields["remove_people"] = leaving = [_leaving(found, people.find(name)) for name in given.remove]
        lines.append(f"remove {', '.join(leaving)}")
    known = {p.id: p for p in found.purchases} if found else {}
    drafts = [_purchase(book, purchase, known, people) for purchase in given.purchases]
    if drafts:
        fields["purchases"] = [data for data, _ in drafts]
        lines += [line for _, line in drafts]
    _settle(given, found, [data for data, _ in drafts], fields, lines)
    if not fields:
        raise UnclearError("Nothing would change")
    if drafts or given.to_debts is True:
        lines += (
            f"After it, {line[0].lower()}{line[1:]}" for line in render.to_be_even(book, _after(given, found, people, drafts))
        )
    title = f"{one_line(found.name, 60) if found else clean_name(given.name)}: {_what_is_new(given, people, known)}"
    data = EventData.model_validate(fields)
    if found is None:
        return Draft("add", title, data, preview=lines)
    return Draft("change", title, data, target_of("event", found), lines)


def _what_is_new(given: Given, people: _People, known: Mapping[int, Purchase]) -> str:
    news = ["new event"] if given.create else ["new name"] if given.rename.strip() else []
    if people.added:
        news.append(f"{len(people.added)} people")
    if len(given.purchases) == 1:
        only = given.purchases[0]
        number = Id.read(only.id)
        before = known.get(number.number) if number else None
        news.append(one_line(only.note or (before.note if before else ""), 60) or "purchase")
    elif given.purchases:
        news.append(f"{len(given.purchases)} purchases")
    if given.remove:
        news.append(f"without {', '.join(one_line(name, 40) for name in given.remove)}")
    if given.to_debts is not None:
        news.append("split into debts" if given.to_debts else "out of the debts")
    if given.fewest_transfers is not None:
        news.append("fewest payments" if given.fewest_transfers else "payments one by one")
    return ", ".join(news)


def _leaving(event: Event | None, name: str) -> str:
    """Only who has nothing to do with any purchase can go: the app keeps the others."""
    if name == ME:
        raise UnclearError("The user can't leave their own event")
    ids = {p.id for p in event.people if p.name == name} if event else set()
    if event and any(p.payer in ids or any(s.person in ids for s in p.shares) for p in event.purchases):
        raise UnclearError(
            f"{one_line(name, 40)} paid for something in the event or had a part of it. Change these purchases first"
        )
    return name


def _settle(given: Given, event: Event | None, changes: list[PurchaseData], fields: dict[str, object], lines: list[str]) -> None:
    if given.to_debts is not None:
        fields["in_debts"] = given.to_debts
        lines.append(_into_debts(event, changes) if given.to_debts else _out_of_debts(event))
    if given.fewest_transfers is not None and given.fewest_transfers != (event is not None and event.fewest_transfers):
        fields["fewest_transfers"] = given.fewest_transfers
        lines.append("as few payments as possible" if given.fewest_transfers else "everybody pays back whom they owe")


def _after(given: Given, event: Event | None, people: _People, drafts: list[tuple[PurchaseData, str]]) -> Event:
    """The event as it will be, for the sums. What is new has numbers below zero."""
    ids: dict[str, int | None] = {ME: None} | {name: number for number, name in people.everybody().items()}
    purchases = {p.id: p for p in event.purchases} if event else {}
    for number, (data, _) in enumerate(drafts, 1):
        fields = data.model_dump(include={"minor", "currency", "at"}, exclude_none=True)
        if data.payer is not None:
            fields["payer"] = ids[data.payer]
        if data.portions is not None:
            fields["shares"] = [EventShare(person=ids[p.person or ME], minor=p.preview) for p in data.portions]
        if data.id is None:
            purchases[-number] = Purchase.model_validate({"id": -number} | fields)
        else:
            purchases[data.id] = purchases[data.id].model_copy(update=fields)
    if given.to_debts is True:
        everybody = dict.fromkeys(ids.values(), Decimal(1))
        for p in purchases.values():
            if not p.shares:
                equal = divide(p.minor, [Part(None, everybody)], p.payer)
                purchases[p.id] = p.model_copy(update={"shares": [EventShare(person=who, minor=m) for who, m in equal.items()]})
    accounts = {p.id: p.account for p in event.people} if event else {}
    fewest = given.fewest_transfers
    return Event(
        id=event.id if event else 0,
        name="",
        people=[Person(id=number, name=name, account=accounts.get(number)) for number, name in people.everybody().items()],
        purchases=list(purchases.values()),
        fewest_transfers=(event is not None and event.fewest_transfers) if fewest is None else fewest,
    )


def _into_debts(event: Event | None, changes: list[PurchaseData]) -> str:
    """What the app does with "Split": also what nobody said anything about, equally among everybody."""
    changed = {c.id: c for c in changes}
    equally: list[str] = []
    bare: list[str] = []

    def look(name: str, *, category: bool, sharing: set[int | str | None], mine: bool) -> None:
        if not sharing:
            equally.append(name)
        # My part of somebody else's purchase becomes an expense, and those have a category.
        if not (mine or category) and (not sharing or None in sharing):
            bare.append(name)

    waiting = [p for p in event.purchases if not p.split] if event else []
    for p in waiting:
        new = changed.get(p.id) or PurchaseData()
        said = {s.person for s in new.portions or []} or {s.person for s in p.shares}
        look(f"p{p.id}", category=(p.category or new.category) is not None, sharing={*said}, mine=p.payer is None)
    added = [c for c in changes if c.id is None]
    for c in added:
        name = render.quoted(c.note or "") or "the new one"
        look(name, category=c.category is not None, sharing={s.person for s in c.portions or []}, mine=False)
    if not waiting and not added:
        raise UnclearError("Every purchase is in the debts already")
    if bare:
        raise UnclearError(f"The user's part becomes an expense, so give a `category` in `purchases` to {', '.join(bare)}")
    text = f"{len(waiting) + len(added)} purchases are split into debts"
    return text + (f"; equally among everybody: {', '.join(equally)}" if equally else "")


def _out_of_debts(event: Event | None) -> str:
    split = [p for p in event.purchases if p.split] if event else []
    if not split:
        raise UnclearError("None of its purchases is in the debts")
    return f"{len(split)} purchases are taken back out of the debts; who had what stays"


class _People:
    """Everybody of an event but me, with those who are to be added."""

    def __init__(self, event: Event | None, names: list[str]) -> None:
        self._by_id = {p.id: p.name for p in event.people} if event else {}
        self._by_key = {key_of(name): name for name in self._by_id.values()}
        added = {key_of(name): clean_name(name) for name in names if not is_me(name) and key_of(name) not in self._by_key}
        self.added = list(added.values())
        self._by_key |= added

    def everybody(self) -> dict[int, str]:
        """By number. Those who are to be added have none yet, so theirs are below zero."""
        return self._by_id | {-number: name for number, name in enumerate(self.added, 1)}

    def find(self, text: str) -> str:
        """The name as it is in the event, or [ME]."""
        if is_me(text):
            return ME
        wanted = key_of(text)
        if wanted in self._by_key:
            return self._by_key[wanted]
        words = re.compile(rf"(?<!\w){re.escape(wanted)}(?!\w)")
        close = [name for known, name in self._by_key.items() if wanted and words.search(known)]
        if len(close) == 1:
            return close[0]
        names = ", ".join(["Me", *(one_line(n, 40) for n in self._by_key.values())])
        raise UnclearError(f'"{one_line(text, 40)}" is not in the event. There are: {names}. Add somebody with `people`')

    def name_of(self, person_id: int | None) -> str:
        return ME if person_id is None else self._by_id.get(person_id, "")


def _purchase(book: Book, given: NewPurchase, known: Mapping[int, Purchase], people: _People) -> tuple[PurchaseData, str]:
    """The purchase, and a line that says it."""
    before = _known_purchase(given, known) if given.id.strip() else None
    if before is None:
        _check_new(given)
    fields: dict[str, object] = {"id": before.id, "rev": before.rev} if before else {}
    currency = named_currency(book, given.amount) or book.currency(before.currency if before else book.records.currency)
    minor = before.minor if before else 0
    if given.amount.strip():
        minor = read_amount(book, given.amount, currency, "The event")
        fields |= {"minor": minor, "currency": currency.code}
    payer = people.find(given.payer) if given.payer.strip() else ""
    if payer == ME:
        raise UnclearError("The user's own purchases are expenses: save_transaction with `event`")
    if payer:
        fields["payer"] = payer
    if given.date.strip() or before is None:
        fields["at"] = book.read_moment(given.date)
    if given.note is not None:
        fields["note"] = one_line(given.note, NOTE)
    if given.category.strip():
        fields["category"] = ref(book.category(given.category, "expense"))
    line = render.joined(
        f"p{before.id} {render.quoted(before.note)}" if before else "purchase",
        f"{payer} paid" if payer else "",
        book.money(minor, currency.code),
        render.quoted(given.note or ""),
    )
    if split := given.split or []:
        parts, what = read_parts(book, split, currency, people.find)
        equal = is_equal(parts)
        shares = share_out(minor, parts, payer or people.name_of(before.payer if before else None), currency)
        fields["portions"] = [
            EventPortion(
                person=None if who == ME else who, rule=rule_of(share, equal=equal), what=what.get(who, []), preview=share
            )
            for who, share in shares.items()
        ]
        line += ": " + ", ".join(f"{'Me' if who == ME else who} {plain(share, currency)}" for who, share in shares.items())
    return PurchaseData.model_validate(fields), line


def _known_purchase(given: NewPurchase, known: Mapping[int, Purchase]) -> Purchase:
    number = Id.read(given.id)
    before = known.get(number.number) if number and number.kind == "p" else None
    if before is None:
        raise UnclearError(f'The event has no purchase "{one_line(given.id, 20)}". Look with find(id=…)')
    if before.payer is None and any((given.amount, given.payer, given.note is not None, given.date, given.category)):
        raise UnclearError(
            f"p{before.id} is the user's own expense t{before.transaction}: change it with save_transaction. Here only its split"
        )
    return before


def _check_new(given: NewPurchase) -> None:
    if not given.payer.strip() or is_me(given.payer):
        raise UnclearError("Give the `payer`. What the user paid is an expense: save_transaction with `event`")
    if not given.amount.strip():
        raise UnclearError("Give the `amount` of every purchase")
