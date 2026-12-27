"""The key ring's building blocks. The format is shared with the phone, see docs/encryption.md.

Everything encrypted has the same shape: `FNR1`, a random salt, and AES-256-GCM's output. The salt turns the key into a fresh
subkey and nonce, so no nonce is ever used twice with one key. The context says what the data is and whose; it is needed to open
it, so one object can't be passed off as another.
"""

import base64
import binascii
import hashlib
import hmac
import secrets
from dataclasses import dataclass
from typing import Final

from cryptography.exceptions import InvalidTag
from cryptography.hazmat.primitives import hashes
from cryptography.hazmat.primitives.ciphers.aead import AESGCM
from cryptography.hazmat.primitives.kdf.argon2 import Argon2id
from cryptography.hazmat.primitives.kdf.hkdf import HKDF

KEY_SIZE: Final = 32
MAGIC: Final = b"FNR1"
SALT_SIZE: Final = 32
_NONCE_SIZE: Final = 12
_TAG_SIZE: Final = 16
OVERHEAD: Final = len(MAGIC) + SALT_SIZE + _TAG_SIZE
LEAST_MEMORY_KIB: Final = 19 * 1024
LEAST_PASSES: Final = 2
"""A password turned into keys with less work than this would be cheap to guess. The phone refuses it, and so does the server."""


class UnsealableError(Exception):
    """The key or the context is wrong, or the data was changed. Which of them can't be told."""


def new_key() -> bytes:
    return secrets.token_bytes(KEY_SIZE)


def derive(secret: bytes, context: str, size: int = KEY_SIZE, salt: bytes | None = None) -> bytes:
    """Unrelated values out of one secret: knowing one of them says nothing about another."""
    return HKDF(algorithm=hashes.SHA256(), length=size, salt=salt, info=f"finora/1/{context}".encode()).derive(secret)


def seal(key: bytes, plain: bytes, context: str) -> bytes:
    salt = secrets.token_bytes(SALT_SIZE)
    return MAGIC + salt + _cipher(key, salt, context, plain, encrypt=True)


def unseal(key: bytes, sealed: bytes, context: str) -> bytes:
    if len(sealed) < OVERHEAD or not sealed.startswith(MAGIC):
        raise UnsealableError("This is not something Finora encrypted")
    salt = sealed[len(MAGIC) : len(MAGIC) + SALT_SIZE]
    try:
        return _cipher(key, salt, context, sealed[len(MAGIC) + SALT_SIZE :], encrypt=False)
    except InvalidTag:
        raise UnsealableError("Wrong key, or the data was changed") from None


def is_sealed(data: bytes) -> bool:
    """Whether [data] looks encrypted. All the server can check of what it can't open."""
    return len(data) >= OVERHEAD and data.startswith(MAGIC)


def _cipher(key: bytes, salt: bytes, context: str, data: bytes, *, encrypt: bool) -> bytes:
    if len(key) != KEY_SIZE:
        raise ValueError(f"A key has {KEY_SIZE} bytes")
    material = derive(key, f"seal/{context}", KEY_SIZE + _NONCE_SIZE, salt)
    cipher = AESGCM(material[:KEY_SIZE])
    nonce, extra = material[KEY_SIZE:], context.encode()
    return cipher.encrypt(nonce, data, extra) if encrypt else cipher.decrypt(nonce, data, extra)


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
    return hmac.compare_digest(a, b)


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
