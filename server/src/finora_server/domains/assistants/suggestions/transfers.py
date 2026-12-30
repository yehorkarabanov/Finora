"""Transfers, new or changed; also with people: lent and paid back."""

import re
from dataclasses import dataclass

from finora_server.contract.extract import Event
from finora_server.contract.suggestion import Ref, TransferData
from finora_server.domains.assistants.records import render
from finora_server.domains.assistants.records.book import Book, UnclearError, is_me
from finora_server.domains.assistants.suggestions.drafting import (
    Changes,
    Common,
    Draft,
    change_common,
    changed,
    clean_name,
    existing,
    key,
    named_currency,
    note_and_tags,
    read_amount,
    ref,
    shown,
    what_it_is,
)
from finora_server.domains.common.money import Currency
from finora_server.domains.common.text import one_line


@dataclass(frozen=True, slots=True, kw_only=True)
class Given(Common):
    source: str
    to: str
    received: str
    event: str


def transfer(book: Book, given: Given) -> Draft:
    return _changed(book, given) if given.id.strip() else _new(book, given)


def _changed(book: Book, given: Given) -> Draft:
    before = existing(book, given.id, ("transfer",))
    if given.source.strip() or given.to.strip():
        raise UnclearError("The accounts of a transfer can't be changed. Delete it and add a new one")
    sent, got = book.accounts.get(before.account), book.accounts.get(before.to or 0)
    if sent is None or got is None:
        raise UnclearError("One of its accounts is gone")
    change = Changes(TransferData)
    if given.amount.strip():
        minor = read_amount(book, given.amount, book.currency_of(sent), sent.name)
        change.set("minor", minor, f"amount {book.money(before.minor, sent.currency)} → {book.money(minor, sent.currency)}")
        if sent.currency != got.currency and not given.received.strip():
            raise UnclearError(f"Give `received` in {got.currency} too")
    if given.received.strip():
        minor = read_amount(book, given.received, book.currency_of(got), got.name)
        change.set("received", minor, f"received {book.money(minor, got.currency)}")
    change_common(book, change, before, given)
    if given.event.strip():
        event = _settled(book, given.event, sent.id, got.id)
        if event.id != before.event:
            change.set("event", ref(event), f"event {one_line(event.name, 40)}")
    return changed(change, "transfer", before, name=what_it_is(book, before), line=render.transaction_line(book, before))


@dataclass(frozen=True, slots=True)
class _Side:
    """One end of a transfer."""

    who: Ref
    currency: Currency
    minor: int


def _new(book: Book, given: Given) -> Draft:
    source, to = _sides(book, given)
    at = book.read_moment(given.date)
    fields: dict[str, object] = {"at": at, "source": source.who, "to": to.who, "minor": source.minor}
    money = book.money(source.minor, source.currency.code)
    arrives = ""
    if source.currency != to.currency:
        fields["received"] = to.minor
        arrives = f" → {book.money(to.minor, to.currency.code)}"
    if given.category.strip():
        fields["category"] = ref(book.category(given.category, "transfer"))
    event = _settled(book, given.event, source.who.id, to.who.id) if given.event.strip() else None
    if event:
        fields["event"] = ref(event)
    route = f"{shown(source.who)} → {shown(to.who)}"
    head = render.joined(
        f"transfer {money}{arrives}",
        route,
        f"{book.moment(at):%Y-%m-%d %H:%M}",
        render.quoted(given.note or ""),
        f"event {one_line(event.name, 40)}" if event else "",
    )
    after = [_debt_after(book, source, -source.minor), _debt_after(book, to, to.minor)]
    if all(after):
        after.append(
            "Between two people it moves a debt to the user. What they gave each other is not recorded: then delete this"
        )
    draft = Draft(
        "add",
        f"{route} {money}",
        TransferData.model_validate(fields | note_and_tags(book, given)),
        preview=[head, *filter(None, after)],
    )
    recorded, _ = book.similar(source.currency.code, source.minor, at, "transfer")
    draft.similar = [t.id for t in recorded]
    draft.similar_lines = [render.transaction_line(book, t) for t in recorded[:3]]
    return draft


def _settled(book: Book, name: str, *sides: int | None) -> Event:
    """The event that money between me and somebody in it pays back for."""
    event = book.event(name)
    people = {person.account for person in event.people if person.account is not None}
    own = {account.id for account in book.own_accounts}
    if len(people.intersection(sides)) != 1 or not own.intersection(sides):
        names = ", ".join(one_line(p.name, 40) for p in event.people if p.account in people) or "nobody yet"
        raise UnclearError(f"In an event money goes between an account of the user and somebody with a debt in it: {names}")
    return event


def _sides(book: Book, given: Given) -> tuple[_Side, _Side]:
    if not (given.amount.strip() and given.source.strip() and given.to.strip()):
        raise UnclearError("Give `amount`, `source` and `to`. What a person gives back comes from that person")
    if is_me(given.source) or is_me(given.to):
        raise UnclearError("Give the user's account instead of the user")
    named = named_currency(book, given.amount)
    source, sent_in = _find(book, given.source, named)
    to, got_in = _find(book, given.to, sent_in)
    if key(source) == key(to):
        raise UnclearError("`source` and `to` are the same")
    # Somebody new has a debt in the currency of the other side.
    sent_in = sent_in or got_in or named or book.currency(book.records.currency)
    got_in = got_in or sent_in
    for side, currency in ((source, sent_in), (to, got_in)):
        if side.new is not None:
            side.currency = currency.code
    minor = read_amount(book, given.amount, sent_in, source.name or source.new or "")
    if sent_in == got_in:
        return _Side(source, sent_in, minor), _Side(to, got_in, minor)
    if not given.received.strip():
        raise UnclearError(f"The money goes from {sent_in.code} to {got_in.code}. Ask how much arrived and give `received`")
    received = read_amount(book, given.received, got_in, to.name or to.new or "")
    return _Side(source, sent_in, minor), _Side(to, got_in, received)


def _find(book: Book, text: str, currency: Currency | None) -> tuple[Ref, Currency | None]:
    code = currency.code if currency else None
    if found := re.fullmatch(r"\s*new\s+(.+)", text, re.IGNORECASE):
        if person := book.person(found[1], code or ""):
            return ref(person), book.currency_of(person)
        return Ref(new=clean_name(found[1])), None
    try:
        account = book.account(text, currency=code)
    except UnclearError as error:
        raise UnclearError(f'{error}. If this is a new person, write "new {one_line(text, 40)}"') from None
    return ref(account), book.currency_of(account)


def _debt_after(book: Book, side: _Side, change: int) -> str:
    """What the transfer does to a debt, for a check that nobody has mixed up who owes whom."""
    account = book.accounts.get(side.who.id or 0)
    if account is not None and account.type != "debt":
        return ""
    after = (account.balance if account else 0) + change
    name = shown(side.who)
    if after == 0:
        return f"After it {name} and the user are even"
    owes = f"{name} owes the user" if after > 0 else f"the user owes {name}"
    return f"After it {owes} {book.money(abs(after), side.currency.code)}"
