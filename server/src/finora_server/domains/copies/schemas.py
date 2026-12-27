"""What the phone says about its copies, and what it gets. The copies themselves are plain bytes."""

from datetime import datetime

from pydantic import BaseModel, Field

from finora_server.domains.common.schemas import Body, Id


class SyncQuery(Body):
    """What goes with the bytes of a sync copy."""

    copy_id: Id
    version: int = Field(ge=1)
    key_id: Id
    take_over: bool = False
    """This phone has the user's data now, whoever sent the copy before."""


class SyncInfo(BaseModel):
    copy_id: str
    version: int
    key_id: str
    size: int
    saved_at: datetime
    from_this_device: bool


class BackupQuery(Body):
    """What goes with the bytes of a backup."""

    id: Id
    """Chosen by the phone, so sending the same backup again after a lost answer makes no second one."""
    by_hand: bool = False


class BackupInfo(BaseModel):
    id: str
    by_hand: bool
    size: int
    made_at: datetime


class Space(BaseModel):
    used: int
    limit: int
