"""One user's records as Claude sees them: the opened extract and what already waits for a yes. Lives as long as a request."""

import calendar
import re
from collections import defaultdict
from collections.abc import Iterable
from dataclasses import dataclass, field
from datetime import UTC, date, datetime, time, timedelta
from functools import cached_property
from zoneinfo import ZoneInfo, ZoneInfoNotFoundError

from finora_server.contract.extract import Account, Category, Event, Extract, Person, Schedule, Tag, Transaction
from finora_server.contract.suggestion import Suggestion
from finora_server.domains.common.money import Currency, with_code
from finora_server.domains.common.text import key_of, one_line

ME = "me"
_ME_NAMES = {"me", "i", "myself", "я"}
DEEPEST = 5
"""Categories inside categories: the app has fewer, but a wrong extract must not go round in circles."""


class UnclearError(Exception):
    """Something Claude has to ask or correct. The message is for Claude."""


@dataclass(frozen=True, slots=True)
class Waiting:
    seq: int
    suggestion: Suggestion


@dataclass(frozen=True, slots=True)
class Id:
    """Such as t123: what kind of record, and its number."""

    kind: str
    number: int

    @classmethod
    def read(cls, text: str) -> Id | None:
        found = re.fullmatch(r"([tepacgrs])(\d{1,18})", text.strip().lower())
        return cls(found[1], int(found[2])) if found else None


