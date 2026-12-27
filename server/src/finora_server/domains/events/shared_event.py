"""An event as everybody works it out from its entries: who is in it, what was bought, who owes whom."""

from collections.abc import Iterable, Mapping
from dataclasses import dataclass, field
from decimal import Decimal

from finora_server.contract.event import About, Content, Paid, Person, Purchase
from finora_server.domains.common.money import SYMBOLS, Currency
from finora_server.domains.events.bill import Part, check, divide
from finora_server.domains.events.settlement import Settlement, fewest_transfers


def parts_of(purchase: Purchase) -> list[Part[str]]:
    return [Part(p.minor, {who: Decimal(str(w)) for who, w in p.people.items() if w > 0}) for p in purchase.parts]


@dataclass(slots=True)
class Sums:
    """Of one person, in one currency."""

    paid: int = 0
    """For purchases."""
    had: int = 0
    gave: int = 0
    """To the others, to be even."""
    got: int = 0

    @property
    def balance(self) -> int:
        """What they are still to get, below zero what they are to pay."""
        return self.paid - self.had + self.gave - self.got


@dataclass
class SharedEvent:
    about: About = field(default_factory=lambda: About(name=""))
    people: dict[str, Person] = field(default_factory=dict)
    purchases: dict[str, Purchase] = field(default_factory=dict)
    payments: dict[str, Paid] = field(default_factory=dict)
    authors: dict[str, str] = field(default_factory=dict)
    """Who added a purchase or payment first: a guest may change only their own."""

    @classmethod
    def of(cls, entries: Iterable[tuple[str, Content]]) -> SharedEvent:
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

    @property
    def currencies(self) -> Mapping[str, int]:
        """Decimals of those that may be used, by code."""
        return self.about.currencies or {self.about.currency or "EUR": 2}

    @property
    def main_currency(self) -> str:
        """For a purchase that doesn't name one."""
        return self.about.currency if self.about.currency in self.currencies else next(iter(self.currencies))

    def currency(self, code: str) -> Currency:
        return Currency(code, self.currencies.get(code, 2), SYMBOLS.get(code, code))

    def name_of(self, person_id: str) -> str:
        found = self.people.get(person_id)
        return found.name if found else "?"

    def shares(self, purchase: Purchase) -> dict[str, int]:
        """Who had how much. Equally among everybody when nobody said, or when what they said doesn't add up."""
        parts = parts_of(purchase)
        try:
            check(purchase.minor, parts)
        except ValueError:
            everybody = [p.id for p in self.present] or [purchase.payer]
            parts = [Part(None, dict.fromkeys(everybody, Decimal(1)))]
        return divide(purchase.minor, parts, purchase.payer)

    def spent(self) -> dict[str, int]:
        """By currency, what was bought for."""
        result: dict[str, int] = {}
        for purchase in self.purchases.values():
            if not purchase.removed:
                result[purchase.currency] = result.get(purchase.currency, 0) + purchase.minor
        return result

    def sums(self) -> dict[str, dict[str, Sums]]:
        """By currency and person."""
        result: dict[str, dict[str, Sums]] = {}

        def of(person: str, currency: str) -> Sums:
            return result.setdefault(currency, {p: Sums() for p in self.people}).setdefault(person, Sums())

        for purchase in self.purchases.values():
            if not purchase.removed:
                of(purchase.payer, purchase.currency).paid += purchase.minor
                for person, minor in self.shares(purchase).items():
                    of(person, purchase.currency).had += minor
        for payment in self.payments.values():
            if not payment.removed:
                of(payment.payer, payment.currency).gave += payment.minor
                of(payment.receiver, payment.currency).got += payment.minor
        return result

    def balances(self) -> dict[str, dict[str, int]]:
        """By currency, what each person is still to get, below zero what they are to pay."""
        return {currency: {person: sums.balance for person, sums in people.items()} for currency, people in self.sums().items()}

    def to_be_even(self) -> dict[str, list[Settlement[str]]]:
        return {currency: fewest_transfers(balances) for currency, balances in self.balances().items()}
