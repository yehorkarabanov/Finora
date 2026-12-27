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
from sqlalchemy import delete, func, select
from sqlalchemy.ext.asyncio import AsyncSession

from finora_server import crypto, inbox, records
from finora_server.accounts import Body, Id, User
from finora_server.languages import Translations, language_of, translate
from finora_server.limits import Rule
from finora_server.records import FriendInvite, Friendship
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
    code, expires = crypto.fingerprint(body.code), server.now() + INVITE_DAYS * 86400
    async with server.db.tx() as db:
        await db.execute(delete(FriendInvite).where(FriendInvite.expires_at < server.now()))
        if (await db.scalar(select(func.count()).where(FriendInvite.user_id == who.user_id)) or 0) >= MOST_INVITES:
            raise ApiError(409, "too_many_invites", "Too many invitations are open")
        before = await db.get(FriendInvite, code)
        if before is None:
            db.add(FriendInvite(code=code, user_id=who.user_id, expires_at=expires))
        elif before.user_id == who.user_id:
            before.expires_at = expires
        else:
            # Somebody was given the link and tries to make it their own.
            raise ApiError(409, "id_taken", "Choose another code")
    return Invite(url=f"{server.settings.public_url}/i/{crypto.to_text(body.code)}", expires_at=moment(expires))


@router.post("/accept", status_code=201)
async def accept(body: Acceptance, who: User, server: Ctx) -> Friend:
    """Both are friends from now on. The phone has to compare the returned key with the one in the link."""
    code = crypto.fingerprint(body.code)
    async with server.db.tx() as db:
        found = await db.get(FriendInvite, code)
        if found is None or found.expires_at < server.now():
            raise ApiError(404, "invite_gone", "The invitation was used already or is too old")
        friend_id = found.user_id
        if friend_id == who.user_id:
            raise ApiError(409, "own_invite", "This is your own invitation")
        for user_id in (who.user_id, friend_id):
            if (await db.scalar(select(func.count()).where(Friendship.user_id == user_id)) or 0) >= MOST_FRIENDS:
                raise ApiError(409, "too_many_friends", "Too many friends")
        await db.delete(found)
        for a, b in ((who.user_id, friend_id), (friend_id, who.user_id)):
            if await db.get(Friendship, (a, b)) is None:
                db.add(Friendship(user_id=a, friend_id=b, since=server.now()))
        note = inbox.NewItem(
            user_id=friend_id,
            kind="friend",
            id=crypto.to_text(code)[:32],
            body=body.proof,
            from_name=await name_of(db, server, who.user_id),
            from_user=who.user_id,
        )
        await inbox.add(db, server, note)
        return next(f for f in await _friends(db, server, who.user_id) if f.id == friend_id)


async def name_of(db: AsyncSession, server: Server, user_id: str) -> str:
    hidden = await db.scalar(select(records.User.name).where(records.User.id == user_id))
    return "" if hidden is None else server.vault.show("name", user_id, hidden)


@router.get("")
async def friends(who: User, server: Ctx) -> list[Friend]:
    async with server.db.read() as db:
        return await _friends(db, server, who.user_id)


async def _friends(db: AsyncSession, server: Server, user_id: str) -> list[Friend]:
    rows = await db.execute(
        select(records.User, Friendship.since)
        .join(Friendship, Friendship.friend_id == records.User.id)
        .where(Friendship.user_id == user_id)
    )
    known = [
        Friend(
            id=user.id,
            name=server.vault.show("name", user.id, user.name),
            identity_key=user.identity_key,
            since=moment(since),
        )
        for user, since in rows
    ]
    return sorted(known, key=lambda f: (f.name.casefold(), f.id))


@router.delete("/{friend_id}", status_code=204)
async def remove(friend_id: str, who: User, server: Ctx) -> None:
    """For both of them. What each has recorded stays."""
    async with server.db.tx() as db:
        await check_friend(db, who.user_id, friend_id)
        for a, b in ((who.user_id, friend_id), (friend_id, who.user_id)):
            await db.execute(delete(Friendship).where(Friendship.user_id == a, Friendship.friend_id == b))
        await db.execute(
            delete(records.InboxItem).where(
                records.InboxItem.user_id == who.user_id,
                records.InboxItem.from_user == friend_id,
                records.InboxItem.state == "waiting",
            )
        )


@router.post("/{friend_id}/messages", status_code=202)
async def send(friend_id: str, body: NewMessage, who: User, server: Ctx) -> None:
    """The phone chooses the id, so a message that is sent again after a lost answer arrives once."""
    async with server.db.tx() as db:
        await check_friend(db, who.user_id, friend_id)
        server.limits.hit(Rule("message", MESSAGES_PER_DAY, 86400), who.user_id)
        name = await name_of(db, server, who.user_id)
        message = inbox.NewItem(
            user_id=friend_id, kind="message", id=body.id, body=body.body, from_name=name, from_user=who.user_id
        )
        await inbox.add(db, server, message)


async def check_friend(db: AsyncSession, user_id: str, friend_id: str) -> None:
    if await db.get(Friendship, (user_id, friend_id)) is None:
        raise ApiError(404, "not_found", "No such friend")


_TITLE = "An invitation to Finora"
_TEXT = "Copy the whole address of this page and paste it in the app: Settings → Server → Friends → Add."
TRANSLATIONS: Translations = {
    "ru": {
        _TITLE: "Приглашение в Finora",
        _TEXT: "Скопируйте адрес этой страницы целиком и вставьте его в приложении: Настройки → Сервер → Друзья → Добавить.",
    },
    "uk": {
        _TITLE: "Запрошення до Finora",
        _TEXT: "Скопіюйте повну адресу цієї сторінки й вставте її в застосунку: Налаштування → Сервер → Друзі → Додати.",
    },
}
_STYLE = (
    "body{font:18px/1.5 system-ui,sans-serif;max-width:28rem;margin:20vh auto;padding:0 1.5rem;background:#121314;color:#e3e2e3}"
    "h1{font-size:1.4rem;color:#6dffba}@media(prefers-color-scheme:light){body{background:#f8f8f9;color:#1b1c1d}h1{color:#006c46}}"
)
_STYLE_DIGEST = base64.b64encode(hashlib.sha256(_STYLE.encode()).digest()).decode()


@page.get("/i/{code}")
async def invitation(code: str, request: Request) -> HTMLResponse:  # noqa: ARG001 - it has to be in the address, and nothing is said about it
    """For somebody who opened the link in a browser. The same page whether the code is right or not."""
    language = language_of(request.headers.get("accept-language"))
    title, text = (html.escape(translate(TRANSLATIONS, language, t, {})) for t in (_TITLE, _TEXT))
    return HTMLResponse(
        f'<!doctype html><html lang="{language}"><meta charset="utf-8"><meta name="viewport" content="width=device-width">'
        f"<title>{title}</title><style>{_STYLE}</style><h1>{title}</h1><p>{text}</p>",
        headers={"Content-Security-Policy": f"default-src 'none'; style-src 'sha256-{_STYLE_DIGEST}'; frame-ancestors 'none'"},
    )
