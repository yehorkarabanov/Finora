"""What all suggestions are made with. Nothing is guessed: what doesn't fit is an [Unclear] that says what to correct."""

import re
from collections.abc import Callable, Sequence
from dataclasses import dataclass, field
from decimal import Decimal
from typing import Annotated, Any, Literal

from pydantic import BaseModel, BeforeValidator, ConfigDict, Field

from finora_server.ai.book import Book, Unclear
from finora_server.contract.copy import Exact, Rule, Transaction
from finora_server.contract.suggestion import (
    Data,
    Ref,
    Target,
)
from finora_server.money import Currency, NotAnAmount, parse_amount, plain
from finora_server.split import Part, WrongSum, divide
from finora_server.text import key_of, one_line

NOTE = 500
NAME = 60

Text = Annotated[str, BeforeValidator(lambda v: str(v) if isinstance(v, int | float) and not isinstance(v, bool) else v)]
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


@dataclass
class Draft:
    action: Literal["add", "change", "delete"]
    title: str
    data: Data | None = None
    target: Target | None = None
    preview: list[str] = field(default_factory=list)
    similar: list[int] = field(default_factory=list)
    similar_lines: list[str] = field(default_factory=list)


class Changes:
    """Only what differs gets into the suggestion, with a line that says so."""

    def __init__(self, kind: type[BaseModel]) -> None:
        self._kind, self._fields = kind, {}
        self.lines: list[str] = []

    def set(self, field: str, value: object, line: str = "") -> None:
        self._fields[field] = value
        if line:
            self.lines.append(line)

    def done(self) -> Any:
        if not self._fields:
            raise Unclear("Nothing would change")
        return self._kind(**self._fields)


def changed(change: Changes, record: Any, before: Any, head: str) -> Draft:
    data = change.done()
    return Draft(
        "change",
        f"{one_line(before.name, 60)}: {', '.join(change.lines)}"[:200],
        data,
        Target(record=record, id=before.id, rev=before.rev),
        [head, *(f"  {line}" for line in change.lines)],
    )


def gone(text: str) -> Any:
    raise Unclear(f'There is no record "{text}"')


def what_it_is(book: Book, t: Transaction) -> str:
    code = book.accounts[t.account].currency if t.account in book.accounts else book.copy.currency
    if t.kind == "transfer":
        return f"{book.account_name(t.account)} → {book.account_name(t.to)} {book.money(t.minor, code)}"
    return f"{one_line(t.note, 60) or book.category_path(t.category) or t.kind} {book.money(t.minor, code)}"


def ref(record: Any) -> Ref:
    return Ref(id=record.id, name=record.name)


def shown(side: Ref) -> str:
    return one_line(side.name or "", 40) if side.id else f"{side.new} (new person)"


def key(side: Ref) -> str:
    return f"a{side.id}" if side.id else key_of(side.new or "")


def clean_name(text: str) -> str:
    name = one_line(text, NAME)
    if not name:
        raise Unclear("A name can't be empty")
    return name


def tag_refs(book: Book, names: list[str]) -> list[Ref]:
    known = {key_of(t.name): t for t in book.copy.tags}
    refs: dict[str, Ref] = {}
    for name in names:
        clean = clean_name(name.lstrip("# "))
        tag = known.get(key_of(clean))
        refs[key_of(clean)] = ref(tag) if tag else Ref(new=clean)
    return list(refs.values())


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
        raise Unclear(
            f"{one_line(where, 40)} is in {currency.code}, not {named.code}. Ask the user what was charged in {currency.code}, or choose something in {named.code}"
        )
    try:
        return parse_amount(text, currency)
    except NotAnAmount as error:
        raise Unclear(str(error)) from None


def read_parts[P](
    book: Book, given: Sequence[SplitPart], total: int, currency: Currency, find: Callable[[str], P]
) -> tuple[list[Part[P]], dict[P, list[str]]]:
    parts: list[Part[P]] = []
    what: dict[P, list[str]] = {}
    for part in given:
        weights: dict[P, Decimal] = {}
        for name, weight in part.people.items():
            if not 0 <= weight <= 1_000_000:
                raise Unclear("A weight is a number above 0, usually 1")
            if weight:
                who = find(name)
                weights[who] = weights.get(who, Decimal(0)) + Decimal(str(weight))
                if part.what.strip():
                    what.setdefault(who, []).append(one_line(part.what, 80))
        parts.append(Part(None if is_rest(part.amount) else read_amount(book, part.amount, currency, "The bill"), weights))
    return parts, what


def share_out[P](total: int, parts: list[Part[P]], payer: P, currency: Currency) -> dict[P, int]:
    try:
        return divide(total, parts, payer)
    except WrongSum as error:
        more = "more" if error.difference > 0 else "less"
        raise Unclear(
            f"The parts are {plain(abs(error.difference), currency)} {more} than the bill of {plain(total, currency)}. "
            'Check the receipt: tips and discounts are parts too. One part can be "rest"'
        ) from None
    except ValueError as error:
        raise Unclear(str(error)) from None


def rule_of(equal: bool, share: int) -> Rule:
    return "equal" if equal else Exact(exact=share)
