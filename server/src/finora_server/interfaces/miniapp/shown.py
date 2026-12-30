"""An event put into words and sums for the templates, the way the app's own screen of an event has it."""

from dataclasses import dataclass
from datetime import UTC, date, datetime
from typing import override

from finora_server.contract.event import Paid, Purchase
from finora_server.domains.common.money import plain
from finora_server.domains.common.text import one_line
from finora_server.domains.events.settlement import Settlement
from finora_server.domains.guests.taking_part import View
from finora_server.infrastructure.i18n import gettext as _

NAME, NOTE = 40, 200
COLOURS = 8
"""Of people, in web/static/finora.css. The entries of an event say nothing about colours."""


@dataclass(frozen=True, slots=True)
class Face:
    """Somebody in a list."""

    id: str
    name: str
    letter: str
    colour: int
    is_me: bool


@dataclass(frozen=True, slots=True)
class Amount:
    """In pieces, because the decimals are written smaller."""

    whole: str
    decimals: str
    symbol: str

    @override
    def __str__(self) -> str:
        return f"{self.whole}{self.decimals}\N{NO-BREAK SPACE}{self.symbol}"


@dataclass(frozen=True, slots=True)
class Total:
    """What was spent in one currency."""

    spent: Amount
    mine: Amount
    percent: float
    """How much of it is mine."""
    state: str


@dataclass(frozen=True, slots=True)
class Owed:
    """A line of "who owes whom"."""

    payer: Face
    receiver: Face
    title: str
    amount: Amount
    minor: int
    currency: str

    @property
    def is_mine(self) -> bool:
        return self.payer.is_me or self.receiver.is_me

    @property
    def other(self) -> Face:
        return self.receiver if self.payer.is_me else self.payer


@dataclass(frozen=True, slots=True)
class Standing:
    """What one person paid and had in one currency."""

    paid: Amount
    had: Amount
    difference: Amount


@dataclass(frozen=True, slots=True)
class Line:
    """A purchase, or money paid back."""

    id: str
    face: Face
    title: str
    by: str
    at: datetime
    amount: Amount
    my_share: Amount | None
    is_mine: bool
    """They have added it, so they may change it."""

    @property
    def day(self) -> date:
        return self.at.date()


class Shown:
    def __init__(self, view: View) -> None:
        self.view, self.event = view, view.event
        self._order = {person: number for number, person in enumerate(view.event.people)}

    @property
    def name(self) -> str:
        return one_line(self.event.about.name, 60)

    @property
    def people(self) -> list[Face]:
        """Me first."""
        return sorted((self.face(p.id) for p in self.event.present), key=lambda f: not f.is_me)

    def face(self, person: str) -> Face:
        name, is_me = one_line(self.event.name_of(person), NAME), person == self.view.me
        return Face(person, _("Me") if is_me else name, name[:1].upper(), self._order.get(person, 0) % COLOURS, is_me)

    def amount(self, minor: int, currency: str, *, signed: bool = False) -> Amount:
        in_currency = self.event.currency(currency)
        whole, dot, decimals = plain(minor, in_currency).partition(".")
        return Amount(f"+{whole}" if signed and minor > 0 else whole, dot + decimals, in_currency.symbol)

    # The parts of the page.

    def totals(self) -> list[Total]:
        sums, me = self.event.sums(), self.view.me
        return [
            Total(
                self.amount(minor, currency),
                self.amount(sums[currency][me].had, currency),
                100 * sums[currency][me].had / minor,
                self._state(sums[currency][me].balance, currency),
            )
            for currency, minor in self.event.spent().items()
        ]

    def _state(self, balance: int, currency: str) -> str:
        if not balance:
            return _("You are even with everybody.")
        amount = str(self.amount(abs(balance), currency))
        return _("You get %(amount)s", amount=amount) if balance > 0 else _("You owe %(amount)s", amount=amount)

    def owed(self) -> list[Owed]:
        return [self._owed(line, currency) for currency, lines in self.event.to_be_even().items() for line in lines]

    def _owed(self, line: Settlement[str], currency: str) -> Owed:
        payer, receiver = self.face(line.payer), self.face(line.receiver)
        return Owed(payer, receiver, _between(payer, receiver), self.amount(line.minor, currency), line.minor, currency)

    def standings(self) -> list[tuple[Face, list[Standing]]]:
        sums = self.event.sums()

        def of(person: str, currency: str) -> Standing:
            one = sums[currency][person]
            return Standing(
                self.amount(one.paid, currency),
                self.amount(one.had, currency),
                self.amount(one.paid - one.had, currency, signed=True),
            )

        return [(face, [of(face.id, currency) for currency in self.event.spent()]) for face in self.people]

    def purchases(self) -> list[Line]:
        return [self.purchase(p) for p in self.view.purchases()]

    def purchase(self, purchase: Purchase) -> Line:
        payer, share = self.face(purchase.payer), self.event.shares(purchase).get(self.view.me)
        return Line(
            purchase.id,
            payer,
            one_line(purchase.note, NOTE) or _("Purchase"),
            _("I paid") if payer.is_me else _("%(name)s paid", name=payer.name),
            _time(purchase.at),
            self.amount(purchase.minor, purchase.currency),
            None if share is None else self.amount(share, purchase.currency),
            self.view.is_open and self.view.is_mine(purchase),
        )

    def shares(self, purchase: Purchase) -> list[tuple[Face, Amount]]:
        shares = self.event.shares(purchase)
        faces = sorted((self.face(person) for person in shares), key=lambda f: (not f.is_me, self._order.get(f.id, 0)))
        return [(face, self.amount(shares[face.id], purchase.currency)) for face in faces]

    def payments(self) -> list[Line]:
        return [self.payment(p) for p in self.view.payments()]

    def payment(self, payment: Paid) -> Line:
        payer, receiver = self.face(payment.payer), self.face(payment.receiver)
        return Line(
            payment.id,
            receiver if payer.is_me else payer,
            _between(payer, receiver),
            "",
            _time(payment.at),
            self.amount(payment.minor, payment.currency),
            None,
            self.view.is_open and self.view.is_mine(payment),
        )


def _between(payer: Face, receiver: Face) -> str:
    """Such as "Vadym → me"."""
    return f"{payer.name} → {_('me') if receiver.is_me else receiver.name}"


def _time(at: int) -> datetime:
    return datetime.fromtimestamp(at / 1000, UTC)
