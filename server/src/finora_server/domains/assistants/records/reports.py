"""Everything Claude can read: the names, a search, totals."""

from collections import Counter, defaultdict
from collections.abc import Callable, Iterator, Mapping
from dataclasses import dataclass
from datetime import date
from itertools import groupby
from typing import Literal

from finora_server.contract.extract import Account, Transaction
from finora_server.domains.assistants.records import render
from finora_server.domains.assistants.records.book import Book, Id, UnclearError
from finora_server.domains.assistants.suggestions.drafting import gone
from finora_server.domains.common.money import plain
from finora_server.domains.common.text import key_of, one_line

PAGE = 20
SILENT_DAYS = 2
MOST_GROUPS = 40

type Kind = Literal["", "expense", "income", "transfer", "waiting", "repeating"]
type By = Literal["category", "month", "account", "person", "tag", "event", "balance"]


def context(book: Book) -> str:
    """All the names, so that a purchase takes two calls: this one and the one that saves it."""
    records = book.records
    made = book.moment(records.made_at)
    lines = [f"Today is {book.today:%Y-%m-%d, %A}. Main currency {records.currency}. Records as of {made:%Y-%m-%d %H:%M}."]
    if records.since is not None:
        lines.append(f"Transactions since {records.since}. Older ones are only on the phone.")
    if (book.today - made.date()).days >= SILENT_DAYS:
        lines.append("The phone hasn't sent changes for days: tell the user to open Finora if something is missing.")
    used = Counter(t.account for t in records.transactions[-500:])
    own = sorted((a for a in book.own_accounts if not a.archived), key=lambda a: -used[a.id])
    lines.append("Accounts: " + render.listed((f"{one_line(a.name, 40)} {a.currency}" for a in own), 40))
    twice = Counter(key_of(a.name) for a in book.debts if not a.archived)
    people = (
        f"{one_line(a.name, 40)} {a.currency}" + (f" (a{a.id})" if twice[key_of(a.name)] > 1 else "")
        for a in book.debts
        if not a.archived
    )
    lines.append("People: " + (render.listed(people, 60) or "none yet"))
    trees = ((kind, _category_tree(book, kind)) for kind in ("expense", "income", "transfer"))
    lines += [f"{kind.title()} categories: {tree}" for kind, tree in trees if tree]
    if records.tags:
        lines.append("Tags: " + render.listed((one_line(t.name, 30) for t in records.tags), 40))
    unsettled = [e for e in records.events if not e.settled]
    if unsettled:
        lines.append(
            "Open events: "
            + "; ".join(
                f"{one_line(e.name, 40)} (Me, {', '.join(one_line(p.name, 40) for p in e.people)})" for e in unsettled[:10]
            )
        )
    if book.waiting:
        lines.append(f"{len(book.waiting)} of your suggestions wait for the user's yes: find(kind=waiting)")
    return "\n".join(lines)


def _category_tree(book: Book, kind: str) -> str:
    chosen = [c for c in book.records.categories if c.kind == kind]
    children = defaultdict(list)
    for c in chosen:
        children[c.parent].append(c)

    def text(parent: int | None) -> Iterator[str]:
        for c in children[parent]:
            below = ", ".join(text(c.id))
            yield one_line(c.name, 40) + (f" ({below})" if below else "")

    return ", ".join(text(None))


