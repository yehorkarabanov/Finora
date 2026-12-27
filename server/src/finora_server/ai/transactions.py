"""Expenses, incomes and transfers, new or changed."""

import re
from collections.abc import Sequence
from typing import Any, Literal

from finora_server.ai import render
from finora_server.ai.book import ME, Book, Id, Unclear, is_me
from finora_server.ai.drafting import (
    NOTE,
    Changes,
    Draft,
    PaidPart,
    SplitPart,
    clean_name,
    is_rest,
    key,
    named_currency,
    read_amount,
    read_parts,
    ref,
    rule_of,
    share_out,
    shown,
    tag_refs,
    what_it_is,
)
from finora_server.contract.copy import Account, Exact, Transaction
from finora_server.contract.suggestion import (
    PaidFrom,
    Portion,
    Ref,
    Target,
    TransactionData,
    TransferData,
)
from finora_server.money import Currency, plain
from finora_server.split import is_equal
from finora_server.text import one_line


def transaction(
    book: Book,
    *,
    id: str,
    kind: Literal["expense", "income"] | None,
    amount: str,
    account: str,
    paid_by: str,
    paid_from: list[PaidPart] | None,
    category: str,
    date: str,
    note: str | None,
    tags: list[str] | None,
    split: list[SplitPart] | None,
    event: str | None,
) -> Draft:
    before = _existing(book, id, ("expense", "income")) if id.strip() else None
    if before is None:
        return _new_transaction(
            book, kind or "expense", amount, account, paid_by, paid_from, category, date, note, tags, split, event
        )
    if kind and kind != before.kind:
        raise Unclear("An expense can't become an income. Delete it and add the other")
    if paid_from or paid_by:
        raise Unclear("Who or what paid can only be given for a new one. Ask the user to change it in the app")
    payer = book.account(account) if account.strip() else book.accounts.get(before.account)
    if payer is None:
        raise Unclear("Its account is gone. Give `account`")
    currency = book.currency_of(payer)
    old_payer = book.accounts.get(before.account)
    if old_payer and old_payer.currency != payer.currency and not amount.strip():
        raise Unclear(f"{payer.name} is in {payer.currency}. Give the amount in {payer.currency}")
    minor = read_amount(book, amount, currency, payer.name) if amount.strip() else before.minor
    change = Changes(TransactionData)
    if payer.id != before.account:
        change.set("account", ref(payer), f"account {book.account_name(before.account)} → {one_line(payer.name, 40)}")
    if minor != before.minor or (old_payer and old_payer.currency != payer.currency):
        old = book.money(before.minor, old_payer.currency if old_payer else payer.currency)
        change.set("minor", minor, f"amount {old} → {book.money(minor, currency.code)}")
        change.set("currency", currency.code)
        fixed = before.split and any(isinstance(r, Exact) for r in (before.split.rule, *(s.rule for s in before.split.shares)))
        if fixed and split is None:
            raise Unclear(
                f"The shares were set by amounts ({render.shares(book, before, currency.code)}). Give `split` for the new amount too"
            )
    _change_common(book, change, before, category, date, note, tags)
    if split is not None:
        if not split:
            change.set("portions", [], "not shared any more")
        else:
            portions, _ = _portions(book, split, minor, currency, ME)
            change.set("portions", portions, _portion_text(portions, currency))
    if event is not None:
        found = book.event(event) if event.strip() else None
        if (found.id if found else None) != before.event:
            change.set("event", Ref(id=found.id, name=found.name) if found else None, f"event {found.name if found else 'none'}")
    what = what_it_is(book, before)
    return Draft(
        "change",
        f"{what}: {', '.join(change.lines)}"[:200],
        change.done(),
        Target(record="transaction", id=before.id, rev=before.rev),
        [render.transaction_line(book, before), *(f"  {line}" for line in change.lines)],
    )


