"""What everything here is encrypted with, all from the library `cryptography`. The format is shared with the phone, see docs/encryption.md.

Everything is encrypted with AES-256-GCM the way NIST describes it: a random nonce of 12 bytes, then the cipher's output. The context
says what the data is and whose. It is the cipher's "associated data", needed to open it, so one object can't be passed off as another.
"""

import base64
import binascii
import hashlib
import secrets
from typing import Final

from cryptography.exceptions import InvalidTag
from cryptography.hazmat.primitives import constant_time, hashes
from cryptography.hazmat.primitives.ciphers.aead import AESGCM
from cryptography.hazmat.primitives.kdf.hkdf import HKDF

KEY_SIZE: Final = 32
MAGIC: Final = b"FNR1"
"""Which format this is, in case there is ever another one."""
_NONCE_SIZE: Final = 12
_TAG_SIZE: Final = 16
OVERHEAD: Final = len(MAGIC) + _NONCE_SIZE + _TAG_SIZE


class UnsealableError(Exception):
    """The key or the context is wrong, or the data was changed. Which of them can't be told."""


def new_key() -> bytes:
    return secrets.token_bytes(KEY_SIZE)


def derive(secret: bytes, context: str, size: int = KEY_SIZE) -> bytes:
    """Unrelated values out of one secret: knowing one of them says nothing about another."""
    return HKDF(algorithm=hashes.SHA256(), length=size, salt=None, info=f"finora/1/{context}".encode()).derive(secret)


def seal(key: bytes, plain: bytes, context: str) -> bytes:
    nonce = secrets.token_bytes(_NONCE_SIZE)
    return MAGIC + nonce + _cipher(key).encrypt(nonce, plain, context.encode())


def unseal(key: bytes, sealed: bytes, context: str) -> bytes:
    if len(sealed) < OVERHEAD or not sealed.startswith(MAGIC):
        raise UnsealableError("This is not something Finora encrypted")
    start = len(MAGIC) + _NONCE_SIZE
    try:
        return _cipher(key).decrypt(sealed[len(MAGIC) : start], sealed[start:], context.encode())
    except InvalidTag:
        raise UnsealableError("Wrong key, or the data was changed") from None


def is_sealed(data: bytes) -> bool:
    """Whether [data] looks encrypted. All the server can check of what it can't open."""
    return len(data) >= OVERHEAD and data.startswith(MAGIC)


def _cipher(key: bytes) -> AESGCM:
    # It would take a shorter one as well.
    if len(key) != KEY_SIZE:
        raise ValueError(f"A key has {KEY_SIZE} bytes")
    return AESGCM(key)


def fingerprint(secret: bytes) -> bytes:
    """What the server keeps instead of a secret. Enough only for random secrets, which can't be guessed."""
    return hashlib.sha256(secret).digest()


def same(a: bytes, b: bytes) -> bool:
    return constant_time.bytes_eq(a, b)


def to_text(data: bytes) -> str:
    return base64.urlsafe_b64encode(data).rstrip(b"=").decode()


def from_text(text: str) -> bytes:
    """Raises ValueError for anything [to_text] doesn't write."""
    try:
        data = base64.b64decode(text + "=" * (-len(text) % 4), altchars=b"-_", validate=True)
    except binascii.Error, ValueError:
        raise ValueError("Not base64url text") from None
    if to_text(data) != text:
        raise ValueError("Not base64url text")
    return data
