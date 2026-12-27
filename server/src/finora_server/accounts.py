"""Accounts, signing in, devices. The server never gets a password, only a secret the phone derives from it."""

import contextlib
import json
import logging
import re
from collections.abc import Sequence
from dataclasses import dataclass
from datetime import datetime
from typing import Annotated, Literal

from fastapi import APIRouter, Depends, Request
from pydantic import AfterValidator, BaseModel, ConfigDict, Field
from sqlalchemy import delete, func, select, update
from sqlalchemy.ext.asyncio import AsyncSession

from finora_server import crypto, records
from finora_server.limits import Rule
from finora_server.server import Ctx, Server
from finora_server.storage import StorageError
from finora_server.text import new_id, one_line
from finora_server.web import ApiError, Key32, SealedText, ShortBytes, moment

log = logging.getLogger(__name__)
router = APIRouter(prefix="/v1", tags=["accounts"])

SESSION_PREFIX = "fnrs_"
SEEN_EVERY = 3600
GUESSES = Rule("guess", 300, 3600)
MOST_DEVICES = 20


def _login(value: str) -> str:
    login = value.strip().lower()
    if not re.fullmatch(r"[a-z0-9][a-z0-9._-]{2,31}", login):
        raise ValueError("3 to 32 latin letters, digits, dots, dashes or underscores")
    return login


def _name(value: str) -> str:
    name = one_line(value, 40)
    if not name:
        raise ValueError("can't be empty")
    return name


type Login = Annotated[str, AfterValidator(_login)]
type Name = Annotated[str, Field(max_length=200), AfterValidator(_name)]
type Id = Annotated[str, Field(pattern=r"^[A-Za-z0-9_-]{8,64}$")]


class Body(BaseModel):
    model_config = ConfigDict(extra="forbid")


class KdfBody(Body):
    """Lower values than these would make a stolen password list cheap to try out."""

    salt: ShortBytes = Field(min_length=16)
    memory_kib: int = Field(ge=crypto.LEAST_MEMORY_KIB, le=1024 * 1024)
    passes: int = Field(ge=crypto.LEAST_PASSES, le=20)
    lanes: int = Field(ge=1, le=8)


class Keyring(Body):
    """The account key, wrapped once with the password and once with the recovery code, and the other keys, wrapped with it."""

    password: SealedText
    recovery: SealedText
    keys: SealedText


class Registration(Body):
    login: Login
    name: Name
    kdf: KdfBody
    login_secret: Key32
    recovery_secret: Key32
    identity_key: Key32
    keyring: Keyring
    sync_key_id: Id
    device_name: Name


class SignInStart(Body):
    login: Login


class SignIn(Body):
    login: Login
    secret: Key32
    by: Literal["password", "recovery_code"] = "password"
    device_name: Name


class NewPassword(Body):
    kdf: KdfBody
    login_secret: Key32
    recovery_secret: Key32 | None = None
    keyring: Keyring
    keyring_version: int


class WrappedKey(Body):
    id: Id
    wrapped_sync_key: SealedText


class NewKeyring(Body):
    """The sync key was replaced: Claude's other keys get it as well, and a removed one doesn't."""

    keyring: Keyring
    keyring_version: int
    sync_key_id: Id
    ai_keys: list[WrappedKey] = Field(default_factory=list, max_length=20)


class Rename(Body):
    name: Name


class Confirmation(Body):
    login_secret: Key32


class Session(BaseModel):
    token: str
    device_id: str


class Me(BaseModel):
    id: str
    login: str
    name: str
    state: str
    kdf: KdfBody
    identity_key: Key32
    keyring: Keyring
    keyring_version: int
    sync_key_id: str


class Device(BaseModel):
    id: str
    name: str
    signed_in_at: datetime
    seen_at: datetime
    this_one: bool


@dataclass(frozen=True, slots=True)
class Caller:
    user_id: str
    device_id: str
    state: str


