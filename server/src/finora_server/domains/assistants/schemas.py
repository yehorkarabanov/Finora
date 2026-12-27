"""Claude's keys, as the phone makes and lists them."""

from datetime import datetime

from pydantic import BaseModel, Field

from finora_server.domains.accounts.schemas import Keyring
from finora_server.domains.common.schemas import Body, Id, Key32, Name, SealedText


class NewAiKey(Body):
    id: str = Field(pattern=r"^[a-z0-9]{8,32}$")
    name: Name
    login_secret: Key32
    wrapped_sync_key: SealedText
    sync_key_id: Id
    read_only: bool = False


class AiKeyInfo(BaseModel):
    id: str
    name: str
    read_only: bool
    created_at: datetime
    used_at: datetime | None


class WrappedKey(Body):
    id: Id
    wrapped_sync_key: SealedText


class NewKeyring(Body):
    """The sync key was replaced: Claude's other keys get it as well, and a removed one doesn't."""

    keyring: Keyring
    keyring_version: int
    sync_key_id: Id
    ai_keys: list[WrappedKey] = Field(default_factory=list, max_length=20)
