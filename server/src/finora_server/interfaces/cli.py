"""The command line: running the server, and what an admin does without the admin page.

The commands run beside the server, in the same container and within the same memory. So what only one of them
needs, like the web and Telegram, is imported there and not above.
"""

import asyncio
import contextlib
import secrets
import sys
from collections.abc import AsyncGenerator, Coroutine
from io import TextIOWrapper
from typing import Annotated, Any

import typer
from pydantic import ValidationError
from sqlalchemy import URL, text
from sqlalchemy.exc import SQLAlchemyError

from finora_server.context import Context
from finora_server.domains.accounts import service as accounts
from finora_server.infrastructure.config import MB, Settings
from finora_server.infrastructure.database.engine import Database, NewerDatabaseError, new_loop, reason
from finora_server.infrastructure.logging import set_up_log
from finora_server.infrastructure.mirror import StartRefusedError
from finora_server.infrastructure.storage import StorageError, memory_storage, open_storage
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
    except (StartRefusedError, NewerDatabaseError) as error:
        _stop(str(error))


@app.command()
def check() -> None:
    """Try the settings, the storage, the database and the Telegram bot, and change nothing."""
    if not _run(_check(_settings())):
        raise typer.Exit(1)


@app.command()
def users() -> None:
    """List the accounts."""
    _run(_users(_settings()))


@app.command()
def approve(login: Annotated[str, typer.Argument(help="As `users` shows it.")]) -> None:
    """Let a new account in."""
    if not _run(_approve(_settings(), login.strip().lower())):
        _stop(f"Nobody called {login} is waiting.")
    typer.echo(f"{login} can sign in now.")


def _stop(why: str, code: int = 1) -> None:
    typer.echo(why, err=True)
    raise typer.Exit(code)


def _run[T](work: Coroutine[Any, Any, T]) -> T:
    return asyncio.run(work, loop_factory=new_loop)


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
    tell("Storage", *await _try_storage(settings))
    if settings.database is not None:
        tell("Database", await _try_database(settings.database), "PostgreSQL")
    if settings.telegram_token is None:
        typer.echo("off  Telegram")
    else:
        tell("Telegram", *await _try_telegram(settings.telegram_token.get_secret_value(), settings.telegram_api))
    typer.echo(f"{'on ' if settings.mcp else 'off'}  AI assistants")
    typer.echo(f"{'off' if settings.admin_password is None else 'on '}  Admin page")
    return good


async def _try_storage(settings: Settings) -> tuple[str | None, str]:
    """What is wrong with it, if anything, and else how much is in it."""
    probe, storage = f"check/{secrets.token_hex(8)}", open_storage(settings)
    try:
        await storage.put(probe, b"finora")
        same = await storage.get(probe) == b"finora"
        listed = [o.key for o in await storage.objects("check/")]
        await storage.delete(probe)
        gone = await storage.get(probe) is None
        used = sum(o.size for o in await storage.objects(""))
    except StorageError as error:
        return str(error), ""
    if not same or probe not in listed or not gone:
        return "answers, but doesn't give back what was put there", ""
    return None, f"{settings.storage}, {used / MB:.1f} MB in use"


async def _try_database(address: URL) -> str | None:
    """Creates nothing."""
    database = Database(address)
    try:
        async with database.read() as db:
            may = await db.scalar(text("SELECT has_database_privilege(current_database(), 'CREATE')"))
    except SQLAlchemyError as error:
        return reason(error)
    finally:
        await database.close()
    return None if may else "this user may not create the schema finora in it"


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
    """Beside the running server: it notices the change and saves it to the storage."""
    if settings.database is None and not settings.database_path.exists():
        _stop("There are no records on this machine yet. Start the server first.")
    database = await Database.open(settings.where)
    try:
        yield Context(settings, database, memory_storage())
    finally:
        await database.close()


async def _users(settings: Settings) -> None:
    async with _records(settings) as ctx:
        for person in reversed(await people(ctx)):
            typer.echo(f"{person.state:<8} {person.login:<32} {person.name}")


async def _approve(settings: Settings, login: str) -> bool:
    async with _records(settings) as ctx:
        found = next((p for p in await people(ctx) if p.login == login), None)
        return found is not None and await accounts.approve(ctx, found.id)


def main() -> None:
    # A console on Windows may not know the letters of every name.
    for stream in (sys.stdout, sys.stderr):
        if isinstance(stream, TextIOWrapper):
            stream.reconfigure(errors="replace")
    app()
