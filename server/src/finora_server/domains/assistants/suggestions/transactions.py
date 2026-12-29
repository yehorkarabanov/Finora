"""Expenses and incomes, new or changed."""

from collections.abc import Sequence
from dataclasses import dataclass, field
from typing import Literal

from finora_server.contract.extract import Account, Exact, Transaction
from finora_server.contract.suggestion import PaidFrom, Portion, Ref, TransactionData
from finora_server.domains.assistants.records import render
from finora_server.domains.assistants.records.book import ME, Book, UnclearError, is_me
from finora_server.domains.assistants.suggestions.drafting import (
    Changes,
    Common,
    Draft,
    PaidPart,
    SplitPart,
    change_common,
    changed,
    clean_name,
    existing,
    is_rest,
    key,
    named_currency,
    note_and_tags,
    read_amount,
    read_parts,
    ref,
    rule_of,
    share_out,
    shown,
    tag_refs,
    what_it_is,
)
from finora_server.domains.common.money import Currency, plain
from finora_server.domains.common.text import one_line
from finora_server.domains.events.bill import is_equal

type Kind = Literal["expense", "income"]


@dataclass(frozen=True, slots=True, kw_only=True)
class Given(Common):
    """What Claude said. No split is "not shared any more", an empty event "none"; None is "not said"."""

    kind: Kind | None
    account: str
    paid_by: str
    paid_from: list[PaidPart]
    split: list[SplitPart] | None
    event: str | None


def transaction(book: Book, given: Given) -> Draft:
    return _changed(book, given) if given.id.strip() else _new(book, given)


# A change.


def _changed(book: Book, given: Given) -> Draft:
    before = existing(book, given.id, ("expense", "income"))
    if given.kind is not None and given.kind != before.kind:
        raise UnclearError("An expense can't become an income. Delete it and add the other")
    if given.paid_from or given.paid_by.strip():
        raise UnclearError("Who or what paid can only be given for a new one. Ask the user to change it in the app")
    payer = book.account(given.account) if given.account.strip() else book.accounts.get(before.account)
    if payer is None:
        raise UnclearError("Its account is gone. Give `account`")
    change = Changes(TransactionData)
    if payer.id != before.account:
        names = f"account {book.account_name(before.account)} → {one_line(payer.name, 40)}"
        change.set("account", ref(payer), names)
    minor = _change_amount(book, given, change, before, payer)
    change_common(book, change, before, given)
    if given.split is not None:
        currency = book.currency_of(payer)
        portions = _portions(book, given.split, minor, currency, ME) if given.split else []
        change.set("portions", portions, _portion_text(portions, currency) if portions else "not shared any more")
    if given.event is not None:
        event = book.event(given.event) if given.event.strip() else None
        if (event.id if event else None) != before.event:
            change.set("event", ref(event) if event else None, f"event {one_line(event.name, 40) if event else 'none'}")
    return changed(change, "transaction", before, name=what_it_is(book, before), line=render.transaction_line(book, before))


def _change_amount(book: Book, given: Given, change: Changes[TransactionData], before: Transaction, payer: Account) -> int:
    """What it costs after the change."""
    currency = book.currency_of(payer)
    old = book.accounts.get(before.account)
    other_currency = old is not None and old.currency != payer.currency
    if other_currency and not given.amount.strip():
        raise UnclearError(f"{payer.name} is in {payer.currency}. Give the amount in {payer.currency}")
    minor = read_amount(book, given.amount, currency, payer.name) if given.amount.strip() else before.minor
    if minor == before.minor and not other_currency:
        return minor
    was = book.money(before.minor, old.currency if old else payer.currency)
    change.set("minor", minor, f"amount {was} → {book.money(minor, currency.code)}")
    change.set("currency", currency.code)
    if given.split is None and _is_split_by_amounts(before):
        shares = render.shares(book, before, currency.code)
        raise UnclearError(f"The shares were set by amounts ({shares}). Give `split` for the new amount too")
    return minor