def _new_transaction(
    book: Book,
    kind: Literal["expense", "income"],
    amount: str,
    account: str,
    paid_by: str,
    paid_from: list[PaidPart] | None,
    category: str,
    date: str,
    note: str | None,
    tags: list[str] | None,
    split: list[SplitPart] | None,
    event: str | None,
) -> Draft:
    if not amount.strip():
        raise Unclear("Give the `amount`")
    if kind == "income" and (split or paid_from or paid_by or event):
        raise Unclear("Only an expense can be shared, paid by others or belong to an event")
    if sum(map(bool, (account.strip(), paid_by.strip(), paid_from))) != 1:
        own = render.listed((f"{one_line(a.name, 40)} {a.currency}" for a in book.own_accounts if not a.archived), 20)
        raise Unclear(f"Give one of `account`, `paid_from`, or `paid_by` when somebody else paid. The user's accounts: {own}")
    if not category.strip():
        raise Unclear("Give a `category` from context")
    chosen = book.category(category, kind)
    at = book.read_moment(date)
    parts: list[PaidFrom] = []
    if paid_by.strip():
        payer, currency = _lender(book, paid_by, amount)
        title_account = f"{payer.new or payer.name}{' (new person)' if payer.new else ''} paid"
    else:
        first = book.account(paid_from[0].account if paid_from else account)
        if first.type == "debt":
            raise Unclear(f'"{one_line(first.name, 40)}" is a person. If they paid, use `paid_by`')
        payer, currency, title_account = ref(first), book.currency_of(first), one_line(first.name, 40)
    minor = read_amount(book, amount, currency, payer.name or payer.new or "")
    if paid_from:
        parts = _paid_from(book, paid_from, minor, currency)
        title_account = " + ".join(f"{p.account.name} {plain(p.minor, currency)}" for p in parts)
    portions: list[Portion] | None = None
    lines: list[str] = []
    whole = minor
    if split and paid_by.strip():
        who_paid: Any = key(payer)
        portions, _ = _portions(book, split, minor, currency, who_paid)
        mine = next((p.preview for p in portions if p.who is None), 0)
        if not mine:
            raise Unclear("Nothing of it is the user's, so there is nothing to record. In an event, use save_event")
        lines.append(
            f"The bill was {book.money(minor, currency.code)} ({_portion_text(portions, currency)}). Only the user's share is recorded, as "
            f"owed to {payer.name or payer.new}. What others owe {payer.name or payer.new} is not the user's money; an event keeps track of it"
        )
        minor, portions = mine, None
    elif split:
        portions, _ = _portions(book, split, minor, currency, ME)
        lines.append(_portion_text(portions, currency))
        if all(p.who is None for p in portions):
            portions, lines = None, []
    found_event = book.event(event) if event and event.strip() else None
    if found_event and paid_by.strip():
        raise Unclear("What somebody else paid in an event goes to save_event")
    fields: dict[str, Any] = {
        "kind": kind,
        "at": at,
        "account": payer,
        "minor": minor,
        "currency": currency.code,
        "category": Ref(id=chosen.id, name=chosen.name),
    }
    if note and note.strip():
        fields["note"] = one_line(note, NOTE)
    if tags:
        fields["tags"] = tag_refs(book, tags)
    if portions:
        fields["portions"] = portions
    if parts:
        fields["paid_from"] = parts
    if found_event:
        fields["event"] = Ref(id=found_event.id, name=found_event.name)
    data = TransactionData(**fields)
    title = f"{one_line(note or '', 60) or chosen.name} {book.money(minor, currency.code)}"
    head = render.joined(
        f"{kind} {book.money(minor, currency.code)}",
        book.category_path(chosen.id),
        title_account,
        f"{book.moment(at):%Y-%m-%d %H:%M}",
        render.quoted(note or ""),
        " ".join(f"#{t.name or t.new}{' (new)' if t.new else ''}" for t in fields.get("tags", [])),
        f"event {one_line(found_event.name, 40)}" if found_event else "",
    )
    draft = Draft("add", title, data, preview=[head, *lines])
    for amount_to_find in {whole, minor}:
        recorded, queued = book.similar(currency.code, amount_to_find, at, kind)
        draft.similar += [t.id for t in recorded]
        draft.similar_lines += [*(render.transaction_line(book, t) for t in recorded[:3]), *map(render.waiting_line, queued[:3])]
    return draft


def _lender(book: Book, name: str, amount: str) -> tuple[Ref, Currency]:
    """Whoever paid instead of the user. Somebody new gets a debt in the amount's currency."""
    if is_me(name):
        raise Unclear("When the user paid, give the `account`")
    currency = named_currency(book, amount) or book.currency(book.copy.currency)
    person = book.person(name, currency.code)
    if person:
        return ref(person), book.currency_of(person)
    return Ref(new=clean_name(name), currency=currency.code), currency