async def any_caller(request: Request, server: Ctx) -> Caller:
    """The signed-in device, also of somebody who still waits for approval."""
    scheme, _, token = request.headers.get("authorization", "").partition(" ")
    row = None
    if scheme.lower() == "bearer" and token.startswith(SESSION_PREFIX):
        async with server.db.read() as db:
            found = await db.execute(
                select(records.Device, records.User.state)
                .join(records.User, records.User.id == records.Device.user_id)
                .where(records.Device.secret == crypto.fingerprint(token.encode()))
            )
            row = found.one_or_none()
    if row is None or server.now() - row[0].seen_at > server.settings.session_days * 86400:
        raise ApiError(401, "signed_out", "Sign in again", {"WWW-Authenticate": "Bearer"})
    device, state = row
    if state == "blocked":
        raise ApiError(403, "blocked", "The admin has blocked this account")
    server.limits.hit(Rule("device", server.settings.app_per_minute, 60), device.id)
    if server.now() - device.seen_at >= SEEN_EVERY:
        async with server.db.tx(quiet=True) as db:
            await db.execute(update(records.Device).where(records.Device.id == device.id).values(seen_at=server.now()))
    return Caller(device.user_id, device.id, state)


async def caller(who: Annotated[Caller, Depends(any_caller)]) -> Caller:
    if who.state != "active":
        raise ApiError(403, "waiting", "The admin hasn't approved this account yet")
    return who


type AnyUser = Annotated[Caller, Depends(any_caller)]
type User = Annotated[Caller, Depends(caller)]


def _new_session(db: AsyncSession, server: Server, user_id: str, name: str) -> Session:
    token, device_id, now = SESSION_PREFIX + crypto.to_text(crypto.new_key()), new_id(), server.now()
    db.add(
        records.Device(
            id=device_id,
            user_id=user_id,
            name=server.vault.hide("device", device_id, name),
            secret=crypto.fingerprint(token.encode()),
            created_at=now,
            seen_at=now,
        )
    )
    return Session(token=token, device_id=device_id)


@router.post("/accounts", status_code=201)
async def register(body: Registration, request: Request, server: Ctx) -> Session:
    """The account waits for the admin. The session works at once, but only to ask whether it is approved."""
    settings = server.settings
    if not settings.registration:
        raise ApiError(403, "registration_closed", "This server doesn't take new accounts")
    server.limits.hit(Rule("register", settings.registrations_per_day, 86400), request.state.address)
    mark = server.vault.mark("login", body.login)
    async with server.db.tx() as db:
        await forget_waiting(db, server)
        waiting = select(func.count()).select_from(records.User).where(records.User.state == "waiting")
        if (await db.scalar(waiting) or 0) >= settings.max_waiting:
            raise ApiError(503, "too_many_waiting", "Too many accounts wait for approval, try again later")
        if await db.scalar(select(records.User.id).where(records.User.login_mark == mark)) is not None:
            raise ApiError(409, "login_taken", "Somebody already has this login")
        user_id = new_id()
        db.add(
            records.User(
                id=user_id,
                login_mark=mark,
                login=server.vault.hide("login", user_id, body.login),
                name=server.vault.hide("name", user_id, body.name),
                state="waiting",
                kdf=body.kdf.model_dump_json(),
                login_secret=crypto.fingerprint(body.login_secret),
                recovery_secret=crypto.fingerprint(body.recovery_secret),
                identity_key=body.identity_key,
                keyring=body.keyring.model_dump_json(),
                sync_key_id=body.sync_key_id,
                created_at=server.now(),
            )
        )
        await db.flush()
        session = _new_session(db, server, user_id, body.device_name)
    log.info("A new account waits for approval")
    return session


async def forget_waiting(db: AsyncSession, server: Server) -> None:
    """Whoever wasn't approved for two weeks."""
    too_old = server.now() - server.settings.waiting_days * 86400
    await db.execute(delete(records.User).where(records.User.state == "waiting", records.User.created_at < too_old))


@router.post("/sign-in/start")
async def start_sign_in(body: SignInStart, server: Ctx) -> KdfBody:
    """How to turn the password into a secret. An unknown login gets an answer that looks the same, and always the same one."""
    async with server.db.read() as db:
        found = await db.scalar(select(records.User.kdf).where(records.User.login_mark == server.vault.mark("login", body.login)))
    if found is not None:
        return KdfBody.model_validate_json(found)
    kdf = crypto.Kdf(crypto.derive(server.settings.key, f"unknown-login/{body.login}", 16))
    return KdfBody(salt=kdf.salt, memory_kib=kdf.memory_kib, passes=kdf.passes, lanes=kdf.lanes)


