"""What waits for the user, and their answer."""

from datetime import datetime
from typing import Literal

from pydantic import BaseModel

from finora_server.domains.common.schemas import Body, SealedText

type Kind = Literal["suggestion", "message", "friend", "event"]


class Item(BaseModel):
    seq: int
    id: str
    kind: Kind
    from_user: str | None
    from_name: str
    key_id: str | None
    body: SealedText
    created_at: datetime


class Decision(Body):
    result: Literal["accepted", "declined"]
