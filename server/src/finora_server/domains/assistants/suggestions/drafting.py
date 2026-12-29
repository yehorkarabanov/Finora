"""What all suggestions are made with. Nothing is guessed: what doesn't fit is an [UnclearError] that says what to correct."""

import re
from collections.abc import Callable, Hashable, Sequence
from dataclasses import dataclass, field
from decimal import Decimal
from typing import Annotated, Literal, NoReturn, Protocol

from pydantic import BaseModel, BeforeValidator, ConfigDict, Field

from finora_server.contract.extract import Exact, Rule, Transaction
from finora_server.contract.suggestion import Data, Record, Ref, Target
from finora_server.domains.assistants.records import render
from finora_server.domains.assistants.records.book import Book, Id, UnclearError
from finora_server.domains.common.money import Currency, NotAnAmountError, parse_amount, plain
from finora_server.domains.common.text import key_of, one_line
from finora_server.domains.events.bill import Part, WrongSumError, divide

NOTE = 500
NAME = 60
TITLE = 200
MOST_WEIGHT = 1_000_000


def _as_text(value: object) -> object:
    return str(value) if isinstance(value, int | float) and not isinstance(value, bool) else value


Text = Annotated[str, BeforeValidator(_as_text)]
"""Models sometimes send 125.95 instead of "125.95"."""


class SplitPart(BaseModel):
    model_config = ConfigDict(extra="forbid", populate_by_name=True)

    what: str = ""
    amount: Text = "rest"
    people: dict[str, float] = Field(alias="for")


class PaidPart(BaseModel):
    model_config = ConfigDict(extra="forbid")

    account: str
    amount: Text = "rest"


class NewPurchase(BaseModel):
    model_config = ConfigDict(extra="forbid")

    id: str = ""
    payer: str = ""
    amount: Text = ""
    note: str | None = None
    date: str = ""
    category: str = ""
    split: list[SplitPart] | None = None


@dataclass(frozen=True, slots=True, kw_only=True)
class Common:
    """What Claude can say about every expense, income and transfer. An empty text is "not said", but an empty note or no tags
    remove what is there, so for these None is "not said".
    """

    id: str
    amount: str
    category: str
    date: str
    note: str | None
    tags: list[str] | None


@dataclass
class Draft:
    action: Literal["add", "change", "delete"]
    title: str
    data: Data | None = None
    target: Target | None = None
    preview: list[str] = field(default_factory=list)
    similar: list[int] = field(default_factory=list)
    similar_lines: list[str] = field(default_factory=list)


class Numbered(Protocol):
    @property
    def id(self) -> int: ...
    @property
    def rev(self) -> int: ...


class Named(Protocol):
    @property
    def id(self) -> int: ...
    @property
    def name(self) -> str: ...


class Changes[T: Data]:
    """Only what differs gets into the suggestion, with a line that says so."""

    def __init__(self, kind: type[T]) -> None:
        self._kind = kind
        self._fields: dict[str, object] = {}
        self.lines: list[str] = []

    def set(self, field: str, value: object, line: str = "") -> None:
        self._fields[field] = value
        if line:
            self.lines.append(line)

    def done(self) -> T:
        if not self._fields:
            raise UnclearError("Nothing would change")
        return self._kind.model_validate(self._fields)


def changed[T: Data](change: Changes[T], record: Record, before: Numbered, *, name: str, line: str) -> Draft:
    data = change.done()
    return Draft(
        "change",
        f"{name}: {', '.join(change.lines)}"[:TITLE],
        data,
        target_of(record, before),
        [line, *(f"  {text}" for text in change.lines)],
    )


def target_of(record: Record, before: Numbered) -> Target:
    return Target(record=record, id=before.id, rev=before.rev)


def gone(text: str) -> NoReturn:
    raise UnclearError(f'There is no record "{one_line(text, 20)}". Ids are like t12: get them from find')


# Expenses, incomes and transfers.


def existing(book: Book, text: str, kinds: Sequence[str]) -> Transaction:
    given = Id.read(text)
    if given and given.kind == "s":
        raise UnclearError(f"s{given.number} isn't recorded yet. Withdraw it with delete, then save it again")
    found = book.transactions.get(given.number) if given and given.kind == "t" else None
    if found is None:
        gone(text)
    if found.kind not in kinds:
        tool = {"transfer": "save_transfer", "opening": "the app"}.get(found.kind, "save_transaction")
        raise UnclearError(f"t{found.id} is {'an' if found.kind[0] in 'aeiou' else 'a'} {found.kind}: use {tool}")
    return found


