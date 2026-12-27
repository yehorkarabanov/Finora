"""Pages that one interface has and another one sends people to."""

from typing import Final

from finora_server.infrastructure import crypto
from finora_server.infrastructure.config import Settings

MINI_APP: Final = "/telegram"


def event_page(settings: Settings, ticket: bytes) -> str | None:
    """The event of a guest's [ticket] as a page inside Telegram, which opens only https. The ticket is behind the #, a part of an
    address that browsers don't send: so it is in no log on the way. Telegram adds there who has opened the page.
    """
    return f"{settings.public_url}{MINI_APP}/#t={crypto.to_text(ticket)}" if settings.is_https else None
