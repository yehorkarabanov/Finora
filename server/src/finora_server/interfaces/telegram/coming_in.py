"""From an invitation link into an event: who are you, and what is your name."""

import contextlib

from telegram.error import TelegramError

from finora_server.contract.event import Person
from finora_server.domains.common.text import key_of, new_id, one_line
from finora_server.domains.guests import service as guests
from finora_server.domains.guests.taking_part import event_of
from finora_server.infrastructure.i18n import current_language
from finora_server.infrastructure.i18n import gettext as _
from finora_server.interfaces.telegram.chat import INVITATION, NAME, Chat, button, view_of
from finora_server.interfaces.telegram.looking import menu
from finora_server.interfaces.telegram.steps import Naming

MOST_NAMES = 50


async def invited(chat: Chat, code: bytes | None) -> None:
    chat.forget()
    invite = None if code is None else await guests.open_invite(chat.ctx, code, chat.id)
    if code is None or invite is None:
        await _no_invitation(chat)
        return
    if invite.mine is not None:
        await come_in(chat, code, invite.mine)
        return
    event = await event_of(chat.ctx, invite.event_id, invite.event_key)
    free = [p for p in event.present if p.id not in invite.taken and p.user is None and invite.only in {None, p.id}]
    if not free and invite.only is not None:
        await _no_invitation(chat)
        return
    buttons = [[button(one_line(p.name, NAME), INVITATION, code, "am", p.id)] for p in free[:MOST_NAMES]]
    if invite.only is None:
        buttons.append([button(_("Somebody else"), INVITATION, code, "new")])
    name = one_line(event.about.name, NAME)
    await chat.send(_("You are invited to “%(event)s”. Who are you?", event=name), buttons)


async def _no_invitation(chat: Chat) -> None:
    await chat.send(_("This invitation doesn't work any more. Ask for a new one."))


async def somebody_else(chat: Chat, code: bytes) -> None:
    invite = await guests.open_invite(chat.ctx, code, chat.id)
    if invite is None or invite.only is not None or invite.mine is not None:
        await invited(chat, code)
        return
    chat.remember(Naming(code))
    await chat.send(_("What is your name? Others in the event will see it."))


async def named(chat: Chat, code: bytes, text: str) -> None:
    invite = await guests.open_invite(chat.ctx, code, chat.id)
    if invite is None:
        await invited(chat, code)
        return
    event = await event_of(chat.ctx, invite.event_id, invite.event_key)
    name = one_line(text, NAME)
    if not name or name.startswith("/"):
        await chat.send(_("What is your name? Others in the event will see it."))
    elif any(key_of(p.name) == key_of(name) for p in event.present):
        await chat.send(_("Somebody has this name already. Write another one."))
    else:
        await come_in(chat, code, Person(id=new_id(), name=name))


async def come_in(chat: Chat, code: bytes, who: str | Person) -> None:
    invite = await guests.open_invite(chat.ctx, code, chat.id)
    if invite is not None and isinstance(who, str):
        found = (await event_of(chat.ctx, invite.event_id, invite.event_key)).people.get(who)
        if found is None or found.removed or found.user is not None:
            invite = None
    seat = await guests.take_seat(chat.ctx, code, chat.id, who, current_language()) if invite else None
    if invite is None or seat is None:
        # Somebody else was faster: who is still free?
        await (invited(chat, code) if invite and invite.only is None else _no_invitation(chat))
        return
    view = await view_of(chat, seat)
    name = one_line(view.event.name_of(seat.person_id), NAME)
    if invite.mine is not None:
        text = _("You are in “%(event)s” already, as %(name)s.", event=view.name, name=name)
    else:
        text = _(
            "Welcome, %(name)s! You are in “%(event)s” now. Everything you add here, the others see.", name=name, event=view.name
        )
    number = await menu(chat, view, text)
    # So that its buttons can be found later. Without it everything works as well.
    with contextlib.suppress(TelegramError):
        await chat.bot.pin_chat_message(chat.id, number, disable_notification=True)
