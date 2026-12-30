"""Runs the server: its addresses, the bot, the pushes, and what happens by itself, all in one process and one loop."""

import asyncio
import contextlib
import logging
import signal
import socket
from collections.abc import Awaitable, Callable, Generator
from typing import Literal, override

import httpx
import uvicorn
from apscheduler.schedulers.asyncio import AsyncIOScheduler
from starlette.types import ASGIApp

from finora_server import __version__
from finora_server.context import Context
from finora_server.domains import maintenance
from finora_server.domains.journal.service import write_problems_down
from finora_server.domains.push.service import Waker
from finora_server.infrastructure.config import Settings
from finora_server.infrastructure.database.engine import Database, DatabaseAwayError
from finora_server.infrastructure.webpush import WebPush
from finora_server.interfaces.admin.app import create_admin
from finora_server.interfaces.app import create_app
from finora_server.interfaces.telegram.bot import TelegramBot

log = logging.getLogger(__name__)

type MakeBot = Callable[[Context], TelegramBot | None]

PUSH_TIMEOUT = 20


class StartRefusedError(Exception):
    """Something on this machine is in the way."""


def usual_bot(ctx: Context) -> TelegramBot | None:
    token = ctx.settings.telegram_token
    return None if token is None else TelegramBot(ctx, token.get_secret_value(), ctx.settings.telegram_api)


async def serve(
    settings: Settings, ready: Callable[[Context], Awaitable[None]] | None = None, make_bot: MakeBot = usual_bot
) -> None:
    """Until the process is asked to stop. [ready] is called once everything answers; [make_bot] is for the demo, which has its own."""
    has_admin = settings.admin_password is not None
    sockets = [_listen(settings.host, port) for port in (settings.port, *([settings.admin_port] if has_admin else []))]
    ctx = Context(settings, await Database.open(settings.database_path))
    logging.getLogger().addHandler(ctx.problems)
    if settings.previous_key is not None:
        await maintenance.rekey(ctx)
    addresses = [_Address(create_app(ctx), lifespan="on")]
    if has_admin:
        addresses.append(_Address(create_admin(ctx), lifespan="off"))
    scheduler, bot = _scheduler(ctx), make_bot(ctx)
    scheduler.start()
    tasks = [asyncio.create_task(_wake_phones(ctx)), asyncio.create_task(_tell_ready(ctx, addresses, ready))]
    if bot is not None:
        # Not waited for: Telegram may be away for hours.
        tasks.append(asyncio.create_task(bot.start()))
    try:
        with _stop_on_signal(addresses):
            await asyncio.gather(*(address.serve([own]) for address, own in zip(addresses, sockets, strict=True)))
    finally:
        for task in tasks:
            task.cancel()
        await asyncio.gather(*tasks, return_exceptions=True)
        if bot is not None:
            await bot.stop()
        scheduler.shutdown(wait=False)
        logging.getLogger().removeHandler(ctx.problems)
        with contextlib.suppress(DatabaseAwayError):
            await write_problems_down(ctx)
        await ctx.db.close()
        log.info("Stopped")


async def _wake_phones(ctx: Context) -> None:
    limits = httpx.Limits(max_connections=20, max_keepalive_connections=2)
    async with httpx.AsyncClient(timeout=PUSH_TIMEOUT, limits=limits) as http:
        await Waker(ctx, WebPush(ctx.settings.key, ctx.settings.public_url), http).run()


def _scheduler(ctx: Context) -> AsyncIOScheduler:
    """What happens by itself. One that fails is written down and comes again at its next time."""
    scheduler = AsyncIOScheduler(job_defaults={"max_instances": 1, "coalesce": True, "misfire_grace_time": None}, timezone="UTC")
    scheduler.add_job(write_problems_down, "interval", [ctx], minutes=1)
    # At a time of its own, and not a day after the start: a server that is updated every night would never get to it.
    scheduler.add_job(maintenance.housekeeping, "cron", [ctx], hour=4, minute=30)
    return scheduler


async def _tell_ready(ctx: Context, addresses: list[_Address], ready: Callable[[Context], Awaitable[None]] | None) -> None:
    while not all(a.started for a in addresses):  # noqa: ASYNC110 - uvicorn has no event for it
        await asyncio.sleep(0.05)
    log.info("Finora server %s answers at %s", __version__, ctx.settings.public_url)
    if ready is not None:
        await ready(ctx)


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
                # Ours has no addresses and paths in it.
                access_log=False,
                log_config=None,
                server_header=False,
                # The application does it, with the networks from the settings.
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
