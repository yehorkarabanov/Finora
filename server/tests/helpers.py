"""What several tests need."""

from pathlib import Path

import pytest

from finora_server.infrastructure.crypto import to_text
from phone import RefusedError

SERVER = Path(__file__).parent.parent
CONTRACT = SERVER / "contract"
KEY = b"k" * 32
KEY_TEXT = to_text(KEY)
ADMIN_PASSWORD = "an admin password"
MINUTE, HOUR, DAY = 60, 3600, 86400


async def refused(call, code):
    with pytest.raises(RefusedError) as error:
        await call
    assert error.value.code == code, error.value


def purchase(payer, minor, note="", currency="PLN", **more):
    return {
        "type": "purchase",
        "id": f"{note or 'buy'}-{minor}",
        "payer": payer,
        "minor": minor,
        "currency": currency,
        "at": 1,
        "note": note,
    } | more
