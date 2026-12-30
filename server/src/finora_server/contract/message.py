"""What friends' phones write to each other about money between them. The server passes it on and can't read it.

Encrypted with a key both phones derive from their identity keys, so only the two of them can write or read it; the context is
`message/<from user>/<to user>/<message id>`.
"""

from typing import Annotated, Literal

from pydantic import BaseModel, ConfigDict, Field

from finora_server.contract.event import Id
from finora_server.contract.extract import Minor, Moment


class Part(BaseModel):
    model_config = ConfigDict(extra="ignore")


class Debt(Part):
    """Asks: "Restaurant, your part 44.95. Is that right?" A correction, or a later change, is the same debt with the next version.

    An `expense` is what one of them had and the other paid for: after a yes, whoever owes has an expense from their debt to the other. A
    `transfer` is money that went from hand to hand, lent or paid back: after a yes, the receiver has a transfer.
    """

    type: Literal["debt"] = "debt"
    debt: Id = Field(description="The same on both phones and in every version")
    version: int = Field(
        ge=1, description="When both send the next one at the same moment, the one of the person with the smaller id counts"
    )
    kind: Literal["expense", "transfer"]
    owed_by: Literal["sender", "receiver"] = Field(
        description="For an expense, whoever has to pay for it in the end. For a transfer, whoever got the money"
    )
    minor: Minor = Field(gt=0)
    currency: str
    at: Moment
    note: str = Field(default="", max_length=500)
    category: str | None = Field(
        default=None, max_length=200, description="By its name on the sender's phone, to suggest one like it"
    )
    bill: Minor | None = Field(default=None, gt=0, description="All of a bill of which this is a part")


class Answer(Part):
    """To a version of a debt. Whatever it is, the sender's own record stays as it is, and says "accepted" or "declined" from now on."""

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
