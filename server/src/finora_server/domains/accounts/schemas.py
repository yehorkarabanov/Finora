"""What the phone sends about an account, and what it gets."""

import re
from datetime import datetime
from typing import Annotated, Literal

from pydantic import AfterValidator, BaseModel, Field

from finora_server.domains.common.schemas import Body, Id, Key32, Name, SealedText, ShortBytes
from finora_server.infrastructure import crypto


def _login(value: str) -> str:
    login = value.strip().lower()
    if not re.fullmatch(r"[a-z0-9][a-z0-9._-]{2,31}", login):
        raise ValueError("3 to 32 latin letters, digits, dots, dashes or underscores")
    return login


type Login = Annotated[str, AfterValidator(_login)]


class KdfBody(Body):
    """Lower values than these would make a stolen password list cheap to try out."""

    salt: ShortBytes = Field(min_length=16)
    memory_kib: int = Field(ge=crypto.LEAST_MEMORY_KIB, le=1024 * 1024)
    passes: int = Field(ge=crypto.LEAST_PASSES, le=20)
    lanes: int = Field(ge=1, le=8)


class Keyring(Body):
    """The account key, wrapped once with the password and once with the recovery code, and the other keys, wrapped with it."""

    password: SealedText
    recovery: SealedText
    keys: SealedText


class Registration(Body):
    login: Login
    name: Name
    kdf: KdfBody
    login_secret: Key32
    recovery_secret: Key32
    identity_key: Key32
    keyring: Keyring
    sync_key_id: Id
    device_name: Name


class SignInStart(Body):
    login: Login


class SignIn(Body):
    login: Login
    secret: Key32
    by: Literal["password", "recovery_code"] = "password"
    device_name: Name


class NewPassword(Body):
    kdf: KdfBody
    login_secret: Key32
    recovery_secret: Key32 | None = None
    keyring: Keyring
    keyring_version: int


class Rename(Body):
    name: Name


class Confirmation(Body):
    login_secret: Key32


class Session(BaseModel):
    token: str
    device_id: str


class Me(BaseModel):
    id: str
    login: str
    name: str
    state: str
    kdf: KdfBody
    identity_key: Key32
    keyring: Keyring
    keyring_version: int
    sync_key_id: str


class DeviceInfo(BaseModel):
    id: str
    name: str
    signed_in_at: datetime
    seen_at: datetime
    this_one: bool