def _paid_from(book: Book, given: list[PaidPart], total: int, currency: Currency) -> list[PaidFrom]:
    accounts = [book.account(p.account, debts=False) for p in given]
    if len({a.id for a in accounts}) < len(accounts):
        raise Unclear("An account is there twice in `paid_from`")
    amounts = [None if is_rest(p.amount) else read_amount(book, p.amount, currency, "The bill") for p in given]
    known = sum(a for a in amounts if a is not None)
    if amounts.count(None) > 1:
        raise Unclear('Only one amount in `paid_from` can be "rest"')
    rest = total - known
    if rest < 0 or (rest > 0 and None not in amounts) or (rest == 0 and None in amounts):
        raise Unclear(f"`paid_from` adds up to {plain(known, currency)}, the bill is {plain(total, currency)}")
    return [PaidFrom(account=ref(a), minor=rest if m is None else m) for a, m in zip(accounts, amounts, strict=True)]


# Transfers, also with people: lent and paid back.


def transfer(
    book: Book,
    *,
    id: str,
    amount: str,
    source: str,
    to: str,
    received: str,
    category: str,
    date: str,
    note: str | None,
    tags: list[str] | None,
) -> Draft:
    if id.strip():
        before = _existing(book, id, ("transfer",))
        if source.strip() or to.strip():
            raise Unclear("The accounts of a transfer can't be changed. Delete it and add a new one")
        sent, got = book.accounts.get(before.account), book.accounts.get(before.to or 0)
        if sent is None or got is None:
            raise Unclear("One of its accounts is gone")
        change = Changes(TransferData)
        if amount.strip():
            minor = read_amount(book, amount, book.currency_of(sent), sent.name)
            change.set("minor", minor, f"amount {book.money(before.minor, sent.currency)} → {book.money(minor, sent.currency)}")
            if sent.currency != got.currency and not received.strip():
                raise Unclear(f"Give `received` in {got.currency} too")
        if received.strip():
            minor = read_amount(book, received, book.currency_of(got), got.name)
            change.set("received", minor, f"received {book.money(minor, got.currency)}")
        _change_common(book, change, before, category, date, note, tags)
        return Draft(
            "change",
            f"{what_it_is(book, before)}: {', '.join(change.lines)}"[:200],
            change.done(),
            Target(record="transfer", id=before.id, rev=before.rev),
            [render.transaction_line(book, before), *(f"  {line}" for line in change.lines)],
        )
    if not (amount.strip() and source.strip() and to.strip()):
        raise Unclear("Give `amount`, `source` and `to`. What a person gives back comes from that person")
    if is_me(source) or is_me(to):
        raise Unclear("Give the user's account instead of the user")
    named = named_currency(book, amount)
    first, first_currency = _side(book, source, named)
    second, second_currency = _side(book, to, first_currency)
    if first_currency is None:
        first_currency = second_currency or named or book.currency(book.copy.currency)
        first.currency = first_currency.code
    if second_currency is None:
        second_currency = first_currency
        second.currency = second_currency.code
    if key(first) == key(second):
        raise Unclear("`source` and `to` are the same")
    minor = read_amount(book, amount, first_currency, first.name or first.new or "")
    fields: dict[str, Any] = {"at": book.read_moment(date), "source": first, "to": second, "minor": minor}
    arrives = ""
    if first_currency != second_currency:
        if not received.strip():
            raise Unclear(
                f"The money goes from {first_currency.code} to {second_currency.code}. Ask how much arrived and give `received`"
            )
        fields["received"] = read_amount(book, received, second_currency, second.name or second.new or "")
        arrives = f" → {book.money(fields['received'], second_currency.code)}"
    if category.strip():
        chosen = book.category(category, "transfer")
        fields["category"] = Ref(id=chosen.id, name=chosen.name)
    if note and note.strip():
        fields["note"] = one_line(note, NOTE)
    if tags:
        fields["tags"] = tag_refs(book, tags)
    route = f"{shown(first)} → {shown(second)}"
    head = render.joined(
        f"transfer {book.money(minor, first_currency.code)}{arrives}",
        route,
        f"{book.moment(fields['at']):%Y-%m-%d %H:%M}",
        render.quoted(note or ""),
    )
    effects = [
        _debt_effect(book, first, first_currency, -minor),
        _debt_effect(book, second, second_currency, fields.get("received", minor)),
    ]
    draft = Draft(
        "add", f"{route} {book.money(minor, first_currency.code)}", TransferData(**fields), preview=[head, *filter(None, effects)]
    )
    recorded, _ = book.similar(first_currency.code, minor, fields["at"], "transfer")
    draft.similar = [t.id for t in recorded]
    draft.similar_lines = [render.transaction_line(book, t) for t in recorded[:3]]
    return draft


