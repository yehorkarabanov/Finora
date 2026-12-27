"""Names among the server's records: logins, people, devices.

Whoever keeps the database or a copy of it, such as a provider of PostgreSQL, sees numbers and dates but no names. The server's key
opens them, so its admin can still see who is waiting for approval.
"""

import hashlib
import hmac
from typing import Literal, override

from finora_server.infrastructure import crypto

type What = Literal["login", "name", "device", "ai-key", "sender", "chat"]


class Vault:
    def __init__(self, key: bytes, previous_key: bytes | None = None) -> None:
        self._keys = [crypto.derive(k, "server/seal") for k in (key, previous_key) if k is not None]
        self._mark_key = crypto.derive(key, "server/marks")

    @override
    def __repr__(self) -> str:
        return "Vault()"

    def hide(self, what: What, whose: str, text: str) -> bytes:
        """[whose] is the id of what the name belongs to: one name can't be passed off as another's."""
        return crypto.seal(self._keys[0], text.encode(), f"server/{what}/{whose}")

    def show(self, what: What, whose: str, hidden: bytes) -> str:
        *others, last = self._keys
        for key in others:
            try:
                return crypto.unseal(key, hidden, f"server/{what}/{whose}").decode()
            except crypto.UnsealableError:
                continue
        return crypto.unseal(last, hidden, f"server/{what}/{whose}").decode()

    def mark(self, what: What, text: str) -> bytes:
        """The same for the same text, to find a record by it. Says nothing about the text without the server's key."""
        return hmac.digest(self._mark_key, f"{what}/{text}".encode(), hashlib.sha256)
