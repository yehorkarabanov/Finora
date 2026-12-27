"""What every request goes through: size limits, the caller's address, errors in one shape, a log without anything private."""

import logging
import time
from collections.abc import Callable
from datetime import UTC, datetime
from http import HTTPStatus
from ipaddress import IPv4Address, IPv6Address, IPv6Network, ip_address
from typing import Annotated

from fastapi import FastAPI, Request
from fastapi.exceptions import RequestValidationError
from fastapi.responses import JSONResponse
from pydantic import AfterValidator, BeforeValidator, PlainSerializer, WithJsonSchema
from starlette.exceptions import HTTPException
from starlette.types import ASGIApp, Message, Receive, Scope, Send

from finora_server import crypto
from finora_server.config import Settings
from finora_server.database import DATABASE_AWAY, SupersededError
from finora_server.limits import Rule, TooManyError
from finora_server.server import Server
from finora_server.storage import StorageError

log = logging.getLogger("finora_server.requests")

MB = 1024 * 1024
HEALTH = "/health"
REQUESTS = Rule("address", 600, 60)
"""Of everything one address may ask for. The features have stricter rules of their own."""
STOPPED = "Another server has taken over the records of this one"


class ApiError(Exception):
    """An answer the app can act on by its [code]; the [message] is for a person reading a log."""

    def __init__(self, status: int, code: str, message: str, headers: dict[str, str] | None = None) -> None:
        super().__init__(message)
        self.status, self.code, self.message, self.headers = status, code, message, headers


def error_response(status: int, code: str, message: str, headers: dict[str, str] | None = None, **more: object) -> JSONResponse:
    return JSONResponse({"error": {"code": code, "message": message, **more}}, status, headers)


def too_many(error: TooManyError) -> JSONResponse:
    return error_response(
        429,
        "too_many",
        "Too many requests, try again later",
        {"Retry-After": str(error.retry_after)},
        retry_after=error.retry_after,
    )


def add_error_handlers(app: FastAPI) -> None:
    @app.exception_handler(ApiError)
    async def _(_: Request, error: ApiError) -> JSONResponse:
        return error_response(error.status, error.code, error.message, error.headers)

    @app.exception_handler(TooManyError)
    async def _(_: Request, error: TooManyError) -> JSONResponse:
        return too_many(error)

    @app.exception_handler(StorageError)
    async def _(_: Request, error: StorageError) -> JSONResponse:
        log.warning("%s", error)
        return error_response(503, "storage_away", "The storage can't be reached, try again later", {"Retry-After": "60"})

    async def database_away(_: Request, error: Exception) -> JSONResponse:
        log.warning("The database can't be reached: %s", type(error).__name__)
        return error_response(503, "database_away", "The database can't be reached, try again later", {"Retry-After": "60"})

    for kind in DATABASE_AWAY:
        app.add_exception_handler(kind, database_away)

    @app.exception_handler(SupersededError)
    async def _(request: Request, _: SupersededError) -> JSONResponse:
        request.app.state.server.mirror.superseded = True
        return error_response(503, "stopped", STOPPED, {"Retry-After": "300"})

    @app.exception_handler(HTTPException)
    async def _(_: Request, error: HTTPException) -> JSONResponse:
        return error_response(
            error.status_code, "not_found" if error.status_code == HTTPStatus.NOT_FOUND else "refused", str(error.detail)
        )

    @app.exception_handler(RequestValidationError)
    async def _(_: Request, error: RequestValidationError) -> JSONResponse:
        # What was sent isn't repeated: it may be a secret in the wrong field.
        fields = [{"field": ".".join(str(part) for part in e["loc"][1:]), "message": e["msg"]} for e in error.errors()]
        return error_response(422, "invalid", "Something in the request doesn't fit", fields=fields)


def _bytes_from(value: object) -> object:
    return crypto.from_text(value) if isinstance(value, str) else value


def _sized(size: int | None = None, longest: int | None = None) -> Callable[[bytes], bytes]:
    def check(value: bytes) -> bytes:
        if size is not None and len(value) != size:
            raise ValueError(f"has to have {size} bytes")
        if longest is not None and len(value) > longest:
            raise ValueError(f"can have at most {longest} bytes")
        return value

    return check


def _sealed(value: bytes) -> bytes:
    if not crypto.is_sealed(value):
        raise ValueError("has to be encrypted")
    return value


_TEXT = (
    BeforeValidator(_bytes_from),
    PlainSerializer(crypto.to_text, return_type=str, when_used="json"),
    WithJsonSchema({"type": "string", "format": "base64url"}),
)
type Key32 = Annotated[bytes, *_TEXT, AfterValidator(_sized(size=32))]
"""32 bytes as base64url text."""
type SealedText = Annotated[bytes, *_TEXT, AfterValidator(_sized(longest=64 * 1024)), AfterValidator(_sealed)]
"""Something encrypted, as base64url text."""
type ShortBytes = Annotated[bytes, *_TEXT, AfterValidator(_sized(longest=64))]


