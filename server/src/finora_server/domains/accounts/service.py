"""Accounts, signing in, devices. The server never gets a password, only a secret the phone derives from it."""

import contextlib
import json
import logging
from collections.abc import Sequence
from dataclasses import dataclass

from sqlalchemy import delete, func, select, update
from sqlalchemy.ext.asyncio import AsyncSession

from finora_server.context import Context
from finora_server.domains.accounts.models import Device, User
from finora_server.domains.accounts.schemas import DeviceInfo, KdfBody, Keyring, Me, NewPassword, Registration, Session, SignIn
from finora_server.domains.common.errors import ConflictError, NotAllowedError, NotFoundError, SignedOutError, UnavailableError
from finora_server.domains.common.schemas import moment
from finora_server.domains.common.text import new_id
from finora_server.infrastructure import crypto
from finora_server.infrastructure.limits import DAY, HOUR, rule
from finora_server.infrastructure.storage import StorageError
from finora_server.infrastructure.vault import Vault

log = logging.getLogger(__name__)

SESSION_PREFIX = "fnrs_"
SEEN_EVERY = HOUR
FAILURES = rule("failed-sign-in", 5, 15 * 60)
"""For one login from one address."""
GUESSES = rule("guess", 300, HOUR)
"""For one login from everywhere."""
MOST_DEVICES = 20


@dataclass(frozen=True, slots=True)
class Caller:
    user_id: str
    device_id: str
    state: str


async def find_caller(ctx: Context, token: str) -> Caller:
    """The signed-in device, also of somebody who still waits for approval."""
    row = None
    if token.startswith(SESSION_PREFIX):
        async with ctx.db.read() as db:
            found = await db.execute(
                select(Device, User.state)
                .join(User, User.id == Device.user_id)
                .where(Device.secret == crypto.fingerprint(token.encode()))
            )
            row = found.one_or_none()
    if row is None or ctx.now() - row[0].seen_at > ctx.settings.session_days * DAY:
        raise _signed_out()
    device, state = row
    if state == "blocked":
        raise _blocked()
    await ctx.limits.hit(rule("device", ctx.settings.app_per_minute, 60), device.id)
    if ctx.now() - device.seen_at >= SEEN_EVERY:
        async with ctx.db.tx(quiet=True) as db:
            await db.execute(update(Device).where(Device.id == device.id).values(seen_at=ctx.now()))
    return Caller(device.user_id, device.id, state)


def _signed_out() -> SignedOutError:
    return SignedOutError("signed_out", "Sign in again")


def _blocked() -> NotAllowedError:
    return NotAllowedError("blocked", "The admin has blocked this account")


def _new_session(db: AsyncSession, ctx: Context, user_id: str, name: str) -> Session:
    token, device_id, now = SESSION_PREFIX + crypto.to_text(crypto.new_key()), new_id(), ctx.now()
    db.add(
        Device(
            id=device_id,
            user_id=user_id,
            name=ctx.vault.hide("device", device_id, name),
            secret=crypto.fingerprint(token.encode()),
            created_at=now,
            seen_at=now,
        )
    )
    return Session(token=token, device_id=device_id)


async def register(ctx: Context, new: Registration, address: str) -> Session:
    settings = ctx.settings
    if not settings.registration:
        raise NotAllowedError("registration_closed", "This server doesn't take new accounts")
    await ctx.limits.hit(rule("register", settings.registrations_per_day, DAY), address)
    mark = ctx.vault.mark("login", new.login)
    async with ctx.db.tx() as db:
        await forget_waiting(db, ctx)
        waiting = select(func.count()).select_from(User).where(User.state == "waiting")
        if (await db.scalar(waiting) or 0) >= settings.max_waiting:
            raise UnavailableError("too_many_waiting", "Too many accounts wait for approval, try again later")
        if await db.scalar(select(User.id).where(User.login_mark == mark)) is not None:
            raise ConflictError("login_taken", "Somebody already has this login")
        user_id = new_id()
        db.add(
            User(
                id=user_id,
                login_mark=mark,
                login=ctx.vault.hide("login", user_id, new.login),
                name=ctx.vault.hide("name", user_id, new.name),
                state="waiting",
                kdf=new.kdf.model_dump_json(),
                login_secret=crypto.fingerprint(new.login_secret),
                recovery_secret=crypto.fingerprint(new.recovery_secret),
                identity_key=new.identity_key,
                keyring=new.keyring.model_dump_json(),
                sync_key_id=new.sync_key_id,
                created_at=ctx.now(),
            )
        )
        await db.flush()
        session = _new_session(db, ctx, user_id, new.device_name)
    log.info("A new account waits for approval")
    return session