@dataclass(frozen=True, slots=True)
class Filter:
    text: str = ""
    since: str = ""
    until: str = ""
    kind: str = ""
    account: str = ""
    person: str = ""
    category: str = ""
    tag: str = ""
    event: str = ""

    def of(self, book: Book) -> tuple[list[Transaction], date, date]:
        """The newest first."""
        start, end = book.period(self.since, self.until)
        if (first := book.records.since) is not None:
            if end < first:
                raise UnclearError(f"Transactions before {first} are only on the phone")
            # So that a total names the days it really has.
            start = max(start, first)
        tests: list[Callable[[Transaction], bool]] = [lambda t: start <= book.day(t.at) <= end]
        tests.append((lambda t: t.kind == self.kind) if self.kind else (lambda t: t.kind != "opening"))
        for name in (self.account, self.person):
            if name.strip():
                wanted = book.account(name).id
                tests.append(lambda t, wanted=wanted: wanted in _accounts_of(t))
        if self.category.strip():
            within = _category_ids(book, self.category, self.kind)
            tests.append(lambda t: t.category in within)
        if self.tag.strip():
            tags = {g.id for g in book.records.tags if key_of(g.name) == key_of(self.tag.lstrip("#"))}
            tests.append(lambda t: bool(tags.intersection(t.tags)))
        if self.event.strip():
            event_id = book.event(self.event).id
            tests.append(lambda t: t.event == event_id)
        if self.text.strip():
            tests.append(_text_test(book, self.text))
        found = [t for t in book.records.transactions if all(test(t) for test in tests)]
        return sorted(found, key=lambda t: (-t.at, -t.id)), start, end


def _accounts_of(t: Transaction) -> set[int | None]:
    return {t.account, t.to, *(p.account for p in t.paid_from), *(s.account for s in (t.split.shares if t.split else ()))}


def _category_ids(book: Book, name: str, kind: str) -> set[int]:
    problem: UnclearError | None = None
    for candidate in [kind] if kind else ["expense", "income", "transfer"]:
        try:
            return book.children[book.category(name, candidate).id]
        except UnclearError as error:
            problem = problem or error
    raise problem or UnclearError("No such category")


def _text_test(book: Book, text: str) -> Callable[[Transaction], bool]:
    words = key_of(text).split()

    def test(t: Transaction) -> bool:
        tags = " ".join(book.tags[g].name for g in t.tags if g in book.tags)
        everything = key_of(f"{t.note} {book.category_path(t.category)} {tags}")
        amount = render.transaction_line(book, t) if any(w[:1].isdigit() for w in words) else ""
        return all(w in everything or (w[:1].isdigit() and w.replace(",", ".") in amount) for w in words)

    return test


