"""Accounts, signing in, devices. The server never gets a password, only a secret the phone derives from it."""

import contextlib
import json
import logging
import re
from dataclasses import dataclass
from datetime import datetime
from typing import Annotated, Literal

from fastapi import APIRouter, Depends, Request
from pydantic import AfterValidator, BaseModel, ConfigDict, Field

from finora_server import crypto
from finora_server.database import Database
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
    memory_kib: int = Field(ge=19 * 1024, le=1024 * 1024)
    passes: int = Field(ge=2, le=20)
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
        row = server.db.one(
            "SELECT d.id, d.seen_at, d.user_id, u.state FROM device d JOIN user u ON u.id = d.user_id WHERE d.secret = ?",
            crypto.fingerprint(token.encode()),
        )
    if row is None or server.now() - row["seen_at"] > server.settings.session_days * 86400:
        raise ApiError(401, "signed_out", "Sign in again", {"WWW-Authenticate": "Bearer"})
    if row["state"] == "blocked":
        raise ApiError(403, "blocked", "The admin has blocked this account")
    server.limits.hit(Rule("device", server.settings.app_per_minute, 60), row["id"])
    if server.now() - row["seen_at"] >= SEEN_EVERY:
        with server.db.tx(quiet=True) as db:
            db.run("UPDATE device SET seen_at = ? WHERE id = ?", server.now(), row["id"])
    return Caller(row["user_id"], row["id"], row["state"])


async def caller(who: Annotated[Caller, Depends(any_caller)]) -> Caller:
    if who.state != "active":
        raise ApiError(403, "waiting", "The admin hasn't approved this account yet")
    return who


type AnyUser = Annotated[Caller, Depends(any_caller)]
type User = Annotated[Caller, Depends(caller)]


def _new_session(db: Database, user_id: str, name: str, now: int) -> Session:
    token, device_id = SESSION_PREFIX + crypto.to_text(crypto.new_key()), new_id()
    db.run("INSERT INTO device VALUES (?, ?, ?, ?, ?, ?)", device_id, user_id, name, crypto.fingerprint(token.encode()), now, now)
    return Session(token=token, device_id=device_id)


def _kdf_json(kdf: KdfBody) -> str:
    return kdf.model_dump_json()


@router.post("/accounts", status_code=201)
async def register(body: Registration, request: Request, server: Ctx) -> Session:
    """The account waits for the admin. The session works at once, but only to ask whether it is approved."""
    settings, now = server.settings, server.now()
    if not settings.registration:
        raise ApiError(403, "registration_closed", "This server doesn't take new accounts")
    server.limits.hit(Rule("register", settings.registrations_per_day, 86400), request.state.address)
    with server.db.tx() as db:
        db.run("DELETE FROM user WHERE state = 'waiting' AND created_at < ?", now - settings.waiting_days * 86400)
        if db.value("SELECT count(*) FROM user WHERE state = 'waiting'") >= settings.max_waiting:
            raise ApiError(503, "too_many_waiting", "Too many accounts wait for approval, try again later")
        if db.one("SELECT 1 FROM user WHERE login = ?", body.login):
            raise ApiError(409, "login_taken", "Somebody already has this login")
        user_id = new_id()
        db.run(
            "INSERT INTO user (id, login, name, state, kdf, login_secret, recovery_secret, identity_key, keyring, sync_key_id, created_at) "
            "VALUES (?, ?, ?, 'waiting', ?, ?, ?, ?, ?, ?, ?)",
            user_id,
            body.login,
            body.name,
            _kdf_json(body.kdf),
            crypto.fingerprint(body.login_secret),
            crypto.fingerprint(body.recovery_secret),
            body.identity_key,
            body.keyring.model_dump_json(),
            body.sync_key_id,
            now,
        )
        session = _new_session(db, user_id, body.device_name, now)
    log.info("A new account waits for approval")
    return session


