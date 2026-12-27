"""The kinds of values in requests and answers."""

from datetime import UTC, datetime
from typing import Annotated

from pydantic import AfterValidator, BaseModel, BeforeValidator, ConfigDict, Field, PlainSerializer, WithJsonSchema

from finora_server.domains.common.text import one_line
from finora_server.infrastructure import crypto

LONGEST_SEALED = 64 * 1024


class Body(BaseModel):
    """Something sent by a phone. A field that nobody knows is a mistake."""

    model_config = ConfigDict(extra="forbid")


def _bytes_from(value: object) -> object:
    return crypto.from_text(value) if isinstance(value, str) else value


def _sealed(value: bytes) -> bytes:
    if not crypto.is_sealed(value):
        raise ValueError("has to be encrypted")
    return value


def _name(value: str) -> str:
    name = one_line(value, 40)
    if not name:
        raise ValueError("can't be empty")
    return name


_AS_TEXT = (
    BeforeValidator(_bytes_from),
    PlainSerializer(crypto.to_text, return_type=str, when_used="json"),
    WithJsonSchema({"type": "string", "format": "base64url"}),
)
type Key32 = Annotated[bytes, Field(min_length=crypto.KEY_SIZE, max_length=crypto.KEY_SIZE), *_AS_TEXT]
"""32 bytes as base64url text."""
type SealedText = Annotated[bytes, Field(max_length=LONGEST_SEALED), AfterValidator(_sealed), *_AS_TEXT]
"""Something encrypted, as base64url text."""
type ShortBytes = Annotated[bytes, Field(max_length=64), *_AS_TEXT]

type Name = Annotated[str, Field(max_length=200), AfterValidator(_name)]
type Id = Annotated[str, Field(pattern=r"^[A-Za-z0-9_-]{8,64}$")]


def moment(seconds: float) -> datetime:
    return datetime.fromtimestamp(int(seconds), UTC)
