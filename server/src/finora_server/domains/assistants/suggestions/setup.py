"""Accounts, debts, categories, tags and what repeats; and deleting anything."""

import re
from collections.abc import Callable, Mapping
from dataclasses import dataclass
from typing import Literal

from finora_server.contract.extract import Account
from finora_server.contract.suggestion import AccountData, CategoryData, Record, ScheduleData, TagData
from finora_server.domains.assistants.records import render
from finora_server.domains.assistants.records.book import Book, Id, UnclearError
from finora_server.domains.assistants.suggestions.drafting import (
    Changes,
    Draft,
    Numbered,
    changed,
    clean_name,
    gone,
    read_amount,
    ref,
    tag_refs,
    target_of,
    what_it_is,
)
from finora_server.domains.common.money import Currency, plain
from finora_server.domains.common.text import key_of, one_line

type Kind = Literal["expense", "income"]
type What = Literal["account", "debt", "category", "tag", "recurring"]

LETTERS: Mapping[What, str] = {"account": "a", "debt": "a", "category": "c", "tag": "g", "recurring": "r"}
TYPES = ("bank", "cash", "savings", "investment", "debt", "other")


@dataclass(frozen=True, slots=True, kw_only=True)
class Given:
    """What Claude said. An empty text and None are "not said", but an empty parent is the top level."""

    what: What
    id: str
    name: str
    currency: str
    account_type: str
    balance: str
    archived: bool | None
    kind: Literal["expense", "income", "transfer"] | None
    parent: str | None
    amount: str
    account: str
    category: str
    every: str
    start: str
    end: str
    active: bool | None
    skip_next: bool
    tags: list[str] | None


def setup(book: Book, given: Given) -> Draft:
    number = _number(given)
    if number is None and not given.name.strip():
        raise UnclearError("Give a `name`")
    match given.what:
        case "account" | "debt":
            return _new_account(book, given) if number is None else _changed_account(book, given, number)
        case "category":
            return _new_category(book, given) if number is None else _changed_category(book, given, number)
        case "tag":
            return _tag(book, given.name, number)
        case "recurring":
            return _schedule(book, given, number)


def _number(given: Given) -> int | None:
    if not given.id.strip():
        return None
    letter = LETTERS[given.what]
    record = Id.read(given.id)
    if record is None or record.kind != letter:
        kind = "an account" if letter == "a" else f"a {given.what}"
        raise UnclearError(f'"{one_line(given.id, 20)}" is not the id of {kind}, those look like {letter}12')
    return record.number


def _new_account(book: Book, given: Given) -> Draft:
    currency = book.currency(given.currency or book.records.currency)
    kind = "debt" if given.what == "debt" else (given.account_type.strip().lower() or "bank")
    if kind not in TYPES:
        raise UnclearError("`account_type` is bank, cash, savings, investment or other")
    if any(key_of(a.name) == key_of(given.name) and a.currency == currency.code for a in book.records.accounts):
        raise UnclearError(f'There is "{one_line(given.name, 40)}" in {currency.code} already')
    fields: dict[str, object] = {"name": clean_name(given.name), "type": kind, "currency": currency.code}
    text = f"{kind} {render.quoted(given.name)} {currency.code}"
    if given.balance.strip():
        fields["opening"] = opening = _opening(book, given.balance, currency, given.name)
        text += f", starts with {book.money(opening, currency.code)}"
    return Draft("add", text.capitalize(), AccountData.model_validate(fields), preview=[f"new {text}"])


def _opening(book: Book, text: str, currency: Currency, name: str) -> int:
    minor = read_amount(book, text.strip().removeprefix("-"), currency, name)
    return -minor if text.strip().startswith("-") else minor


def _changed_account(book: Book, given: Given, number: int) -> Draft:
    before = book.accounts.get(number) or gone(f"a{number}")
    if given.currency:
        raise UnclearError("An account keeps its currency. Ask the user to change it in the app")
    change = Changes(AccountData)
    _rename(change, before.name, given.name)
    if kind := given.account_type.strip().lower():
        if before.type == "debt" or kind == "debt" or kind not in TYPES:
            raise UnclearError("`account_type` is bank, cash, savings, investment or other, and a debt stays a debt")
        if kind != before.type:
            change.set("type", kind, f"type {before.type} → {kind}")
    if given.balance.strip():
        opening = _opening(book, given.balance, book.currency_of(before), before.name)
        change.set("opening", opening, f"started with {plain(opening, book.currency_of(before))}. The balance moves with it")
    if given.archived is not None and given.archived != before.archived:
        change.set("archived", given.archived, "archived" if given.archived else "used again")
    return _changed(change, "account", before, before.name, f"a{number} {render.quoted(before.name)}")


