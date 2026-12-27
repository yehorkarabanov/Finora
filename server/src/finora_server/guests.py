"""Telegram guests of an event: people without Finora, who see it and add to it through a bot.

They have the event's key like everybody else, but a chat can't keep a secret from the server that writes in it. So the key is there
in two halves. The server has the event's key encrypted, and what opens it is only in the guest's chat: first in the invitation link,
which the phone makes, then in the buttons under the bot's messages. The server gets it with every button that is pressed, uses it for
that one answer and forgets it. Its records, and any copy of them, open nothing.
"""

import contextlib
import secrets
from dataclasses import dataclass, field
from datetime import datetime

from fastapi import APIRouter
from pydantic import BaseModel
from sqlalchemy import delete, func, select
from sqlalchemy.ext.asyncio import AsyncSession

from finora_server import crypto
from finora_server.accounts import Body, User
from finora_server.contract.event import Id as PersonId
from finora_server.contract.event import Person
from finora_server.events import MOST_PEOPLE, Content, append, check_member, check_owner, seal_entry
from finora_server.languages import Language, language_of
from finora_server.records import Guest, GuestInvite
from finora_server.server import Ctx, News, Server
from finora_server.web import ApiError, Key32, SealedText, moment

router = APIRouter(prefix="/v1/events", tags=["events"])

INVITE_DAYS = 30
TICKET_SIZE = 16
"""Bytes of what a link or a button carries. As text 22 characters: a button has room for 64."""


class NewInvite(Body):
    """The phone makes a random code of 16 bytes for the link, `https://t.me/<bot>?start=<code>`, and keeps it from the server."""

    login: Key32
    """Derived from the code. The server recognizes the link by it."""
    sealed_key: SealedText
    """The event's key, encrypted with what else is derived from the code."""
    person_id: PersonId | None = None
    """For one person of the event the link works once. Without a person it is for a group chat: everybody says who they are."""


class Invite(BaseModel):
    bot: str
    """The bot's name in Telegram, for the link."""
    expires_at: datetime


class GuestInfo(BaseModel):
    person_id: str
    joined_at: datetime


def login_of(ticket: bytes) -> bytes:
    return crypto.derive(ticket, "guest/login")


def wrap_of(ticket: bytes) -> bytes:
    return crypto.derive(ticket, "guest/wrap")


def key_context(event_id: str) -> str:
    return f"guest/event-key/{event_id}"


@router.get("/{event_id}/guests")
async def guests(event_id: str, who: User, server: Ctx) -> list[GuestInfo]:
    async with server.db.read() as db:
        await check_member(db, event_id, who.user_id)
        found = await db.scalars(select(Guest).where(Guest.event_id == event_id).order_by(Guest.joined_at, Guest.person_id))
        return [GuestInfo(person_id=g.person_id, joined_at=moment(g.joined_at)) for g in found]


@router.post("/{event_id}/guests/invites", status_code=201)
async def invite(event_id: str, body: NewInvite, who: User, server: Ctx) -> Invite:
    if server.settings.telegram_token is None:
        raise ApiError(409, "telegram_off", "This server has no Telegram bot")
    if not server.telegram_name:
        raise ApiError(503, "telegram_away", "The Telegram bot doesn't answer, try again later")
    code, expires = crypto.fingerprint(body.login), server.now() + INVITE_DAYS * 86400
    async with server.db.tx() as db:
        await check_owner(db, event_id, who.user_id)
        await db.execute(delete(GuestInvite).where(GuestInvite.expires_at < server.now()))
        if (await db.scalar(select(func.count()).where(GuestInvite.event_id == event_id)) or 0) >= MOST_PEOPLE:
            raise ApiError(409, "too_many_invites", "Too many invitations are open")
        if await db.get(GuestInvite, code) is not None:
            raise ApiError(409, "id_taken", "Choose another code")
        db.add(
            GuestInvite(
                code=code, event_id=event_id, sealed_key=body.sealed_key, person_id=body.person_id, expires_at=expires
            )
        )
    return Invite(bot=server.telegram_name, expires_at=moment(expires))


@router.delete("/{event_id}/guests", status_code=204)
async def stop(event_id: str, who: User, server: Ctx) -> None:
    """The guests lose the event, and the invitations stop working. What the guests added stays."""
    async with server.db.tx() as db:
        await check_owner(db, event_id, who.user_id)
        await db.execute(delete(Guest).where(Guest.event_id == event_id))
        await db.execute(delete(GuestInvite).where(GuestInvite.event_id == event_id))


