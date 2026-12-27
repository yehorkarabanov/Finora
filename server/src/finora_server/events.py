"""Events that several people fill in. The server keeps a list of encrypted entries and who may read it.

App users have the event's key. Telegram guests can't have one, so for them the owner hands the key over to the server, for this event
only. It is kept encrypted with the server's own key.
"""

import sqlite3
from datetime import datetime

from fastapi import APIRouter, Query
from pydantic import BaseModel, ValidationError

from finora_server import crypto, inbox
from finora_server.accounts import Body, Id, User
from finora_server.contract.event import ENTRY, About, Paid, Person, Purchase, SharedEvent
from finora_server.contract.event import Id as PersonId
from finora_server.database import Database
from finora_server.friends import check_friend
from finora_server.limits import Rule
from finora_server.server import Ctx, Server
from finora_server.text import new_id
from finora_server.web import ApiError, Key32, SealedText, moment

router = APIRouter(prefix="/v1/events", tags=["events"])

MOST_ENTRIES = 5000
MOST_EVENTS = 200
MOST_PEOPLE = 100
ENTRY_BYTES = 16 * 1024
GUEST_INVITE_DAYS = 30


class NewEvent(Body):
    id: Id
    sealed_key: SealedText
    """The event's key, encrypted with the creator's account key."""


class Member(BaseModel):
    id: str
    name: str
    joined: bool


class Event(BaseModel):
    id: str
    mine: bool
    joined: bool
    sealed_key: SealedText
    members: list[Member]
    latest: int
    """The number of the last entry, to see whether there is something new."""
    guests: bool


class Invitation(Body):
    friend_id: str
    id: Id
    body: SealedText
    """An `EventInvitation` for the friend."""


class Join(Body):
    sealed_key: SealedText


class NewEntry(Body):
    id: Id
    body: SealedText


class Entry(BaseModel):
    seq: int
    id: str
    author: str
    """A user's id, or `guest:` with the person's id in the event."""
    body: SealedText
    created_at: datetime


class GuestKey(Body):
    event_key: Key32


class NewGuestInvite(Body):
    person_id: PersonId | None = None


class GuestInvite(BaseModel):
    url: str
    expires_at: datetime


class Guest(BaseModel):
    person_id: str
    joined_at: datetime


@router.post("", status_code=201)
async def create(body: NewEvent, who: User, server: Ctx) -> None:
    with server.db.tx() as db:
        owner = db.value("SELECT owner_id FROM event WHERE id = ?", body.id)
        if owner == who.user_id:
            return
        if owner is not None:
            raise ApiError(409, "id_taken", "Choose another id")
        if db.value("SELECT count(*) FROM event WHERE owner_id = ?", who.user_id) >= MOST_EVENTS:
            raise ApiError(409, "too_many_events", "Too many events")
        db.run("INSERT INTO event VALUES (?, ?, NULL, ?)", body.id, who.user_id, server.now())
        db.run("INSERT INTO event_member VALUES (?, ?, ?, 1)", body.id, who.user_id, body.sealed_key)


@router.get("")
async def events(who: User, server: Ctx) -> list[Event]:
    rows = server.db.all(
        "SELECT e.*, m.sealed_key, m.joined, (SELECT coalesce(max(seq), 0) FROM event_entry WHERE event_id = e.id) AS latest "
        "FROM event_member m JOIN event e ON e.id = m.event_id WHERE m.user_id = ? ORDER BY e.created_at, e.id",
        who.user_id,
    )
    return [
        Event(
            id=r["id"],
            mine=r["owner_id"] == who.user_id,
            joined=bool(r["joined"]),
            sealed_key=r["sealed_key"],
            members=[
                Member(id=m["id"], name=m["name"], joined=bool(m["joined"]))
                for m in server.db.all(
                    "SELECT u.id, u.name, m.joined FROM event_member m JOIN user u ON u.id = m.user_id WHERE m.event_id = ? ORDER BY u.name, u.id",
                    r["id"],
                )
            ],
            latest=r["latest"],
            guests=r["guest_key"] is not None,
        )
        for r in rows
    ]


def _check_member(db: Database, event_id: str, user_id: str, *, joined: bool = True) -> None:
    row = db.one("SELECT joined FROM event_member WHERE event_id = ? AND user_id = ?", event_id, user_id)
    if row is None or (joined and not row["joined"]):
        raise ApiError(404, "not_found", "No such event")


def _check_owner(db: Database, event_id: str, user_id: str) -> None:
    _check_member(db, event_id, user_id)
    if db.value("SELECT owner_id FROM event WHERE id = ?", event_id) != user_id:
        raise ApiError(403, "not_yours", "Only the one who made the event can do this")


@router.post("/{event_id}/invite", status_code=202)
async def invite(event_id: str, body: Invitation, who: User, server: Ctx) -> None:
    """A friend of the owner. They see the event after they accept it in the app."""
    with server.db.tx() as db:
        _check_owner(db, event_id, who.user_id)
        check_friend(db, who.user_id, body.friend_id)
        if db.value("SELECT count(*) FROM event_member WHERE event_id = ?", event_id) >= MOST_PEOPLE:
            raise ApiError(409, "too_many_people", "Too many people")
        db.run("INSERT OR IGNORE INTO event_member VALUES (?, ?, ?, 0)", event_id, body.friend_id, body.body)
        name = db.value("SELECT name FROM user WHERE id = ?", who.user_id)
        inbox.add(db, server.now(), body.friend_id, "event", body.id, body.body, from_name=name, from_user=who.user_id)


