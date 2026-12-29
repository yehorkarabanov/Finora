"""Short lines for Claude instead of JSON: a record takes a third of the tokens. Text from records is cut and kept on one line."""

from collections.abc import Iterable
from datetime import date

from finora_server.contract.extract import Event, Purchase, Schedule, Transaction
from finora_server.domains.assistants.records.book import Book, Waiting
from finora_server.domains.common.money import plain
from finora_server.domains.common.text import one_line
from finora_server.domains.events.settlement import fewest_transfers


def quoted(text: str) -> str:
    return f'"{one_line(text, 80)}"' if text.strip() else ""


def joined(*parts: str) -> str:
    return " · ".join(part for part in parts if part)


def transaction_line(book: Book, t: Transaction, *, with_time: bool = False) -> str:
    code = book.code_of(t.account)
    when = f"{book.moment(t.at):%Y-%m-%d %H:%M}" if with_time else f"{book.day(t.at)}"
    if t.kind == "transfer":
        target = book.accounts.get(t.to or 0)
        other = target is not None and target.currency != code
        received = f" → {book.money(t.received, target.currency)}" if other and t.received is not None else ""
        route = f"{book.account_name(t.account)} → {book.account_name(t.to)}"
    else:
        received, route = "", book.account_name(t.account)
    event = book.events.get(t.event or 0)
    return joined(
        f"t{t.id} {when} {t.kind} {book.money(t.minor, code)}{received}",
        book.category_path(t.category),
        paid_from(book, t) or route,
        quoted(t.note),
        " ".join(f"#{one_line(book.tags[g].name, 30)}" for g in t.tags if g in book.tags),
        shares(book, t, code),
        f"event {one_line(event.name, 40)}" if event else "",
        "repeats" if t.schedule is not None and with_time else "",
    )


def paid_from(book: Book, t: Transaction) -> str:
    code = book.code_of(t.account)
    return " + ".join(f"{book.account_name(p.account)} {plain(p.minor, book.currency(code))}" for p in t.paid_from)


def shares(book: Book, t: Transaction, code: str) -> str:
    if t.split is None:
        return ""
    currency = book.currency(code)
    everybody = [("Me", t.split.mine), *((book.account_name(s.account), s.minor) for s in t.split.shares)]
    text = ", ".join(f"{name} {plain(minor, currency)}" for name, minor in everybody if minor)
    payer = book.accounts.get(t.account)
    return f"debt transfer: {text}" if payer and payer.type == "debt" else text


def waiting_line(waiting: Waiting) -> str:
    s = waiting.suggestion
    return f"s{waiting.seq} waits for the user's yes: {s.action} {one_line(s.title, 120)}"


def schedule_line(book: Book, s: Schedule) -> str:
    code = book.code_of(s.account)
    every = f"every {s.every} {s.unit}s" if s.every > 1 else f"every {s.unit}"
    return joined(
        f"r{s.id} {quoted(s.name)} {s.kind} {book.money(s.minor, code)} {every}",
        book.category_path(s.category),
        book.account_name(s.account),
        f"next {s.next}" if s.next and s.active else "",
        "" if s.active else "paused",
    )


def names_of(event: Event) -> dict[int | None, str]:
    return {None: "Me"} | {p.id: one_line(p.name, 40) for p in event.people}


def event_lines(book: Book, event: Event) -> list[str]:
    names = names_of(event)
    lines: list[str] = [
        f"e{event.id} {quoted(event.name)}{', settled' if event.settled else ''}. People: {', '.join(names.values())}",
        *(purchase_line(book, p, names) for p in event.purchases),
    ]
    paid_back = _paid_back(book, event)
    for code, balances in event_balances(event).items():
        currency = book.currency(code)
        lines.append(
            f"Paid minus had, {code}: " + ", ".join(f"{names.get(p, '?')} {plain(m, currency)}" for p, m in balances.items())
        )
        lines += (
            f"Paid back: {names.get(a, '?')} → {names.get(b, '?')} {plain(minor, currency)}"
            for a, b, minor in paid_back.get(code, [])
        )
        lines += to_be_even(book, event, code)
    if any(not p.shares for p in event.purchases):
        lines.append("Purchases without shares are not in the balances yet.")
    return lines


def to_be_even(book: Book, event: Event, only: str = "") -> list[str]:
    """Who gives whom how much, by currency. The app shows the same payments when the event has the fewest of them switched on."""
    names, paid_back = names_of(event), _paid_back(book, event)
    lines: list[str] = []
    how = "" if event.fewest_transfers else " in the fewest payments"
    for code, balances in event_balances(event).items():
        if only not in ("", code):
            continue
        for a, b, minor in paid_back.get(code, []):
            balances[a], balances[b] = balances.get(a, 0) + minor, balances.get(b, 0) - minor
        currency = book.currency(code)
        payments = [f"{names.get(a, '?')} → {names.get(b, '?')} {plain(m, currency)}" for a, b, m in fewest_transfers(balances)]
        if payments:
            lines.append(f"To be even{how}: {', '.join(payments)}")
    return lines


def purchase_line(book: Book, p: Purchase, names: dict[int | None, str]) -> str:
    currency = book.currency(p.currency)
    return joined(
        f"p{p.id} {book.day(p.at)} {names.get(p.payer, '?')} paid {book.money(p.minor, p.currency)}",
        quoted(p.note),
        book.category_path(p.category),
        ", ".join(f"{names.get(s.person, '?')} {plain(s.minor, currency)}" for s in p.shares) or "nobody said who had what",
    )


def event_balances(event: Event) -> dict[str, dict[int | None, int]]:
    """What each person paid minus what they had, by currency. Me is None."""
    result: dict[str, dict[int | None, int]] = {}
    for p in event.purchases:
        if not p.shares:
            continue
        balances = result.setdefault(p.currency, dict.fromkeys([None, *(person.id for person in event.people)], 0))
        balances[p.payer] = balances.get(p.payer, 0) + sum(s.minor for s in p.shares)
        for share in p.shares:
            balances[share.person] = balances.get(share.person, 0) - share.minor
    return result


def _paid_back(book: Book, event: Event) -> dict[str, list[tuple[int | None, int | None, int]]]:
    """Who gave whom how much, by currency. Between two debts it isn't money: the app moves them to have fewer payments."""
    people = {p.account: p.id for p in event.people if p.account is not None}
    result: dict[str, list[tuple[int | None, int | None, int]]] = {}
    for t in book.records.transactions:
        if t.kind == "transfer" and t.event == event.id and (t.account in people) != (t.to in people):
            code = book.code_of(t.account if t.account in people else t.to or 0)
            minor = t.received if t.to in people and t.received is not None else t.minor
            result.setdefault(code, []).append((people.get(t.account), people.get(t.to), minor))
    return result


def period_text(start: date, end: date) -> str:
    if start == date.min and end == date.max:
        return "all time"
    return f"{'the beginning' if start == date.min else start} – {'today' if end == date.max else end}"


def listed(names: Iterable[str], most: int) -> str:
    names = list(names)
    more = f" and {len(names) - most} more" if len(names) > most else ""
    return ", ".join(names[:most]) + more