async def forget_waiting(db: AsyncSession, ctx: Context) -> None:
    """Whoever wasn't approved for two weeks."""
    too_old = ctx.now() - ctx.settings.waiting_days * DAY
    await db.execute(delete(User).where(User.state == "waiting", User.created_at < too_old))


async def kdf_of(ctx: Context, login: str) -> KdfBody:
    """How to turn the password into a secret. An unknown login gets an answer that looks the same, and always the same one."""
    async with ctx.db.read() as db:
        found = await db.scalar(select(User.kdf).where(User.login_mark == ctx.vault.mark("login", login)))
    if found is not None:
        return KdfBody.model_validate_json(found)
    kdf = crypto.Kdf(crypto.derive(ctx.settings.key, f"unknown-login/{login}", 16))
    return KdfBody(salt=kdf.salt, memory_kib=kdf.memory_kib, passes=kdf.passes, lanes=kdf.lanes)


async def sign_in(ctx: Context, given: SignIn, address: str) -> Session:
    await ctx.limits.hit(rule("sign-in", ctx.settings.sign_in_per_hour, HOUR), address)
    mark = ctx.vault.mark("login", given.login)
    user_id = await _check_secret(ctx, mark, given.secret, address, by=given.by)
    async with ctx.db.tx() as db:
        # A phone that signs in again and again must not fill the list of devices.
        own = select(Device.id).where(Device.user_id == user_id)
        latest = (await db.scalars(own.order_by(Device.seen_at.desc()).limit(MOST_DEVICES - 1))).all()
        await db.execute(delete(Device).where(Device.user_id == user_id, Device.id.not_in(latest)))
        return _new_session(db, ctx, user_id, given.device_name)


async def _check_secret(ctx: Context, login_mark: bytes, secret: bytes, address: str, *, by: str = "password") -> str:
    """The user's id. After five failures there are no more tries from there for a while; nobody else is held up by it.

    A login that is guessed at from many addresses takes no password at all until that stops, or the right one would still get
    through. Phones that are signed in go on, and the recovery code works: it can't be guessed.
    """
    login = login_mark.hex()
    subject = f"{login} {address}"
    # Counted before the look at the records, or many tries at the same moment would all get through.
    await ctx.limits.hit(FAILURES, subject)
    if by == "password":
        await ctx.limits.hit(GUESSES, login)
    async with ctx.db.read() as db:
        user = await db.scalar(select(User).where(User.login_mark == login_mark))
    expected = bytes(32) if user is None else user.login_secret if by == "password" else user.recovery_secret
    fits = crypto.same(crypto.fingerprint(secret), expected)
    if user is None or not fits:
        raise SignedOutError("wrong_login", "The login or the password is wrong")
    await ctx.limits.forget(FAILURES, subject)
    if user.state == "blocked":
        raise _blocked()
    return user.id


async def me(ctx: Context, user_id: str) -> Me:
    async with ctx.db.read() as db:
        user = await get_user(db, user_id)
    return Me(
        id=user.id,
        login=ctx.vault.show("login", user.id, user.login),
        name=ctx.vault.show("name", user.id, user.name),
        state=user.state,
        kdf=KdfBody.model_validate_json(user.kdf),
        identity_key=user.identity_key,
        keyring=Keyring.model_validate_json(user.keyring),
        keyring_version=user.keyring_version,
        sync_key_id=user.sync_key_id,
    )


async def get_user(db: AsyncSession, user_id: str) -> User:
    """The caller, who may have been deleted since the request came in."""
    user = await db.get(User, user_id)
    if user is None:
        raise _signed_out()
    return user


async def name_of(db: AsyncSession, ctx: Context, user_id: str) -> str:
    hidden = await db.scalar(select(User.name).where(User.id == user_id))
    return "" if hidden is None else ctx.vault.show("name", user_id, hidden)


async def rename(ctx: Context, user_id: str, name: str) -> None:
    async with ctx.db.tx() as db:
        (await get_user(db, user_id)).name = ctx.vault.hide("name", user_id, name)


