"""What waits for a person, and what became of it."""

from datetime import datetime
from typing import Literal

from pydantic import BaseModel, Field

from finora_server.domains.common.schemas import Body, SealedText

type Kind = Literal["suggestion", "message", "friend", "event"]


class Item(BaseModel):
    seq: int
    id: str
    kind: Kind
    from_user: str | None
    from_name: str | None
    """Of a friend. None for Claude, whose suggestion says itself which key made it."""
    key_id: str | None
    body: SealedText
    created_at: datetime


class Closed(Body):
    seq: int
    result: Literal["delivered", "accepted", "declined"]
    """What a friend sent is delivered as soon as the phone has kept it. Claude's suggestion stays until the user has answered: so long
    Claude can still find it and take it back."""


class Closing(Body):
    items: list[Closed] = Field(max_length=200)
