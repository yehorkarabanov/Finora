"""The extract: what Claude may read of the phone's records, balances and the last year. It has a documented format of its own, so that a
change of the app's database doesn't break the server. Amounts are whole minor units of their currency, moments are milliseconds since
1970, both as in the app.

Unknown fields are ignored: an app newer than the server may send more.
"""

from datetime import date
from typing import Annotated, Literal

from pydantic import BaseModel, ConfigDict, Field

FORMAT = 1

type Moment = Annotated[int, Field(description="Milliseconds since 1970-01-01 UTC")]
type Minor = Annotated[int, Field(description="Whole minor units, 12595 for 125.95")]
type Revision = Annotated[int, Field(description="Grows with every change of the record; milliseconds of the last one will do")]


class Part(BaseModel):
    model_config = ConfigDict(extra="ignore")


class ExtractCurrency(Part):
    code: str
    scale: int = Field(ge=0, le=4)
    symbol: str


class Account(Part):
    """Also a debt: what one person owes me (above zero) or I owe them (below zero)."""

    id: int
    name: str
    type: Literal["bank", "cash", "savings", "investment", "debt", "other"]
    currency: str
    balance: Minor
    archived: bool = False
    rev: Revision = 0


class Category(Part):
    id: int
    name: str
    kind: Literal["expense", "income", "transfer"]
    parent: int | None = None
    rev: Revision = 0


class Tag(Part):
    id: int
    name: str
    rev: Revision = 0


class Exact(Part):
    exact: Minor


type Rule = Literal["equal"] | Exact
"""How a share was set: "equal" follows the bill, an exact one stays."""


class Share(Part):
    account: int = Field(description="The person's debt account")
    minor: Minor = Field(description="In the bill's currency")
    rule: Rule = "equal"
    recorded: Minor | None = Field(default=None, description="In the debt's currency, when that is another one")


class Split(Part):
    """Several people share an expense: one record, with the shares inside. When its account is somebody's debt, it is a debt
    transfer: that person paid for everybody in it, I owe them all of it, and the others owe their shares to me.
    """

    mine: Minor
    rule: Rule | None = Field(default="equal", description="null when I have no share")
    shares: list[Share]


class Payment(Part):
    account: int
    minor: Minor = Field(description="In the bill's currency")


class Transaction(Part):
    id: int
    kind: Literal["expense", "income", "transfer", "opening"]
    at: Moment
    rev: Revision
    account: int = Field(description="Where the money came from; for an income, where it came to")
    minor: Minor = Field(description="Above zero, except for an opening balance. In the account's currency")
    category: int | None = None
    note: str = ""
    tags: list[int] = []
    split: Split | None = None
    paid_from: list[Payment] = Field(default=[], description="When several accounts paid, the main one first")
    to: int | None = Field(default=None, description="For a transfer")
    received: Minor | None = Field(default=None, description="For a transfer, in the currency of `to`")
    event: int | None = Field(default=None, description="For a transfer, the event whose debts it settles")
    schedule: int | None = None


class Person(Part):
    id: int
    name: str
    account: int | None = Field(default=None, description="Their debt account, if there is one")


class EventShare(Part):
    person: int | None = Field(description="null is me")
    minor: Minor


class Purchase(Part):
    id: int
    payer: int | None = Field(default=None, description="null is me")
    currency: str
    minor: Minor
    at: Moment
    note: str = ""
    category: int | None = None
    transaction: int | None = Field(default=None, description="Mine: the expense it is")
    split: bool = Field(default=False, description="Whether it is in the debts already")
    shares: list[EventShare] = Field(default=[], description="Who had how much, as far as it is known")
    rev: Revision = 0


class Event(Part):
    id: int
    name: str
    people: list[Person] = Field(description="Without me")
    purchases: list[Purchase] = []
    settled: bool = False
    fewest_transfers: bool = False
    rev: Revision = 0


class Schedule(Part):
    """Something that repeats."""

    id: int
    name: str
    kind: Literal["expense", "income"]
    account: int
    minor: Minor
    category: int | None = None
    unit: Literal["day", "week", "month", "year"]
    every: int = Field(default=1, ge=1)
    start: date
    end: date | None = None
    next: date | None = None
    active: bool = True
    tags: list[int] = []
    rev: Revision = 0


class Extract(Part):
    """Gzipped, then encrypted with a key derived from Claude's own; the context is `extract/<user id>`."""

    format: Literal[1] = FORMAT
    records_id: str = Field(description="Changes when the phone's records are replaced: numbers may mean something else then")
    made_at: Moment
    since: date | None = Field(default=None, description="Transactions from this day on; null when all of them are here")
    zone: str = Field(description="Such as Europe/Warsaw")
    language: str = "en"
    currency: str = Field(description="The main one")
    currencies: list[ExtractCurrency]
    accounts: list[Account]
    categories: list[Category]
    tags: list[Tag] = []
    transactions: list[Transaction] = []
    events: list[Event] = []
    schedules: list[Schedule] = []
