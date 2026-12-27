"""After the server's key was replaced: every name among the records is encrypted again, with the new one.

What is in the storage gets it with the next save, see [finora_server.mirror].
"""

import logging

from sqlalchemy import select, update

from finora_server.database import Database
from finora_server.inbox import sender_of
from finora_server.records import AiKey, Device, Guest, InboxItem, User
from finora_server.vault import Vault

log = logging.getLogger(__name__)


async def rekey(database: Database, vault: Vault) -> None:
    async with database.tx() as db:
        for user in await db.scalars(select(User)):
            login = vault.show("login", user.id, user.login)
            user.login, user.login_mark = vault.hide("login", user.id, login), vault.mark("login", login)
            user.name = vault.hide("name", user.id, vault.show("name", user.id, user.name))
        for device in await db.scalars(select(Device)):
            device.name = vault.hide("device", device.id, vault.show("device", device.id, device.name))
        for key in await db.scalars(select(AiKey)):
            key.name = vault.hide("ai-key", key.id, vault.show("ai-key", key.id, key.name))
        # Without the bodies, which can be large.
        items = await db.execute(select(InboxItem.seq, InboxItem.user_id, InboxItem.id, InboxItem.from_name))
        for seq, user_id, item_id, hidden in items.all():
            whose = sender_of(user_id, item_id)
            name = vault.hide("sender", whose, vault.show("sender", whose, hidden))
            await db.execute(update(InboxItem).where(InboxItem.seq == seq).values(from_name=name))
        guests = await db.execute(select(Guest.event_id, Guest.person_id, Guest.chat))
        for event_id, person_id, hidden in guests.all():
            chat = vault.show("chat", event_id, hidden)
            await db.execute(
                update(Guest)
                .where(Guest.event_id == event_id, Guest.person_id == person_id)
                .values(chat=vault.hide("chat", event_id, chat), chat_mark=vault.mark("chat", chat))
            )
    log.info("Everything the previous server key encrypted has the new one now. FINORA_SERVER_KEY_PREVIOUS can go.")