def moment(seconds: float) -> datetime:
    return datetime.fromtimestamp(int(seconds), UTC)


class Addresses:
    """Who is calling. A proxy's word is taken only when the proxy is one of ours."""

    def __init__(self, settings: Settings) -> None:
        self._trusted = settings.trusted_proxies
        self._header = settings.client_ip_header.lower().encode()

    def of(self, scope: Scope) -> str:
        peer = _address(scope["client"][0]) if scope.get("client") else None
        if peer is not None and self._is_trusted(peer):
            named = b",".join(value for name, value in scope["headers"] if name == self._header).decode("latin-1")
            for part in reversed(named.split(",")):
                address = _address(part.strip())
                if address is None:
                    break
                peer = address
                if not self._is_trusted(address):
                    break
        if peer is None:
            return "unknown"
        # One household or server usually has a whole /64 of IPv6 addresses.
        return str(IPv6Network((peer, 64), strict=False)) if isinstance(peer, IPv6Address) else str(peer)

    def _is_trusted(self, address: IPv4Address | IPv6Address) -> bool:
        return any(address in network for network in self._trusted if network.version == address.version)


def _address(text: str) -> IPv4Address | IPv6Address | None:
    try:
        address = ip_address(text)
    except ValueError:
        return None
    mapped = address.ipv4_mapped if isinstance(address, IPv6Address) else None
    return address if mapped is None else mapped


class _TooLargeError(Exception):
    pass


class Doorway:
    """The outermost layer, before any of the application's code."""

    def __init__(
        self, app: ASGIApp, server: Server, *, is_large: Callable[[str], bool] | None = None, closes: bool = True
    ) -> None:
        """[is_large] says on which paths copies arrive. [closes] when another server has taken over the records."""
        settings = server.settings
        self._app, self._server, self._is_large, self._closes = app, server, is_large, closes
        self._addresses = Addresses(settings)
        self._large_bytes = settings.max_copy_mb * MB
        self._headers = [
            (b"x-content-type-options", b"nosniff"),
            (b"referrer-policy", b"no-referrer"),
            (b"cache-control", b"no-store"),
            (b"content-security-policy", b"default-src 'none'; frame-ancestors 'none'"),
            *([(b"strict-transport-security", b"max-age=31536000")] if settings.is_https else []),
        ]

    async def __call__(self, scope: Scope, receive: Receive, send: Send) -> None:
        if scope["type"] == "lifespan":
            await self._app(scope, receive, send)
        if scope["type"] != "http":
            return
        started, status = time.perf_counter(), 0
        scope.setdefault("state", {})["address"] = self._addresses.of(scope)

        async def answer(message: Message) -> None:
            nonlocal status
            if message["type"] == "http.response.start":
                status = message["status"]
                named = {name.lower() for name, _ in message["headers"]}
                message["headers"] = [*message["headers"], *(h for h in self._headers if h[0] not in named)]
            await send(message)

        try:
            if refusal := self._refusal(scope):
                await refusal(scope, receive, answer)
            else:
                await self._let_in(scope, receive, answer)
        finally:
            # The route's pattern, not the path: a path may have an id or a code in it.
            route = getattr(scope.get("route"), "path", None) or scope["state"].get("route", "-")
            # Docker asks about the health twice a minute.
            level = logging.DEBUG if route == HEALTH and status == HTTPStatus.OK else logging.INFO
            log.log(level, "%s %s %s %dms", scope["method"], route, status or "aborted", (time.perf_counter() - started) * 1000)

    def _refusal(self, scope: Scope) -> JSONResponse | None:
        """The answer to a request that doesn't come in."""
        if scope["path"] != HEALTH:
            if self._closes and self._server.mirror.superseded:
                return error_response(503, "stopped", STOPPED, {"Retry-After": "300"})
            try:
                self._server.limits.hit(REQUESTS, scope["state"]["address"])
            except TooManyError as error:
                return too_many(error)
        length = dict(scope["headers"]).get(b"content-length", b"0")
        limit = self._limit(scope)
        return None if length.isdigit() and int(length) <= limit else _too_large(limit)

    def _limit(self, scope: Scope) -> int:
        return self._large_bytes if self._is_large is not None and self._is_large(scope["path"]) else MB

    async def _let_in(self, scope: Scope, receive: Receive, send: Send) -> None:
        """Counts what really comes: the length that a request names may be a lie or missing."""
        limit, received, begun = self._limit(scope), 0, False

        async def counted() -> Message:
            nonlocal received
            message = await receive()
            received += len(message.get("body", b""))
            if received > limit:
                raise _TooLargeError
            return message

        async def noted(message: Message) -> None:
            nonlocal begun
            begun = True
            await send(message)

        try:
            await self._app(scope, counted, noted)
        except _TooLargeError:
            if not begun:
                await _too_large(limit)(scope, receive, send)


def _too_large(limit: int) -> JSONResponse:
    return error_response(413, "too_large", f"At most {limit // MB} MB")
