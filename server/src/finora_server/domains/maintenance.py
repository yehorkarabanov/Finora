"""What concerns all domains at once: the daily cleaning, and a new key for the server."""

import logging

from finora_server.context import Context
from finora_server.domains.accounts import service as accounts
from finora_server.domains.assistants import service as assistants
from finora_server.domains.events import service as events
from finora_server.domains.friends import service as friends
from finora_server.domains.guests import service as guests
from finora_server.domains.inbox import service as inbox
from finora_server.domains.journal import service as journal

log = logging.getLogger(__name__)


async def housekeeping(ctx: Context) -> None:
    """Once a day: whatever has expired."""
    async with ctx.db.tx() as db:
        await accounts.forget_waiting(db, ctx)
        await friends.forget_invites(db, ctx)
        await guests.forget_invites(db, ctx)
        await events.forget_old(db, ctx)
        await inbox.expire(db, ctx)
        await journal.forget_old(db, ctx)


async def rekey(ctx: Context) -> None:
    """After the server's key was replaced: every name among the records is encrypted again, with the new one."""
    async with ctx.db.tx() as db:
        for domain in (accounts, assistants, guests):
            await domain.rekey(db, ctx.vault)
    log.info("Everything the previous server key encrypted has the new one now. FINORA_SERVER_KEY_PREVIOUS can go.")