@router.post("/sign-in")
async def sign_in(body: SignIn, request: Request, server: Ctx) -> Session:
    address = request.state.address
    server.limits.hit(Rule("sign-in", server.settings.sign_in_per_hour, 3600), address)
    mark = server.vault.mark("login", body.login)
    user_id = await _check_secret(server, mark, body.secret, address, by=body.by)
    async with server.db.tx() as db:
        # A phone that signs in again and again must not fill the list of devices.
        own = select(records.Device.id).where(records.Device.user_id == user_id)
        latest = (await db.scalars(own.order_by(records.Device.seen_at.desc()).limit(MOST_DEVICES - 1))).all()
        await db.execute(delete(records.Device).where(records.Device.user_id == user_id, records.Device.id.not_in(latest)))
        return _new_session(db, server, user_id, body.device_name)


async def _check_secret(server: Server, login_mark: bytes, secret: bytes, address: str, *, by: str = "password") -> str:
    """The user's id. After five failures every further try from there has to wait longer; nobody else is held up by it.

    A login that is guessed at from many addresses takes no password at all until that stops, or the right one would still get
    through. Phones that are signed in go on, and the recovery code works: it can't be guessed.
    """
    login = login_mark.hex()
    subject = f"{login} {address}"
    server.limits.check_wait(subject)
    if by == "password":
        server.limits.check(GUESSES, login)
    async with server.db.read() as db:
        user = await db.scalar(select(records.User).where(records.User.login_mark == login_mark))
    expected = bytes(32) if user is None else user.login_secret if by == "password" else user.recovery_secret
    fits = crypto.same(crypto.fingerprint(secret), expected)
    if user is None or not fits:
        server.limits.fail(subject)
        server.limits.hit(GUESSES, login)
        raise ApiError(401, "wrong_login", "The login or the password is wrong")
    server.limits.succeed(subject)
    if user.state == "blocked":
        raise ApiError(403, "blocked", "The admin has blocked this account")
    return user.id


@router.get("/me")
async def me(who: AnyUser, server: Ctx) -> Me:
    async with server.db.read() as db:
        user = await _found(db, who.user_id)
    return Me(
        id=user.id,
        login=server.vault.show("login", user.id, user.login),
        name=server.vault.show("name", user.id, user.name),
        state=user.state,
        kdf=KdfBody.model_validate_json(user.kdf),
        identity_key=user.identity_key,
        keyring=Keyring.model_validate_json(user.keyring),
        keyring_version=user.keyring_version,
        sync_key_id=user.sync_key_id,
    )


async def _found(db: AsyncSession, user_id: str) -> records.User:
    """The caller, who may have been deleted since the request came in."""
    user = await db.get(records.User, user_id)
    if user is None:
        raise ApiError(401, "signed_out", "Sign in again", {"WWW-Authenticate": "Bearer"})
    return user


@router.patch("/me", status_code=204)
async def rename(body: Rename, who: User, server: Ctx) -> None:
    async with server.db.tx() as db:
        (await _found(db, who.user_id)).name = server.vault.hide("name", who.user_id, body.name)


@router.put("/me/password", status_code=204)
async def change_password(body: NewPassword, who: User, server: Ctx) -> None:
    """Every other device is signed out. The backups open with the new password from now on."""
    async with server.db.read() as db:
        _check_version(await _found(db, who.user_id), body.keyring_version)
    kdf, keyring = body.kdf.model_dump_json(), body.keyring.model_dump_json()
    await _put_keyring_copy(server, who.user_id, kdf, keyring)
    async with server.db.tx() as db:
        user = await _found(db, who.user_id)
        _check_version(user, body.keyring_version)
        user.kdf, user.keyring = kdf, keyring
        user.keyring_version += 1
        user.login_secret = crypto.fingerprint(body.login_secret)
        if body.recovery_secret is not None:
            user.recovery_secret = crypto.fingerprint(body.recovery_secret)
        await db.execute(delete(records.Device).where(records.Device.user_id == who.user_id, records.Device.id != who.device_id))