def _is_split_by_amounts(t: Transaction) -> bool:
    return t.split is not None and any(isinstance(r, Exact) for r in (t.split.rule, *(s.rule for s in t.split.shares)))


# A new one.


@dataclass(frozen=True, slots=True)
class _Bill:
    """The whole sum, and who or what paid it."""

    minor: int
    currency: Currency
    payer: Ref
    paid: str
    lent: bool = False
    parts: list[PaidFrom] = field(default_factory=list)


def _new(book: Book, given: Given) -> Draft:
    kind = given.kind or "expense"
    _check(book, given, kind)
    chosen = book.category(given.category, kind)
    at = book.read_moment(given.date)
    bill = _bill(book, given)
    event_name = given.event or ""
    event = book.event(event_name) if event_name.strip() else None
    if event and bill.lent:
        raise UnclearError("What somebody else paid in an event goes to save_event")
    minor, portions, lines = _shares(book, given, bill)
    fields: dict[str, object] = {
        "kind": kind,
        "at": at,
        "account": bill.payer,
        "minor": minor,
        "currency": bill.currency.code,
        "category": ref(chosen),
        **note_and_tags(book, given),
    }
    if portions:
        fields["portions"] = portions
    if bill.parts:
        fields["paid_from"] = bill.parts
    if event:
        fields["event"] = ref(event)
    money = book.money(minor, bill.currency.code)
    note = given.note or ""
    head = render.joined(
        f"{kind} {money}",
        book.category_path(chosen.id),
        bill.paid,
        f"{book.moment(at):%Y-%m-%d %H:%M}",
        render.quoted(note),
        " ".join(f"#{t.name or t.new}{'' if t.new is None else ' (new)'}" for t in tag_refs(book, given.tags or [])),
        f"event {one_line(event.name, 40)}" if event else "",
    )
    draft = Draft(
        "add", f"{one_line(note, 60) or chosen.name} {money}", TransactionData.model_validate(fields), preview=[head, *lines]
    )
    # The whole bill too: the bank tells about it, whoever had what.
    for amount in {bill.minor, minor}:
        recorded, queued = book.similar(bill.currency.code, amount, at, kind)
        draft.similar += [t.id for t in recorded]
        draft.similar_lines += (render.transaction_line(book, t) for t in recorded[:3])
        draft.similar_lines += map(render.waiting_line, queued[:3])
    return draft


def _check(book: Book, given: Given, kind: Kind) -> None:
    if not given.amount.strip():
        raise UnclearError("Give the `amount`")
    if kind == "income" and any(map(bool, (given.split, given.paid_from, given.paid_by.strip(), given.event))):
        raise UnclearError("Only an expense can be shared, paid by others or belong to an event")
    if sum(map(bool, (given.account.strip(), given.paid_by.strip(), given.paid_from))) != 1:
        own = render.listed((f"{one_line(a.name, 40)} {a.currency}" for a in book.own_accounts if not a.archived), 20)
        raise UnclearError(
            f"Give one of `account`, `paid_from`, or `paid_by` when somebody else paid. The user's accounts: {own}"
        )
    if not given.category.strip():
        raise UnclearError("Give a `category` from context")


def _bill(book: Book, given: Given) -> _Bill:
    if given.paid_by.strip():
        payer, currency = _lender(book, given.paid_by, given.amount)
        name = payer.new or payer.name or ""
        minor = read_amount(book, given.amount, currency, name)
        return _Bill(minor, currency, payer, f"{name}{'' if payer.new is None else ' (new person)'} paid", lent=True)
    first = book.account(given.paid_from[0].account if given.paid_from else given.account)
    if first.type == "debt":
        raise UnclearError(f'"{one_line(first.name, 40)}" is a person. If they paid, use `paid_by`')
    currency = book.currency_of(first)
    minor = read_amount(book, given.amount, currency, first.name)
    if not given.paid_from:
        return _Bill(minor, currency, ref(first), one_line(first.name, 40))
    parts = _paid_from(book, given.paid_from, minor, currency)
    paid = " + ".join(f"{one_line(p.account.name or '', 40)} {plain(p.minor, currency)}" for p in parts)
    return _Bill(minor, currency, ref(first), paid, parts=parts)


