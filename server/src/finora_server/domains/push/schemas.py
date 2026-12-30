"""Where a phone can be woken, as Android's push service tells it."""

from typing import Annotated

from pydantic import AfterValidator, Field

from finora_server.domains.common.schemas import AS_TEXT, Body
from finora_server.infrastructure.webpush import is_public_key


def _public_key(value: bytes) -> bytes:
    if not is_public_key(value):
        raise ValueError("has to be a point on the curve P-256")
    return value


class PushAddress(Body):
    endpoint: str = Field(max_length=2000)
    p256dh: Annotated[bytes, Field(min_length=65, max_length=65), AfterValidator(_public_key), *AS_TEXT]
    auth: Annotated[bytes, Field(min_length=16, max_length=16), *AS_TEXT]
