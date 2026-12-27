"""Opens a user's records for one request, and puts what Claude suggests into the queue."""

import asyncio
import logging
import zlib
from datetime import UTC, datetime
from typing import Any

from pydantic import ValidationError

from finora_server import crypto, inbox
from finora_server.ai.book import Book, Id, Unclear, Waiting
from finora_server.ai.drafting import Draft
from finora_server.ai.keys import AiCaller
from finora_server.contract.copy import SyncCopy
from finora_server.contract.suggestion import Suggestion
from finora_server.copies import load_sync
from finora_server.server import Server
from finora_server.text import new_id
from finora_server.usage import day_of

log = logging.getLogger(__name__)

LONGEST_COPY = 8 * 1024 * 1024
"""When unpacked: about 50,000 transactions, which need 100 MB of memory while they are open."""


async def open_book(server: Server, caller: AiCaller) -> Book:
    """Readable only in memory, and only until the answer is sent."""
    copy = await load_sync(server, caller.user_id)
    if copy is None:
        raise Unclear(
            "The phone hasn't sent any records yet. Ask the user to open Finora and switch on the copy for AI assistants"
        )
    if copy.key_id != caller.sync_key_id:
        raise Unclear("The phone is changing its keys. Ask the user to open Finora, then try again")
    rows = server.db.all(
        "SELECT seq, id, body FROM inbox WHERE user_id = ? AND kind = 'suggestion' AND state = 'waiting' AND key_id = ? ORDER BY seq",
        caller.user_id,
        caller.sync_key_id,
    )

    def read() -> Book:
        key = caller.sync_key()
        records = SyncCopy.model_validate_json(_unzip(crypto.unseal(key, copy.data, f"sync/{caller.user_id}")))
        waiting = [
            Waiting(
                row["seq"], Suggestion.model_validate_json(crypto.unseal(key, row["body"], _context(caller.user_id, row["id"])))
            )
            for row in rows
        ]
        return Book(records, waiting, datetime.fromtimestamp(server.clock(), UTC))

    try:
        return await asyncio.to_thread(read)
    except crypto.Unsealable, zlib.error:
        raise Unclear("This key doesn't open the records. Ask the user to make a new one in Finora") from None
    except ValidationError as error:
        # Without what was sent: only where it doesn't fit.
        log.warning(
            "A sync copy doesn't fit the format: %s", [(e["loc"], e["type"]) for e in error.errors(include_input=False)][:3]
        )
        raise Unclear("The server doesn't understand this version of the records. Finora or the server needs an update") from None


def _unzip(data: bytes) -> bytes:
    """Not more than allowed, whatever the archive says about itself: a small one can hold a huge file."""
    unpacking = zlib.decompressobj(wbits=31)
    plain = unpacking.decompress(data, LONGEST_COPY)
    if not unpacking.eof:
        raise Unclear("There are more records than this server can open")
    return plain


def _context(user_id: str, suggestion_id: str) -> str:
    return f"suggestion/{user_id}/{suggestion_id}"


def check_may_write(server: Server, caller: AiCaller) -> None:
    if caller.read_only:
        raise Unclear("This key can only read. The user can make another one in Finora")
    limit = server.settings.ai_suggestions_per_day
    if (
        server.db.value("SELECT suggestions FROM ai_day WHERE user_id = ? AND day = ?", caller.user_id, day_of(server.now())) or 0
    ) >= limit:
        raise Unclear(f"{limit} suggestions were made today, that is the limit. Go on tomorrow")


def submit(server: Server, caller: AiCaller, book: Book, draft: Draft) -> str:
    suggestion_id = new_id()
    fields: dict[str, Any] = {"target": draft.target} if draft.target else {}
    if draft.data:
        fields["data"] = draft.data
    if draft.similar:
        fields["similar"] = sorted(set(draft.similar))
    suggestion = Suggestion(
        id=suggestion_id,
        made_at=int(server.clock() * 1000),
        by=caller.key_name,
        copy_id=book.copy.copy_id,
        copy_version=book.copy.version,
        action=draft.action,
        title=draft.title,
        preview=draft.preview,
        **fields,
    )
    body = crypto.seal(caller.sync_key(), suggestion.to_json(), _context(caller.user_id, suggestion_id))
    with server.db.tx() as db:
        inbox.add(
            db,
            server.now(),
            caller.user_id,
            "suggestion",
            suggestion_id,
            body,
            from_name=caller.key_name,
            key_id=caller.sync_key_id,
        )
        seq = db.value("SELECT seq FROM inbox WHERE user_id = ? AND id = ?", caller.user_id, suggestion_id)
        db.run(
            "INSERT INTO ai_day (user_id, day, suggestions) VALUES (?, ?, 1) ON CONFLICT DO UPDATE SET suggestions = suggestions + 1",
            caller.user_id,
            day_of(server.now()),
        )
    lines = [f"Suggested as s{seq}. Nothing is recorded until the user confirms it in Finora.", *draft.preview]
    if similar := list(dict.fromkeys(draft.similar_lines)):
        lines += ["Maybe the same, tell the user:", *similar]
    return "\n".join(lines)


def withdraw(server: Server, caller: AiCaller, book: Book, given: Id) -> str:
    """Only Claude's own suggestion, and only while nobody has answered it."""
    title = next((w.suggestion.title for w in book.waiting if w.seq == given.number), None)
    with server.db.tx() as db:
        changed = title is not None and db.run(
            "UPDATE inbox SET state = 'withdrawn', closed_at = ?, body = x'' WHERE seq = ? AND user_id = ? AND kind = 'suggestion' "
            "AND state = 'waiting'",
            server.now(),
            given.number,
            caller.user_id,
        )
    if not changed:
        raise Unclear(f"s{given.number} doesn't wait any more")
    return f"Withdrawn: {title}"