@router.delete("/{event_id}/guests/{person_id}", status_code=204)
async def remove(event_id: str, person_id: str, who: User, server: Ctx) -> None:
    """What they added stays."""
    async with server.db.tx() as db:
        await check_owner(db, event_id, who.user_id)
        await db.execute(delete(GuestInvite).where(GuestInvite.event_id == event_id, GuestInvite.person_id == person_id))
        guest = await db.scalar(select(Guest).where(Guest.event_id == event_id, Guest.person_id == person_id))
        if guest is None:
            raise ApiError(404, "not_found", "No such guest")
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


async def open_invite(server: Server, code: bytes, chat: int) -> OpenInvite | None:
    async with server.db.read() as db:
        return await _open_invite(db, server, code, chat)


async def _open_invite(db: AsyncSession, server: Server, code: bytes, chat: int) -> OpenInvite | None:
    found = await db.get(GuestInvite, crypto.fingerprint(login_of(code)))
    if found is None or found.expires_at < server.now():
        return None
    try:
        event_key = crypto.unseal(wrap_of(code), found.sealed_key, key_context(found.event_id))
    except crypto.Unsealable:
        return None
    here = (await db.scalars(select(Guest).where(Guest.event_id == found.event_id))).all()
    mark = server.vault.mark("chat", str(chat))
    mine = next((g.person_id for g in here if g.chat_mark == mark), None)
    return OpenInvite(found.event_id, event_key, found.person_id, frozenset(g.person_id for g in here), mine)


async def take_seat(server: Server, code: bytes, chat: int, who: str | Person, language: Language) -> Seat | None:
    """Lets the chat in as [who]: the id of somebody the event knows, or a new person, who is added to it. For a chat that is in
    already, as the same person, there are new buttons. None when the invitation doesn't allow it, or somebody else was faster.
    """
    ticket = secrets.token_bytes(TICKET_SIZE)
    person_id = who if isinstance(who, str) else who.id
    async with server.db.tx() as db:
        invite = await _open_invite(db, server, code, chat)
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
                chat_mark=server.vault.mark("chat", str(chat)),
                chat=server.vault.hide("chat", invite.event_id, str(chat)),
                person_id=person_id,
                sealed_key=crypto.seal(wrap_of(ticket), invite.event_key, key_context(invite.event_id)),
                language=language,
                joined_at=server.now(),
            )
        )
        if isinstance(who, Person):
            await append(db, server, invite.event_id, seal_entry(invite.event_id, invite.event_key, author_of(who.id), who))
        if invite.only == person_id:
            await db.execute(delete(GuestInvite).where(GuestInvite.code == crypto.fingerprint(login_of(code))))
    return Seat(invite.event_id, invite.event_key, person_id, ticket)


async def find_seat(server: Server, ticket: bytes, chat: int) -> Seat | None:
    """What a button opens. None for an old button, or when the guest was removed."""
    wrap = wrap_of(ticket)
    async with server.db.read() as db:
        seats = (await db.scalars(select(Guest).where(Guest.chat_mark == server.vault.mark("chat", str(chat))))).all()
    for seat in seats:
        with contextlib.suppress(crypto.Unsealable):
            event_key = crypto.unseal(wrap, seat.sealed_key, key_context(seat.event_id))
            return Seat(seat.event_id, event_key, seat.person_id, ticket)
    return None


async def is_guest(server: Server, chat: int) -> bool:
    async with server.db.read() as db:
        mark = server.vault.mark("chat", str(chat))
        return await db.scalar(select(Guest.event_id).where(Guest.chat_mark == mark).limit(1)) is not None


async def write(server: Server, seat: Seat, content: Content) -> None:
    async with server.db.tx() as db:
        # They may have been removed while they were writing.
        if await db.scalar(select(Guest).where(Guest.event_id == seat.event_id, Guest.person_id == seat.person_id)) is None:
            raise ApiError(404, "not_found", "No such guest")
        entry = seal_entry(seat.event_id, seat.event_key, author_of(seat.person_id), content)
        added = await append(db, server, seat.event_id, entry)
    server.tell(News(seat.event_id, added.seq, seat.event_key))


async def leave(server: Server, seat: Seat) -> None:
    async with server.db.tx() as db:
        await db.execute(delete(Guest).where(Guest.event_id == seat.event_id, Guest.person_id == seat.person_id))


def author_of(person_id: str) -> str:
    return f"guest:{person_id}"


@dataclass(frozen=True, slots=True)
class Listener:
    chat: int
    person_id: str
    language: Language


async def listeners(server: Server, event_id: str) -> list[Listener]:
    """Every guest's chat, for what the others add."""
    async with server.db.read() as db:
        rows = (await db.scalars(select(Guest).where(Guest.event_id == event_id))).all()
    return [
        Listener(int(server.vault.show("chat", event_id, g.chat)), g.person_id, language_of(g.language)) for g in rows
    ]
