"""Who knows whom, and messages between them. The server sees who writes to whom and when, never what.

An invitation is a link that one friend gives the other directly. Behind its `#`, which browsers don't send, it has the
inviter's public key and a secret. So the one who accepts knows the real key, and proves with the secret to have had the link: this
server can't put itself in between.
"""

from sqlalchemy import delete, func, select
from sqlalchemy.ext.asyncio import AsyncSession

from finora_server.context import Context
from finora_server.domains.accounts.models import User
from finora_server.domains.accounts.service import name_of
from finora_server.domains.common.errors import ConflictError, NotFoundError
from finora_server.domains.common.schemas import moment
from finora_server.domains.friends.models import FriendInvite, Friendship
from finora_server.domains.friends.schemas import Acceptance, Friend, FriendInviteLink, NewMessage
from finora_server.domains.inbox import service as inbox
from finora_server.infrastructure import crypto
from finora_server.infrastructure.limits import DAY, rule

INVITE_DAYS = 7
MOST_INVITES = 20
MOST_FRIENDS = 200
MESSAGES = rule("message", 300, DAY)


async def invite(ctx: Context, user_id: str, code: bytes) -> FriendInviteLink:
    mark, expires = crypto.fingerprint(code), ctx.now() + INVITE_DAYS * DAY
    async with ctx.db.tx() as db:
        await forget_invites(db, ctx)
        if (await db.scalar(select(func.count()).where(FriendInvite.user_id == user_id)) or 0) >= MOST_INVITES:
            raise ConflictError("too_many_invites", "Too many invitations are open")
        before = await db.get(FriendInvite, mark)
        if before is None:
            db.add(FriendInvite(code=mark, user_id=user_id, expires_at=expires))
        elif before.user_id == user_id:
            before.expires_at = expires
        else:
            # Somebody was given the link and tries to make it their own.
            raise ConflictError("id_taken", "Choose another code")
    return FriendInviteLink(url=f"{ctx.settings.public_url}/i/{crypto.to_text(code)}", expires_at=moment(expires))


async def accept(ctx: Context, user_id: str, given: Acceptance) -> Friend:
    code = crypto.fingerprint(given.code)
    async with ctx.db.tx() as db:
        found = await db.get(FriendInvite, code)
        if found is None or found.expires_at < ctx.now():
            raise NotFoundError("invite_gone", "The invitation was used already or is too old")
        friend_id = found.user_id
        if friend_id == user_id:
            raise ConflictError("own_invite", "This is your own invitation")
        for one in (user_id, friend_id):
            if (await db.scalar(select(func.count()).where(Friendship.user_id == one)) or 0) >= MOST_FRIENDS:
                raise ConflictError("too_many_friends", "Too many friends")
        await db.delete(found)
        for a, b in ((user_id, friend_id), (friend_id, user_id)):
            if await db.get(Friendship, (a, b)) is None:
                db.add(Friendship(user_id=a, friend_id=b, since=ctx.now()))
        note = inbox.NewItem(
            user_id=friend_id,
            kind="friend",
            id=crypto.to_text(code)[:32],
            body=given.proof,
            from_name=await name_of(db, ctx, user_id),
            from_user=user_id,
        )
        await inbox.add(db, ctx, note)
        return next(f for f in await _friends(db, ctx, user_id) if f.id == friend_id)


async def friends(ctx: Context, user_id: str) -> list[Friend]:
    async with ctx.db.read() as db:
        return await _friends(db, ctx, user_id)


async def _friends(db: AsyncSession, ctx: Context, user_id: str) -> list[Friend]:
    rows = await db.execute(
        select(User, Friendship.since).join(Friendship, Friendship.friend_id == User.id).where(Friendship.user_id == user_id)
    )
    known = [
        Friend(
            id=user.id,
            name=ctx.vault.show("name", user.id, user.name),
            identity_key=user.identity_key,
            since=moment(since),
        )
        for user, since in rows
    ]
    return sorted(known, key=lambda f: (f.name.casefold(), f.id))


async def remove(ctx: Context, user_id: str, friend_id: str) -> None:
    async with ctx.db.tx() as db:
        await check_friend(db, user_id, friend_id)
        for a, b in ((user_id, friend_id), (friend_id, user_id)):
            await db.execute(delete(Friendship).where(Friendship.user_id == a, Friendship.friend_id == b))
        await inbox.forget_from(db, user_id, friend_id)


async def send(ctx: Context, user_id: str, friend_id: str, message: NewMessage) -> None:
    async with ctx.db.tx() as db:
        await check_friend(db, user_id, friend_id)
        await ctx.limits.hit(MESSAGES, user_id)
        item = inbox.NewItem(
            user_id=friend_id,
            kind="message",
            id=message.id,
            body=message.body,
            from_name=await name_of(db, ctx, user_id),
            from_user=user_id,
        )
        await inbox.add(db, ctx, item)


async def check_friend(db: AsyncSession, user_id: str, friend_id: str) -> None:
    if await db.get(Friendship, (user_id, friend_id)) is None:
        raise NotFoundError("not_found", "No such friend")


async def forget_invites(db: AsyncSession, ctx: Context) -> None:
    await db.execute(delete(FriendInvite).where(FriendInvite.expires_at < ctx.now()))