async def change_password(ctx: Context, who: Caller, new: NewPassword) -> None:
    async with ctx.db.read() as db:
        check_version(await get_user(db, who.user_id), new.keyring_version)
    kdf, keyring = new.kdf.model_dump_json(), new.keyring.model_dump_json()
    await put_keyring_copy(ctx, who.user_id, kdf, keyring)
    async with ctx.db.tx() as db:
        user = await get_user(db, who.user_id)
        check_version(user, new.keyring_version)
        user.kdf, user.keyring = kdf, keyring
        user.keyring_version += 1
        user.login_secret = crypto.fingerprint(new.login_secret)
        if new.recovery_secret is not None:
            user.recovery_secret = crypto.fingerprint(new.recovery_secret)
        await db.execute(delete(Device).where(Device.user_id == who.user_id, Device.id != who.device_id))


def check_version(user: User, version: int) -> None:
    if user.keyring_version != version:
        raise ConflictError("keyring_changed", "Another device changed the keys, get them again")


async def put_keyring_copy(ctx: Context, user_id: str, kdf: str, keyring: str) -> None:
    """Next to the backups, so that they and the password are enough even if this server is gone."""
    ring = {"format": 1, "kdf": json.loads(kdf), "keyring": json.loads(keyring)}
    await ctx.storage.put(f"users/{user_id}/keyring", json.dumps(ring).encode())


async def save_keyring_copy(ctx: Context, user_id: str) -> None:
    async with ctx.db.read() as db:
        user = await get_user(db, user_id)
    await put_keyring_copy(ctx, user_id, user.kdf, user.keyring)


async def delete_me(ctx: Context, who: Caller, secret: bytes, address: str) -> None:
    """Asks for the password again: a found phone is not enough."""
    async with ctx.db.read() as db:
        mark = (await get_user(db, who.user_id)).login_mark
    await _check_secret(ctx, mark, secret, address)
    await delete_user(ctx, who.user_id)


async def devices(ctx: Context, who: Caller) -> list[DeviceInfo]:
    return [
        DeviceInfo(
            id=d.id,
            name=ctx.vault.show("device", d.id, d.name),
            signed_in_at=moment(d.created_at),
            seen_at=moment(d.seen_at),
            this_one=d.id == who.device_id,
        )
        for d in await devices_of(ctx, who.user_id)
    ]


async def devices_of(ctx: Context, user_id: str) -> Sequence[Device]:
    async with ctx.db.read() as db:
        own = select(Device).where(Device.user_id == user_id)
        return (await db.scalars(own.order_by(Device.seen_at.desc(), Device.id))).all()


async def disconnect(ctx: Context, user_id: str, device_id: str) -> None:
    async with ctx.db.tx() as db:
        device = await db.get(Device, device_id)
        if device is None or device.user_id != user_id:
            raise NotFoundError("not_found", "No such device")
        await db.delete(device)


# What the admin does.


async def login_of(ctx: Context, user_id: str) -> str | None:
    async with ctx.db.read() as db:
        hidden = await db.scalar(select(User.login).where(User.id == user_id))
    return None if hidden is None else ctx.vault.show("login", user_id, hidden)


async def approve(ctx: Context, user_id: str) -> bool:
    async with ctx.db.tx() as db:
        user = await db.get(User, user_id)
        if user is None or user.state != "waiting":
            return False
        user.state, user.approved_at = "active", ctx.now()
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
    """[only] when they are still in this state."""
    async with ctx.db.tx() as db:
        user = await db.get(User, user_id)
        if user is None or (only is not None and user.state != only):
            return
        await db.delete(user)
    # What a failure leaves behind is encrypted, belongs to nobody and is swept up daily.
    with contextlib.suppress(StorageError):
        for stored in await ctx.storage.objects(f"users/{user_id}/"):
            await ctx.storage.delete(stored.key)


# What the server does by itself.


async def forget_old_devices(db: AsyncSession, ctx: Context) -> None:
    await db.execute(delete(Device).where(Device.seen_at < ctx.now() - ctx.settings.session_days * DAY))


async def rekey(db: AsyncSession, vault: Vault) -> None:
    for user in await db.scalars(select(User)):
        login = vault.show("login", user.id, user.login)
        user.login, user.login_mark = vault.hide("login", user.id, login), vault.mark("login", login)
        user.name = vault.hide("name", user.id, vault.show("name", user.id, user.name))
    for device in await db.scalars(select(Device)):
        device.name = vault.hide("device", device.id, vault.show("device", device.id, device.name))