def _side(book: Book, text: str, currency: Currency | None) -> tuple[Ref, Currency | None]:
    if found := re.fullmatch(r"\s*new\s+(.+)", text, re.IGNORECASE):
        if person := book.person(found[1], currency.code if currency else ""):
            return ref(person), book.currency_of(person)
        return Ref(new=clean_name(found[1])), None
    try:
        account = book.account(text, currency=currency.code if currency else None)
    except Unclear as error:
        raise Unclear(f'{error}. If this is a new person, write "new {one_line(text, 40)}"') from None
    return ref(account), book.currency_of(account)


def _debt_effect(book: Book, side: Ref, currency: Currency, change: int) -> str:
    account = book.accounts.get(side.id or 0)
    if account is not None and account.type != "debt":
        return ""
    after = (account.balance if account else 0) + change
    name = shown(side)
    if after == 0:
        return f"After it {name} and the user are even"
    owes = f"{name} owes the user" if after > 0 else f"the user owes {name}"
    return f"After it {owes} {book.money(abs(after), currency.code)}"


def _change_common(
    book: Book, change: Changes, before: Transaction, category: str, date: str, note: str | None, tags: list[str] | None
) -> None:
    if category.strip():
        chosen = book.category(category, before.kind)
        if chosen.id != before.category:
            change.set(
                "category",
                Ref(id=chosen.id, name=chosen.name),
                f"category {book.category_path(before.category) or 'none'} → {book.category_path(chosen.id)}",
            )
    if date.strip():
        at = book.read_moment(date)
        if at != before.at:
            change.set("at", at, f"date {book.moment(before.at):%Y-%m-%d %H:%M} → {book.moment(at):%Y-%m-%d %H:%M}")
    if note is not None and one_line(note, NOTE) != before.note:
        change.set("note", one_line(note, NOTE), f"note {render.quoted(before.note) or 'none'} → {render.quoted(note) or 'none'}")
    if tags is not None:
        refs = tag_refs(book, tags)
        if {r.id for r in refs} != set(before.tags) or any(r.new for r in refs):
            change.set("tags", refs, "tags " + (" ".join(f"#{r.name or r.new}" for r in refs) or "none"))


def _existing(book: Book, text: str, kinds: Sequence[str]) -> Transaction:
    given = Id.read(text)
    if given and given.kind == "s":
        raise Unclear(f"s{given.number} isn't recorded yet. Withdraw it with delete, then save it again")
    found = book.transactions.get(given.number) if given and given.kind == "t" else None
    if found is None:
        raise Unclear(f'There is no record "{one_line(text, 20)}". Ids are like t12: get them from find')
    if found.kind not in kinds:
        raise Unclear(
            f"t{found.id} is a{'n' if found.kind[0] in 'aeiou' else ''} {found.kind}: use {'save_transfer' if found.kind == 'transfer' else 'save_transaction' if found.kind != 'opening' else 'the app'}"
        )
    return found


def _portions(
    book: Book, given: Sequence[SplitPart], total: int, currency: Currency, payer: str
) -> tuple[list[Portion], dict[str, int]]:
    people: dict[str, Ref] = {}

    def find(name: str) -> str:
        if is_me(name):
            return ME
        account: Account | None = book.person(name, currency.code)
        who = ref(account) if account else Ref(new=clean_name(name), currency=currency.code)
        return key(people.setdefault(key(who), who))

    parts, what = read_parts(book, given, total, currency, find)
    shares = share_out(total, parts, payer, currency)
    equal = is_equal(parts)
    return [
        Portion(who=people.get(who), rule=rule_of(equal, share), what=what.get(who, []), preview=share)
        for who, share in shares.items()
    ], shares


def _portion_text(portions: list[Portion], currency: Currency) -> str:
    def text(p: Portion) -> str:
        name = "Me" if p.who is None else shown(p.who)
        return f"{name} {plain(p.preview, currency)}" + (f" ({', '.join(p.what)})" if p.what else "")

    return ", ".join(map(text, portions))