@router.post("/sign-in/start")
async def start_sign_in(body: SignInStart, server: Ctx) -> KdfBody:
    """How to turn the password into a secret. An unknown login gets an answer that looks the same, and always the same one."""
    row = server.db.one("SELECT kdf FROM user WHERE login = ?", body.login)
    if row:
        return KdfBody.model_validate_json(row["kdf"])
    kdf = crypto.Kdf(crypto.derive(server.settings.key, f"unknown-login/{body.login}", 16))
    return KdfBody(salt=kdf.salt, memory_kib=kdf.memory_kib, passes=kdf.passes, lanes=kdf.lanes)


@router.post("/sign-in")
async def sign_in(body: SignIn, request: Request, server: Ctx) -> Session:
    address = request.state.address
    server.limits.hit(Rule("sign-in", server.settings.sign_in_per_hour, 3600), address)
    user_id = _check_secret(server, body.login, body.secret, address, by=body.by)
    with server.db.tx() as db:
        # A phone that signs in again and again must not fill the list of devices.
        db.run(
            "DELETE FROM device WHERE user_id = ? AND id NOT IN (SELECT id FROM device WHERE user_id = ? ORDER BY seen_at DESC LIMIT 19)",
            user_id,
            user_id,
        )
        return _new_session(db, user_id, body.device_name, server.now())


def _check_secret(server: Server, login: str, secret: bytes, address: str, *, by: str = "password") -> str:
    """The user's id. After five failures every further try from there has to wait longer; nobody else is held up by it.

    A login that is guessed at from many addresses takes no password at all until that stops, or the right one would still get
    through. Phones that are signed in go on, and the recovery code works: it can't be guessed.
    """
    column = "login_secret" if by == "password" else "recovery_secret"
    subject = f"{login} {address}"
    server.limits.check_wait(subject)
    if by == "password":
        server.limits.check(GUESSES, login)
    row = server.db.one(f"SELECT id, state, {column} AS secret FROM user WHERE login = ?", login)  # noqa: S608 - one of two names
    fits = crypto.same(crypto.fingerprint(secret), row["secret"] if row else bytes(32))
    if row is None or not fits:
        server.limits.fail(subject)
        server.limits.hit(GUESSES, login)
        raise ApiError(401, "wrong_login", "The login or the password is wrong")
    server.limits.succeed(subject)
    if row["state"] == "blocked":
        raise ApiError(403, "blocked", "The admin has blocked this account")
    return row["id"]


@router.get("/me")
async def me(who: AnyUser, server: Ctx) -> Me:
    row = server.db.one("SELECT * FROM user WHERE id = ?", who.user_id)
    assert row  # noqa: S101 - the caller was just found
    fields = {name: row[name] for name in ("id", "login", "name", "state", "identity_key", "keyring_version", "sync_key_id")}
    return Me(kdf=KdfBody.model_validate_json(row["kdf"]), keyring=Keyring.model_validate_json(row["keyring"]), **fields)


@router.patch("/me", status_code=204)
async def rename(body: Rename, who: User, server: Ctx) -> None:
    with server.db.tx() as db:
        db.run("UPDATE user SET name = ? WHERE id = ?", body.name, who.user_id)


@router.put("/me/password", status_code=204)
async def change_password(body: NewPassword, who: User, server: Ctx) -> None:
    """Every other device is signed out. The backups open with the new password from now on."""
    await _save_keyring_copy(server, who.user_id, _kdf_json(body.kdf), body.keyring.model_dump_json(), body.keyring_version)
    with server.db.tx() as db:
        _check_keyring_version(db, who.user_id, body.keyring_version)
        db.run(
            "UPDATE user SET kdf = ?, login_secret = ?, keyring = ?, keyring_version = keyring_version + 1 WHERE id = ?",
            _kdf_json(body.kdf),
            crypto.fingerprint(body.login_secret),
            body.keyring.model_dump_json(),
            who.user_id,
        )
        if body.recovery_secret:
            db.run("UPDATE user SET recovery_secret = ? WHERE id = ?", crypto.fingerprint(body.recovery_secret), who.user_id)
        db.run("DELETE FROM device WHERE user_id = ? AND id <> ?", who.user_id, who.device_id)


