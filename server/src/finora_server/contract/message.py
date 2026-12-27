"""What friends' phones write to each other about debts. The server passes it on and can't read it.

Encrypted with a key both phones derive from their identity keys, so only the two of them can write or read it; the context is
`message/<from user>/<to user>/<message id>`.
"""

from typing import Annotated, Literal

from pydantic import BaseModel, ConfigDict, Field

from finora_server.contract.copy import Minor, Moment
from finora_server.contract.event import Id


class Part(BaseModel):
    model_config = ConfigDict(extra="ignore")


class Debt(Part):
    """Asks: "You owe me 50 for the taxi. Is that right?" A correction is the same debt with the next version."""

    type: Literal["debt"] = "debt"
    debt: Id = Field(description="The same on both phones and in every version")
    version: int = Field(ge=1)
    owed_by: Literal["sender", "receiver"]
    minor: Minor = Field(gt=0)
    currency: str
    at: Moment
    note: str = Field(default="", max_length=500)


class Answer(Part):
    """To a version of a debt. Yes links the two records; no leaves the sender's own one as it is, marked as declined."""

    type: Literal["answer"] = "answer"
    debt: Id
    version: int = Field(ge=1)
    result: Literal["accepted", "declined"]


class Withdrawn(Part):
    """The sender deleted the debt before or after it was accepted. The other phone asks what to do with its record."""

    type: Literal["withdrawn"] = "withdrawn"
    debt: Id


class EventInvitation(Part):
    """The key of a shared event. Comes with kind `event` in the inbox."""

    type: Literal["event"] = "event"
    event: Id
    name: str
    key: str = Field(description="The event's key as base64url text")


type Message = Annotated[Debt | Answer | Withdrawn | EventInvitation, Field(discriminator="type")]
