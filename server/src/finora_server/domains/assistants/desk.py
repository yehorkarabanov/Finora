"""Opens a user's records for one request, and puts what Claude suggests into the queue."""

import asyncio
import logging
import zlib
from datetime import UTC, datetime
from typing import Any

from pydantic import ValidationError
from sqlalchemy import select

from finora_server.context import Context
from finora_server.contract.copy import SyncCopy
from finora_server.contract.suggestion import Suggestion
from finora_server.domains.assistants.models import AiDay
from finora_server.domains.assistants.records.book import Book, Id, UnclearError, Waiting
from finora_server.domains.assistants.service import AiCaller, ai_day, day_of
from finora_server.domains.assistants.suggestions.drafting import Draft
from finora_server.domains.common.text import new_id
from finora_server.domains.copies.service import load_sync
from finora_server.domains.inbox import service as inbox
from finora_server.domains.inbox.models import InboxItem
from finora_server.infrastructure import crypto

log = logging.getLogger(__name__)

LONGEST_COPY = 8 * 1024 * 1024
"""When unpacked: about 50,000 transactions, which need 100 MB of memory while they are open."""


async def open_book(ctx: Context, caller: AiCaller) -> Book:
    """Readable only in memory, and only until the answer is sent."""
    copy = await load_sync(ctx, caller.user_id)
    if copy is None:
        raise UnclearError(
            "The phone hasn't sent any records yet. Ask the user to open Finora and switch on the copy for AI assistants"
        )
    if copy.key_id != caller.sync_key_id:
        raise UnclearError("The phone is changing its keys. Ask the user to open Finora, then try again")
    suggested = select(InboxItem).where(
        InboxItem.user_id == caller.user_id,
        InboxItem.kind == "suggestion",
        InboxItem.state == "waiting",
        InboxItem.key_id == caller.sync_key_id,
    )
    async with ctx.db.read() as db:
        items = (await db.scalars(suggested.order_by(InboxItem.seq))).all()

    def read() -> Book:
        key = caller.sync_key()
        records = SyncCopy.model_validate_json(_unzip(crypto.unseal(key, copy.data, f"sync/{caller.user_id}")))
        waiting = [
            Waiting(i.seq, Suggestion.model_validate_json(crypto.unseal(key, i.body, _context(caller.user_id, i.id))))
            for i in items
        ]
        return Book(records, waiting, datetime.fromtimestamp(ctx.now(), UTC))

    try:
        return await asyncio.to_thread(read)
    except crypto.UnsealableError, zlib.error:
        raise UnclearError("This key doesn't open the records. Ask the user to make a new one in Finora") from None
    except ValidationError as error:
        # Without what was sent: only where it doesn't fit.
        log.warning(
            "A sync copy doesn't fit the format: %s", [(e["loc"], e["type"]) for e in error.errors(include_input=False)][:3]
        )
        raise UnclearError(
            "The server doesn't understand this version of the records. Finora or the server needs an update"
        ) from None


def _unzip(data: bytes) -> bytes:
    """Not more than allowed, whatever the archive says about itself: a small one can hold a huge file."""
    unpacking = zlib.decompressobj(wbits=31)
    plain = unpacking.decompress(data, LONGEST_COPY)
    if not unpacking.eof:
        raise UnclearError("There are more records than this server can open")
    return plain


def _context(user_id: str, suggestion_id: str) -> str:
    return f"suggestion/{user_id}/{suggestion_id}"


async def check_may_write(ctx: Context, caller: AiCaller) -> None:
    if caller.read_only:
        raise UnclearError("This key can only read. The user can make another one in Finora")
    limit = ctx.settings.ai_suggestions_per_day
    async with ctx.db.read() as db:
        today = await db.get(AiDay, (caller.user_id, day_of(ctx.now())))
    if today is not None and today.suggestions >= limit:
        raise UnclearError(f"{limit} suggestions were made today, that is the limit. Go on tomorrow")


async def submit(ctx: Context, caller: AiCaller, book: Book, draft: Draft) -> str:
    suggestion_id = new_id()
    fields: dict[str, Any] = {"target": draft.target} if draft.target else {}
    if draft.data:
        fields["data"] = draft.data
    if draft.similar:
        fields["similar"] = sorted(set(draft.similar))
    suggestion = Suggestion(
        id=suggestion_id,
        made_at=int(ctx.now() * 1000),
        by=caller.key_name,
        copy_id=book.copy.copy_id,
        copy_version=book.copy.version,
        action=draft.action,
        title=draft.title,
        preview=draft.preview,
        **fields,
    )
    body = crypto.seal(caller.sync_key(), suggestion.to_json(), _context(caller.user_id, suggestion_id))
    item = inbox.NewItem(
        user_id=caller.user_id,
        kind="suggestion",
        id=suggestion_id,
        body=body,
        from_name=caller.key_name,
        key_id=caller.sync_key_id,
    )
    async with ctx.db.tx() as db:
        seq = await inbox.add(db, ctx, item)
        (await ai_day(db, caller.user_id, ctx.now())).suggestions += 1
    lines = [f"Suggested as s{seq}. Nothing is recorded until the user confirms it in Finora.", *draft.preview]
    if similar := list(dict.fromkeys(draft.similar_lines)):
        lines += ["Maybe the same, tell the user:", *similar]
    return "\n".join(lines)


async def withdraw(ctx: Context, caller: AiCaller, book: Book, given: Id) -> str:
    """Only Claude's own suggestion, and only while nobody has answered it."""
    title = next((w.suggestion.title for w in book.waiting if w.seq == given.number), None)
    async with ctx.db.tx() as db:
        item = await db.get(InboxItem, given.number)
        if title is None or item is None or item.user_id != caller.user_id or item.state != "waiting":
            raise UnclearError(f"s{given.number} doesn't wait any more")
        inbox.shut(item, "withdrawn", ctx)
    return f"Withdrawn: {title}"
