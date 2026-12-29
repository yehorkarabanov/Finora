"""Wakes a phone through a push service, the way browsers do it (RFC 8030, 8291 and 8292).

The push service, such as Google's, is told where to but not what: the text is encrypted for the phone with `http_ece`. The server signs with
a key of its own, made by `py_vapid`, so nobody needs an account with Google. Both libraries are those that `pywebpush` is made of; that one
would bring two more HTTP clients.
"""

import time
from collections.abc import Collection
from dataclasses import dataclass, field
from email.utils import parsedate_to_datetime
from http import HTTPStatus
from typing import Final, Literal
from urllib.parse import urlsplit

import http_ece
import httpx
from cryptography.hazmat.primitives.asymmetric import ec
from cryptography.hazmat.primitives.serialization import Encoding, PublicFormat
from py_vapid import Vapid02

from finora_server.infrastructure import crypto
from finora_server.infrastructure.limits import DAY, HOUR

KEEP_SECONDS: Final = 28 * DAY
"""How long the push service waits for a phone that is off. Google allows no more."""
_CURVE: Final = ec.SECP256R1()
_ORDER: Final = 0xFFFFFFFF00000000FFFFFFFFFFFFFFFFBCE6FAADA7179E84F3B9CAC2FC632551
_TRY_LATER: Final = {HTTPStatus.REQUEST_TIMEOUT, HTTPStatus.TOO_MANY_REQUESTS}
_GONE: Final = {HTTPStatus.NOT_FOUND, HTTPStatus.GONE}


class GoneError(Exception):
    """The phone can't be reached there any more."""


class AwayError(Exception):
    """The push service doesn't answer, or asks to come again."""

    def __init__(self, why: str, wait: float | None = None) -> None:
        super().__init__(why)
        self.wait = wait


class RefusedError(Exception):
    """The push service doesn't take it, and trying again wouldn't help."""


@dataclass(frozen=True, slots=True)
class Destination:
    endpoint: str = field(repr=False)
    p256dh: bytes = field(repr=False)
    """The phone's public key for pushes."""
    auth: bytes = field(repr=False)


@dataclass(frozen=True, slots=True)
class Push:
    text: bytes
    topic: str
    """A newer push with the same one takes the place of one that still waits for the phone."""
    urgency: Literal["normal", "high"]
    """A high one also wakes a phone that lies on the table."""


def is_allowed(endpoint: str, hosts: Collection[str]) -> bool:
    """The address comes from a phone, and the server is going to call it: so only a push service from the list, or anybody could have the
    server look around in its own network.
    """
    try:
        address = urlsplit(endpoint)
        port = address.port
    except ValueError:
        return False
    return address.scheme == "https" and address.hostname in hosts and port in {None, 443} and address.username is None


def is_public_key(data: bytes) -> bool:
    try:
        ec.EllipticCurvePublicKey.from_encoded_point(_CURVE, data)
    except ValueError:
        return False
    return True


class WebPush:
    def __init__(self, server_key: bytes, subject: str) -> None:
        """[subject] is where a push service can complain: the server's address."""
        # More bytes than needed, so that every key is equally likely.
        number = int.from_bytes(crypto.derive(server_key, "push/vapid", 48)) % (_ORDER - 1) + 1
        self._vapid = Vapid02(private_key=ec.derive_private_key(number, _CURVE), conf={"no-strict": True})
        self._subject = subject

    @property
    def public_key(self) -> str:
        """The phone gives it to the push service, which then takes pushes only from this server."""
        return crypto.to_text(self._vapid.public_key.public_bytes(Encoding.X962, PublicFormat.UncompressedPoint))

    async def send(self, http: httpx.AsyncClient, to: Destination, push: Push) -> None:
        now = int(time.time())
        claims = {"aud": f"https://{urlsplit(to.endpoint).hostname}", "sub": self._subject, "exp": now + 12 * HOUR}
        body = http_ece.encrypt(push.text, private_key=ec.generate_private_key(_CURVE), dh=to.p256dh, auth_secret=to.auth)
        headers = self._vapid.sign(claims) | {
            "Content-Encoding": "aes128gcm",
            "TTL": str(KEEP_SECONDS),
            "Topic": push.topic,
            "Urgency": push.urgency,
        }
        try:
            answer = await http.post(to.endpoint, content=body, headers=headers)
        except httpx.TransportError as error:
            raise AwayError(type(error).__name__) from None
        if answer.is_success:
            return
        if answer.status_code in _GONE:
            raise GoneError
        if answer.status_code in _TRY_LATER or answer.is_server_error:
            raise AwayError(str(answer.status_code), _asked_to_wait(answer.headers.get("Retry-After", ""), now))
        raise RefusedError(str(answer.status_code))


def _asked_to_wait(text: str, now: int) -> float | None:
    if text.isdecimal():
        return float(text)
    try:
        return max(0.0, parsedate_to_datetime(text).timestamp() - now)
    except ValueError:
        return None
