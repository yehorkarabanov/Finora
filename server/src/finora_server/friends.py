"""Who knows whom, and messages between them. The server sees who writes to whom and when, never what.

An invitation is a link that one friend gives the other directly. Behind its `#`, which browsers don't send, it has the
inviter's public key and a secret. So the one who accepts knows the real key, and proves with the secret to have had the link: this
server can't put itself in between.
"""

import base64
import hashlib
import html
from datetime import datetime

from fastapi import APIRouter, Request
from fastapi.responses import HTMLResponse
from pydantic import BaseModel

from finora_server import crypto, inbox
from finora_server.accounts import Body, Id, User
from finora_server.database import Database
from finora_server.limits import Rule
from finora_server.server import Ctx, Server
from finora_server.web import ApiError, Key32, SealedText, moment

router = APIRouter(prefix="/v1/friends", tags=["friends"])
page = APIRouter(include_in_schema=False)

INVITE_DAYS = 7
MOST_INVITES = 20
MOST_FRIENDS = 200
MESSAGES_PER_DAY = 300


class NewInvite(Body):
    code: Key32
    """Chosen by the phone. Kept as a hash, like a password."""


class Invite(BaseModel):
    url: str
    """The phone adds `#` with its public key and the secret."""
    expires_at: datetime


class Acceptance(Body):
    code: Key32
    proof: SealedText
    """The accepting phone's public key, encrypted with the secret of the link."""


class Friend(BaseModel):
    id: str
    name: str
    identity_key: Key32
    since: datetime


class NewMessage(Body):
    id: Id
    body: SealedText


@router.post("/invites", status_code=201)
async def invite(body: NewInvite, who: User, server: Ctx) -> Invite:
    expires = server.now() + INVITE_DAYS * 86400
    with server.db.tx() as db:
        db.run("DELETE FROM friend_invite WHERE expires_at < ?", server.now())
        if db.value("SELECT count(*) FROM friend_invite WHERE user_id = ?", who.user_id) >= MOST_INVITES:
            raise ApiError(409, "too_many_invites", "Too many invitations are open")
        code = crypto.fingerprint(body.code)
        if db.value("SELECT user_id FROM friend_invite WHERE code = ?", code) not in (None, who.user_id):
            # Somebody was given the link and tries to make it their own.
            raise ApiError(409, "id_taken", "Choose another code")
        db.run("INSERT OR REPLACE INTO friend_invite VALUES (?, ?, ?)", code, who.user_id, expires)
    return Invite(url=f"{server.settings.public_url}/i/{crypto.to_text(body.code)}", expires_at=moment(expires))


@router.post("/accept", status_code=201)
async def accept(body: Acceptance, who: User, server: Ctx) -> Friend:
    """Both are friends from now on. The phone has to compare the returned key with the one in the link."""
    code = crypto.fingerprint(body.code)
    with server.db.tx() as db:
        found = db.one("SELECT user_id FROM friend_invite WHERE code = ? AND expires_at >= ?", code, server.now())
        if found is None:
            raise ApiError(404, "invite_gone", "The invitation was used already or is too old")
        friend_id = found["user_id"]
        if friend_id == who.user_id:
            raise ApiError(409, "own_invite", "This is your own invitation")
        for user_id in (who.user_id, friend_id):
            if db.value("SELECT count(*) FROM friendship WHERE user_id = ?", user_id) >= MOST_FRIENDS:
                raise ApiError(409, "too_many_friends", "Too many friends")
        db.run("DELETE FROM friend_invite WHERE code = ?", code)
        for a, b in ((who.user_id, friend_id), (friend_id, who.user_id)):
            db.run("INSERT OR IGNORE INTO friendship VALUES (?, ?, ?)", a, b, server.now())
        name = db.value("SELECT name FROM user WHERE id = ?", who.user_id)
        note_id = crypto.to_text(code)[:32]
        inbox.add(db, server.now(), friend_id, "friend", note_id, body.proof, from_name=name, from_user=who.user_id)
    return _friends(server, who.user_id, friend_id)[0]


@router.get("")
async def friends(who: User, server: Ctx) -> list[Friend]:
    return _friends(server, who.user_id)


def _friends(server: Server, user_id: str, only: str | None = None) -> list[Friend]:
    rows = server.db.all(
        "SELECT u.id, u.name, u.identity_key, f.since FROM friendship f JOIN user u ON u.id = f.friend_id "
        "WHERE f.user_id = ? AND (?2 IS NULL OR u.id = ?2) ORDER BY u.name, u.id",
        user_id,
        only,
    )
    return [Friend(id=r["id"], name=r["name"], identity_key=r["identity_key"], since=moment(r["since"])) for r in rows]


@router.delete("/{friend_id}", status_code=204)
async def remove(friend_id: str, who: User, server: Ctx) -> None:
    """For both of them. What each has recorded stays."""
    with server.db.tx() as db:
        check_friend(db, who.user_id, friend_id)
        for a, b in ((who.user_id, friend_id), (friend_id, who.user_id)):
            db.run("DELETE FROM friendship WHERE user_id = ? AND friend_id = ?", a, b)
        db.run("DELETE FROM inbox WHERE user_id = ? AND from_user = ? AND state = 'waiting'", who.user_id, friend_id)


@router.post("/{friend_id}/messages", status_code=202)
async def send(friend_id: str, body: NewMessage, who: User, server: Ctx) -> None:
    """The phone chooses the id, so a message that is sent again after a lost answer arrives once."""
    with server.db.tx() as db:
        check_friend(db, who.user_id, friend_id)
        server.limits.hit(Rule("message", MESSAGES_PER_DAY, 86400), who.user_id)
        name = db.value("SELECT name FROM user WHERE id = ?", who.user_id)
        inbox.add(db, server.now(), friend_id, "message", body.id, body.body, from_name=name, from_user=who.user_id)


def check_friend(db: Database, user_id: str, friend_id: str) -> None:
    if not db.one("SELECT 1 FROM friendship WHERE user_id = ? AND friend_id = ?", user_id, friend_id):
        raise ApiError(404, "not_found", "No such friend")


@page.get("/i/{code}")
async def invitation(code: str, request: Request) -> HTMLResponse:
    """For somebody who opened the link in a browser. The same page whether the code is right or not."""
    russian = request.headers.get("accept-language", "").lower().startswith("ru")
    title = "Приглашение в Finora" if russian else "An invitation to Finora"
    text = (
        "Скопируйте адрес этой страницы целиком и вставьте его в приложении: Настройки → Сервер → Друзья → Добавить."
        if russian
        else "Copy the whole address of this page and paste it in the app: Settings → Server → Friends → Add."
    )
    style = (
        "body{font:18px/1.5 system-ui,sans-serif;max-width:28rem;margin:20vh auto;padding:0 1.5rem;background:#121314;color:#e3e2e3}"
        "h1{font-size:1.4rem;color:#6dffba}@media(prefers-color-scheme:light){body{background:#f8f8f9;color:#1b1c1d}h1{color:#006c46}}"
    )
    digest = base64.b64encode(hashlib.sha256(style.encode()).digest()).decode()
    return HTMLResponse(
        f'<!doctype html><html lang="{"ru" if russian else "en"}"><meta charset="utf-8"><meta name="viewport" content="width=device-width">'
        f"<title>{html.escape(title)}</title><style>{style}</style><h1>{html.escape(title)}</h1><p>{html.escape(text)}</p>",
        headers={"Content-Security-Policy": f"default-src 'none'; style-src 'sha256-{digest}'; frame-ancestors 'none'"},
    )
