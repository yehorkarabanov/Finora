"""Claude's key, as the phone makes and shows it."""

from datetime import datetime

from pydantic import BaseModel, Field

from finora_server.domains.common.schemas import Body, Key32, Name


class NewAiKey(Body):
    id: str = Field(pattern=r"^[a-z0-9]{8,32}$")
    name: Name
    login_secret: Key32
    """Derived from the key's secret. The server recognizes the key by it, and it opens nothing."""


class AiKeyInfo(BaseModel):
    id: str
    name: str
    created_at: datetime
    used_at: datetime | None
    extract_at: datetime | None
    """When the phone last sent what Claude may read."""
