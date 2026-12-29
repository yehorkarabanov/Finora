"""Expenses and incomes, new or changed."""

from collections.abc import Sequence
from dataclasses import dataclass, field, replace
from typing import Literal

from finora_server.contract.extract import Exact, Transaction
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

ONLY_EXPENSES = "Only an expense can be shared, paid by others or belong to an event"


@dataclass(frozen=True, slots=True, kw_only=True)
class Given(Common):
    """What Claude said. No split is "not shared any more", an empty event "none"; None is "not said"."""

    kind: Kind | None
    account: str
    paid_by: str
    paid_from: list[PaidPart]
    split: list[SplitPart] | None
    debt_transfer: bool | None
    event: str | None


def transaction(book: Book, given: Given) -> Draft:
    return _changed(book, given) if given.id.strip() else _new(book, given)


# A change.


def _changed(book: Book, given: Given) -> Draft:
    before = existing(book, given.id, ("expense", "income"))
    if given.kind is not None and given.kind != before.kind:
        raise UnclearError("An expense can't become an income. Delete it and add the other")
    if before.kind == "income" and any(map(bool, (given.split, given.paid_from, given.paid_by.strip(), given.event))):
        raise UnclearError(ONLY_EXPENSES)
    was = _bill_before(book, before)
    bill, portions = _shares_after(book, given, before, _bill(book, given, was), was)
    change = Changes(TransactionData)
    _change_bill(book, change, was, bill)
    change_common(book, change, before, given)
    if portions is not None:
        change.set("portions", portions, _portion_text(portions, bill.currency) if portions else "not shared any more")
    _change_event(book, given, change, before)
    in_event = before.event is not None if given.event is None else bool(given.event.strip())
    # The part of somebody's purchase that an event has made an expense of may still get another note or category.
    if bill.lent and in_event and any(map(bool, (not was.lent, given.event, given.split))):
        raise UnclearError("What somebody else paid in an event goes to save_event")
    draft = changed(change, "transaction", before, name=what_it_is(book, before), line=render.transaction_line(book, before))
    if bill.lent and (before.split is not None if portions is None else portions != []):
        draft.preview.append(f"  {_debt_transfer_text(book, bill)}")
    return draft


def _change_bill(book: Book, change: Changes[TransactionData], was: _Bill, bill: _Bill) -> None:
    if (bill.payer.id, bill.parts) != (was.payer.id, was.parts):
        change.set("account", bill.payer, f"account {was.paid} → {bill.paid.removesuffix(' paid')}")
        if bill.parts or was.parts:
            change.set("paid_from", bill.parts)
    if (bill.minor, bill.currency) != (was.minor, was.currency):
        texts = (book.money(b.minor, b.currency.code) for b in (was, bill))
        change.set("minor", bill.minor, "amount " + " → ".join(texts))
        change.set("currency", bill.currency.code)


def _change_event(book: Book, given: Given, change: Changes[TransactionData], before: Transaction) -> None:
    if given.event is None:
        return
    event = book.event(given.event) if given.event.strip() else None
    if (event.id if event else None) != before.event:
        change.set("event", ref(event) if event else None, f"event {one_line(event.name, 40) if event else 'none'}")


def _bill_before(book: Book, before: Transaction) -> _Bill:
    account = book.accounts.get(before.account)
    if account is None:
        raise UnclearError("Its account is gone. Ask the user to change it in the app")
    currency = book.currency_of(account)
    parts = [
        PaidFrom(account=Ref(id=part.account, name=book.account_name(part.account)), minor=part.minor)
        for part in before.paid_from
    ]
    paid = render.paid_from(book, before) or one_line(account.name, 40)
    return _Bill(before.minor, currency, ref(account), paid, lent=account.type == "debt", parts=parts)


def _shares_after(book: Book, given: Given, before: Transaction, bill: _Bill, was: _Bill) -> tuple[_Bill, list[Portion] | None]:
    """How it is shared after the change, None for "as before", and what of the bill is the user's to record."""
    split, shares = given.split or [], before.split.shares if before.split else []
    if given.split is None and bill.minor != before.minor and _is_split_by_amounts(before):
        text = render.shares(book, before, book.code_of(before.account))
        raise UnclearError(f"The shares were set by amounts ({text}). Give `split` for the new amount too")
    if bill.lent and (split or (shares and given.split is None)):
        return _shared_with_payer(book, given, before, bill, known=was.lent and bool(shares))
    if split:
        return bill, _portions(book, split, bill.minor, bill.currency, ME)
    return bill, None if given.split is None else []


def _shared_with_payer(
    book: Book, given: Given, before: Transaction, bill: _Bill, *, known: bool
) -> tuple[_Bill, list[Portion] | None]:
    """Somebody else paid, and there are others besides me. [known]: it is a debt transfer already, so nobody has to say it again."""
    split, shares = given.split or [], before.split.shares if before.split else []
    payer = shown(bill.payer)
    if given.debt_transfer is None and not known:
        raise UnclearError(
            f"{payer} paid, and others share it. Give `debt_transfer`: true if the user pays {payer} for the others too and gets it "
            f"back from them, false if everybody pays {payer} themselves"
        )
    if given.debt_transfer is False:
        # What the others had is not the user's money.
        parts = _portions(book, split, bill.minor, bill.currency, key(bill.payer)) if split else []
        mine = sum(p.preview for p in parts if p.who is None) if split else before.split.mine if before.split else 0
        if not mine:
            raise UnclearError("Nothing of it is the user's then. Suggest to delete it")
        return replace(bill, minor=mine), [] if shares else None
    if split:
        total, portions = _taken_over(book, split, bill)
        if total != bill.minor:
            raise UnclearError("Leave out what the payer had: `amount` is what the user owes them")
        return bill, portions
    if any(share.account == bill.payer.id for share in shares):
        raise UnclearError(f"{payer} is among those who share it. Give `split` without them too")
    return bill, None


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
        recorded, queued = book.similar(bill.currency.code, amount, at, kind, bill.payer.id if bill.lent else None)
        draft.similar += [t.id for t in recorded]
        draft.similar_lines += (render.transaction_line(book, t) for t in recorded[:3])
        draft.similar_lines += map(render.waiting_line, queued[:3])
    return draft


