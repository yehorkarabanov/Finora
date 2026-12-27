"""A server full of made-up people on this machine, to look at and click through: `uv run demo/run.py`.

Everything is real except the phones, which are `phone.py`, and Telegram, which is `fake_telegram.py`. Nothing leaves the machine, and
the folder it lives in is deleted at the end.

The admin page is at http://localhost:8081, its password is the [PASSWORD] below, and [CLAUDE_SECRET] makes the key for Claude that
the README shows. They are the same for everybody, so this is nothing to put real records into.
"""

import argparse
import asyncio
import random
import tempfile
from datetime import UTC, date, datetime, timedelta
from pathlib import Path

import httpx2
from pydantic import SecretStr

from fake_telegram import FakeRequest, FakeTelegram
from finora_server import run
from finora_server.context import Context
from finora_server.domains.accounts import service as accounts
from finora_server.domains.assistants.models import AiDay
from finora_server.infrastructure import crypto
from finora_server.infrastructure.config import Settings
from finora_server.infrastructure.logging import set_up_log
from finora_server.interfaces.telegram.bot import TelegramBot
from phone import Phone
from sample import records

PASSWORD = "a demo password"  # noqa: S105 - for made-up people
TOKEN = "1:demo"  # noqa: S105 - for a Telegram that is made up as well
CLAUDE_SECRET = crypto.fingerprint(b"Finora's demo")
IDLE_DAYS = 0.2


async def fill(ctx: Context, url: str) -> dict[str, str]:
    """People as they would come. Returns where to look: the event, and an invitation to it."""
    today = datetime.now(UTC).date()
    async with httpx2.AsyncClient(base_url=url, timeout=60) as http:

        async def person(login: str, name: str, phone_name: str) -> Phone:
            phone = Phone(http, phone_name)
            await phone.register(login, PASSWORD, name)
            await accounts.approve(ctx, phone.id)
            return phone

        anna = await person("anna", "Anna", "Pixel 9")
        denys = await person("denys", "Denys", "Galaxy S25")
        vadym = await person("vadym", "Vadym", "Redmi Note 14")
        await denys.accept_friend(await anna.invite_friend())
        (met,) = await anna.inbox()
        anna.meet(met)
        await anna.close(met["seq"], "accepted")
        await anna.publish(records(today))
        await denys.publish(records(today))
        for size in (3_100_000, 3_300_000, 3_600_000):
            await anna.back_up(random.randbytes(size), by_hand=True)
        await denys.back_up(random.randbytes(14_000_000))
        await anna.new_ai_key("Claude", secret=CLAUDE_SECRET)
        await denys.new_ai_key("Claude", read_only=True)
        await accounts.set_blocked(ctx, vadym.id, blocked=True)
        for login, name in (("olena", "Olena"), ("marek", "Marek")):
            await Phone(http, "Pixel 8a").register(login, PASSWORD, name)

        trip = await anna.create_event(
            {"type": "event", "name": "Tatra weekend", "currency": "PLN", "currencies": {"PLN": 2, "EUR": 2}},
            {"type": "person", "id": "anna", "name": "Anna", "user": anna.id},
            {"type": "person", "id": "denys", "name": "Denys", "user": denys.id},
            {"type": "person", "id": "vadym", "name": "Vadym"},
            {
                "type": "purchase",
                "id": "cabin",
                "payer": "anna",
                "currency": "PLN",
                "minor": 60_000,
                "at": 1_000,
                "note": "Cabin",
            },
        )
        while ctx.telegram_name is None:  # noqa: ASYNC110 - the bot asks for its name at the start
            await asyncio.sleep(0.05)
        invitation = await anna.invite_guest(trip)
    await _use_history(ctx, today, (anna.id, 14), (denys.id, 5))
    return {"event": trip, "invitation": invitation}


async def _use_history(ctx: Context, today: date, *people: tuple[str, int]) -> None:
    """A month of requests: a new server would have none to show."""
    dice = random.Random(7)
    async with ctx.db.tx() as db:
        for user_id, usual in people:
            for back in range(1, 26):
                if dice.random() < IDLE_DAYS:
                    continue
                requests = max(1, round(dice.gauss(usual, usual / 2)))
                day = (today - timedelta(days=back)).isoformat()
                db.add(AiDay(user_id=user_id, day=day, requests=requests, suggestions=requests // 4))


async def _main(arguments: argparse.Namespace) -> None:
    telegram = FakeTelegram()
    url = f"http://localhost:{arguments.port}"
    with tempfile.TemporaryDirectory(prefix="finora-demo-", ignore_cleanup_errors=True) as folder:
        settings = Settings(
            server_key=SecretStr(crypto.to_text(crypto.new_key())),
            admin_password=SecretStr(PASSWORD),
            telegram_token=SecretStr(TOKEN),
            data_dir=Path(folder),
            port=arguments.port,
            admin_port=arguments.port + 1,
            public_url=url,
            registrations_per_day=100,
        )

        async def ready(ctx: Context) -> None:
            await fill(ctx, url)
            print(f"\nAdmin page   http://localhost:{settings.admin_port}\nFor Claude   {url}/mcp")
            print("The password and Claude's key are in server/README.md, under Try it. Ctrl+C ends it.\n", flush=True)

        await run.serve(settings, ready, lambda ctx: TelegramBot(ctx, TOKEN, settings.telegram_api, FakeRequest(telegram)))


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--port", type=int, default=8080)
    set_up_log("WARNING")
    asyncio.run(_main(parser.parse_args()))
