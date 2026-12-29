"""A change that waits for the user's yes. The phone shows it, and writes it through the same code as a hand-made entry.

In a change only the fields that change are there. A field that is there and null or empty is to be emptied.
"""

from datetime import date
from typing import Annotated, Literal, override

from pydantic import BaseModel, ConfigDict, Field, model_validator

from finora_server.contract.extract import Minor, Moment, Revision, Rule

FORMAT = 1


class Part(BaseModel):
    model_config = ConfigDict(extra="ignore")

    @override
    def model_post_init(self, _: object) -> None:
        # What isn't set isn't sent, but what the thing is has to be.
        self.__pydantic_fields_set__.update({"format", "record"} & type(self).model_fields.keys())


class Ref(Part):
    """A record of the extract by its [id], or a new one by its name. Two new ones with one name are the same record."""

    id: int | None = None
    new: str | None = None
    currency: str | None = Field(default=None, description="Of a new debt")
    name: str | None = Field(default=None, description="Of an existing one, to show it when it is gone meanwhile")

    @model_validator(mode="after")
    def _one_of_them(self) -> Ref:
        if (self.id is None) == (self.new is None):
            raise ValueError("Either an id or a new name")
        return self


class Portion(Part):
    who: Ref | None = Field(description="null is me; otherwise the person's debt")
    rule: Rule
    what: list[str] = Field(default=[], description="What they had, for the user to check")
    preview: Minor = Field(description="What the server worked out. The phone does it again and shows its own")


class PaidFrom(Part):
    account: Ref
    minor: Minor


class TransactionData(Part):
    record: Literal["transaction"] = "transaction"
    kind: Literal["expense", "income"] | None = None
    at: Moment | None = None
    account: Ref | None = Field(default=None, description="A debt when that person paid; with `portions` it is a debt transfer")
    minor: Minor | None = None
    currency: str | None = None
    category: Ref | None = None
    note: str | None = None
    tags: list[Ref] | None = None
    portions: list[Portion] | None = Field(
        default=None,
        description="How it is shared; empty for not shared. In an event it says who had what, for the event's split to use",
    )
    paid_from: list[PaidFrom] | None = None
    event: Ref | None = None


class TransferData(Part):
    record: Literal["transfer"] = "transfer"
    at: Moment | None = None
    source: Ref | None = None
    to: Ref | None = None
    minor: Minor | None = None
    received: Minor | None = Field(default=None, description="When the accounts have different currencies")
    category: Ref | None = None
    note: str | None = None
    tags: list[Ref] | None = None
    event: Ref | None = Field(default=None, description="The event whose debts it settles")


class PurchaseData(Part):
    """Somebody else's purchase of an event, or who had what of any purchase in it."""

    id: int | None = None
    rev: Revision | None = None
    payer: str | None = Field(default=None, description="The person's name in the event; null is me")
    minor: Minor | None = None
    currency: str | None = None
    at: Moment | None = None
    note: str | None = None
    category: Ref | None = None
    portions: list[EventPortion] | None = None


class EventPortion(Part):
    person: str | None = Field(description="Name in the event; null is me")
    rule: Rule
    what: list[str] = []
    preview: Minor


class EventData(Part):
    record: Literal["event"] = "event"
    name: str | None = None
    add_people: list[str] = []
    remove_people: list[str] = []
    purchases: list[PurchaseData] = []
    in_debts: bool | None = Field(
        default=None,
        description="After the rest of the change. true: every purchase that isn't in the debts yet is split into them, equally among "
        "all when nobody said who had it; false: all of them are taken back",
    )
    fewest_transfers: bool | None = None


class AccountData(Part):
    record: Literal["account"] = "account"
    name: str | None = None
    type: Literal["bank", "cash", "savings", "investment", "debt", "other"] | None = None
    currency: str | None = None
    opening: Minor | None = Field(default=None, description="The balance it starts with, or started with")
    archived: bool | None = None


class CategoryData(Part):
    record: Literal["category"] = "category"
    name: str | None = None
    kind: Literal["expense", "income", "transfer"] | None = None
    parent: Ref | None = None


class TagData(Part):
    record: Literal["tag"] = "tag"
    name: str | None = None


class ScheduleData(Part):
    record: Literal["schedule"] = "schedule"
    name: str | None = None
    kind: Literal["expense", "income"] | None = None
    account: Ref | None = None
    minor: Minor | None = None
    category: Ref | None = None
    unit: Literal["day", "week", "month", "year"] | None = None
    every: int | None = Field(default=None, ge=1, le=366)
    start: date | None = None
    end: date | None = None
    active: bool | None = None
    skip_next: bool | None = Field(default=None, description="Leaves out the next one")
    tags: list[Ref] | None = None


type Data = Annotated[
    TransactionData | TransferData | EventData | AccountData | CategoryData | TagData | ScheduleData,
    Field(discriminator="record"),
]
type Record = Literal["transaction", "transfer", "event", "purchase", "account", "category", "tag", "schedule"]


class Target(Part):
    record: Record
    id: int
    rev: Revision = Field(description="As Claude saw it. When the record has another one now, the user is told")


class Suggestion(Part):
    """Encrypted with the same key as the extract; the context is `suggestion/<user id>/<id>`."""

    format: Literal[1] = FORMAT
    id: str
    made_at: Moment
    by: str = Field(description="The name of Claude's key")
    records_id: str = Field(description="Of the extract it was made from")
    action: Literal["add", "change", "delete"]
    target: Target | None = None
    data: Data | None = None
    title: str = Field(
        description="One line in English. The app says it in its own language, from `data`; this is for what it can't"
    )
    preview: list[str] = Field(description="What Claude was told will happen")
    similar: list[int] = Field(
        default=[], description='Transactions of the extract that may be the same purchase; not for "Confirm all"'
    )

    def to_json(self) -> bytes:
        return self.model_dump_json(exclude_unset=True).encode()
