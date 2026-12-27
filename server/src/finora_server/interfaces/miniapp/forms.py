"""What a guest fills in: read, checked, and answered in words when something doesn't fit."""

import re
from dataclasses import dataclass, field
from decimal import Decimal
from typing import Self

from starlette.datastructures import FormData

from finora_server.contract.event import Purchase, Shared
from finora_server.domains.common.money import NotAnAmountError, parse_amount, plain
from finora_server.domains.common.text import new_id, one_line
from finora_server.domains.events import bill
from finora_server.domains.events.shared_event import parts_of
from finora_server.domains.guests.taking_part import LONGEST_NOTE, NewPayment, NewPurchase, View
from finora_server.infrastructure.i18n import gettext as _
from finora_server.interfaces.miniapp.shown import Shown


class WrongFormError(Exception):
    """[text] is for the person, in their language."""

    def __init__(self, text: str) -> None:
        super().__init__(text)
        self.text = text


@dataclass(frozen=True, slots=True)
class PurchaseForm:
    """As it is on the screen. Everything in it is text."""

    currency: str
    who: list[str]
    amount: str = ""
    note: str = ""
    exact: bool = False
    shares: dict[str, str] = field(default_factory=dict)
    """With [exact], what each person has. Those without an amount share the rest equally."""
    id: str = field(default_factory=new_id)

    @classmethod
    def empty(cls, view: View) -> Self:
        return cls(view.event.main_currency, [p.id for p in view.event.present])

    @classmethod
    def of(cls, view: View, purchase: Purchase) -> Self:
        """To change something they have added."""
        currency, parts, shares = view.event.currency(purchase.currency), parts_of(purchase), view.event.shares(purchase)
        exact = bool(parts) and not bill.is_equal(parts)
        return cls(
            purchase.currency,
            list(shares),
            plain(purchase.minor, currency),
            purchase.note,
            exact,
            {who: plain(minor, currency) for who, minor in shares.items()} if exact else {},
            purchase.id,
        )

    @classmethod
    def sent(cls, view: View, form: FormData) -> Self:
        def text(name: str) -> str:
            value = form.get(name, "")
            return value.strip() if isinstance(value, str) else ""

        chosen = {who for who in form.getlist("who") if isinstance(who, str)}
        return cls(
            text("currency") or view.event.main_currency,
            [p.id for p in view.event.present if p.id in chosen],
            text("amount"),
            one_line(text("note"), LONGEST_NOTE),
            bool(text("exact")),
            {who: text(f"share-{who}") for who in chosen},
            _id(text("id")),
        )

    def read(self, view: View) -> NewPurchase:
        """Raises [WrongFormError]."""
        minor = _amount(view, self.amount, self.currency)
        if not self.who:
            raise WrongFormError(_("Choose at least one person."))
        exact = {
            who: _amount(view, self.shares[who], self.currency) for who in self.who if self.exact and self.shares.get(who, "")
        }
        rest, left = [who for who in self.who if who not in exact], minor - sum(exact.values())
        if left < 0 or (left > 0 and not rest):
            raise WrongFormError(_wrong_sum(view, -left, self.currency))
        if not left and rest:
            raise WrongFormError(_("Nothing is left for those without an amount."))
        # Named, also when it is everybody: somebody who joins later didn't eat this pizza.
        parts = [Shared(people=dict.fromkeys(self.who, 1.0))]
        if exact:
            # A cent that can't be shared goes to one of the others, so that what was written stays as it is.
            others = bill.divide(left, [bill.Part(None, dict.fromkeys(rest, Decimal(1)))], rest[0]) if rest else {}
            parts = [Shared(minor=share, people={who: 1.0}) for who, share in (exact | others).items()]
        return NewPurchase(minor, self.currency, self.note, parts, self.id)

    def each(self, view: View) -> str:
        """What it says under the people while they are being chosen."""
        if not self.amount or not self.who:
            return ""
        new = self.read(view)
        written = [who for who in self.who if self.exact and self.shares.get(who, "")]
        if len(written) == len(self.who):
            return _("The shares add up.")
        if not written:
            return _("%(amount)s each", amount=str(Shown(view).amount(new.minor // len(self.who), self.currency)))
        least = min(part.minor or 0 for part in new.parts if part.people.keys().isdisjoint(written))
        return _("The others: %(amount)s each", amount=str(Shown(view).amount(least, self.currency)))


@dataclass(frozen=True, slots=True)
class PaymentForm:
    """Money that somebody gave back."""

    currency: str
    who: str = ""
    """The other one."""
    gave: bool = True
    """Or else they have got it."""
    amount: str = ""
    note: str = ""
    """What it is about, when a debt was tapped."""
    id: str = field(default_factory=new_id)

    @classmethod
    def about(cls, view: View, who: str, currency: str) -> Self:
        """The debt between them and [who], or an empty form."""
        for line in Shown(view).owed():
            if line.is_mine and line.other.id == who and line.currency == currency:
                names = {"amount": str(line.amount), "name": line.other.name}
                gave = line.payer.is_me
                note = _("You give %(amount)s to %(name)s", **names) if gave else _("You get %(amount)s from %(name)s", **names)
                return cls(currency, who, gave, plain(line.minor, view.event.currency(currency)), note)
        return cls(view.event.main_currency)

    @classmethod
    def sent(cls, form: FormData) -> Self:
        values = {name: value.strip() for name, value in form.items() if isinstance(value, str)}
        return cls(
            values.get("currency", ""),
            values.get("who", ""),
            values.get("direction") != "got",
            values.get("amount", ""),
            id=_id(values.get("id", "")),
        )

    def read(self, view: View) -> NewPayment:
        """Raises [WrongFormError]."""
        if self.who not in view.event.people or self.who == view.me:
            raise WrongFormError(_("Choose the person."))
        minor = _amount(view, self.amount, self.currency)
        payer, receiver = (view.me, self.who) if self.gave else (self.who, view.me)
        return NewPayment(payer, receiver, minor, self.currency, self.id)


def _id(text: str) -> str:
    """Of the form, so that it can be sent twice: see [finora_server.domains.guests.taking_part]."""
    return text if re.fullmatch(r"[A-Za-z0-9_-]{4,32}", text) else new_id()


def _wrong_sum(view: View, difference: int, currency: str) -> str:
    amount = str(Shown(view).amount(abs(difference), currency))
    if difference > 0:
        return _("The shares are %(amount)s more than the purchase.", amount=amount)
    return _("The shares are %(amount)s less than the purchase.", amount=amount)


def _amount(view: View, text: str, currency: str) -> int:
    if not text:
        raise WrongFormError(_("Enter the amount."))
    try:
        return parse_amount(text, view.event.currency(currency))
    except NotAnAmountError:
        raise WrongFormError(_("“%(text)s” is not an amount. Write it like 45.50", text=one_line(text, 20))) from None
