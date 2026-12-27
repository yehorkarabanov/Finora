"""What every request goes through before the application, on the public address and on the admin's.

Who calls through a proxy is found out by uvicorn's `ProxyHeadersMiddleware`, and how long a request may be is FastAPI's
`max_body_size`. What is here is what they don't do.
"""

import logging
import time
from http import HTTPStatus
from ipaddress import IPv6Address, IPv6Network, ip_address

from fastapi import FastAPI
from starlette.datastructures import MutableHeaders
from starlette.requests import HTTPConnection
from starlette.types import ASGIApp, Message, Receive, Scope, Send
from uvicorn.middleware.proxy_headers import ProxyHeadersMiddleware

from finora_server.context import Context
from finora_server.infrastructure.config import Settings
from finora_server.infrastructure.i18n import language_of, speaking
from finora_server.infrastructure.limits import TooManyError, rule
from finora_server.interfaces.web.errors import stopped, too_many

log = logging.getLogger("finora_server.requests")

HEALTH = "/health"
REQUESTS = rule("address", 600, 60)
"""Of everything one address may ask for. The domains have stricter rules of their own."""


def add_middleware(app: FastAPI, ctx: Context, *, closes: bool = True) -> None:
    """[closes] when another server has taken over the records. The last one added is the first one a request meets."""
    app.add_middleware(PreferredLanguage)
    app.add_middleware(Doorkeeper, ctx=ctx, closes=closes)
    app.add_middleware(ProtectiveHeaders, settings=ctx.settings)
    app.add_middleware(RequestLog)
    app.add_middleware(ProxyHeadersMiddleware, trusted_hosts=[str(network) for network in ctx.settings.trusted_proxies])


def address_of(scope: Scope) -> str:
    """Whose limits a request counts for."""
    host = scope["client"][0] if scope.get("client") else ""
    try:
        address = ip_address(host)
    except ValueError:
        return "unknown"
    if not isinstance(address, IPv6Address):
        return str(address)
    # One household or server usually has a whole /64 of IPv6 addresses.
    return str(address.ipv4_mapped or IPv6Network((address, 64), strict=False))


class RequestLog:
    """In place of uvicorn's, which writes addresses and paths: here is only the route's pattern, because a path can have an id or a
    code in it.
    """

    def __init__(self, app: ASGIApp) -> None:
        self._app = app

    async def __call__(self, scope: Scope, receive: Receive, send: Send) -> None:
        if scope["type"] != "http":
            await self._app(scope, receive, send)
            return
        started, status = time.perf_counter(), 0

        async def noted(message: Message) -> None:
            nonlocal status
            if message["type"] == "http.response.start":
                status = message["status"]
            await send(message)

        try:
            await self._app(scope, receive, noted)
        finally:
            route = getattr(scope.get("route"), "path", None) or "-"
            # Docker asks about the health twice a minute.
            level = logging.DEBUG if route == HEALTH and status == HTTPStatus.OK else logging.INFO
            log.log(level, "%s %s %s %dms", scope["method"], route, status or "aborted", (time.perf_counter() - started) * 1000)


class ProtectiveHeaders:
    """Those that an answer doesn't have already."""

    def __init__(self, app: ASGIApp, settings: Settings) -> None:
        self._app = app
        self._headers = {
            "X-Content-Type-Options": "nosniff",
            "Referrer-Policy": "no-referrer",
            "Cache-Control": "no-store",
            "Content-Security-Policy": "default-src 'none'; frame-ancestors 'none'",
            **({"Strict-Transport-Security": "max-age=31536000"} if settings.is_https else {}),
        }

    async def __call__(self, scope: Scope, receive: Receive, send: Send) -> None:
        async def protected(message: Message) -> None:
            if message["type"] == "http.response.start":
                headers = MutableHeaders(scope=message)
                for name, value in self._headers.items():
                    headers.setdefault(name, value)
            await send(message)

        await self._app(scope, receive, protected)


class Doorkeeper:
    """Lets nobody in who asks too often, and nobody at all after another server has taken over."""

    def __init__(self, app: ASGIApp, ctx: Context, *, closes: bool) -> None:
        self._app, self._ctx, self._closes = app, ctx, closes

    async def __call__(self, scope: Scope, receive: Receive, send: Send) -> None:
        if scope["type"] == "http" and scope["path"] != HEALTH:
            if self._closes and self._ctx.mirror.superseded:
                await stopped()(scope, receive, send)
                return
            try:
                await self._ctx.limits.hit(REQUESTS, address_of(scope))
            except TooManyError as error:
                await too_many(error)(scope, receive, send)
                return
        await self._app(scope, receive, send)


class PreferredLanguage:
    """Pages speak the language chosen on them, or else the browser's."""

    def __init__(self, app: ASGIApp) -> None:
        self._app = app

    async def __call__(self, scope: Scope, receive: Receive, send: Send) -> None:
        if scope["type"] != "http":
            await self._app(scope, receive, send)
            return
        asked = HTTPConnection(scope)
        wishes = asked.query_params.get("lang"), asked.cookies.get("lang"), asked.headers.get("accept-language")
        with speaking(language_of(*wishes)):
            await self._app(scope, receive, send)
