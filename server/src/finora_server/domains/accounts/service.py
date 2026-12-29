"""Who uses the server. There is no password, because there is nothing here to come back for: everybody's records are on their phone.

The phone makes a random token and is known by it from then on. The token is in the phone's own backup, and so a new phone goes on where the
old one stopped.
"""

import logging
from dataclasses import dataclass

from sqlalchemy import delete, func, select, update
from sqlalchemy.ext.asyncio import AsyncSession

from finora_server.context import Context, NewItem
from finora_server.domains.accounts.models import User
from finora_server.domains.accounts.schemas import Connection, Me, NewPerson
from finora_server.domains.common.errors import ConflictError, NotAllowedError, SignedOutError, UnavailableError
from finora_server.domains.common.text import new_id
from finora_server.infrastructure import crypto
from finora_server.infrastructure.limits import DAY, HOUR, rule
from finora_server.infrastructure.vault import Vault

log = logging.getLogger(__name__)

TOKEN_PREFIX = "fnrs_"  # noqa: S105 - what a token begins with
SEEN_EVERY = HOUR


@dataclass(frozen=True, slots=True)
class Caller:
    user_id: str
    state: str


def token_text(token: bytes) -> str:
    return TOKEN_PREFIX + crypto.to_text(token)


def code_of(user_id: str) -> str:
    """Short enough to compare two of them by eye, such as 3F9-A1C."""
    return f"{user_id[:3]}-{user_id[3:6]}".upper()


async def find_caller(ctx: Context, given: str) -> Caller:
    """The phone's owner, also one who still waits for approval."""
    try:
        token = crypto.from_text(given.removeprefix(TOKEN_PREFIX)) if given.startswith(TOKEN_PREFIX) else b""
    except ValueError:
        token = b""
    async with ctx.db.read() as db:
        user = await db.scalar(select(User).where(User.secret == crypto.fingerprint(token)))
    if user is None:
        raise _unknown()
    if user.state == "blocked":
        raise NotAllowedError("blocked", "The admin has blocked this phone")
    await ctx.limits.hit(rule("phone", ctx.settings.app_per_minute, 60), user.id)
    if ctx.now() - user.seen_at >= SEEN_EVERY:
        async with ctx.db.tx() as db:
            await db.execute(update(User).where(User.id == user.id).values(seen_at=ctx.now()))
    return Caller(user.id, user.state)


def _unknown() -> SignedOutError:
    return SignedOutError("signed_out", "The server doesn't know this phone. Another one took over, or it has to connect again")


async def connect(ctx: Context, new: NewPerson, address: str) -> Connection:
    settings, secret = ctx.settings, crypto.fingerprint(new.token)
    async with ctx.db.tx() as db:
        known = await db.scalar(select(User.id).where(User.secret == secret))
        if known is not None:
            return Connection(id=known, code=code_of(known))
        if not settings.registration:
            raise NotAllowedError("registration_closed", "This server doesn't take new people")
        await ctx.limits.hit(rule("connect", settings.registrations_per_day, DAY), address)
        await forget_waiting(db, ctx)
        waiting = select(func.count()).select_from(User).where(User.state == "waiting")
        if (await db.scalar(waiting) or 0) >= settings.max_waiting:
            raise UnavailableError("too_many_waiting", "Too many people wait for approval, try again later")
        user_id, now = new_id(), ctx.now()
        db.add(
            User(
                id=user_id,
                name=ctx.vault.hide("name", user_id, new.name),
                state="waiting",
                secret=secret,
                identity_key=new.identity_key,
                created_at=now,
                seen_at=now,
            )
        )
    log.info("Somebody new waits for approval")
    return Connection(id=user_id, code=code_of(user_id))


async def take_over(ctx: Context, who: Caller, token: bytes) -> None:
    """From now on only the phone with [token] is this person's: the old phone's stops working, and nobody wakes it any more."""
    secret = crypto.fingerprint(token)
    async with ctx.db.tx() as db:
        user = await get_user(db, who.user_id)
        if user.secret == secret:
            return
        if await db.scalar(select(User.id).where(User.secret == secret)) is not None:
            raise ConflictError("id_taken", "Make another token")
        user.secret, user.push = secret, None


async def me(ctx: Context, user_id: str) -> Me:
    async with ctx.db.read() as db:
        user = await get_user(db, user_id)
    return Me(
        id=user.id,
        code=code_of(user.id),
        name=ctx.vault.show("name", user.id, user.name),
        state=user.state,
        identity_key=user.identity_key,
        push=user.push is not None,
    )


async def get_user(db: AsyncSession, user_id: str) -> User:
    """The caller, who may have been deleted since the request came in."""
    user = await db.get(User, user_id)
    if user is None:
        raise _unknown()
    return user


async def name_of(ctx: Context, user_id: str) -> str | None:
    async with ctx.db.read() as db:
        hidden = await db.scalar(select(User.name).where(User.id == user_id))
    return None if hidden is None else ctx.vault.show("name", user_id, hidden)


async def rename(ctx: Context, user_id: str, name: str) -> None:
    async with ctx.db.tx() as db:
        (await get_user(db, user_id)).name = ctx.vault.hide("name", user_id, name)


# What the admin does.


async def approve(ctx: Context, user_id: str) -> bool:
    async with ctx.db.tx() as db:
        user = await db.get(User, user_id)
        if user is None or user.state != "waiting":
            return False
        user.state, user.approved_at = "active", ctx.now()
    ctx.tell(NewItem(user_id))
    return True


async def set_blocked(ctx: Context, user_id: str, *, blocked: bool) -> bool:
    before, after = ("active", "blocked") if blocked else ("blocked", "active")
    async with ctx.db.tx() as db:
        user = await db.get(User, user_id)
        if user is None or user.state != before:
            return False
        user.state = after
        return True


async def delete_user(ctx: Context, user_id: str, *, only: str | None = None) -> None:
    """With everything that belongs to them, as the tables say. [only] when they are still in this state."""
    async with ctx.db.tx() as db:
        user = await db.get(User, user_id)
        if user is not None and only in {None, user.state}:
            await db.delete(user)


# What the server does by itself.


async def forget_waiting(db: AsyncSession, ctx: Context) -> None:
    """Whoever wasn't approved for two weeks."""
    too_old = ctx.now() - ctx.settings.waiting_days * DAY
    await db.execute(delete(User).where(User.state == "waiting", User.created_at < too_old))


async def rekey(db: AsyncSession, vault: Vault) -> None:
    for user in await db.scalars(select(User)):
        user.name = vault.hide("name", user.id, vault.show("name", user.id, user.name))
        if user.push is not None:
            user.push = vault.hide("push", user.id, vault.show("push", user.id, user.push))
