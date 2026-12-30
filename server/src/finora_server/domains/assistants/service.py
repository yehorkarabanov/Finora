"""Claude's key and the records it opens. Everybody has one key for all their assistants, and it may do everything: read and suggest.

A key looks like `fnra_<id>_<secret>`. The phone makes it, shows it once, and sends the server only a value derived from the secret. With
another value derived from it the phone encrypts the extract. So the server recognizes the key, and can open the records only while Claude
sends it.
"""

from dataclasses import dataclass, field

from sqlalchemy import delete, select, update
from sqlalchemy.ext.asyncio import AsyncSession

from finora_server.context import Context
from finora_server.domains.accounts.models import User
from finora_server.domains.accounts.service import get_user
from finora_server.domains.assistants.models import AiKey, Extract
from finora_server.domains.assistants.schemas import AiKeyInfo, NewAiKey
from finora_server.domains.common.errors import ConflictError, InvalidError, NotAllowedError
from finora_server.domains.common.schemas import moment
from finora_server.domains.journal import service as journal
from finora_server.infrastructure import crypto
from finora_server.infrastructure.config import MB
from finora_server.infrastructure.limits import HOUR, rule
from finora_server.infrastructure.vault import Vault

PREFIX = "fnra_"
EXTRACT_BYTES = 2 * MB
EXTRACTS = rule("extract", 60, HOUR)


# The phone's side.


def key_text(key_id: str, secret: bytes) -> str:
    return f"{PREFIX}{key_id}_{crypto.to_text(secret)}"


def login_of(secret: bytes) -> bytes:
    return crypto.derive(secret, "ai/login")


def data_key_of(secret: bytes) -> bytes:
    """Encrypts the extract, and what Claude suggests."""
    return crypto.derive(secret, "ai/data")


def extract_context(user_id: str) -> str:
    return f"extract/{user_id}"


async def ai_key(ctx: Context, user_id: str) -> AiKeyInfo | None:
    async with ctx.db.read() as db:
        key = await db.get(AiKey, user_id)
        if key is None:
            return None
        saved_at = await db.scalar(select(Extract.saved_at).where(Extract.key_id == key.id))
    return AiKeyInfo(
        id=key.id,
        name=ctx.vault.show("ai-key", key.id, key.name),
        created_at=moment(key.created_at),
        used_at=None if key.used_at is None else moment(key.used_at),
        extract_at=None if saved_at is None else moment(saved_at),
    )


async def set_key(ctx: Context, user_id: str, new: NewAiKey) -> None:
    """In place of the one before, which stops working at once. What only the old one opened goes with it."""
    if not ctx.settings.mcp:
        raise NotAllowedError("mcp_off", "The admin has switched AI assistants off")
    secret, name = crypto.fingerprint(new.login_secret), ctx.vault.hide("ai-key", new.id, new.name)
    async with ctx.db.tx() as db:
        await get_user(db, user_id)
        same = await db.scalar(select(AiKey).where(AiKey.id == new.id))
        if same is not None:
            if same.user_id != user_id or not crypto.same(same.secret, secret):
                raise ConflictError("id_taken", "Choose another id")
            same.name = name
            return
        await _forget_key(db, user_id)
        db.add(AiKey(user_id=user_id, id=new.id, name=name, secret=secret, created_at=ctx.now()))


async def remove_key(ctx: Context, user_id: str) -> None:
    async with ctx.db.tx() as db:
        await _forget_key(db, user_id)


async def _forget_key(db: AsyncSession, user_id: str) -> None:
    await db.execute(delete(AiKey).where(AiKey.user_id == user_id))


async def save_extract(ctx: Context, user_id: str, key_id: str, data: bytes) -> None:
    """In place of the one before."""
    if not crypto.is_sealed(data):
        raise InvalidError("not_encrypted", "It has to be encrypted")
    await ctx.limits.hit(EXTRACTS, user_id)
    async with ctx.db.tx() as db:
        key = await db.get(AiKey, user_id)
        if key is None or key.id != key_id:
            raise ConflictError("key_changed", "This is not the key any more")
        await db.merge(Extract(key_id=key_id, data=data, saved_at=ctx.now()))


# Claude's side.


@dataclass(frozen=True, slots=True)
class AiCaller:
    user_id: str
    key_id: str
    key_name: str
    data_key: bytes = field(repr=False)
    """Opens the extract. Lives as long as the request."""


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
    return AiCaller(known.user_id, known.id, ctx.vault.show("ai-key", known.id, known.name), data_key_of(secret))


async def note_use(ctx: Context, caller: AiCaller) -> None:
    """For the admin's page and for the app, which shows when the key was last used."""
    async with ctx.db.tx() as db:
        if await db.get(User, caller.user_id) is None:
            return
        await journal.count(db, ctx, caller.user_id, "request")
        await db.execute(update(AiKey).where(AiKey.id == caller.key_id).values(used_at=ctx.now()))


# What the server does by itself.


async def rekey(db: AsyncSession, vault: Vault) -> None:
    for key in await db.scalars(select(AiKey)):
        key.name = vault.hide("ai-key", key.id, vault.show("ai-key", key.id, key.name))