def _lender(book: Book, name: str, amount: str) -> tuple[Ref, Currency]:
    """Whoever paid instead of the user. Somebody new gets a debt in the amount's currency."""
    if is_me(name):
        raise UnclearError("When the user paid, give the `account`")
    currency = named_currency(book, amount) or book.currency(book.records.currency)
    person = book.person(name, currency.code)
    if person:
        return ref(person), book.currency_of(person)
    return Ref(new=clean_name(name), currency=currency.code), currency


def _paid_from(book: Book, given: list[PaidPart], total: int, currency: Currency) -> list[PaidFrom]:
    accounts = [book.account(p.account, debts=False) for p in given]
    if len({a.id for a in accounts}) < len(accounts):
        raise UnclearError("An account is there twice in `paid_from`")
    amounts = [None if is_rest(p.amount) else read_amount(book, p.amount, currency, "The bill") for p in given]
    known = sum(a for a in amounts if a is not None)
    if amounts.count(None) > 1:
        raise UnclearError('Only one amount in `paid_from` can be "rest"')
    rest = total - known
    if rest < 0 or (rest > 0 and None not in amounts) or (rest == 0 and None in amounts):
        raise UnclearError(f"`paid_from` adds up to {plain(known, currency)}, the bill is {plain(total, currency)}")
    return [PaidFrom(account=ref(a), minor=rest if m is None else m) for a, m in zip(accounts, amounts, strict=True)]


# Who had what.


def _shares(book: Book, given: Given, bill: _Bill) -> tuple[int, list[Portion], list[str]]:
    """What to record: how much, how it is shared, and how to say that."""
    split = given.split or []
    if not split:
        return bill.minor, [], []
    portions = _portions(book, split, bill.minor, bill.currency, key(bill.payer) if bill.lent else ME)
    text = _portion_text(portions, bill.currency)
    if not bill.lent:
        shared = any(p.who is not None for p in portions)
        return (bill.minor, portions, [text]) if shared else (bill.minor, [], [])
    mine = sum(p.preview for p in portions if p.who is None)
    if not mine:
        raise UnclearError("Nothing of it is the user's, so there is nothing to record. In an event, use save_event")
    payer = bill.payer.name or bill.payer.new
    explained = (
        f"The bill was {book.money(bill.minor, bill.currency.code)} ({text}). Only the user's share is recorded, as owed to "
        f"{payer}. What others owe {payer} is not the user's money; an event keeps track of it"
    )
    return mine, [], [explained]


def _portions(book: Book, given: Sequence[SplitPart], total: int, currency: Currency, payer: str) -> list[Portion]:
    people: dict[str, Ref] = {}

    def find(name: str) -> str:
        if is_me(name):
            return ME
        account = book.person(name, currency.code)
        who = ref(account) if account else Ref(new=clean_name(name), currency=currency.code)
        return key(people.setdefault(key(who), who))

    parts, what = read_parts(book, given, currency, find)
    equal = is_equal(parts)
    return [
        Portion(who=people.get(who), rule=rule_of(share, equal=equal), what=what.get(who, []), preview=share)
        for who, share in share_out(total, parts, payer, currency).items()
    ]


def _portion_text(portions: list[Portion], currency: Currency) -> str:
    def text(p: Portion) -> str:
        name = "Me" if p.who is None else shown(p.who)
        return f"{name} {plain(p.preview, currency)}" + (f" ({', '.join(p.what)})" if p.what else "")

    return ", ".join(map(text, portions))
