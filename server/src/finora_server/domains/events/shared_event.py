"""An event as everybody works it out from its entries: who is in it, what was bought, who owes whom."""

from collections.abc import Iterable
from dataclasses import dataclass, field
from decimal import Decimal

from finora_server.contract.event import About, Content, Paid, Person, Purchase
from finora_server.domains.events.bill import Part, check, divide
from finora_server.domains.events.settlement import Settlement, fewest_transfers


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

    def name_of(self, person_id: str) -> str:
        found = self.people.get(person_id)
        return found.name if found else "?"

    def shares(self, purchase: Purchase) -> dict[str, int]:
        """Who had how much. Equally among everybody when nobody said, or when what they said doesn't add up."""
        parts = [Part(p.minor, {who: Decimal(str(w)) for who, w in p.people.items() if w > 0}) for p in purchase.parts]
        try:
            check(purchase.minor, parts)
        except ValueError:
            everybody = [p.id for p in self.present] or [purchase.payer]
            parts = [Part(None, dict.fromkeys(everybody, Decimal(1)))]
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