@dataclass
class Book:
    records: Extract
    waiting: list[Waiting] = field(default_factory=list)
    now: datetime = field(default_factory=lambda: datetime.now(UTC))

    # Looking things up.

    @cached_property
    def zone(self) -> ZoneInfo:
        try:
            return ZoneInfo(self.records.zone)
        except ZoneInfoNotFoundError, ValueError:
            return ZoneInfo("UTC")

    @cached_property
    def today(self) -> date:
        return self.now.astimezone(self.zone).date()

    @cached_property
    def currencies(self) -> dict[str, Currency]:
        return {c.code: Currency(c.code, c.scale, c.symbol) for c in self.records.currencies}

    @cached_property
    def accounts(self) -> dict[int, Account]:
        return {a.id: a for a in self.records.accounts}

    @cached_property
    def categories(self) -> dict[int, Category]:
        return {c.id: c for c in self.records.categories}

    @cached_property
    def tags(self) -> dict[int, Tag]:
        return {t.id: t for t in self.records.tags}

    @cached_property
    def transactions(self) -> dict[int, Transaction]:
        return {t.id: t for t in self.records.transactions}

    @cached_property
    def events(self) -> dict[int, Event]:
        return {e.id: e for e in self.records.events}

    @cached_property
    def schedules(self) -> dict[int, Schedule]:
        return {s.id: s for s in self.records.schedules}

    @property
    def own_accounts(self) -> list[Account]:
        return [a for a in self.records.accounts if a.type != "debt"]

    @property
    def debts(self) -> list[Account]:
        return [a for a in self.records.accounts if a.type == "debt"]

    def currency(self, code: str) -> Currency:
        found = self.currencies.get(code.strip().upper())
        if found is None:
            raise UnclearError(f'Unknown currency "{one_line(code, 10)}". Use a code such as {self.records.currency}')
        return found

    def currency_of(self, account: Account) -> Currency:
        return self.currency(account.currency)

    def code_of(self, account_id: int) -> str:
        found = self.accounts.get(account_id)
        return found.currency if found else self.records.currency

    def money(self, minor: int, code: str) -> str:
        return with_code(minor, self.currency(code))

    def day(self, at: int) -> date:
        return self.moment(at).date()

    def moment(self, at: int) -> datetime:
        return datetime.fromtimestamp(at / 1000, self.zone)

    def category_path(self, category_id: int | None) -> str:
        names: list[str] = []
        while (found := self.categories.get(category_id or 0)) and len(names) < DEEPEST:
            names.insert(0, one_line(found.name, 40))
            category_id = found.parent
        return "/".join(names)

    def account_name(self, account_id: int | None) -> str:
        found = self.accounts.get(account_id or 0)
        return one_line(found.name, 40) if found else "a removed account"

    # Names. An unknown or ambiguous one is a question, never a guess.

    def account(self, text: str, *, debts: bool = True, currency: str | None = None) -> Account:
        choices = self.records.accounts if debts else self.own_accounts
        found = self._accounts_called(text, choices)
        if len(found) > 1:
            found = [a for a in found if not a.archived] or found
        if len(found) > 1 and currency is not None:
            found = [a for a in found if a.currency == currency] or found
        if len(found) == 1:
            return found[0]
        if found:
            raise UnclearError(f'"{one_line(text, 40)}" may be {self._choice(found, "a")}. Use the id')
        shown = ", ".join(f"{one_line(a.name, 40)} {a.currency}" for a in choices if not a.archived)
        raise UnclearError(f'There is no account "{one_line(text, 40)}". There are: {shown[:600]}')

    def _accounts_called(self, text: str, choices: list[Account]) -> list[Account]:
        """Also as the lists here write them, with the currency behind: "Cash PLN"."""
        name, _, code = text.strip().rpartition(" ")
        return _matches(text, choices, "a") or [a for a in _matches(name, choices, "a") if a.currency == code.upper()]

    def person(self, text: str, currency: str) -> Account | None:
        """The debt of this person, None when there is none yet."""
        found = self._accounts_called(text, self.debts)
        if len(found) > 1:
            found = [a for a in found if not a.archived] or found
        if len(found) > 1:
            found = [a for a in found if a.currency == currency] or found
        if len(found) > 1:
            raise UnclearError(f'"{one_line(text, 40)}" may be {self._choice(found, "a")}. Ask the user, then use the id')
        if not found and self._accounts_called(text, self.own_accounts):
            raise UnclearError(f'"{one_line(text, 40)}" is the user\'s own account, not a person')
        return found[0] if found else None

    def category(self, text: str, kind: str) -> Category:
        *parents, name = [part for part in re.split(r"\s*[/>→]\s*", text.strip()) if part] or [""]
        choices = [c for c in self.records.categories if c.kind == kind]
        found = _matches(name, choices, "c")
        if parents:
            found = [c for c in found if key_of(parents[-1]) in key_of(self.category_path(c.parent))]
        if len(found) == 1:
            return found[0]
        if found:
            raise UnclearError(f'"{one_line(text, 40)}" may be {self._choice(found, "c")}. Use the id')
        shown = ", ".join(self.category_path(c.id) for c in choices)
        raise UnclearError(f'There is no {kind} category "{one_line(text, 40)}". There are: {shown[:1200]}')

    def event(self, text: str) -> Event:
        found = _matches(text, self.records.events, "e")
        if len(found) > 1:
            found = [e for e in found if not e.settled] or found
        if len(found) == 1:
            return found[0]
        if found:
            raise UnclearError(f'"{one_line(text, 40)}" may be {self._choice(found, "e")}. Use the id')
        shown = ", ".join(one_line(e.name, 40) for e in self.records.events[-20:])
        raise UnclearError(f'There is no event "{one_line(text, 40)}". There are: {shown or "none"}')

    def person_of(self, event: Event, text: str) -> Person | None:
        """None is me."""
        if is_me(text):
            return None
        found = _matches(text, event.people, "")
        if len(found) == 1:
            return found[0]
        names = ", ".join(one_line(p.name, 40) for p in event.people)
        raise UnclearError(f'"{one_line(text, 40)}" is not one person of {one_line(event.name, 40)}. There are: Me, {names}')

    def _choice(self, found: Iterable[Account | Category | Event], letter: str) -> str:
        def detail(record: Account | Category | Event) -> str:
            if isinstance(record, Account):
                return f"{one_line(record.name, 40)} {self.money(record.balance, record.currency)}"
            return self.category_path(record.id) if isinstance(record, Category) else one_line(record.name, 40)

        return " or ".join(f"{detail(r)} ({letter}{r.id})" for r in list(found)[:8])

    # Dates.

    def read_moment(self, text: str) -> int:
        """Reads "today", "yesterday", "2026-12-24" or "2026-12-24 18:30"; empty is now. In the phone's time zone."""
        words = text.strip().lower()
        if not words:
            return int(self.now.timestamp() * 1000)
        day_text, _, time_text = words.replace("t", " ", 1).partition(" ") if words[:1].isdigit() else words.partition(" ")
        day = self.read_day(day_text)
        try:
            clock = time.fromisoformat(time_text.strip()) if time_text.strip() else None
        except ValueError:
            raise UnclearError(f'"{one_line(text, 40)}" is not a time. Write it like 2026-12-24 18:30') from None
        now = self.now.astimezone(self.zone)
        if clock is None:
            clock = now.time() if day == self.today else time(12)
        at = datetime.combine(day, clock.replace(tzinfo=None), self.zone)
        if at > now + timedelta(minutes=5):
            raise UnclearError(
                f"{at:%Y-%m-%d %H:%M} is in the future, and today is {self.today}. What repeats goes to save_setup"
            )
        return int(min(at, now).timestamp() * 1000)

    def read_day(self, text: str) -> date:
        words = text.strip().lower()
        if words in ("today", "yesterday"):
            return self.today - timedelta(days=words == "yesterday")
        try:
            return date.fromisoformat(words)
        except ValueError:
            raise UnclearError(f'"{one_line(text, 40)}" is not a date. Write it like 2026-12-24') from None

    def period(self, since: str, until: str) -> tuple[date, date]:
        """A month ("2026-12") or a year ("2026") may stand for its first or last day."""

        def edge(text: str, *, last: bool) -> date:
            if found := re.fullmatch(r"(\d{4})(?:-(\d{2}))?", text.strip()):
                year, month = int(found[1]), int(found[2] or (12 if last else 1))
                if month in calendar.Month and year:
                    return date(year, month, calendar.monthrange(year, month)[1] if last else 1)
            return self.read_day(text)

        start = edge(since, last=False) if since.strip() else date.min
        end = edge(until, last=True) if until.strip() else date.max
        if start > end:
            raise UnclearError("`since` is after `until`")
        return start, end

    # What a transaction means.

    def my_part(self, t: Transaction) -> int:
        """An expense counts with my share, as in the app."""
        return t.split.mine if t.split else t.minor

    def similar(
        self, currency: str, minor: int, at: int, kind: str, lender: int | None = None
    ) -> tuple[list[Transaction], list[Waiting]]:
        """The same amount about the same day: maybe the same purchase, recorded from another source. What two people paid isn't."""
        day = self.day(at)

        def near(other: int) -> bool:
            return abs((self.day(other) - day).days) <= 1

        recorded = [
            t
            for t in self.records.transactions
            if t.kind == kind
            and t.minor == minor
            and near(t.at)
            and self.code_of(t.account) == currency
            and (lender in (None, t.account) or self.accounts[t.account].type != "debt")
        ]
        queued = [
            w
            for w in self.waiting
            if w.suggestion.action == "add"
            and w.suggestion.data is not None
            and w.suggestion.data.record == "transaction"
            and (w.suggestion.data.kind, w.suggestion.data.minor, w.suggestion.data.currency) == (kind, minor, currency)
            and near(w.suggestion.data.at or 0)
        ]
        return recorded, queued

    @cached_property
    def children(self) -> dict[int, set[int]]:
        """Every category with the ones below it, itself included."""
        below: dict[int, set[int]] = defaultdict(set)
        for category in self.records.categories:
            current: int | None = category.id
            for _ in range(DEEPEST):
                if current is None:
                    break
                below[current].add(category.id)
                current = self.categories[current].parent if current in self.categories else None
        return below


def is_me(text: str) -> bool:
    return key_of(text) in _ME_NAMES


def _matches[T: (Account, Category, Tag, Event, Person)](text: str, choices: Iterable[T], letter: str) -> list[T]:
    """By id, else by the whole name, else by whole words of it."""
    choices = list(choices)
    given = Id.read(text) if letter else None
    if given and given.kind == letter and (by_id := [c for c in choices if c.id == given.number]):
        return by_id
    wanted = key_of(text)
    if not wanted:
        return []
    if exact := [c for c in choices if key_of(c.name) == wanted]:
        return exact
    words = re.compile(rf"(?<!\w){re.escape(wanted)}(?!\w)")
    return [c for c in choices if words.search(key_of(c.name))]
