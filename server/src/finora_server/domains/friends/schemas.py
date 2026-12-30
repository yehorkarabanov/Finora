"""Invitations between friends, and messages, whose content only the two phones can read."""

from datetime import datetime

from pydantic import BaseModel

from finora_server.domains.common.schemas import Body, Id, Key32, SealedText


class NewFriendInvite(Body):
    code: Key32
    """Chosen by the phone. Kept as a hash, like a password."""


class FriendInviteLink(BaseModel):
    url: str
    """The phone adds `#` with its public key and the secret."""
    expires_at: datetime


class Acceptance(Body):
    code: Key32
    proof: SealedText
    """The accepting phone's public key, encrypted with the secret of the link."""


class Friend(BaseModel):
    id: str
    name: str
    identity_key: Key32
    since: datetime


class NewMessage(Body):
    id: Id
    body: SealedText