@router.post("/{event_id}/join", status_code=204)
async def join(event_id: str, body: Join, who: User, server: Ctx) -> None:
    """The key is encrypted again with the member's own account key, so that their next phone can open it."""
    with server.db.tx() as db:
        _check_member(db, event_id, who.user_id, joined=False)
        db.run(
            "UPDATE event_member SET joined = 1, sealed_key = ? WHERE event_id = ? AND user_id = ?",
            body.sealed_key,
            event_id,
            who.user_id,
        )


@router.delete("/{event_id}/members/{user_id}", status_code=204)
async def remove_member(event_id: str, user_id: str, who: User, server: Ctx) -> None:
    """Oneself, or anybody by the owner. What they added stays, and so does what they have on their phone."""
    with server.db.tx() as db:
        if user_id != who.user_id:
            _check_owner(db, event_id, who.user_id)
        _check_member(db, event_id, user_id, joined=False)
        if db.value("SELECT owner_id FROM event WHERE id = ?", event_id) == user_id:
            raise ApiError(409, "owner_stays", "Delete the event instead")
        db.run("DELETE FROM event_member WHERE event_id = ? AND user_id = ?", event_id, user_id)


@router.delete("/{event_id}", status_code=204)
async def delete(event_id: str, who: User, server: Ctx) -> None:
    with server.db.tx() as db:
        _check_owner(db, event_id, who.user_id)
        db.run("DELETE FROM event WHERE id = ?", event_id)


@router.get("/{event_id}/entries")
async def entries(
    event_id: str, who: User, server: Ctx, after: int = Query(0, ge=0), limit: int = Query(500, ge=1, le=1000)
) -> list[Entry]:
    _check_member(server.db, event_id, who.user_id)
    rows = server.db.all("SELECT * FROM event_entry WHERE event_id = ? AND seq > ? ORDER BY seq LIMIT ?", event_id, after, limit)
    return [Entry(seq=r["seq"], id=r["id"], author=r["author"], body=r["body"], created_at=moment(r["created_at"])) for r in rows]


@router.post("/{event_id}/entries", status_code=201)
async def add_entry(event_id: str, body: NewEntry, who: User, server: Ctx) -> int:
    """Returns the entry's number. The phone chooses the id, so sending it again adds nothing."""
    _check_member(server.db, event_id, who.user_id)
    server.limits.hit(Rule("entry", 1000, 86400), who.user_id)
    return append(server, event_id, body.id, who.user_id, body.body)


def append(server: Server, event_id: str, entry_id: str, author: str, body: bytes) -> int:
    if len(body) > ENTRY_BYTES:
        raise ApiError(413, "too_large", f"At most {ENTRY_BYTES // 1024} KB")
    with server.db.tx() as db:
        before = db.one("SELECT seq, author FROM event_entry WHERE event_id = ? AND id = ?", event_id, entry_id)
        if before is not None:
            if before["author"] != author:
                raise ApiError(409, "id_taken", "Choose another id")
            return before["seq"]
        seq = db.value("SELECT coalesce(max(seq), 0) + 1 FROM event_entry WHERE event_id = ?", event_id)
        if seq > MOST_ENTRIES:
            raise ApiError(409, "event_full", "The event has too many entries")
        db.run("INSERT INTO event_entry VALUES (?, ?, ?, ?, ?, ?)", event_id, seq, entry_id, author, body, server.now())
        has_guests = db.value("SELECT guest_key IS NOT NULL FROM event WHERE id = ?", event_id)
    if has_guests:
        for listener in server.entry_added:
            listener(event_id, seq)
    return seq


# Telegram guests.


@router.put("/{event_id}/guests", status_code=204)
async def allow_guests(event_id: str, body: GuestKey, who: User, server: Ctx) -> None:
    """From now on the server can read this event. The app has to say so before it sends the key."""
    if server.settings.telegram_token is None:
        raise ApiError(409, "telegram_off", "This server has no Telegram bot")
    with server.db.tx() as db:
        _check_owner(db, event_id, who.user_id)
        db.run(
            "UPDATE event SET guest_key = ? WHERE id = ?",
            crypto.seal(server.settings.key, body.event_key, _guest(event_id)),
            event_id,
        )


@router.delete("/{event_id}/guests", status_code=204)
async def stop_guests(event_id: str, who: User, server: Ctx) -> None:
    """The server forgets the key, and the guests lose the event."""
    with server.db.tx() as db:
        _check_owner(db, event_id, who.user_id)
        db.run("UPDATE event SET guest_key = NULL WHERE id = ?", event_id)
        db.run("DELETE FROM guest WHERE event_id = ?", event_id)
        db.run("DELETE FROM guest_invite WHERE event_id = ?", event_id)


