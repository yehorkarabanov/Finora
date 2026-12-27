"""A shared event is a list that only grows. Everybody adds to it, and everybody works out the same event from it.

Every entry is encrypted with the event's key; the context is `event/<event id>/<entry id>`. Of two entries about the same person,
purchase or payment the later one counts. The order is the server's.
"""

from collections.abc import Iterable
from dataclasses import dataclass, field
from decimal import Decimal
from typing import Annotated, Literal

from pydantic import BaseModel, ConfigDict, Field, TypeAdapter

from finora_server.contract.copy import Minor, Moment
from finora_server.settle import Settlement, fewest_transfers
from finora_server.split import Part as SplitPart
from finora_server.split import check, divide

type Id = Annotated[str, Field(pattern=r"^[A-Za-z0-9_-]{4,32}$")]
"""Short enough for a button of the Telegram bot."""


class Part(BaseModel):
    model_config = ConfigDict(extra="ignore")


class About(Part):
    type: Literal["event"] = "event"
    name: str = Field(max_length=200)
    settled: bool = False
    currency: str = Field(default="", description="For a purchase that doesn't name one")
    currencies: dict[str, int] = Field(default={}, description="Decimals of the currencies that may be used, by code")


class Person(Part):
    """Everybody is one, also the event's owner."""

    type: Literal["person"] = "person"
    id: Id
    name: str = Field(max_length=200)
    user: str | None = Field(default=None, description="Their account on this server, if they have one")
    removed: bool = False


class Shared(Part):
    minor: Minor | None = Field(default=None, description='null for "the rest"')
    what: str = Field(default="", max_length=200)
    people: dict[Id, float] = Field(description="Who shares it, with a weight")


class Purchase(Part):
    type: Literal["purchase"] = "purchase"
    id: Id
    payer: Id
    minor: Minor = Field(gt=0)
    currency: str
    at: Moment
    note: str = Field(default="", max_length=500)
    parts: list[Shared] = Field(default=[], description="Who had what; empty for equally among everybody")
    removed: bool = False


class Paid(Part):
    """Money that went from one person to another to be even."""

    type: Literal["paid"] = "paid"
    id: Id
    payer: Id
    receiver: Id
    minor: Minor = Field(gt=0)
    currency: str
    at: Moment
    removed: bool = False


type Entry = Annotated[About | Person | Purchase | Paid, Field(discriminator="type")]
ENTRY: TypeAdapter[About | Person | Purchase | Paid] = TypeAdapter(Entry)


@dataclass
class SharedEvent:
    about: About = field(default_factory=lambda: About(name=""))
    people: dict[str, Person] = field(default_factory=dict)
    purchases: dict[str, Purchase] = field(default_factory=dict)
    payments: dict[str, Paid] = field(default_factory=dict)
    authors: dict[str, str] = field(default_factory=dict)
    """Who added a purchase or payment first: a guest may change only their own."""

    @classmethod
    def of(cls, entries: Iterable[tuple[str, About | Person | Purchase | Paid]]) -> SharedEvent:
        """From (author, entry) in the server's order."""
        event = cls()
        for author, entry in entries:
            match entry:
                case About():
                    event.about = entry
                case Person():
                    event.people[entry.id] = entry
                case Purchase():
                    event.purchases[entry.id] = entry
                    event.authors.setdefault(entry.id, author)
                case Paid():
                    event.payments[entry.id] = entry
                    event.authors.setdefault(entry.id, author)
        return event

    @property
    def present(self) -> list[Person]:
        return [p for p in self.people.values() if not p.removed]

    def name_of(self, person_id: str) -> str:
        found = self.people.get(person_id)
        return found.name if found else "?"

    def shares(self, purchase: Purchase) -> dict[str, int]:
        """Who had how much. Equally among everybody when nobody said, or when what they said doesn't add up."""
        parts = [SplitPart(p.minor, {who: Decimal(str(w)) for who, w in p.people.items() if w > 0}) for p in purchase.parts]
        try:
            check(purchase.minor, parts)
        except ValueError:
            everybody = [p.id for p in self.present] or [purchase.payer]
            parts = [SplitPart(None, dict.fromkeys(everybody, Decimal(1)))]
        return divide(purchase.minor, parts, purchase.payer)

    def balances(self) -> dict[str, dict[str, int]]:
        """By currency, what each person is still to get, below zero what they are to pay."""
        result: dict[str, dict[str, int]] = {}

        def add(currency: str, person: str, minor: int) -> None:
            of_currency = result.setdefault(currency, dict.fromkeys(self.people, 0))
            of_currency[person] = of_currency.get(person, 0) + minor

        for purchase in self.purchases.values():
            if not purchase.removed:
                add(purchase.currency, purchase.payer, purchase.minor)
                for person, minor in self.shares(purchase).items():
                    add(purchase.currency, person, -minor)
        for payment in self.payments.values():
            if not payment.removed:
                add(payment.currency, payment.payer, payment.minor)
                add(payment.currency, payment.receiver, -payment.minor)
        return result

    def to_be_even(self) -> dict[str, list[Settlement[str]]]:
        return {currency: fewest_transfers(balances) for currency, balances in self.balances().items()}