def _new_category(book: Book, given: Given) -> Draft:
    kind = given.kind or "expense"
    parent = given.parent or ""
    above = book.category(parent, kind) if parent.strip() else None
    siblings = [c for c in book.records.categories if c.kind == kind and c.parent == (above.id if above else None)]
    if any(key_of(c.name) == key_of(given.name) for c in siblings):
        raise UnclearError(f'There is a category "{one_line(given.name, 40)}" there already')
    fields: dict[str, object] = {"name": clean_name(given.name), "kind": kind}
    text = f"new {kind} category {render.quoted(given.name)}"
    if above:
        fields["parent"] = ref(above)
        text += f" in {book.category_path(above.id)}"
    return Draft("add", f"Category {clean_name(given.name)}", CategoryData.model_validate(fields), preview=[text])


def _changed_category(book: Book, given: Given, number: int) -> Draft:
    before = book.categories.get(number) or gone(f"c{number}")
    if given.kind is not None and given.kind != before.kind:
        raise UnclearError("The kind of a category can't be changed")
    change = Changes(CategoryData)
    _rename(change, before.name, given.name)
    if given.parent is not None:
        above = book.category(given.parent, before.kind) if given.parent.strip() else None
        if above and above.id in book.children.get(before.id, set()):
            raise UnclearError("A category can't be inside itself")
        if (above.id if above else None) != before.parent:
            to = book.category_path(above.id) if above else "the top"
            change.set("parent", ref(above) if above else None, f"moves to {to}")
    return _changed(change, "category", before, before.name, f"c{number} {render.quoted(before.name)}")


def _tag(book: Book, name: str, number: int | None) -> Draft:
    clean = clean_name(name.lstrip("#"))
    if any(key_of(t.name) == key_of(clean) for t in book.records.tags):
        raise UnclearError(f'There is a tag "{clean}" already')
    if number is None:
        return Draft("add", f"Tag {clean}", TagData(name=clean), preview=[f"new tag #{clean}"])
    before = book.tags.get(number) or gone(f"g{number}")
    old = one_line(before.name, 40)
    change = Changes(TagData)
    change.set("name", clean, f"name #{old} → #{clean}")
    return _changed(change, "tag", before, before.name, f"g{number} #{old}")


def _rename[T: (AccountData, CategoryData)](change: Changes[T], old: str, new: str) -> None:
    if new.strip() and new != old:
        change.set("name", clean_name(new), f"name {render.quoted(old)} → {render.quoted(new)}")


def _changed[T: (AccountData, CategoryData, TagData, ScheduleData)](
    change: Changes[T], record: Record, before: Numbered, name: str, line: str
) -> Draft:
    return changed(change, record, before, name=one_line(name, 60), line=line)


# What repeats.


def _schedule(book: Book, given: Given, number: int | None) -> Draft:
    if given.kind == "transfer":
        raise UnclearError("Only expenses and incomes can repeat")
    change = Changes(ScheduleData)
    if number is not None:
        before = book.schedules.get(number) or gone(f"r{number}")
        payer = book.account(given.account, debts=False) if given.account.strip() else book.accounts.get(before.account)
        if given.account.strip() and not given.amount.strip() and payer and payer.currency != book.code_of(before.account):
            raise UnclearError(f"{payer.name} is in {payer.currency}. Give the amount")
        _schedule_fields(book, change, given, before.kind, payer)
        if given.active is not None and given.active != before.active:
            change.set("active", given.active, "goes on" if given.active else "paused")
        if given.skip_next:
            if before.next is None:
                raise UnclearError("It has ended, there is no next one")
            change.set("skip_next", True, f"without the one of {before.next}")  # noqa: FBT003 - a value like the others
        return _changed(change, "schedule", before, before.name, render.schedule_line(book, before))
    if not all(text.strip() for text in (given.amount, given.account, given.category, given.every)):
        raise UnclearError("Give `amount`, `account`, `category` and `every`, such as 1 month")
    kind = given.kind or "expense"
    change.set("kind", kind)
    _schedule_fields(book, change, given, kind, book.account(given.account, debts=False))
    if not given.start.strip():
        change.set("start", book.today, f"from {book.today}")
    line = "new, repeats: " + render.joined(*change.lines)
    return Draft("add", f"{clean_name(given.name)}, repeats", change.done(), preview=[line])


