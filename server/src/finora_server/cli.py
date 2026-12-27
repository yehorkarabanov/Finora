"""The command line. What isn't needed for a command is imported only by those that need it: the health check runs all day."""

import argparse
import asyncio
import contextlib
import os
import secrets
import sys
from collections.abc import AsyncGenerator, Coroutine
from typing import TYPE_CHECKING, Any

if TYPE_CHECKING:
    from sqlalchemy import URL

    from finora_server.config import Settings
    from finora_server.server import Server


def main() -> None:
    parser = argparse.ArgumentParser("finora-server", description="Optional self-hosted server for Finora.")
    commands = parser.add_subparsers(dest="command")
    commands.add_parser("serve", help="run the server (the default)")
    commands.add_parser("check", help="try the settings, the storage, the database and the Telegram bot, and change nothing")
    commands.add_parser("users", help="list the accounts")
    approve = commands.add_parser("approve", help="let a new account in")
    approve.add_argument("login")
    commands.add_parser("healthcheck", help="for Docker: whether the server on this machine answers")
    arguments = parser.parse_args()
    sys.exit(_run(arguments))


def _run(arguments: argparse.Namespace) -> int:
    if arguments.command == "healthcheck":
        return _healthcheck()
    settings = _settings()
    if settings is None:
        return 2
    match arguments.command:
        case "check":
            return _run_async(_check(settings))
        case "users":
            return _run_async(_users(settings))
        case "approve":
            return _run_async(_approve(settings, arguments.login))
        case _:
            return _serve(settings)


def _run_async[T](work: Coroutine[Any, Any, T]) -> T:
    from finora_server.database import new_loop

    return asyncio.run(work, loop_factory=new_loop)


def _settings() -> Settings | None:
    from pydantic import ValidationError

    from finora_server.config import Settings

    try:
        return Settings.load()
    except ValidationError as error:
        # The value isn't shown: it may be a secret.
        for problem in error.errors(include_input=False, include_url=False):
            name = "_".join(str(part) for part in problem["loc"]).upper()
            text = "is missing" if problem["type"] == "missing" else problem["msg"].removeprefix("Value error, ")
            print(f"FINORA_{name} {text}" if name else text, file=sys.stderr)
        return None


def _serve(settings: Settings) -> int:
    from finora_server.database import NewerDatabaseError
    from finora_server.main import serve, set_up_log
    from finora_server.mirror import StartRefusedError

    set_up_log(settings.log_level)
    try:
        _run_async(serve(settings))
    except (StartRefusedError, NewerDatabaseError) as error:
        print(error, file=sys.stderr)
        return 1
    return 0


def _healthcheck() -> int:
    from http import HTTPStatus
    from http.client import HTTPConnection

    connection = HTTPConnection("127.0.0.1", int(os.environ.get("FINORA_PORT", "8080")), timeout=5)
    try:
        connection.request("GET", "/health")
        return 0 if connection.getresponse().status == HTTPStatus.OK else 1
    except OSError:
        return 1


async def _check(settings: Settings) -> int:
    from finora_server.storage import StorageError, open_storage
    from finora_server.telegram.client import Telegram, TelegramAwayError

    good = True

    def tell(name: str, problem: str | None, fine: str) -> None:
        nonlocal good
        good = good and problem is None
        print(f"{'ok ' if problem is None else 'BAD'}  {name}: {problem or fine}")

    tell("Settings", None, settings.public_url)
    probe, storage = f"check/{secrets.token_hex(8)}", open_storage(settings)
    try:
        await storage.put(probe, b"finora")
        same = await storage.get(probe) == b"finora"
        listed = [o.key for o in await storage.objects("check/")]
        await storage.delete(probe)
        gone = await storage.get(probe) is None
        tell(
            "Storage",
            None if same and probe in listed and gone else "answers, but doesn't give back what was put there",
            settings.storage,
        )
        used = sum(o.size for o in await storage.objects(""))
        print(f"     {used / 1024 / 1024:.1f} MB in use")
    except StorageError as error:
        tell("Storage", str(error), "")
    if settings.database is not None:
        problem = await _try_database(settings.database)
        tell("Database", problem, "PostgreSQL")
    if settings.telegram_token is not None:
        telegram = Telegram(settings.telegram_token.get_secret_value(), settings.telegram_api)
        try:
            tell("Telegram", None, f"@{await telegram.name()}")
        except TelegramAwayError as error:
            tell("Telegram", str(error), "")
        await telegram.close()
    else:
        print("off  Telegram")
    print(f"{'on ' if settings.mcp else 'off'}  AI assistants")
    print(f"{'off' if settings.admin_password is None else 'on '}  Admin page")
    return 0 if good else 1


async def _try_database(address: URL) -> str | None:
    """What is wrong with it, if anything. Creates nothing."""
    from sqlalchemy import text
    from sqlalchemy.exc import SQLAlchemyError

    from finora_server.database import Database, reason

    database = Database(address)
    try:
        async with database.read() as db:
            may = await db.scalar(text("SELECT has_database_privilege(current_database(), 'CREATE')"))
    except SQLAlchemyError as error:
        return reason(error)
    finally:
        await database.close()
    return None if may else "this user may not create the schema finora in it"


@contextlib.asynccontextmanager
async def _records(settings: Settings) -> AsyncGenerator[Server | None]:
    """Beside the running server: it notices the change and saves it to the storage."""
    from finora_server.database import Database
    from finora_server.server import Server
    from finora_server.storage import memory_storage

    if settings.database is None and not settings.database_path.exists():
        print("There are no records on this machine yet. Start the server first.", file=sys.stderr)
        yield None
        return
    database = await Database.open(settings.where)
    try:
        yield Server(settings, database, memory_storage())
    finally:
        await database.close()


async def _users(settings: Settings) -> int:
    from finora_server.admin.figures import people

    async with _records(settings) as server:
        if server is None:
            return 1
        for person in reversed(await people(server)):
            print(f"{person.state:<8} {person.login:<32} {person.name}")
    return 0


async def _approve(settings: Settings, login: str) -> int:
    from finora_server.accounts import approve
    from finora_server.admin.figures import people

    async with _records(settings) as server:
        if server is None:
            return 1
        found = next((p for p in await people(server) if p.login == login.strip().lower()), None)
        done = found is not None and await approve(server, found.id)
    print(f"{login} can sign in now." if done else f"Nobody called {login} is waiting.")
    return 0 if done else 1