def find(book: Book, chosen: Filter, record_id: str = "", page: int = 1) -> str:
    if record_id.strip():
        return _details(book, record_id)
    if chosen.kind == "waiting":
        return "\n".join(map(render.waiting_line, book.waiting)) or "Nothing waits."
    if chosen.kind == "repeating":
        return "\n".join(render.schedule_line(book, s) for s in book.records.schedules) or "Nothing repeats."
    if chosen == Filter(event=chosen.event) and chosen.event.strip():
        return "\n".join(render.event_lines(book, book.event(chosen.event)))
    found, *_ = chosen.of(book)
    if not found:
        return "Nothing found."
    pages = -(-len(found) // PAGE)
    page = min(max(page, 1), pages)
    lines = [render.transaction_line(book, t) for t in found[(page - 1) * PAGE : page * PAGE]]
    if pages > 1:
        lines.append(f"Page {page} of {pages}, {len(found)} records. Narrow the search, or use summary for totals.")
    return "\n".join(lines)


def _details(book: Book, text: str) -> str:
    given = Id.read(text)
    show = _DETAILS.get(given.kind) if given else None
    return (show(book, given.number) if given and show else None) or gone(text)


def _transaction_details(book: Book, number: int) -> str | None:
    t = book.transactions.get(number)
    return None if t is None else render.transaction_line(book, t, with_time=True)


def _event_details(book: Book, number: int) -> str | None:
    e = book.events.get(number)
    return None if e is None else "\n".join(render.event_lines(book, e))


def _schedule_details(book: Book, number: int) -> str | None:
    s = book.schedules.get(number)
    return None if s is None else render.schedule_line(book, s)


def _account_details(book: Book, number: int) -> str | None:
    a = book.accounts.get(number)
    if a is None:
        return None
    archived = ", archived" if a.archived else ""
    return f"a{number} {render.quoted(a.name)} {a.type}, balance {book.money(a.balance, a.currency)}{archived}"


def _waiting_details(book: Book, number: int) -> str:
    found = next((w for w in book.waiting if w.seq == number), None)
    if found is None:
        return f"s{number} doesn't wait any more: the user has answered it, or it was withdrawn."
    return "\n".join([render.waiting_line(found), *found.suggestion.preview])


_DETAILS: Mapping[str, Callable[[Book, int], str | None]] = {
    "t": _transaction_details,
    "e": _event_details,
    "r": _schedule_details,
    "a": _account_details,
    "s": _waiting_details,
}


def summary(book: Book, by: By, chosen: Filter) -> str:
    if by == "balance":
        return _balances(book, chosen)
    if chosen.kind not in ("expense", "income"):
        raise UnclearError("Totals are for kind expense or income")
    found, start, end = chosen.of(book)
    totals: dict[str, Counter[str]] = defaultdict(Counter)
    counts: dict[str, Counter[str]] = defaultdict(Counter)
    records: Counter[str] = Counter()
    for t in found:
        code = book.code_of(t.account)
        groups = _groups(book, by, t, chosen.category)
        records[code] += bool(groups)
        for group, minor in groups:
            totals[code][group] += minor
            counts[code][group] += 1
    what = (
        "What the user paid for others"
        if by == "person"
        else ("Expenses, the user's own shares" if chosen.kind == "expense" else "Incomes")
    )
    lines = [f"{what}, {render.period_text(start, end)}, by {by}"]
    for code, groups in sorted(totals.items(), key=lambda g: -records[g[0]]):
        currency = book.currency(code)
        overall = "" if by == "tag" else f" {plain(groups.total(), currency)}"
        lines.append(f"{code}{overall} in {records[code]} records")
        ordered = sorted(groups.items()) if by == "month" else groups.most_common()
        lines += [f"{name} {plain(minor, currency)} ({counts[code][name]})" for name, minor in ordered[:MOST_GROUPS]]
        if len(ordered) > MOST_GROUPS:
            lines.append(f"and {len(ordered) - MOST_GROUPS} smaller ones")
    return "\n".join(lines) if totals else f"{lines[0]}: nothing."


def _groups(book: Book, by: By, t: Transaction, category: str) -> list[tuple[str, int]]:
    """Where a record belongs, and with how much."""
    if by == "person":
        return [(book.account_name(share.account), share.minor) for share in t.split.shares] if t.split else []
    names: list[str] = []
    match by:
        case "category":
            path = book.category_path(t.category)
            # Inside a chosen category its own parts are of interest, else only the top ones.
            names = [(path if category.strip() else path.split("/")[0]) or "no category"]
        case "month":
            names = [f"{book.day(t.at):%Y-%m}"]
        case "account":
            names = [book.account_name(t.account)]
        case "tag":
            names = [f"#{one_line(book.tags[tag].name, 30)}" for tag in t.tags if tag in book.tags]
        case "event":
            names = [one_line(e.name, 40) for e in book.records.events if e.id == t.event]
        case "balance":
            pass
    return [(name, book.my_part(t)) for name in names]


def _balances(book: Book, chosen: Filter) -> str:
    if chosen.event.strip():
        return "\n".join(render.event_lines(book, book.event(chosen.event)))
    if any((chosen.since, chosen.until, chosen.category, chosen.tag)):
        raise UnclearError("by=balance is what there is now, by account and person. For a period use another `by`")
    if name := chosen.person.strip() or chosen.account.strip():
        return _account_details(book, book.account(name).id) or gone(name)

    def group(accounts: list[Account], title: str) -> Iterator[str]:
        shown = sorted((a for a in accounts if not a.archived and (a.balance or a.type != "debt")), key=lambda a: a.currency)
        if shown:
            yield title
        for code, some in groupby(shown, key=lambda a: a.currency):
            yield f"{code}: " + ", ".join(f"{one_line(a.name, 40)} {plain(a.balance, book.currency(code))}" for a in some)

    lines = [
        *group(book.own_accounts, "Accounts"),
        *group(book.debts, "People: above zero they owe the user, below zero the user owes them"),
    ]
    return "\n".join(lines) or "No accounts yet."
