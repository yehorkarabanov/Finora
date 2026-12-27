"""Accounts, debts, categories, tags and what repeats; and deleting anything."""

import re
from typing import Any, Literal

from finora_server.ai import render
from finora_server.ai.book import Book, Id, Unclear
from finora_server.ai.drafting import (
    Changes,
    Draft,
    changed,
    clean_name,
    gone,
    read_amount,
    ref,
    what_it_is,
)
from finora_server.contract.suggestion import (
    AccountData,
    CategoryData,
    Ref,
    ScheduleData,
    TagData,
    Target,
)
from finora_server.text import key_of, one_line


def setup(
    book: Book,
    *,
    what: Literal["account", "debt", "category", "tag", "recurring"],
    id: str,
    name: str,
    currency: str,
    account_type: str,
    balance: str,
    archived: bool | None,
    kind: Literal["expense", "income", "transfer"] | None,
    parent: str | None,
    amount: str,
    account: str,
    category: str,
    every: str,
    start: str,
    end: str,
    active: bool | None,
) -> Draft:
    letter = {"account": "a", "debt": "a", "category": "c", "tag": "g", "recurring": "r"}[what]
    given = Id.read(id) if id.strip() else None
    if id.strip() and (given is None or given.kind != letter):
        raise Unclear(
            f'"{one_line(id, 20)}" is not the id of {"an account" if letter == "a" else f"a {what}"}, those look like {letter}12'
        )
    number = given.number if given else None
    if number is None and not name.strip():
        raise Unclear("Give a `name`")
    match what:
        case "account" | "debt":
            return _account(book, what, number, name, currency, account_type, balance, archived)
        case "category":
            return _category(book, number, name, kind, parent)
        case "tag":
            return _tag(book, number, name)
        case "recurring":
            return _schedule(book, number, name, kind, amount, account, category, every, start, end, active)


def _account(
    book: Book, what: str, number: int | None, name: str, currency: str, account_type: str, balance: str, archived: bool | None
) -> Draft:
    if number is None:
        code = book.currency(currency or book.copy.currency)
        kind = "debt" if what == "debt" else (account_type.strip().lower() or "bank")
        if kind not in ("bank", "cash", "savings", "investment", "debt", "other"):
            raise Unclear("`account_type` is bank, cash, savings, investment or other")
        if any(key_of(a.name) == key_of(name) and a.currency == code.code for a in book.copy.accounts):
            raise Unclear(f'There is "{one_line(name, 40)}" in {code.code} already')
        fields: dict[str, Any] = {"name": clean_name(name), "type": kind, "currency": code.code}
        text = f"new {kind} {render.quoted(name)} {code.code}"
        if balance.strip():
            negative = balance.strip().startswith("-")
            opening = read_amount(book, balance.strip().removeprefix("-"), code, name) * (-1 if negative else 1)
            fields["opening"] = opening
            text += f", starts with {book.money(opening, code.code)}"
        return Draft("add", text.removeprefix("new ").capitalize(), AccountData(**fields), preview=[text])
    before = book.accounts.get(number) or gone(f"a{number}")
    if currency or account_type or balance:
        raise Unclear("Only the name and `archived` of an account can be changed here")
    change = Changes(AccountData)
    if name.strip() and name != before.name:
        change.set("name", clean_name(name), f"name {render.quoted(before.name)} → {render.quoted(name)}")
    if archived is not None and archived != before.archived:
        change.set("archived", archived, "archived" if archived else "used again")
    return changed(change, "account", before, f"a{number} {render.quoted(before.name)}")


def _category(book: Book, number: int | None, name: str, kind: str | None, parent: str | None) -> Draft:
    before = None if number is None else (book.categories.get(number) or gone(f"c{number}"))
    if before and kind and kind != before.kind:
        raise Unclear("The kind of a category can't be changed")
    of_kind = before.kind if before else kind or "expense"
    above = book.category(parent, of_kind) if parent and parent.strip() else None
    if before is None:
        siblings = [c for c in book.copy.categories if c.kind == of_kind and c.parent == (above.id if above else None)]
        if any(key_of(c.name) == key_of(name) for c in siblings):
            raise Unclear(f'There is a category "{one_line(name, 40)}" there already')
        data = CategoryData.model_validate(
            {"name": clean_name(name), "kind": of_kind} | ({"parent": ref(above)} if above else {})
        )
        text = f"new {of_kind} category {render.quoted(name)}{f' in {book.category_path(above.id)}' if above else ''}"
        return Draft("add", f"Category {clean_name(name)}", data, preview=[text])
    if above and above.id in book.children.get(before.id, set()):
        raise Unclear("A category can't be inside itself")
    change = Changes(CategoryData)
    if name.strip() and name != before.name:
        change.set("name", clean_name(name), f"name {render.quoted(before.name)} → {render.quoted(name)}")
    if parent is not None and (above.id if above else None) != before.parent:
        change.set("parent", ref(above) if above else None, f"moves to {book.category_path(above.id) if above else 'the top'}")
    return changed(change, "category", before, f"c{number} {render.quoted(before.name)}")


def _tag(book: Book, number: int | None, name: str) -> Draft:
    clean = clean_name(name.lstrip("#"))
    if any(key_of(t.name) == key_of(clean) for t in book.copy.tags):
        raise Unclear(f'There is a tag "{clean}" already')
    if number is None:
        return Draft("add", f"Tag {clean}", TagData(name=clean), preview=[f"new tag #{clean}"])
    before = book.tags.get(number) or gone(f"g{number}")
    change = Changes(TagData)
    change.set("name", clean, f"name #{one_line(before.name, 40)} → #{clean}")
    return changed(change, "tag", before, f"g{number} #{one_line(before.name, 40)}")


