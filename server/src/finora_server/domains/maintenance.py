"""What concerns all domains at once: the daily cleaning, and a new key for the server."""

import logging

from finora_server.context import Context
from finora_server.domains.accounts import service as accounts
from finora_server.domains.assistants import service as assistants
from finora_server.domains.copies import service as copies
from finora_server.domains.friends import service as friends
from finora_server.domains.guests import service as guests
from finora_server.domains.inbox import service as inbox

log = logging.getLogger(__name__)


async def housekeeping(ctx: Context) -> None:
    """Once a day: what has expired and what was left behind."""
    async with ctx.db.tx() as db:
        await accounts.forget_waiting(db, ctx)
        await accounts.forget_old_devices(db, ctx)
        await friends.forget_invites(db, ctx)
        await guests.forget_invites(db, ctx)
        await assistants.forget_days(db, ctx)
        await inbox.expire(db, ctx)
    await copies.expire_backups(ctx)
    if swept := await copies.sweep_storage(ctx):
        log.info("Deleted %d objects that belonged to nobody", swept)


async def rekey(ctx: Context) -> None:
    """After the server's key was replaced: every name among the records is encrypted again, with the new one.

    What is in the storage gets it with the next save, see [finora_server.infrastructure.mirror].
    """
    async with ctx.db.tx() as db:
        for domain in (accounts, assistants, inbox, guests):
            await domain.rekey(db, ctx.vault)
    log.info("Everything the previous server key encrypted has the new one now. FINORA_SERVER_KEY_PREVIOUS can go.")