def _check(book: Book, given: Given, kind: Kind) -> None:
    if not given.amount.strip():
        raise UnclearError("Give the `amount`")
    if kind == "income" and any(map(bool, (given.split, given.paid_from, given.paid_by.strip(), given.event))):
        raise UnclearError(ONLY_EXPENSES)
    if not any(_payers(given)):
        own = render.listed((f"{one_line(a.name, 40)} {a.currency}" for a in book.own_accounts if not a.archived), 20)
        raise UnclearError(
            f"Give one of `account`, `paid_from`, or `paid_by` when somebody else paid. The user's accounts: {own}"
        )
    if not given.category.strip():
        raise UnclearError("Give a `category` from context")


def _payers(given: Given) -> tuple[bool, ...]:
    return tuple(map(bool, (given.account.strip(), given.paid_by.strip(), given.paid_from)))


def _bill(book: Book, given: Given, was: _Bill | None = None) -> _Bill:
    """What Claude said, and for a change what [was] there where it said nothing."""
    if sum(_payers(given)) > 1:
        raise UnclearError("Give only one of `account`, `paid_by` and `paid_from`")

    def amount(currency: Currency, where: str) -> int:
        if given.amount.strip() or was is None:
            return read_amount(book, given.amount, currency, where)
        if currency != was.currency:
            raise UnclearError(f"{one_line(where, 40)} is in {currency.code}. Give the amount in {currency.code}")
        return was.minor

    if was and not any(_payers(given)):
        minor = amount(was.currency, was.payer.name or "")
        if minor != was.minor and was.parts:
            raise UnclearError(f"It was paid from several accounts ({was.paid}). Give `paid_from` for the new amount too")
        return replace(was, minor=minor)
    if given.paid_by.strip():
        payer, currency = _lender(book, given.paid_by, given.amount or (was.currency.code if was else ""))
        name = payer.new or payer.name or ""
        paid = f"{name}{'' if payer.new is None else ' (new person)'} paid"
        return _Bill(amount(currency, name), currency, payer, paid, lent=True)
    first = book.account(given.paid_from[0].account if given.paid_from else given.account)
    if first.type == "debt":
        raise UnclearError(f'"{one_line(first.name, 40)}" is a person. If they paid, use `paid_by`')
    currency = book.currency_of(first)
    minor = amount(currency, first.name)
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
    if given.debt_transfer is True:
        total, portions = _taken_over(book, split, bill)
        return total, portions, [_portion_text(portions, bill.currency), _debt_transfer_text(book, replace(bill, minor=total))]
    if not split:
        return bill.minor, [], []
    portions = _portions(book, split, bill.minor, bill.currency, key(bill.payer) if bill.lent else ME)
    text = _portion_text(portions, bill.currency)
    if not bill.lent:
        shared = any(p.who is not None for p in portions)
        return (bill.minor, portions, [text]) if shared else (bill.minor, [], [])
    mine = sum(p.preview for p in portions if p.who is None)
    if not mine:
        raise UnclearError(
            "Nothing of it is the user's, so there is nothing to record. In an event, use save_event. "
            "If the user pays the others' parts back, `debt_transfer`"
        )
    payer = bill.payer.name or bill.payer.new
    explained = (
        f"The bill was {book.money(bill.minor, bill.currency.code)} ({text}). Only the user's share is recorded, as owed to "
        f"{payer}; the others pay {payer} themselves, which is not the user's money. If they pay the user instead, and the user pays "
        f"{payer} for them, this is wrong: delete it and save it again with `debt_transfer`"
    )
    return mine, [], [explained]


def _debt_transfer_text(book: Book, bill: _Bill) -> str:
    money = book.money(bill.minor, bill.currency.code)
    return f"Debt transfer: the user owes {shown(bill.payer)} {money}, the others owe their parts to the user"


def _taken_over(book: Book, given: Sequence[SplitPart], bill: _Bill) -> tuple[int, list[Portion]]:
    """Somebody paid for me and others, and I pay all of it back: what I owe them, and who owes how much of that to me. Nothing
    follows from the bill later, so every part is an amount of its own, as in the app.
    """
    payer = key(bill.payer)
    everybody = _portions(book, given, bill.minor, bill.currency, payer) if given and bill.lent else []
    portions = [p.model_copy(update={"rule": Exact(exact=p.preview)}) for p in everybody if p.who is None or key(p.who) != payer]
    if all(p.who is None for p in portions):
        raise UnclearError("`debt_transfer` needs `paid_by`, and in `split` those who now owe the user")
    return sum(p.preview for p in portions), portions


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
