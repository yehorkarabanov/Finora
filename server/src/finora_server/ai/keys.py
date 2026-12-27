"""Claude's keys, managed by the phone.

A key looks like `fnra_<id>_<secret>`. The phone makes it, shows it once and sends only a value derived from the secret, and the
sync key wrapped with another one. So the server recognizes the key, and can open the sync copy only while Claude sends it.
"""

import sqlite3
from dataclasses import dataclass
from datetime import datetime

from fastapi import APIRouter
from pydantic import BaseModel, Field

from finora_server import crypto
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
    rows = server.db.all("SELECT * FROM ai_key WHERE user_id = ? ORDER BY rowid", who.user_id)
    return [
        AiKey(
            id=r["id"],
            name=r["name"],
            read_only=bool(r["read_only"]),
            created_at=moment(r["created_at"]),
            used_at=moment(r["used_at"]) if r["used_at"] else None,
        )
        for r in rows
    ]


@router.post("", status_code=201)
async def add_key(body: NewAiKey, who: User, server: Ctx) -> None:
    if not server.settings.mcp:
        raise ApiError(403, "mcp_off", "The admin has switched AI assistants off")
    with server.db.tx() as db:
        if db.value("SELECT sync_key_id FROM user WHERE id = ?", who.user_id) != body.sync_key_id:
            raise ApiError(409, "keyring_changed", "Another device changed the keys, get them again")
        if db.value("SELECT count(*) FROM ai_key WHERE user_id = ?", who.user_id) >= MOST_KEYS:
            raise ApiError(409, "too_many_keys", f"At most {MOST_KEYS} keys, remove one first")
        if db.one("SELECT 1 FROM ai_key WHERE id = ?", body.id):
            raise ApiError(409, "id_taken", "Choose another id")
        db.run(
            "INSERT INTO ai_key VALUES (?, ?, ?, ?, ?, ?, ?, ?, NULL)",
            body.id,
            who.user_id,
            body.name,
            crypto.fingerprint(body.login_secret),
            body.wrapped_sync_key,
            body.sync_key_id,
            body.read_only,
            server.now(),
        )


@router.delete("/{key_id}", status_code=204)
async def remove_key(key_id: str, who: User, server: Ctx) -> None:
    """Stops working at once. The phone then makes a new sync key, because the removed one may still know the old."""
    with server.db.tx() as db:
        if not db.run("DELETE FROM ai_key WHERE id = ? AND user_id = ?", key_id, who.user_id):
            raise ApiError(404, "not_found", "No such key")


@dataclass(frozen=True, slots=True)
class AiCaller:
    user_id: str
    key_id: str
    key_name: str
    read_only: bool
    sync_key_id: str
    wrapped_sync_key: bytes
    wrap: bytes
    """Opens [wrapped_sync_key]. Lives as long as the request."""

    def __repr__(self) -> str:
        return f"AiCaller({self.key_id})"

    def sync_key(self) -> bytes:
        return crypto.unseal(self.wrap, self.wrapped_sync_key, wrap_context(self.key_id))


def find_caller(server: Server, authorization: str) -> AiCaller | None:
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
    row: sqlite3.Row | None = server.db.one(
        "SELECT k.*, u.state FROM ai_key k JOIN user u ON u.id = k.user_id WHERE k.id = ?", key_id
    )
    if row is None or not crypto.same(crypto.fingerprint(login_of(secret)), row["secret"]) or row["state"] != "active":
        return None
    return AiCaller(
        row["user_id"],
        row["id"],
        row["name"],
        bool(row["read_only"]),
        row["sync_key_id"],
        row["wrapped_sync_key"],
        wrap_of(secret),
    )