@router.put("/me/keyring", status_code=204)
async def replace_keyring(body: NewKeyring, who: User, server: Ctx) -> None:
    """After a Claude key was removed. The sync copy has to be sent again, encrypted with the new key."""
    keyring = body.keyring.model_dump_json()
    async with server.db.read() as db:
        user = await _found(db, who.user_id)
        _check_version(user, body.keyring_version)
    await _put_keyring_copy(server, who.user_id, user.kdf, keyring)
    async with server.db.tx() as db:
        user = await _found(db, who.user_id)
        _check_version(user, body.keyring_version)
        user.keyring, user.sync_key_id = keyring, body.sync_key_id
        user.keyring_version += 1
        for key in body.ai_keys:
            await db.execute(
                update(records.AiKey)
                .where(records.AiKey.user_id == who.user_id, records.AiKey.id == key.id)
                .values(wrapped_sync_key=key.wrapped_sync_key, sync_key_id=body.sync_key_id)
            )


def _check_version(user: records.User, version: int) -> None:
    if user.keyring_version != version:
        raise ApiError(409, "keyring_changed", "Another device changed the keys, get them again")


async def _put_keyring_copy(server: Server, user_id: str, kdf: str, keyring: str) -> None:
    """Next to the backups, so that they and the password are enough even if this server is gone."""
    ring = {"format": 1, "kdf": json.loads(kdf), "keyring": json.loads(keyring)}
    await server.storage.put(f"users/{user_id}/keyring", json.dumps(ring).encode())


async def save_keyring_copy(server: Server, user_id: str) -> None:
    async with server.db.read() as db:
        user = await _found(db, user_id)
    await _put_keyring_copy(server, user_id, user.kdf, user.keyring)


@router.post("/me/delete", status_code=204)
async def delete_me(body: Confirmation, request: Request, who: AnyUser, server: Ctx) -> None:
    """The account and everything of it on the server. Asks for the password again: a found phone is not enough."""
    async with server.db.read() as db:
        mark = (await _found(db, who.user_id)).login_mark
    await _check_secret(server, mark, body.login_secret, request.state.address)
    await delete_user(server, who.user_id)


@router.get("/devices")
async def devices(who: User, server: Ctx) -> list[Device]:
    return [
        Device(
            id=d.id,
            name=server.vault.show("device", d.id, d.name),
            signed_in_at=moment(d.created_at),
            seen_at=moment(d.seen_at),
            this_one=d.id == who.device_id,
        )
        for d in await devices_of(server, who.user_id)
    ]


async def devices_of(server: Server, user_id: str) -> Sequence[records.Device]:
    async with server.db.read() as db:
        own = select(records.Device).where(records.Device.user_id == user_id)
        return (await db.scalars(own.order_by(records.Device.seen_at.desc(), records.Device.id))).all()


@router.delete("/devices/{device_id}", status_code=204)
async def sign_out(device_id: str, who: AnyUser, server: Ctx) -> None:
    if not await disconnect(server, who.user_id, device_id):
        raise ApiError(404, "not_found", "No such device")


async def disconnect(server: Server, user_id: str, device_id: str) -> bool:
    async with server.db.tx() as db:
        device = await db.get(records.Device, device_id)
        if device is None or device.user_id != user_id:
            return False
        await db.delete(device)
        return True


# For the admin.


async def login_of(server: Server, user_id: str) -> str | None:
    async with server.db.read() as db:
        hidden = await db.scalar(select(records.User.login).where(records.User.id == user_id))
    return None if hidden is None else server.vault.show("login", user_id, hidden)


async def approve(server: Server, user_id: str) -> bool:
    async with server.db.tx() as db:
        user = await db.get(records.User, user_id)
        if user is None or user.state != "waiting":
            return False
        user.state, user.approved_at = "active", server.now()
        return True


async def set_blocked(server: Server, user_id: str, *, blocked: bool) -> bool:
    before, after = ("active", "blocked") if blocked else ("blocked", "active")
    async with server.db.tx() as db:
        user = await db.get(records.User, user_id)
        if user is None or user.state != before:
            return False
        user.state = after
        return True


async def delete_user(server: Server, user_id: str, *, only: str | None = None) -> None:
    """[only] when they are still in this state."""
    async with server.db.tx() as db:
        user = await db.get(records.User, user_id)
        if user is None or (only is not None and user.state != only):
            return
        await db.delete(user)
    # What a failure leaves behind is encrypted, belongs to nobody and is swept up daily.
    with contextlib.suppress(StorageError):
        for stored in await server.storage.objects(f"users/{user_id}/"):
            await server.storage.delete(stored.key)
