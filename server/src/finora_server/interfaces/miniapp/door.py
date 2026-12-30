"""Who is asking, and what they may see.

The page sends two things with everything it asks for. One is what Telegram says about the person who has opened it, signed with the
bot's token. The other is the ticket from the button they pressed, which opens the event; see [finora_server.domains.guests.service].
Neither is enough without the other, and as with the bot's buttons the server forgets both after the answer.
"""

import contextlib
from http import HTTPStatus
from typing import Annotated, Final

from fastapi import Depends, Header
from init_data_py import strip_auth_header, validate_by_hash
from init_data_py.errors import InvalidInitDataError

from finora_server.domains.guests.service import TICKET_SIZE
from finora_server.domains.guests.taking_part import View, open_view
from finora_server.infrastructure import crypto
from finora_server.infrastructure.i18n import gettext_noop as N_
from finora_server.infrastructure.limits import DAY, rule
from finora_server.interfaces.web.dependencies import Ctx

OPEN_FOR: Final = DAY
REQUESTS = rule("guest-page", 150, 60)
"""Of one person."""


class ShutError(Exception):
    """[text] tells the person what to do. It is translated where it is shown."""

    def __init__(self, text: str, status: HTTPStatus) -> None:
        super().__init__(text)
        self.text, self.status = text, status


NO_EVENT: Final = N_("Open the event with its button in the chat with the bot.")
TOO_LONG: Final = N_("This page was open for too long. Close it and open the event again from the chat.")
OLD_BUTTON: Final = N_("This button is too old. Use the newest message, or open the invitation link again.")


def person(ctx: Ctx, authorization: Annotated[str, Header()] = "") -> int:
    """Their number in Telegram, which is also the number of their private chat with the bot."""
    token = ctx.settings.telegram_token
    if token is None or not authorization.removeprefix("tma "):
        raise ShutError(NO_EVENT, HTTPStatus.UNAUTHORIZED)
    try:
        signed = validate_by_hash(strip_auth_header(authorization), token.get_secret_value(), expires_in=OPEN_FOR)
    except InvalidInitDataError:
        raise ShutError(TOO_LONG, HTTPStatus.UNAUTHORIZED) from None
    if signed.user is None:
        raise ShutError(NO_EVENT, HTTPStatus.UNAUTHORIZED)
    return signed.user.id


async def view(ctx: Ctx, chat: Annotated[int, Depends(person)], x_event_ticket: Annotated[str, Header()] = "") -> View:
    await ctx.limits.hit(REQUESTS, str(chat))
    if not x_event_ticket:
        raise ShutError(NO_EVENT, HTTPStatus.UNAUTHORIZED)
    found = None
    with contextlib.suppress(ValueError):
        ticket = crypto.from_text(x_event_ticket)
        found = await open_view(ctx, ticket, chat) if len(ticket) == TICKET_SIZE else None
    if found is None:
        raise ShutError(OLD_BUTTON, HTTPStatus.NOT_FOUND)
    return found


type OwnView = Annotated[View, Depends(view)]
