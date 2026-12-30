"""What a guest sees of an event and may add to it. The same whether they press the bot's buttons or use the page inside Telegram."""

from collections.abc import Sequence
from dataclasses import dataclass, field

from finora_server.context import Context
from finora_server.contract.event import Paid, Purchase, Shared
from finora_server.domains.common.errors import ConflictError, InvalidError, NotAllowedError
from finora_server.domains.common.text import new_id
from finora_server.domains.events import bill
from finora_server.domains.events.entries import read_entries, shared_event
from finora_server.domains.events.shared_event import SharedEvent, parts_of
from finora_server.domains.guests.service import Seat, author_of, find_seat, write
from finora_server.infrastructure.limits import DAY, rule

ENTRIES = rule("guest-entry", 100, DAY)
"""Of one guest in one event."""
LONGEST_NOTE = 200


@dataclass(frozen=True, slots=True)
class View:
    """An event as one guest sees it."""

    seat: Seat
    event: SharedEvent = field(repr=False)

    @property
    def me(self) -> str:
        return self.seat.person_id

    @property
    def is_open(self) -> bool:
        return not self.event.about.settled

    def purchases(self) -> list[Purchase]:
        """The newest first."""
        return sorted((p for p in self.event.purchases.values() if not p.removed), key=lambda p: p.at, reverse=True)

    def payments(self) -> list[Paid]:
        """The newest first."""
        return sorted((p for p in self.event.payments.values() if not p.removed), key=lambda p: p.at, reverse=True)

    def entries(self) -> list[Purchase | Paid]:
        """The newest first."""
        return sorted((*self.purchases(), *self.payments()), key=lambda e: e.at, reverse=True)

    def is_mine(self, entry: Purchase | Paid) -> bool:
        return self.event.authors.get(entry.id) == author_of(self.me)


async def event_of(ctx: Context, event_id: str, event_key: bytes) -> SharedEvent:
    return shared_event(await read_entries(ctx, event_id, event_key))


async def view_of(ctx: Context, seat: Seat) -> View:
    return View(seat, await event_of(ctx, seat.event_id, seat.event_key))


async def open_view(ctx: Context, ticket: bytes, chat: int) -> View | None:
    seat = await find_seat(ctx, ticket, chat)
    return await view_of(ctx, seat) if seat else None


# What they add. With the [id] of something they have added already it changes that instead. This is also what makes it safe to send the
# same again when the first answer got lost.


@dataclass(frozen=True, slots=True)
class NewPurchase:
    """Something they paid for."""

    minor: int
    currency: str
    note: str
    parts: Sequence[Shared]
    id: str = field(default_factory=new_id)


@dataclass(frozen=True, slots=True)
class NewPayment:
    """Money between them and somebody else. Whoever has given or got it may write it down."""

    payer: str
    receiver: str
    minor: int
    currency: str
    id: str = field(default_factory=new_id)


async def buy(ctx: Context, view: View, new: NewPurchase) -> None:
    """Raises [bill.WrongSumError] when the shares don't add up."""
    before = view.event.purchases.get(new.id)
    entry = Purchase(
        id=new.id,
        payer=view.me,
        minor=new.minor,
        currency=new.currency,
        at=before.at if before else ctx.now() * 1000,
        note=new.note[:LONGEST_NOTE],
        parts=list(new.parts),
    )
    bill.check(entry.minor, parts_of(entry))
    await _save(ctx, view, entry, {person for part in entry.parts for person in part.people})


async def pay_back(ctx: Context, view: View, new: NewPayment) -> None:
    if new.payer == new.receiver or view.me not in {new.payer, new.receiver}:
        raise InvalidError("not_yours", "It has to be between the guest and somebody else")
    entry = Paid(id=new.id, payer=new.payer, receiver=new.receiver, minor=new.minor, currency=new.currency, at=ctx.now() * 1000)
    await _save(ctx, view, entry, {new.payer, new.receiver})


async def take_back(ctx: Context, view: View, entry_id: str) -> Purchase | Paid | None:
    """What it was. None when there is no such entry of theirs."""
    entry = next((e for e in view.entries() if e.id == entry_id and view.is_mine(e)), None)
    if entry is not None:
        await _save(ctx, view, entry.model_copy(update={"removed": True}), set())
    return entry


async def _save(ctx: Context, view: View, entry: Purchase | Paid, people: set[str]) -> None:
    if not view.is_open:
        raise ConflictError("settled", "The event is settled")
    if entry.id in view.event.authors and not view.is_mine(entry):
        raise NotAllowedError("not_yours", "Somebody else has added this")
    if not people <= view.event.people.keys():
        raise InvalidError("unknown_person", "Somebody isn't in the event")
    if not entry.removed and entry.currency not in view.event.currencies:
        raise InvalidError("unknown_currency", "The event has no such currency")
    await ctx.limits.hit(ENTRIES, f"{view.seat.event_id}/{view.me}")
    await write(ctx, view.seat, entry)