@router.put("/me/keyring", status_code=204)
async def replace_keyring(body: NewKeyring, who: User, server: Ctx) -> None:
    """After a Claude key was removed. The sync copy has to be sent again, encrypted with the new key."""
    kdf = server.db.value("SELECT kdf FROM user WHERE id = ?", who.user_id)
    await _save_keyring_copy(server, who.user_id, kdf, body.keyring.model_dump_json(), body.keyring_version)
    with server.db.tx() as db:
        _check_keyring_version(db, who.user_id, body.keyring_version)
        db.run(
            "UPDATE user SET keyring = ?, keyring_version = keyring_version + 1, sync_key_id = ? WHERE id = ?",
            body.keyring.model_dump_json(),
            body.sync_key_id,
            who.user_id,
        )
        for key in body.ai_keys:
            db.run(
                "UPDATE ai_key SET wrapped_sync_key = ?, sync_key_id = ? WHERE user_id = ? AND id = ?",
                key.wrapped_sync_key,
                body.sync_key_id,
                who.user_id,
                key.id,
            )


def _check_keyring_version(db: Database, user_id: str, version: int) -> None:
    if db.value("SELECT keyring_version FROM user WHERE id = ?", user_id) != version:
        raise ApiError(409, "keyring_changed", "Another device changed the keys, get them again")


async def _save_keyring_copy(server: Server, user_id: str, kdf: str, keyring: str, version: int) -> None:
    """Next to the backups, so that they and the password are enough even if this server is gone."""
    _check_keyring_version(server.db, user_id, version)
    ring = {"format": 1, "kdf": json.loads(kdf), "keyring": json.loads(keyring)}
    await server.storage.put(f"users/{user_id}/keyring", json.dumps(ring).encode())


async def save_keyring_copy(server: Server, user_id: str) -> None:
    row = server.db.one("SELECT kdf, keyring, keyring_version FROM user WHERE id = ?", user_id)
    assert row  # noqa: S101 - the caller was just found
    await _save_keyring_copy(server, user_id, row["kdf"], row["keyring"], row["keyring_version"])


@router.post("/me/delete", status_code=204)
async def delete_me(body: Confirmation, request: Request, who: AnyUser, server: Ctx) -> None:
    """The account and everything of it on the server. Asks for the password again: a found phone is not enough."""
    login = server.db.value("SELECT login FROM user WHERE id = ?", who.user_id)
    _check_secret(server, login, body.login_secret, request.state.address)
    await delete_user(server, who.user_id)


@router.get("/devices")
async def devices(who: User, server: Ctx) -> list[Device]:
    rows = server.db.all("SELECT * FROM device WHERE user_id = ? ORDER BY seen_at DESC", who.user_id)
    return [
        Device(
            id=r["id"],
            name=r["name"],
            signed_in_at=moment(r["created_at"]),
            seen_at=moment(r["seen_at"]),
            this_one=r["id"] == who.device_id,
        )
        for r in rows
    ]


@router.delete("/devices/{device_id}", status_code=204)
async def sign_out(device_id: str, who: AnyUser, server: Ctx) -> None:
    if not disconnect(server, who.user_id, device_id):
        raise ApiError(404, "not_found", "No such device")


def disconnect(server: Server, user_id: str, device_id: str) -> bool:
    with server.db.tx() as db:
        return db.run("DELETE FROM device WHERE id = ? AND user_id = ?", device_id, user_id) > 0


# For the admin.


def approve(server: Server, user_id: str) -> bool:
    with server.db.tx() as db:
        return (
            db.run("UPDATE user SET state = 'active', approved_at = ? WHERE id = ? AND state = 'waiting'", server.now(), user_id)
            > 0
        )


def set_blocked(server: Server, user_id: str, blocked: bool) -> bool:
    before, after = ("active", "blocked") if blocked else ("blocked", "active")
    with server.db.tx() as db:
        return db.run("UPDATE user SET state = ? WHERE id = ? AND state = ?", after, user_id, before) > 0


async def delete_user(server: Server, user_id: str) -> None:
    with server.db.tx() as db:
        db.run("DELETE FROM user WHERE id = ?", user_id)
    # What a failure leaves behind is encrypted, belongs to nobody and is swept up daily.
    with contextlib.suppress(StorageError):
        for stored in await server.storage.list(f"users/{user_id}/"):
            await server.storage.delete(stored.key)