def _schedule_fields(book: Book, change: Changes[ScheduleData], given: Given, kind: Kind, payer: Account | None) -> None:
    if payer is None:
        raise UnclearError("Its account is gone. Give `account`")
    if given.name.strip():
        change.set("name", clean_name(given.name), render.quoted(given.name))
    if given.account.strip():
        change.set("account", ref(payer), one_line(payer.name, 40))
    if given.amount.strip():
        minor = read_amount(book, given.amount, book.currency_of(payer), payer.name)
        change.set("minor", minor, f"{kind} {book.money(minor, payer.currency)}")
    if given.category.strip():
        chosen = book.category(given.category, kind)
        change.set("category", ref(chosen), book.category_path(chosen.id))
    if given.every.strip():
        every, unit = _read_every(given.every)
        change.set("every", every)
        change.set("unit", unit, f"every {every} {unit}")
    if given.start.strip():
        start = book.read_day(given.start)
        change.set("start", start, f"from {start}")
    if given.end.strip():
        end = book.read_day(given.end)
        change.set("end", end, f"until {end}")
    if given.tags is not None:
        tags = tag_refs(book, given.tags)
        change.set("tags", tags, "tags " + (" ".join(f"#{t.name or t.new}" for t in tags) or "none"))


def _read_every(text: str) -> tuple[int, str]:
    found = re.fullmatch(r"(?:every\s+)?(\d{1,3})?\s*(day|week|month|year)s?", text.strip().lower())
    every = int(found[1] or 1) if found else 0
    if found is None or not every:
        raise UnclearError("`every` is like 1 month, 2 weeks or 1 year")
    return every, str(found[2])


# Deleting.


def deletion(book: Book, text: str) -> Draft:
    given = Id.read(text)
    delete = _DELETIONS.get(given.kind) if given else None
    return (delete(book, given.number) if given and delete else None) or gone(text)


def _deletion(record: Record, before: Numbered, title: str, line: str) -> Draft:
    return Draft("delete", title, target=target_of(record, before), preview=[f"delete {line}"])


def _delete_transaction(book: Book, number: int) -> Draft | None:
    t = book.transactions.get(number)
    if t is None:
        return None
    if t.kind == "opening":
        raise UnclearError("An opening balance can only be changed in the app")
    record = "transfer" if t.kind == "transfer" else "transaction"
    return _deletion(record, t, what_it_is(book, t), render.transaction_line(book, t))


def _delete_event(book: Book, number: int) -> Draft | None:
    e = book.events.get(number)
    if e is None:
        return None
    line = f"the event {render.quoted(e.name)} with {len(e.purchases)} purchases. The user's own expenses stay"
    return _deletion("event", e, one_line(e.name, 60), line)


def _delete_purchase(book: Book, number: int) -> Draft | None:
    found = next(((e, p) for e in book.records.events for p in e.purchases if p.id == number), None)
    if found is None:
        return None
    e, p = found
    if p.payer is None:
        raise UnclearError(f"p{number} is the user's own expense: delete t{p.transaction}")
    title = f"{one_line(p.note, 60) or 'purchase'} of {one_line(e.name, 40)}"
    return _deletion("purchase", p, title, render.purchase_line(book, p, render.names_of(e)))


def _delete_account(book: Book, number: int) -> Draft | None:
    a = book.accounts.get(number)
    if a is None:
        return None
    uses = sum(t.kind != "opening" and number in (t.account, t.to) for t in book.records.transactions)
    line = f"{render.quoted(a.name)} and its {uses} records. To only hide it: save_setup(what=account, archived=true)"
    return _deletion("account", a, one_line(a.name, 60), line)


def _delete_category(book: Book, number: int) -> Draft | None:
    c = book.categories.get(number)
    if c is None:
        return None
    uses = sum(t.category in book.children[number] for t in book.records.transactions)
    return _deletion("category", c, one_line(c.name, 60), f"the category {book.category_path(number)}, used by {uses} records")


def _delete_tag(book: Book, number: int) -> Draft | None:
    g = book.tags.get(number)
    if g is None:
        return None
    uses = sum(number in t.tags for t in book.records.transactions)
    name = f"#{one_line(g.name, 40)}"
    return _deletion("tag", g, name, f"the tag {name}, used by {uses} records")


def _delete_schedule(book: Book, number: int) -> Draft | None:
    s = book.schedules.get(number)
    return None if s is None else _deletion("schedule", s, one_line(s.name, 60), render.schedule_line(book, s))


_DELETIONS: Mapping[str, Callable[[Book, int], Draft | None]] = {
    "t": _delete_transaction,
    "e": _delete_event,
    "p": _delete_purchase,
    "a": _delete_account,
    "c": _delete_category,
    "g": _delete_tag,
    "r": _delete_schedule,
}
