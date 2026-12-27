"""Claude's keys, managed by the phone, and how much they are used.

A key looks like `fnra_<id>_<secret>`. The phone makes it, shows it once and sends only a value derived from the secret, and the
sync key wrapped with another one. So the server recognizes the key, and can open the sync copy only while Claude sends it.
"""

from dataclasses import dataclass, field
from datetime import UTC, datetime

from sqlalchemy import delete, func, select, update
from sqlalchemy.ext.asyncio import AsyncSession

from finora_server.context import Context
from finora_server.domains.accounts.models import User
from finora_server.domains.accounts.service import check_version, get_user, put_keyring_copy
from finora_server.domains.assistants.models import AiDay, AiKey
from finora_server.domains.assistants.schemas import AiKeyInfo, NewAiKey, NewKeyring
from finora_server.domains.common.errors import ConflictError, NotAllowedError, NotFoundError
from finora_server.domains.common.schemas import moment
from finora_server.infrastructure import crypto
from finora_server.infrastructure.limits import DAY
from finora_server.infrastructure.vault import Vault

PREFIX = "fnra_"
MOST_KEYS = 20
USE_DAYS = 90
"""How long the numbers for the admin's chart are kept."""


# The phone's side.


def key_text(key_id: str, secret: bytes) -> str:
    return f"{PREFIX}{key_id}_{crypto.to_text(secret)}"


def login_of(secret: bytes) -> bytes:
    return crypto.derive(secret, "ai/login")


def wrap_of(secret: bytes) -> bytes:
    return crypto.derive(secret, "ai/wrap")


def wrap_context(key_id: str) -> str:
    return f"ai/sync-key/{key_id}"


async def ai_keys(ctx: Context, user_id: str) -> list[AiKeyInfo]:
    own = select(AiKey).where(AiKey.user_id == user_id)
    async with ctx.db.read() as db:
        return [
            AiKeyInfo(
                id=k.id,
                name=ctx.vault.show("ai-key", k.id, k.name),
                read_only=k.read_only,
                created_at=moment(k.created_at),
                used_at=None if k.used_at is None else moment(k.used_at),
            )
            for k in await db.scalars(own.order_by(AiKey.created_at, AiKey.id))
        ]


async def add_key(ctx: Context, user_id: str, new: NewAiKey) -> None:
    if not ctx.settings.mcp:
        raise NotAllowedError("mcp_off", "The admin has switched AI assistants off")
    async with ctx.db.tx() as db:
        if (await get_user(db, user_id)).sync_key_id != new.sync_key_id:
            raise ConflictError("keyring_changed", "Another device changed the keys, get them again")
        if (await db.scalar(select(func.count()).where(AiKey.user_id == user_id)) or 0) >= MOST_KEYS:
            raise ConflictError("too_many_keys", f"At most {MOST_KEYS} keys, remove one first")
        if await db.get(AiKey, new.id) is not None:
            raise ConflictError("id_taken", "Choose another id")
        db.add(
            AiKey(
                id=new.id,
                user_id=user_id,
                name=ctx.vault.hide("ai-key", new.id, new.name),
                secret=crypto.fingerprint(new.login_secret),
                wrapped_sync_key=new.wrapped_sync_key,
                sync_key_id=new.sync_key_id,
                read_only=new.read_only,
                created_at=ctx.now(),
            )
        )


async def remove_key(ctx: Context, user_id: str, key_id: str) -> None:
    async with ctx.db.tx() as db:
        found = await db.get(AiKey, key_id)
        if found is None or found.user_id != user_id:
            raise NotFoundError("not_found", "No such key")
        await db.delete(found)


async def replace_keyring(ctx: Context, user_id: str, new: NewKeyring) -> None:
    keyring = new.keyring.model_dump_json()
    async with ctx.db.read() as db:
        user = await get_user(db, user_id)
        check_version(user, new.keyring_version)
    await put_keyring_copy(ctx, user_id, user.kdf, keyring)
    async with ctx.db.tx() as db:
        user = await get_user(db, user_id)
        check_version(user, new.keyring_version)
        user.keyring, user.sync_key_id = keyring, new.sync_key_id
        user.keyring_version += 1
        for key in new.ai_keys:
            await db.execute(
                update(AiKey)
                .where(AiKey.user_id == user_id, AiKey.id == key.id)
                .values(wrapped_sync_key=key.wrapped_sync_key, sync_key_id=new.sync_key_id)
            )


# Claude's side.


@dataclass(frozen=True, slots=True)
class AiCaller:
    user_id: str
    key_id: str
    key_name: str
    read_only: bool
    sync_key_id: str
    wrapped_sync_key: bytes = field(repr=False)
    wrap: bytes = field(repr=False)
    """Opens [wrapped_sync_key]. Lives as long as the request."""

    def sync_key(self) -> bytes:
        return crypto.unseal(self.wrap, self.wrapped_sync_key, wrap_context(self.key_id))


async def find_caller(ctx: Context, key: str) -> AiCaller | None:
    if not key.startswith(PREFIX):
        return None
    key_id, _, secret_text = key.removeprefix(PREFIX).partition("_")
    try:
        secret = crypto.from_text(secret_text)
    except ValueError:
        return None
    async with ctx.db.read() as db:
        row = await db.execute(select(AiKey, User.state).join(User, User.id == AiKey.user_id).where(AiKey.id == key_id))
        found = row.one_or_none()
    if found is None or not crypto.same(crypto.fingerprint(login_of(secret)), found[0].secret) or found[1] != "active":
        return None
    known = found[0]
    return AiCaller(
        user_id=known.user_id,
        key_id=known.id,
        key_name=ctx.vault.show("ai-key", known.id, known.name),
        read_only=known.read_only,
        sync_key_id=known.sync_key_id,
        wrapped_sync_key=known.wrapped_sync_key,
        wrap=wrap_of(secret),
    )


async def note_use(ctx: Context, caller: AiCaller) -> None:
    """For the admin's chart and for the list of keys in the app."""
    async with ctx.db.tx(quiet=True) as db:
        if await db.get(User, caller.user_id) is None:
            return
        (await ai_day(db, caller.user_id, ctx.now())).requests += 1
        await db.execute(update(AiKey).where(AiKey.id == caller.key_id).values(used_at=ctx.now()))


def day_of(now: float) -> str:
    return datetime.fromtimestamp(now, UTC).date().isoformat()


async def ai_day(db: AsyncSession, user_id: str, now: float) -> AiDay:
    """The user's row for today, to count in."""
    day = day_of(now)
    row = await db.get(AiDay, (user_id, day))
    if row is None:
        row = AiDay(user_id=user_id, day=day, requests=0, suggestions=0)
        db.add(row)
    return row


# What the server does by itself.


async def forget_days(db: AsyncSession, ctx: Context) -> None:
    await db.execute(delete(AiDay).where(AiDay.day < day_of(ctx.now() - USE_DAYS * DAY)))


async def rekey(db: AsyncSession, vault: Vault) -> None:
    for key in await db.scalars(select(AiKey)):
        key.name = vault.hide("ai-key", key.id, vault.show("ai-key", key.id, key.name))