@router.get("/{event_id}/guests")
async def guests(event_id: str, who: User, server: Ctx) -> list[Guest]:
    _check_member(server.db, event_id, who.user_id)
    rows = server.db.all("SELECT person_id, joined_at FROM guest WHERE event_id = ? ORDER BY joined_at, person_id", event_id)
    return [Guest(person_id=r["person_id"], joined_at=moment(r["joined_at"])) for r in rows]


@router.post("/{event_id}/guests/invites", status_code=201)
async def invite_guest(event_id: str, body: NewGuestInvite, who: User, server: Ctx) -> GuestInvite:
    """For one person of the event it works once. Without a person it is a link for a group chat: everybody says who they are."""
    if not server.telegram_name:
        raise ApiError(503, "telegram_away", "The Telegram bot doesn't answer, try again later")
    code, expires = crypto.to_text(crypto.new_key()), server.now() + GUEST_INVITE_DAYS * 86400
    with server.db.tx() as db:
        _check_owner(db, event_id, who.user_id)
        if db.value("SELECT guest_key FROM event WHERE id = ?", event_id) is None:
            raise ApiError(409, "guests_off", "Allow guests first")
        db.run("DELETE FROM guest_invite WHERE expires_at < ?", server.now())
        if db.value("SELECT count(*) FROM guest_invite WHERE event_id = ?", event_id) >= MOST_PEOPLE:
            raise ApiError(409, "too_many_invites", "Too many invitations are open")
        db.run(
            "INSERT INTO guest_invite VALUES (?, ?, ?, ?)", crypto.fingerprint(code.encode()), event_id, body.person_id, expires
        )
    return GuestInvite(url=f"https://t.me/{server.telegram_name}?start={code}", expires_at=moment(expires))


@router.delete("/{event_id}/guests/{person_id}", status_code=204)
async def remove_guest(event_id: str, person_id: str, who: User, server: Ctx) -> None:
    """What they added stays."""
    with server.db.tx() as db:
        _check_owner(db, event_id, who.user_id)
        db.run("DELETE FROM guest_invite WHERE event_id = ? AND person_id = ?", event_id, person_id)
        if not db.run("DELETE FROM guest WHERE event_id = ? AND person_id = ?", event_id, person_id):
            raise ApiError(404, "not_found", "No such guest")


def _guest(event_id: str) -> str:
    return f"server/event/{event_id}"


def entry_context(event_id: str, entry_id: str) -> str:
    return f"event/{event_id}/{entry_id}"


def guest_key(server: Server, event_id: str) -> bytes | None:
    sealed = server.db.value("SELECT guest_key FROM event WHERE id = ?", event_id)
    return _open_with_server_key(server, sealed, _guest(event_id)) if sealed else None


def _open_with_server_key(server: Server, sealed: bytes, context: str) -> bytes:
    try:
        return crypto.unseal(server.settings.key, sealed, context)
    except crypto.Unsealable:
        if server.settings.previous_key is None:
            raise
        return crypto.unseal(server.settings.previous_key, sealed, context)


type Opened = tuple[str, About | Person | Purchase | Paid]


def _open_entry(key: bytes, event_id: str, row: sqlite3.Row) -> Opened | None:
    """None for one of a newer app, or a broken one. The others still count."""
    try:
        return row["author"], ENTRY.validate_json(crypto.unseal(key, row["body"], entry_context(event_id, row["id"])))
    except crypto.Unsealable, ValidationError:
        return None


def read_event(server: Server, event_id: str) -> SharedEvent | None:
    """Only for events with guests; the server has no key for others."""
    key = guest_key(server, event_id)
    if key is None:
        return None
    rows = server.db.all("SELECT * FROM event_entry WHERE event_id = ? ORDER BY seq", event_id)
    return SharedEvent.of(filter(None, (_open_entry(key, event_id, row) for row in rows)))


def read_entry(server: Server, event_id: str, seq: int) -> Opened | None:
    key, row = (
        guest_key(server, event_id),
        server.db.one("SELECT * FROM event_entry WHERE event_id = ? AND seq = ?", event_id, seq),
    )
    return _open_entry(key, event_id, row) if key and row else None


def write_as_guest(server: Server, event_id: str, person_id: str, entry: BaseModel) -> int:
    key = guest_key(server, event_id)
    if key is None:
        raise ApiError(404, "not_found", "No such event")
    entry_id = new_id()
    return append(
        server,
        event_id,
        entry_id,
        f"guest:{person_id}",
        crypto.seal(key, entry.model_dump_json().encode(), entry_context(event_id, entry_id)),
    )


def seal_again(server: Server) -> None:
    """After the server's key was replaced: what the old one encrypted gets the new one."""
    with server.db.tx() as db:
        for row in db.all("SELECT id, guest_key FROM event WHERE guest_key IS NOT NULL"):
            plain = _open_with_server_key(server, row["guest_key"], _guest(row["id"]))
            db.run(
                "UPDATE event SET guest_key = ? WHERE id = ?",
                crypto.seal(server.settings.key, plain, _guest(row["id"])),
                row["id"],
            )
        db.run("UPDATE telegram_chat SET draft = NULL")
