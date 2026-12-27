"""Events that several people fill in, as the phone sees them. What is in them is encrypted."""

from datetime import datetime

from pydantic import BaseModel

from finora_server.domains.common.schemas import Body, Id, Key32, SealedText


class NewEvent(Body):
    id: Id
    sealed_key: SealedText
    """The event's key, encrypted with the creator's account key."""


class Member(BaseModel):
    id: str
    name: str
    joined: bool


class EventInfo(BaseModel):
    id: str
    mine: bool
    joined: bool
    sealed_key: SealedText
    members: list[Member]
    latest: int
    """The number of the last entry, to see whether there is something new."""
    guests: bool
    """Whether there are Telegram guests, or invitations for them: then a new entry should come with the event's key."""


class Invitation(Body):
    friend_id: str
    id: Id
    body: SealedText
    """An `EventInvitation` for the friend."""


class Join(Body):
    sealed_key: SealedText


class NewEntry(Body):
    id: Id
    body: SealedText
    event_key: Key32 | None = None
    """Only for an event with Telegram guests, so that the bot can tell them what is new. Forgotten as soon as it has."""


class EntryInfo(BaseModel):
    seq: int
    id: str
    author: str
    """A user's id, or `guest:` with the person's id in the event."""
    body: SealedText
    created_at: datetime