def _schedule(
    book: Book,
    number: int | None,
    name: str,
    kind: str | None,
    amount: str,
    account: str,
    category: str,
    every: str,
    start: str,
    end: str,
    active: bool | None,
) -> Draft:
    before = None if number is None else (book.schedules.get(number) or gone(f"r{number}"))
    if kind == "transfer":
        raise Unclear("Only expenses and incomes can repeat")
    if before is None and not (amount.strip() and account.strip() and category.strip() and every.strip()):
        raise Unclear("Give `amount`, `account`, `category` and `every`, such as 1 month")
    of_kind = before.kind if before else kind or "expense"
    payer = book.account(account, debts=False) if account.strip() else book.accounts.get(before.account if before else 0)
    if payer is None:
        raise Unclear("Its account is gone. Give `account`")
    change = Changes(ScheduleData)
    if before is None:
        change.set("kind", of_kind)
    if name.strip():
        change.set("name", clean_name(name), render.quoted(name))
    if account.strip():
        change.set("account", ref(payer), one_line(payer.name, 40))
    if amount.strip():
        minor = read_amount(book, amount, book.currency_of(payer), payer.name)
        change.set("minor", minor, f"{of_kind} {book.money(minor, payer.currency)}")
    elif before and account.strip() and payer.currency != book.accounts[before.account].currency:
        raise Unclear(f"{payer.name} is in {payer.currency}. Give the amount")
    if category.strip():
        chosen = book.category(category, of_kind)
        change.set("category", Ref(id=chosen.id, name=chosen.name), book.category_path(chosen.id))
    if every.strip():
        found = re.fullmatch(r"(?:every\s+)?(\d{1,3})?\s*(day|week|month|year)s?", every.strip().lower())
        if not found or found[1] == "0":
            raise Unclear("`every` is like 1 month, 2 weeks or 1 year")
        change.set("every", int(found[1] or 1))
        change.set("unit", found[2], f"every {found[1] or 1} {found[2]}")
    if start.strip() or before is None:
        day = book.read_day(start) if start.strip() else book.today
        change.set("start", day, f"from {day}")
    if end.strip():
        change.set("end", book.read_day(end), f"until {book.read_day(end)}")
    if active is not None and before and active != before.active:
        change.set("active", active, "goes on" if active else "paused")
    if before is None:
        return Draft(
            "add", f"{clean_name(name)}, repeats", change.done(), preview=["new, repeats: " + render.joined(*change.lines)]
        )
    return changed(change, "schedule", before, render.schedule_line(book, before))


# Deleting.


def deletion(book: Book, text: str) -> Draft:
    given = Id.read(text)
    n = given.number if given else 0
    match given.kind if given else "":
        case "t" if n in book.transactions:
            t = book.transactions[n]
            if t.kind == "opening":
                raise Unclear("An opening balance can only be changed in the app")
            record = "transfer" if t.kind == "transfer" else "transaction"
            return Draft(
                "delete",
                what_it_is(book, t),
                target=Target(record=record, id=n, rev=t.rev),
                preview=["delete " + render.transaction_line(book, t)],
            )
        case "e" if n in book.events:
            e = book.events[n]
            line = f"delete the event {render.quoted(e.name)} with {len(e.purchases)} purchases. The user's own expenses stay"
            return Draft("delete", one_line(e.name, 60), target=Target(record="event", id=n, rev=e.rev), preview=[line])
        case "p":
            for e in book.copy.events:
                for p in e.purchases:
                    if p.id == n:
                        if p.payer is None:
                            raise Unclear(f"p{n} is the user's own expense: delete t{p.transaction}")
                        names = {None: "Me"} | {x.id: x.name for x in e.people}
                        return Draft(
                            "delete",
                            f"{one_line(p.note, 60) or 'purchase'} of {one_line(e.name, 40)}",
                            target=Target(record="purchase", id=n, rev=p.rev),
                            preview=["delete " + render.purchase_line(book, p, names)],
                        )
        case "a" if n in book.accounts:
            a = book.accounts[n]
            uses = sum(1 for t in book.copy.transactions if t.kind != "opening" and n in (t.account, t.to))
            line = (
                f"delete {render.quoted(a.name)} and its {uses} records. To only hide it: save_setup(what=account, archived=true)"
            )
            return Draft("delete", one_line(a.name, 60), target=Target(record="account", id=n, rev=a.rev), preview=[line])
        case "c" if n in book.categories:
            c = book.categories[n]
            uses = sum(1 for t in book.copy.transactions if t.category in book.children[n])
            line = f"delete the category {book.category_path(n)}, used by {uses} records"
            return Draft("delete", one_line(c.name, 60), target=Target(record="category", id=n, rev=c.rev), preview=[line])
        case "g" if n in book.tags:
            g = book.tags[n]
            uses = sum(1 for t in book.copy.transactions if n in t.tags)
            line = f"delete the tag #{one_line(g.name, 40)}, used by {uses} records"
            return Draft("delete", f"#{one_line(g.name, 40)}", target=Target(record="tag", id=n, rev=g.rev), preview=[line])
        case "r" if n in book.schedules:
            r = book.schedules[n]
            line = "delete " + render.schedule_line(book, r)
            return Draft("delete", one_line(r.name, 60), target=Target(record="schedule", id=n, rev=r.rev), preview=[line])
    raise Unclear(f'There is no record "{one_line(text, 20)}". Ids are like t12: get them from find')
