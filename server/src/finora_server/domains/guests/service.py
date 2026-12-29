"""Telegram guests of an event: people without Finora, who see it and add to it through a bot.

They have the event's key like everybody else, but a chat can't keep a secret from the server that writes in it. So the key is there
in two halves. The server has the event's key encrypted, and what opens it is only in the guest's chat: first in the invitation link,
which the phone makes, then in the buttons under the bot's messages. The server gets it with every button that is pressed, uses it for
that one answer and forgets it. Its records, and any copy of them, open nothing.
"""

import contextlib
import secrets
from dataclasses import dataclass, field

from sqlalchemy import delete, func, select, update
from sqlalchemy.ext.asyncio import AsyncSession

from finora_server.context import Context, NewEntry
from finora_server.contract.event import Content, Person
from finora_server.domains.common.errors import ConflictError, NotFoundError, UnavailableError
from finora_server.domains.common.schemas import moment
from finora_server.domains.events.entries import append, seal_entry
from finora_server.domains.events.models import EventMember
from finora_server.domains.events.service import MOST_PEOPLE, check_member, check_owner
from finora_server.domains.guests.models import Guest, GuestInvite
from finora_server.domains.guests.schemas import GuestInfo, GuestInviteLink, NewGuestInvite
from finora_server.infrastructure import crypto
from finora_server.infrastructure.i18n import Language, language_of
from finora_server.infrastructure.limits import DAY
from finora_server.infrastructure.vault import Vault

INVITE_DAYS = 30
TICKET_SIZE = 16
"""Bytes of what a link or a button carries. As text 22 characters: a button has room for 64."""


def login_of(ticket: bytes) -> bytes:
    return crypto.derive(ticket, "guest/login")


def wrap_of(ticket: bytes) -> bytes:
    return crypto.derive(ticket, "guest/wrap")


def key_context(event_id: str) -> str:
    return f"guest/event-key/{event_id}"


# The phone's side.


async def guests(ctx: Context, user_id: str, event_id: str) -> list[GuestInfo]:
    async with ctx.db.read() as db:
        await check_member(db, event_id, user_id)
        found = await db.scalars(select(Guest).where(Guest.event_id == event_id).order_by(Guest.joined_at, Guest.person_id))
        return [GuestInfo(person_id=g.person_id, joined_at=moment(g.joined_at)) for g in found]


async def events_with_guests(ctx: Context, user_id: str) -> set[str]:
    """Those of the user's events that have Telegram guests, or invitations for them."""
    mine = select(EventMember.event_id).where(EventMember.user_id == user_id)
    here = select(Guest.event_id).where(Guest.event_id.in_(mine))
    invited = select(GuestInvite.event_id).where(GuestInvite.event_id.in_(mine), GuestInvite.expires_at >= ctx.now())
    async with ctx.db.read() as db:
        return set(await db.scalars(here.union(invited)))


async def invite(ctx: Context, user_id: str, event_id: str, new: NewGuestInvite) -> GuestInviteLink:
    if ctx.settings.telegram_token is None:
        raise ConflictError("telegram_off", "This server has no Telegram bot")
    if ctx.telegram_name is None:
        raise UnavailableError("telegram_away", "The Telegram bot doesn't answer, try again later")
    code, expires = crypto.fingerprint(new.login), ctx.now() + INVITE_DAYS * DAY
    async with ctx.db.tx() as db:
        await check_owner(db, event_id, user_id)
        await forget_invites(db, ctx)
        if (await db.scalar(select(func.count()).where(GuestInvite.event_id == event_id)) or 0) >= MOST_PEOPLE:
            raise ConflictError("too_many_invites", "Too many invitations are open")
        if await db.get(GuestInvite, code) is not None:
            raise ConflictError("id_taken", "Choose another code")
        db.add(GuestInvite(code=code, event_id=event_id, sealed_key=new.sealed_key, person_id=new.person_id, expires_at=expires))
    return GuestInviteLink(bot=ctx.telegram_name, expires_at=moment(expires))


async def stop(ctx: Context, user_id: str, event_id: str) -> None:
    async with ctx.db.tx() as db:
        await check_owner(db, event_id, user_id)
        await db.execute(delete(Guest).where(Guest.event_id == event_id))
        await db.execute(delete(GuestInvite).where(GuestInvite.event_id == event_id))


async def remove(ctx: Context, user_id: str, event_id: str, person_id: str) -> None:
    async with ctx.db.tx() as db:
        await check_owner(db, event_id, user_id)
        await db.execute(delete(GuestInvite).where(GuestInvite.event_id == event_id, GuestInvite.person_id == person_id))
        guest = await db.scalar(select(Guest).where(Guest.event_id == event_id, Guest.person_id == person_id))
        if guest is None:
            raise NotFoundError("not_found", "No such guest")
        await db.delete(guest)


# The bot's side.


@dataclass(frozen=True, slots=True)
class OpenInvite:
    event_id: str
    event_key: bytes = field(repr=False)
    only: str | None
    """The one person it is for."""
    taken: frozenset[str]
    """People who are guests already."""
    mine: str | None
    """Who this chat is in the event, if it is in it already."""


@dataclass(frozen=True, slots=True)
class Seat:
    """A guest's place in an event, for as long as one answer takes."""

    event_id: str
    event_key: bytes = field(repr=False)
    person_id: str
    ticket: bytes = field(repr=False)
    """What the buttons under the answer carry."""


