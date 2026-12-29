"""The command line: running the server, and what an admin does without the admin page.

The commands run beside the server, in the same container and within the same memory. So what only one of them
needs, like the web and Telegram, is imported there and not above.
"""

import asyncio
import contextlib
import sys
import tempfile
from collections.abc import AsyncGenerator, Coroutine
from io import TextIOWrapper
from typing import Annotated, Any

import typer
from pydantic import ValidationError

from finora_server.context import Context
from finora_server.domains.accounts import service as accounts
from finora_server.infrastructure.config import Settings
from finora_server.infrastructure.database.engine import Database, NewerDatabaseError
from finora_server.infrastructure.logging import set_up_log
from finora_server.interfaces.admin.figures import people

app = typer.Typer(
    help="Optional self-hosted server for Finora.",
    no_args_is_help=True,
    add_completion=False,
    # Theirs show what is in the variables.
    pretty_exceptions_enable=False,
)


@app.command()
def serve() -> None:
    """Run the server."""
    from finora_server import run

    settings = _settings()
    set_up_log(settings.log_level)
    try:
        _run(run.serve(settings))
    except (run.StartRefusedError, NewerDatabaseError) as error:
        _stop(str(error))


@app.command()
def check() -> None:
    """Try the settings, the folder for the records and the Telegram bot, and change nothing."""
    if not _run(_check(_settings())):
        raise typer.Exit(1)


@app.command()
def users() -> None:
    """List the people."""
    _run(_users(_settings()))


@app.command()
def approve(code: Annotated[str, typer.Argument(help="As the phone and `users` show it.")]) -> None:
    """Let somebody in. Compare the code with the one on their phone."""
    if not _run(_approve(_settings(), code.strip().upper())):
        _stop(f"Nobody with the code {code} is waiting.")
    typer.echo(f"{code} is connected now.")


def _stop(why: str, code: int = 1) -> None:
    typer.echo(why, err=True)
    raise typer.Exit(code)


def _run[T](work: Coroutine[Any, Any, T]) -> T:
    return asyncio.run(work)


def _settings() -> Settings:
    try:
        return Settings.load()
    except ValidationError as error:
        # The value isn't shown: it may be a secret.
        for problem in error.errors(include_input=False, include_url=False):
            name = "_".join(str(part) for part in problem["loc"]).upper()
            what = "is missing" if problem["type"] == "missing" else problem["msg"].removeprefix("Value error, ")
            typer.echo(f"FINORA_{name} {what}" if name else what, err=True)
        raise typer.Exit(2) from None


async def _check(settings: Settings) -> bool:
    good = True

    def tell(name: str, problem: str | None, fine: str = "") -> None:
        nonlocal good
        good = good and problem is None
        typer.echo(f"{'ok ' if problem is None else 'BAD'}  {name}: {problem or fine}")

    tell("Settings", None, settings.public_url)
    tell("Records", *_try_folder(settings))
    if settings.telegram_token is None:
        typer.echo("off  Telegram")
    else:
        tell("Telegram", *await _try_telegram(settings.telegram_token.get_secret_value(), settings.telegram_api))
    typer.echo(f"{'on ' if settings.mcp else 'off'}  AI assistants")
    typer.echo(f"{'off' if settings.admin_password is None else 'on '}  Admin page")
    return good


def _try_folder(settings: Settings) -> tuple[str | None, str]:
    """What is wrong with it, if anything, and else how large the records are."""
    try:
        with tempfile.TemporaryFile(dir=settings.data_dir):
            pass
        size = settings.records_size()
    except OSError as error:
        return f"{settings.data_dir} can't be written to: {error.strerror}", ""
    return None, f"{settings.database_path}, {size / 1024:.0f} KB" if size else f"{settings.data_dir}, empty"


async def _try_telegram(token: str, api: str) -> tuple[str | None, str]:
    from telegram import Bot
    from telegram.error import TelegramError

    try:
        async with Bot(token, base_url=f"{api}/bot") as bot:
            return None, f"@{bot.username}"
    except TelegramError as error:
        # Not in the error's own words: the token can be among them.
        return type(error).__name__, ""


@contextlib.asynccontextmanager
async def _records(settings: Settings) -> AsyncGenerator[Context]:
    """Beside the running server."""
    if not settings.database_path.exists():
        _stop("There are no records on this machine yet. Start the server first.")
    database = await Database.open(settings.database_path)
    try:
        yield Context(settings, database)
    finally:
        await database.close()


async def _users(settings: Settings) -> None:
    async with _records(settings) as ctx:
        for person in reversed(await people(ctx)):
            typer.echo(f"{person.state:<8} {person.code:<8} {person.name}")


async def _approve(settings: Settings, code: str) -> bool:
    async with _records(settings) as ctx:
        found = next((p for p in await people(ctx) if p.code == code and p.state == "waiting"), None)
        return found is not None and await accounts.approve(ctx, found.id)


def main() -> None:
    # A console on Windows may not know the letters of every name.
    for stream in (sys.stdout, sys.stderr):
        if isinstance(stream, TextIOWrapper):
            stream.reconfigure(errors="replace")
    app()
