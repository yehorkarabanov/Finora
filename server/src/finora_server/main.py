"""Runs the server: its addresses, the mirror, the bot and the cleaning, all in one process and one loop."""

import asyncio
import contextlib
import logging
import signal
import socket
import sys
import traceback
from collections.abc import Awaitable, Callable, Generator
from types import TracebackType
from typing import Literal, override

import uvicorn
from starlette.types import ASGIApp

from finora_server import __version__, copies
from finora_server.admin.pages import create_admin
from finora_server.app import create_app, housekeeping
from finora_server.config import Settings
from finora_server.database import DATABASE_AWAY, SupersededError
from finora_server.mirror import Mirror, StartRefusedError
from finora_server.rekey import rekey
from finora_server.server import Server
from finora_server.storage import open_storage
from finora_server.telegram.bot import Bot
from finora_server.telegram.client import Telegram

log = logging.getLogger(__name__)

USAGE_SECONDS = 300
CLEANING_SECONDS = 24 * 3600


async def serve(
    settings: Settings, ready: Callable[[Server], Awaitable[None]] | None = None, telegram: Telegram | None = None
) -> None:
    """Until the process is asked to stop. [ready] is called once everything answers; [telegram] is for the demo, which has its own."""
    has_admin = settings.admin_password is not None
    # Before the storage is taken over: a server that can't answer must not push out one that can.
    sockets = [_listen(settings.host, port) for port in (settings.port, *([settings.admin_port] if has_admin else []))]
    mirror = Mirror(
        settings.database_path,
        open_storage(settings),
        settings.key,
        previous_key=settings.previous_key,
        database_url=settings.database,
    )
    server = Server(settings, await mirror.start(), mirror.storage, mirror.status)
    copies.forget_uploads(server)
    if settings.previous_key is not None:
        await rekey(server.db, server.vault)
    addresses = [_Address(create_app(server), lifespan="on")]
    if has_admin:
        addresses.append(_Address(create_admin(server), lifespan="off"))
    if telegram is None and settings.telegram_token is not None:
        telegram = Telegram(settings.telegram_token.get_secret_value(), settings.telegram_api)
    work = [
        _forever("Saving the records", mirror.run),
        _forever("Counting", lambda: _flush_usage(server)),
        _forever("Cleaning", lambda: _clean(server)),
        _tell_ready(server, addresses, ready),
    ]
    if telegram is not None:
        work.append(_forever("The Telegram bot", Bot(server, telegram).run))
    tasks = [asyncio.create_task(w) for w in work]
    try:
        with _stop_on_signal(addresses):
            await asyncio.gather(*(address.serve([own]) for address, own in zip(addresses, sockets, strict=True)))
    finally:
        for task in tasks:
            task.cancel()
        await asyncio.gather(*tasks, return_exceptions=True)
        if telegram is not None:
            await telegram.close()
        with contextlib.suppress(SupersededError, *DATABASE_AWAY):
            await server.usage.flush(server.db)
            await mirror.save()
        await server.db.close()
        log.info("Stopped")


async def _flush_usage(server: Server) -> None:
    await asyncio.sleep(USAGE_SECONDS)
    if not server.mirror.superseded:
        await server.usage.flush(server.db)


async def _clean(server: Server) -> None:
    await asyncio.sleep(60)
    if not server.mirror.superseded:
        await housekeeping(server)
    await asyncio.sleep(CLEANING_SECONDS)


async def _tell_ready(server: Server, addresses: list[_Address], ready: Callable[[Server], Awaitable[None]] | None) -> None:
    while not all(a.started for a in addresses):  # noqa: ASYNC110 - uvicorn has no event for it
        await asyncio.sleep(0.05)
    log.info("Finora server %s answers at %s", __version__, server.settings.public_url)
    if ready is not None:
        await ready(server)


async def _forever(name: str, work: Callable[[], Awaitable[None]]) -> None:
    """Again and again. A mistake in the bot or in the cleaning must not take the server down."""
    while True:
        try:
            await work()
        except Exception:
            log.exception("%s failed and starts again in a minute", name)
            await asyncio.sleep(60)


def _listen(host: str, port: int) -> socket.socket:
    try:
        return socket.create_server((host, port), family=socket.AF_INET6 if ":" in host else socket.AF_INET, backlog=512)
    except OSError as error:
        raise StartRefusedError(f"Port {port} can't be opened: {error.strerror}") from error


class _Address(uvicorn.Server):
    def __init__(self, app: ASGIApp, lifespan: Literal["on", "off"]) -> None:
        super().__init__(
            uvicorn.Config(
                app,
                lifespan=lifespan,
                # The door does its own, without addresses and paths.
                access_log=False,
                log_config=None,
                server_header=False,
                proxy_headers=False,
                ws="none",
                limit_concurrency=300,
                timeout_graceful_shutdown=10,
            )
        )

    @override
    @contextlib.contextmanager
    def capture_signals(self) -> Generator[None]:
        """Not by each address on its own: see [_stop_on_signal]."""
        yield


@contextlib.contextmanager
def _stop_on_signal(addresses: list[_Address]) -> Generator[None]:
    def stop(number: int, _: object) -> None:
        for address in addresses:
            address.force_exit = address.should_exit and number == signal.SIGINT
            address.should_exit = True

    before = {number: signal.signal(number, stop) for number in (signal.SIGINT, signal.SIGTERM)}
    try:
        yield
    finally:
        for number, handler in before.items():
            signal.signal(number, handler)


class PrivateFormatter(logging.Formatter):
    """Says what failed and where, but not the error's own words: those may quote what somebody sent."""

    @override
    def formatException(
        self, ei: tuple[type[BaseException], BaseException, TracebackType | None] | tuple[None, None, None]
    ) -> str:
        kind, _, trace = ei
        places = [
            f"{frame.name} ({frame.filename.rsplit('site-packages', 1)[-1]}:{frame.lineno})"
            for frame in traceback.extract_tb(trace)
        ]
        return f"  {kind.__name__ if kind else 'Error'} in " + " > ".join(places[-6:])


def set_up_log(level: str) -> None:
    handler = logging.StreamHandler(sys.stdout)
    handler.setFormatter(PrivateFormatter("%(asctime)s %(levelname)-7s %(message)s", "%Y-%m-%d %H:%M:%S"))
    logging.basicConfig(level=level, handlers=[handler], force=True)
    for noisy in ("uvicorn.error", "mcp", "httpx2", "httpcore2"):
        logging.getLogger(noisy).setLevel(max(logging.WARNING, logging.getLevelNamesMapping()[level]))
