"""The queue in front of every user's records: what Claude suggests and what friends send waits here until the phone has asked its user.

Bodies are encrypted: a suggestion with the user's sync key, a friend's message for the user's identity key.
"""

from datetime import datetime
from typing import Literal

from fastapi import APIRouter, Query
from pydantic import BaseModel

from finora_server.accounts import Body, User
from finora_server.database import Database
from finora_server.server import Ctx, Server
from finora_server.web import ApiError, SealedText, moment

router = APIRouter(prefix="/v1/inbox", tags=["inbox"])

KEEP_DAYS = 30
MOST_WAITING = 500

type Kind = Literal["suggestion", "message", "friend", "event"]


class Item(BaseModel):
    seq: int
    id: str
    kind: Kind
    from_user: str | None
    from_name: str
    key_id: str | None
    body: SealedText
    created_at: datetime


class Decision(Body):
    result: Literal["accepted", "declined"]


def add(
    db: Database,
    now: int,
    user_id: str,
    kind: Kind,
    item_id: str,
    body: bytes,
    *,
    from_name: str,
    from_user: str | None = None,
    key_id: str | None = None,
) -> bool:
    """False when it is already there: whoever sent it didn't get our answer the first time."""
    if db.one(
        "SELECT 1 FROM inbox WHERE user_id = ? AND coalesce(from_user, '') = coalesce(?, '') AND id = ?",
        user_id,
        from_user,
        item_id,
    ):
        return False
    if db.value("SELECT count(*) FROM inbox WHERE user_id = ? AND state = 'waiting'", user_id) >= MOST_WAITING:
        raise ApiError(429, "inbox_full", "Too much waits for an answer already")
    db.run(
        "INSERT INTO inbox (id, user_id, kind, from_user, from_name, key_id, body, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
        item_id,
        user_id,
        kind,
        from_user,
        from_name,
        key_id,
        body,
        now,
    )
    return True


@router.get("")
async def waiting(who: User, server: Ctx, after: int = Query(0, ge=0), limit: int = Query(100, ge=1, le=200)) -> list[Item]:
    """Everything that still waits, the oldest first. What is no longer here was withdrawn or answered on another device."""
    rows = server.db.all(
        "SELECT * FROM inbox WHERE user_id = ? AND state = 'waiting' AND seq > ? ORDER BY seq LIMIT ?", who.user_id, after, limit
    )
    return [
        Item(
            **{k: r[k] for k in ("seq", "id", "kind", "from_user", "from_name", "key_id", "body")},
            created_at=moment(r["created_at"]),
        )
        for r in rows
    ]


@router.post("/{seq}/close", status_code=204)
async def close(seq: int, body: Decision, who: User, server: Ctx) -> None:
    """The user has decided, and the phone has written it down. Saying it twice is fine."""
    with server.db.tx() as db:
        changed = db.run(
            "UPDATE inbox SET state = ?, closed_at = ?, body = x'' WHERE seq = ? AND user_id = ? AND state = 'waiting'",
            body.result,
            server.now(),
            seq,
            who.user_id,
        )
        state = db.value("SELECT state FROM inbox WHERE seq = ? AND user_id = ?", seq, who.user_id)
    if state is None:
        raise ApiError(404, "not_found", "No such item")
    if not changed and state != body.result:
        raise ApiError(409, "already_closed", f"It was already {state}")


def expire(server: Server) -> None:
    with server.db.tx() as db:
        db.run("DELETE FROM inbox WHERE created_at < ?", server.now() - KEEP_DAYS * 86400)
