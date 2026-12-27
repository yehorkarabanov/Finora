"""The command line. What isn't needed for a command is imported only by those that need it: the health check runs all day."""

import argparse
import asyncio
import os
import secrets
import sys
from typing import TYPE_CHECKING

if TYPE_CHECKING:
    from finora_server.config import Settings

ENV = """\
# Settings of the Finora server. Keep this file to yourself: chmod 600 .env
# Every setting is explained in server/docs/settings.md.

# The address your phone uses. https:// is a must for anything but this machine.
FINORA_PUBLIC_URL={url}

# Encrypts the server's own records. Keep a copy in your password manager: without it the records
# in the storage can't be opened, and everybody would have to register again.
FINORA_SERVER_KEY={key}

# For the admin page, http://localhost:8081 on the server's machine.
FINORA_ADMIN_PASSWORD={password}

# Where the encrypted copies are kept. "folder" is a Docker volume on this machine: fine for trying it out,
# but it dies with the machine. Any S3-compatible service works, such as Cloudflare R2, Backblaze B2 or MinIO.
FINORA_STORAGE=folder
#FINORA_STORAGE=s3
#FINORA_S3_ENDPOINT=https://s3.eu-central-003.backblazeb2.com
#FINORA_S3_REGION=eu-central-003
#FINORA_S3_BUCKET=
#FINORA_S3_ACCESS_KEY=
#FINORA_S3_SECRET_KEY=

# A Telegram bot for friends without Finora: make one with @BotFather and put its token here.
#FINORA_TELEGRAM_TOKEN=
"""


def main() -> None:
    parser = argparse.ArgumentParser("finora-server", description="Optional self-hosted server for Finora.")
    commands = parser.add_subparsers(dest="command")
    commands.add_parser("serve", help="run the server (the default)")
    init = commands.add_parser("init", help="print a .env file with new secrets")
    init.add_argument("--url", default="http://localhost:8080", help="the address your phone will use")
    commands.add_parser("check", help="try the settings, the storage and the Telegram bot, and change nothing")
    commands.add_parser("users", help="list the accounts")
    approve = commands.add_parser("approve", help="let a new account in")
    approve.add_argument("login")
    commands.add_parser("healthcheck", help="for Docker: whether the server on this machine answers")
    arguments = parser.parse_args()
    sys.exit(_run(arguments))


def _run(arguments: argparse.Namespace) -> int:
    match arguments.command:
        case "healthcheck":
            return _healthcheck()
        case "init":
            print(ENV.format(url=arguments.url, key=_new_secret(32), password=_new_secret(18)), end="")
            return 0
    settings = _settings()
    if settings is None:
        return 2
    match arguments.command:
        case "check":
            return asyncio.run(_check(settings))
        case "users":
            return _users(settings)
        case "approve":
            return _approve(settings, arguments.login)
    return _serve(settings)


def _new_secret(size: int) -> str:
    """Starts with a letter or a digit, so that no shell or .env reader takes it for something else."""
    while not (text := secrets.token_urlsafe(size))[0].isalnum():
        pass
    return text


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
    from finora_server.database import NewerDatabase
    from finora_server.main import serve, set_up_log
    from finora_server.mirror import StartRefused

    set_up_log(settings.log_level)
    try:
        asyncio.run(serve(settings))
    except (StartRefused, NewerDatabase) as error:
        print(error, file=sys.stderr)
        return 1
    return 0


def _healthcheck() -> int:
    from http.client import HTTPConnection

    connection = HTTPConnection("127.0.0.1", int(os.environ.get("FINORA_PORT", "8080")), timeout=5)
    try:
        connection.request("GET", "/health")
        return 0 if connection.getresponse().status == 200 else 1
    except OSError:
        return 1


async def _check(settings: Settings) -> int:
    from finora_server.storage import StorageError, open_storage
    from finora_server.telegram.client import Telegram, TelegramAway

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
        listed = [o.key for o in await storage.list("check/")]
        await storage.delete(probe)
        gone = await storage.get(probe) is None
        tell(
            "Storage",
            None if same and probe in listed and gone else "answers, but doesn't give back what was put there",
            settings.storage,
        )
        used = sum(o.size for o in await storage.list(""))
        print(f"     {used / 1024 / 1024:.1f} MB in use")
    except StorageError as error:
        tell("Storage", str(error), "")
    if settings.telegram_token:
        telegram = Telegram(settings.telegram_token.get_secret_value().strip(), settings.telegram_api)
        try:
            tell("Telegram", None, f"@{await telegram.name()}")
        except TelegramAway as error:
            tell("Telegram", str(error), "")
        await telegram.close()
    else:
        print("off  Telegram")
    print(f"{'on ' if settings.mcp else 'off'}  AI assistants")
    print(f"{'on ' if settings.admin_password else 'off'}  Admin page")
    return 0 if good else 1


def _users(settings: Settings) -> int:
    from finora_server.database import Database

    if not settings.database_path.exists():
        print("There are no records on this machine yet. Start the server first.", file=sys.stderr)
        return 1
    database = Database(settings.database_path)
    for row in database.all("SELECT login, name, state FROM user ORDER BY created_at"):
        print(f"{row['state']:<8} {row['login']:<32} {row['name']}")
    database.close()
    return 0


def _approve(settings: Settings, login: str) -> int:
    """Beside the running server: it notices the change and saves it to the storage."""
    from finora_server.accounts import approve
    from finora_server.database import Database
    from finora_server.server import Server
    from finora_server.storage import memory_storage

    if not settings.database_path.exists():
        print("There are no records on this machine yet. Start the server first.", file=sys.stderr)
        return 1
    database = Database(settings.database_path)
    user_id = database.value("SELECT id FROM user WHERE login = ?", login.strip().lower())
    done = user_id is not None and approve(Server(settings, database, memory_storage()), user_id)
    database.close()
    print(f"{login} can sign in now." if done else f"Nobody called {login} is waiting.")
    return 0 if done else 1
