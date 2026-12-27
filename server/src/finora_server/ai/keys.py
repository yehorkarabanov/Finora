"""Claude's keys, managed by the phone.

A key looks like `fnra_<id>_<secret>`. The phone makes it, shows it once and sends only a value derived from the secret, and the
sync key wrapped with another one. So the server recognizes the key, and can open the sync copy only while Claude sends it.
"""

from dataclasses import dataclass, field
from datetime import datetime

from fastapi import APIRouter
from pydantic import BaseModel, Field
from sqlalchemy import func, select

from finora_server import crypto, records
from finora_server.accounts import Body, Id, Name, User
from finora_server.server import Ctx, Server
from finora_server.web import ApiError, Key32, SealedText, moment

router = APIRouter(prefix="/v1/ai-keys", tags=["claude"])

PREFIX = "fnra_"
MOST_KEYS = 20


def key_text(key_id: str, secret: bytes) -> str:
    return f"{PREFIX}{key_id}_{crypto.to_text(secret)}"


def login_of(secret: bytes) -> bytes:
    return crypto.derive(secret, "ai/login")


def wrap_of(secret: bytes) -> bytes:
    return crypto.derive(secret, "ai/wrap")


def wrap_context(key_id: str) -> str:
    return f"ai/sync-key/{key_id}"


class NewAiKey(Body):
    id: str = Field(pattern=r"^[a-z0-9]{8,32}$")
    name: Name
    login_secret: Key32
    wrapped_sync_key: SealedText
    sync_key_id: Id
    read_only: bool = False


class AiKey(BaseModel):
    id: str
    name: str
    read_only: bool
    created_at: datetime
    used_at: datetime | None


@router.get("")
async def ai_keys(who: User, server: Ctx) -> list[AiKey]:
    own = select(records.AiKey).where(records.AiKey.user_id == who.user_id)
    async with server.db.read() as db:
        return [
            AiKey(
                id=k.id,
                name=server.vault.show("ai-key", k.id, k.name),
                read_only=k.read_only,
                created_at=moment(k.created_at),
                used_at=None if k.used_at is None else moment(k.used_at),
            )
            for k in await db.scalars(own.order_by(records.AiKey.created_at, records.AiKey.id))
        ]


@router.post("", status_code=201)
async def add_key(body: NewAiKey, who: User, server: Ctx) -> None:
    if not server.settings.mcp:
        raise ApiError(403, "mcp_off", "The admin has switched AI assistants off")
    async with server.db.tx() as db:
        if await db.scalar(select(records.User.sync_key_id).where(records.User.id == who.user_id)) != body.sync_key_id:
            raise ApiError(409, "keyring_changed", "Another device changed the keys, get them again")
        if (await db.scalar(select(func.count()).where(records.AiKey.user_id == who.user_id)) or 0) >= MOST_KEYS:
            raise ApiError(409, "too_many_keys", f"At most {MOST_KEYS} keys, remove one first")
        if await db.get(records.AiKey, body.id) is not None:
            raise ApiError(409, "id_taken", "Choose another id")
        db.add(
            records.AiKey(
                id=body.id,
                user_id=who.user_id,
                name=server.vault.hide("ai-key", body.id, body.name),
                secret=crypto.fingerprint(body.login_secret),
                wrapped_sync_key=body.wrapped_sync_key,
                sync_key_id=body.sync_key_id,
                read_only=body.read_only,
                created_at=server.now(),
            )
        )


@router.delete("/{key_id}", status_code=204)
async def remove_key(key_id: str, who: User, server: Ctx) -> None:
    """Stops working at once. The phone then makes a new sync key, because the removed one may still know the old."""
    async with server.db.tx() as db:
        found = await db.get(records.AiKey, key_id)
        if found is None or found.user_id != who.user_id:
            raise ApiError(404, "not_found", "No such key")
        await db.delete(found)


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


async def find_caller(server: Server, authorization: str) -> AiCaller | None:
    scheme, _, text = authorization.strip().partition(" ")
    if scheme.lower() != "bearer":
        # Some clients can only send the key itself.
        text = authorization.strip()
    if not text.strip().startswith(PREFIX):
        return None
    key_id, _, secret_text = text.strip()[len(PREFIX) :].partition("_")
    try:
        secret = crypto.from_text(secret_text)
    except ValueError:
        return None
    async with server.db.read() as db:
        found = await db.get(records.AiKey, key_id)
        user = await db.get(records.User, found.user_id) if found else None
    if found is None or not crypto.same(crypto.fingerprint(login_of(secret)), found.secret):
        return None
    if user is None or user.state != "active":
        return None
    return AiCaller(
        user_id=found.user_id,
        key_id=found.id,
        key_name=server.vault.show("ai-key", found.id, found.name),
        read_only=found.read_only,
        sync_key_id=found.sync_key_id,
        wrapped_sync_key=found.wrapped_sync_key,
        wrap=wrap_of(secret),
    )