async def open_invite(ctx: Context, code: bytes, chat: int) -> OpenInvite | None:
    async with ctx.db.read() as db:
        return await _open_invite(db, ctx, code, chat)


async def _open_invite(db: AsyncSession, ctx: Context, code: bytes, chat: int) -> OpenInvite | None:
    found = await db.get(GuestInvite, crypto.fingerprint(login_of(code)))
    if found is None or found.expires_at < ctx.now():
        return None
    try:
        event_key = crypto.unseal(wrap_of(code), found.sealed_key, key_context(found.event_id))
    except crypto.UnsealableError:
        return None
    here = (await db.scalars(select(Guest).where(Guest.event_id == found.event_id))).all()
    mark = ctx.vault.mark("chat", str(chat))
    mine = next((g.person_id for g in here if g.chat_mark == mark), None)
    return OpenInvite(found.event_id, event_key, found.person_id, frozenset(g.person_id for g in here), mine)


async def take_seat(ctx: Context, code: bytes, chat: int, who: str | Person, language: Language) -> Seat | None:
    """Lets the chat in as [who]: the id of somebody the event knows, or a new person, who is added to it. For a chat that is in
    already, as the same person, there are new buttons. None when the invitation doesn't allow it, or somebody else was faster.
    """
    ticket = secrets.token_bytes(TICKET_SIZE)
    person_id = who if isinstance(who, str) else who.id
    async with ctx.db.tx() as db:
        invite = await _open_invite(db, ctx, code, chat)
        if invite is None:
            return None
        if invite.mine is not None:
            allowed = person_id == invite.mine
        else:
            allowed = person_id not in invite.taken and invite.only in {None, person_id}
        if not allowed:
            return None
        await db.merge(
            Guest(
                event_id=invite.event_id,
                chat_mark=ctx.vault.mark("chat", str(chat)),
                chat=ctx.vault.hide("chat", invite.event_id, str(chat)),
                person_id=person_id,
                sealed_key=crypto.seal(wrap_of(ticket), invite.event_key, key_context(invite.event_id)),
                language=language,
                joined_at=ctx.now(),
            )
        )
        added = None
        if isinstance(who, Person):
            entry = seal_entry(invite.event_id, invite.event_key, author_of(who.id), who)
            added = await append(db, ctx, invite.event_id, entry)
        if invite.only == person_id:
            await db.execute(delete(GuestInvite).where(GuestInvite.code == crypto.fingerprint(login_of(code))))
    if added is not None:
        ctx.tell(NewEntry(invite.event_id, added.seq, author_of(person_id), invite.event_key))
    return Seat(invite.event_id, invite.event_key, person_id, ticket)


async def find_seat(ctx: Context, ticket: bytes, chat: int) -> Seat | None:
    """What a button opens. None for an old button, or when the guest was removed."""
    wrap = wrap_of(ticket)
    async with ctx.db.read() as db:
        seats = (await db.scalars(select(Guest).where(Guest.chat_mark == ctx.vault.mark("chat", str(chat))))).all()
    for seat in seats:
        with contextlib.suppress(crypto.UnsealableError):
            event_key = crypto.unseal(wrap, seat.sealed_key, key_context(seat.event_id))
            return Seat(seat.event_id, event_key, seat.person_id, ticket)
    return None


async def is_guest(ctx: Context, chat: int) -> bool:
    async with ctx.db.read() as db:
        mark = ctx.vault.mark("chat", str(chat))
        return await db.scalar(select(Guest.event_id).where(Guest.chat_mark == mark).limit(1)) is not None


async def write(ctx: Context, seat: Seat, content: Content) -> None:
    async with ctx.db.tx() as db:
        # They may have been removed while they were writing.
        if await db.scalar(select(Guest).where(Guest.event_id == seat.event_id, Guest.person_id == seat.person_id)) is None:
            raise NotFoundError("not_found", "No such guest")
        entry = seal_entry(seat.event_id, seat.event_key, author_of(seat.person_id), content)
        added = await append(db, ctx, seat.event_id, entry)
    ctx.tell(NewEntry(seat.event_id, added.seq, author_of(seat.person_id), seat.event_key))


async def leave(ctx: Context, seat: Seat) -> None:
    async with ctx.db.tx() as db:
        await db.execute(delete(Guest).where(Guest.event_id == seat.event_id, Guest.person_id == seat.person_id))


def author_of(person_id: str) -> str:
    return f"guest:{person_id}"


@dataclass(frozen=True, slots=True)
class Listener:
    chat: int
    person_id: str
    language: Language


async def listeners(ctx: Context, event_id: str) -> list[Listener]:
    """Every guest's chat, for what the others add."""
    async with ctx.db.read() as db:
        rows = (await db.scalars(select(Guest).where(Guest.event_id == event_id))).all()
    return [Listener(int(ctx.vault.show("chat", event_id, g.chat)), g.person_id, language_of(g.language)) for g in rows]


# What the server does by itself.


async def forget_invites(db: AsyncSession, ctx: Context) -> None:
    await db.execute(delete(GuestInvite).where(GuestInvite.expires_at < ctx.now()))


async def rekey(db: AsyncSession, vault: Vault) -> None:
    guests = await db.execute(select(Guest.event_id, Guest.person_id, Guest.chat))
    for event_id, person_id, hidden in guests.all():
        chat = vault.show("chat", event_id, hidden)
        await db.execute(
            update(Guest)
            .where(Guest.event_id == event_id, Guest.person_id == person_id)
            .values(chat=vault.hide("chat", event_id, chat), chat_mark=vault.mark("chat", chat))
        )
