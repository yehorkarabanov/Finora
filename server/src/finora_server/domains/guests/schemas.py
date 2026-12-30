"""Invitations for people without Finora."""

from datetime import datetime

from pydantic import BaseModel

from finora_server.contract.event import Id as PersonId
from finora_server.domains.common.schemas import Body, Key32, SealedText


class NewGuestInvite(Body):
    """The phone makes a random code of 16 bytes for the link, `https://t.me/<bot>?start=<code>`, and keeps it from the server."""

    login: Key32
    """Derived from the code. The server recognizes the link by it."""
    sealed_key: SealedText
    """The event's key, encrypted with what else is derived from the code."""
    person_id: PersonId | None = None
    """For one person of the event the link works once. Without a person it is for a group chat: everybody says who they are."""


class GuestInviteLink(BaseModel):
    bot: str
    """The bot's name in Telegram, for the link."""
    expires_at: datetime


class GuestInfo(BaseModel):
    person_id: str
    joined_at: datetime
