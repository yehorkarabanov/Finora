"""The key ring's building blocks, all from the library `cryptography`. The format is shared with the phone, see docs/encryption.md.

Everything is encrypted with AES-256-GCM the way NIST describes it: a random nonce of 12 bytes, then the cipher's output. The context
says what the data is and whose. It is the cipher's "associated data", needed to open it, so one object can't be passed off as another.
"""

import base64
import binascii
import hashlib
import secrets
from dataclasses import dataclass
from typing import Final

from cryptography.exceptions import InvalidTag
from cryptography.hazmat.primitives import constant_time, hashes
from cryptography.hazmat.primitives.ciphers.aead import AESGCM
from cryptography.hazmat.primitives.kdf.argon2 import Argon2id
from cryptography.hazmat.primitives.kdf.hkdf import HKDF

KEY_SIZE: Final = 32
MAGIC: Final = b"FNR1"
"""Which format this is, in case there is ever another one."""
_NONCE_SIZE: Final = 12
_TAG_SIZE: Final = 16
OVERHEAD: Final = len(MAGIC) + _NONCE_SIZE + _TAG_SIZE
LEAST_MEMORY_KIB: Final = 19 * 1024
LEAST_PASSES: Final = 2
"""A password turned into keys with less work than this would be cheap to guess. The phone refuses it, and so does the server."""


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


@dataclass(frozen=True, slots=True)
class Kdf:
    """How a password is turned into keys. Stored with the account, so it can get stronger later."""

    salt: bytes
    memory_kib: int = 64 * 1024
    passes: int = 3
    lanes: int = 1

    @classmethod
    def new(cls) -> Kdf:
        return cls(secrets.token_bytes(16))


@dataclass(frozen=True, slots=True)
class PasswordKeys:
    login: bytes
    """Proves the password to the server."""
    wrap: bytes
    """Opens the account key. Never leaves the phone."""


def password_keys(password: str, kdf: Kdf) -> PasswordKeys:
    """Slow on purpose. Runs on the phone; here only for the reference phone and the vectors."""
    root = Argon2id(salt=kdf.salt, length=KEY_SIZE, iterations=kdf.passes, lanes=kdf.lanes, memory_cost=kdf.memory_kib).derive(
        password.encode()
    )
    return PasswordKeys(login=derive(root, "password/login"), wrap=derive(root, "password/wrap"))


def recovery_keys(code: bytes) -> PasswordKeys:
    """The recovery code is random, so it needs no slow derivation."""
    return PasswordKeys(login=derive(code, "recovery/login"), wrap=derive(code, "recovery/wrap"))


def fingerprint(secret: bytes) -> bytes:
    """What the server keeps instead of a secret. Enough only for secrets that can't be guessed: random or derived slowly."""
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
