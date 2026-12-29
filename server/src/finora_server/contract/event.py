"""A shared event is a list that only grows. Everybody adds to it, and everybody works out the same event from it.

Every entry is encrypted with the event's key; the context is `event/<event id>/<entry id>`. Of two entries about the same person,
purchase or payment the later one counts. The order is the server's.
"""

from typing import Annotated, Literal

from pydantic import BaseModel, ConfigDict, Field, TypeAdapter

from finora_server.contract.extract import Minor, Moment

type Id = Annotated[str, Field(pattern=r"^[A-Za-z0-9_-]{4,32}$")]
"""Short enough for a button of the Telegram bot."""


class Part(BaseModel):
    model_config = ConfigDict(extra="ignore")


class About(Part):
    type: Literal["event"] = "event"
    name: str = Field(max_length=200)
    settled: bool = False
    currency: str = Field(default="", description="For a purchase that doesn't name one")
    currencies: dict[str, int] = Field(default={}, description="Decimals of the currencies that may be used, by code")


class Person(Part):
    """Everybody is one, also the event's owner."""

    type: Literal["person"] = "person"
    id: Id
    name: str = Field(max_length=200)
    user: str | None = Field(default=None, description="Their account on this server, if they have one")
    removed: bool = False


class Shared(Part):
    minor: Minor | None = Field(default=None, description='null for "the rest"')
    what: str = Field(default="", max_length=200)
    people: dict[Id, float] = Field(description="Who shares it, with a weight")


class Purchase(Part):
    type: Literal["purchase"] = "purchase"
    id: Id
    payer: Id
    minor: Minor = Field(gt=0)
    currency: str
    at: Moment
    note: str = Field(default="", max_length=500)
    parts: list[Shared] = Field(default=[], description="Who had what; empty for equally among everybody")
    removed: bool = False


class Paid(Part):
    """Money that went from one person to another to be even."""

    type: Literal["paid"] = "paid"
    id: Id
    payer: Id
    receiver: Id
    minor: Minor = Field(gt=0)
    currency: str
    at: Moment
    removed: bool = False


type Content = About | Person | Purchase | Paid
type Entry = Annotated[Content, Field(discriminator="type")]
ENTRY: TypeAdapter[Content] = TypeAdapter(Entry)