def change_common[T: Data](book: Book, change: Changes[T], before: Transaction, given: Common) -> None:
    if given.category.strip():
        chosen = book.category(given.category, before.kind)
        if chosen.id != before.category:
            old = book.category_path(before.category) or "none"
            change.set("category", ref(chosen), f"category {old} → {book.category_path(chosen.id)}")
    if given.date.strip():
        at = book.read_moment(given.date)
        if at != before.at:
            change.set("at", at, f"date {book.moment(before.at):%Y-%m-%d %H:%M} → {book.moment(at):%Y-%m-%d %H:%M}")
    if given.note is not None and one_line(given.note, NOTE) != before.note:
        texts = (render.quoted(before.note) or "none", render.quoted(given.note) or "none")
        change.set("note", one_line(given.note, NOTE), "note " + " → ".join(texts))
    if given.tags is not None:
        refs = tag_refs(book, given.tags)
        if {r.id for r in refs} != set(before.tags) or any(r.new for r in refs):
            change.set("tags", refs, "tags " + (" ".join(f"#{r.name or r.new}" for r in refs) or "none"))


def note_and_tags(book: Book, given: Common) -> dict[str, object]:
    """Of a new one: only what there is."""
    fields: dict[str, object] = {}
    if note := one_line(given.note or "", NOTE):
        fields["note"] = note
    if tags := tag_refs(book, given.tags or []):
        fields["tags"] = tags
    return fields


def what_it_is(book: Book, t: Transaction) -> str:
    money = book.money(t.minor, book.code_of(t.account))
    if t.kind == "transfer":
        return f"{book.account_name(t.account)} → {book.account_name(t.to)} {money}"
    return f"{one_line(t.note, 60) or book.category_path(t.category) or t.kind} {money}"


# Names.


def ref(record: Named) -> Ref:
    return Ref(id=record.id, name=record.name)


def shown(side: Ref) -> str:
    return f"{side.new} (new person)" if side.new is not None else one_line(side.name or "", 40)


def key(side: Ref) -> str:
    return key_of(side.new) if side.new is not None else f"a{side.id}"


def clean_name(text: str) -> str:
    name = one_line(text, NAME)
    if not name:
        raise UnclearError("A name can't be empty")
    return name


def tag_refs(book: Book, names: list[str]) -> list[Ref]:
    known = {key_of(t.name): t for t in book.records.tags}
    refs: dict[str, Ref] = {}
    for name in names:
        clean = clean_name(name.lstrip("# "))
        tag = known.get(key_of(clean))
        refs[key_of(clean)] = ref(tag) if tag else Ref(new=clean)
    return list(refs.values())


# Amounts and shares.


def is_rest(text: str) -> bool:
    return text.strip().lower() in ("rest", "")


def named_currency(book: Book, amount: str) -> Currency | None:
    unit = re.sub(r"[\d\s.,-]", "", amount).casefold()
    if not unit:
        return None
    return next((c for c in book.currencies.values() if unit in (c.code.casefold(), c.symbol.casefold())), None)


def read_amount(book: Book, text: str, currency: Currency, where: str) -> int:
    named = named_currency(book, text)
    if named and named != currency:
        raise UnclearError(
            f"{one_line(where, 40)} is in {currency.code}, not {named.code}. Ask the user what was charged in {currency.code}, "
            f"or choose something in {named.code}"
        )
    try:
        return parse_amount(text, currency)
    except NotAnAmountError as error:
        raise UnclearError(str(error)) from None


def read_parts[P: Hashable](
    book: Book, given: Sequence[SplitPart], currency: Currency, find: Callable[[str], P]
) -> tuple[list[Part[P]], dict[P, list[str]]]:
    """The parts as [divide] takes them, and what everybody had."""
    parts: list[Part[P]] = []
    what: dict[P, list[str]] = {}
    for part in given:
        weights: dict[P, Decimal] = {}
        for name, weight in part.people.items():
            if not 0 <= weight <= MOST_WEIGHT:
                raise UnclearError("A weight is a number above 0, usually 1")
            if weight:
                who = find(name)
                weights[who] = weights.get(who, Decimal(0)) + Decimal(str(weight))
                if part.what.strip():
                    what.setdefault(who, []).append(one_line(part.what, 80))
        parts.append(Part(None if is_rest(part.amount) else read_amount(book, part.amount, currency, "The bill"), weights))
    return parts, what


def share_out[P: Hashable](total: int, parts: list[Part[P]], payer: P, currency: Currency) -> dict[P, int]:
    try:
        return divide(total, parts, payer)
    except WrongSumError as error:
        more = "more" if error.difference > 0 else "less"
        raise UnclearError(
            f"The parts are {plain(abs(error.difference), currency)} {more} than the bill of {plain(total, currency)}. "
            'Check the receipt: tips and discounts are parts too. One part can be "rest"'
        ) from None
    except ValueError as error:
        raise UnclearError(str(error)) from None


def rule_of(share: int, *, equal: bool) -> Rule:
    return "equal" if equal else Exact(exact=share)
