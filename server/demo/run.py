"""A server full of made-up people on this machine, to look at and click through: `uv run demo/run.py`.

Everything is real except the phones, which are `phone.py`, and Telegram, which is `fake_telegram.py`. Nothing leaves the machine, and
the folder it lives in is deleted at the end.

The admin page is at http://localhost:8081, its password is the [PASSWORD] below, and [CLAUDE_SECRET] makes the key for Claude in
`claude.json`. They are the same for everybody, so this is nothing to put real records into.
"""

import argparse
import asyncio
import random
import tempfile
import webbrowser
from datetime import UTC, date, datetime, timedelta
from pathlib import Path
from urllib.parse import urlencode

import httpx2
from fastmcp import Client
from fastmcp.client.transports import StreamableHttpTransport
from pydantic import SecretStr

from fake_telegram import FakeRequest, FakeTelegram, signed
from finora_server import run
from finora_server.context import Context
from finora_server.contract.event import Shared
from finora_server.domains.accounts import service as accounts
from finora_server.domains.guests import service as guests
from finora_server.domains.guests import taking_part
from finora_server.domains.guests.taking_part import NewPurchase
from finora_server.domains.journal.models import DayCount
from finora_server.domains.journal.service import What
from finora_server.infrastructure import crypto
from finora_server.infrastructure.config import Settings
from finora_server.infrastructure.logging import set_up_log
from finora_server.interfaces.telegram.bot import TelegramBot
from finora_server.interfaces.web.addresses import MINI_APP
from phone import Phone
from sample import event, records

PASSWORD = "a demo password"  # noqa: S105 - for made-up people
TOKEN = "1:demo"  # noqa: S105 - for a Telegram that is made up as well
CLAUDE_SECRET = crypto.fingerprint(b"Finora's demo")
IDLE_DAYS = 0.2
VADYM = 501
"""His number in Telegram."""


async def fill(ctx: Context, url: str) -> dict[str, str]:
    """People as they would come. Returns where to look: the event, and an invitation to it."""
    today = datetime.now(UTC).date()
    async with httpx2.AsyncClient(base_url=url, timeout=60) as http:

        async def person(name: str) -> Phone:
            phone = Phone(http)
            await phone.connect(name)
            await accounts.approve(ctx, phone.id)
            return phone

        anna, denys, vadym = await person("Anna"), await person("Denys"), await person("Vadym")
        await accounts.set_blocked(ctx, vadym.id, blocked=True)
        for name in ("Olena", "Marek"):
            await Phone(http).connect(name)

        await denys.accept_friend(await anna.invite_friend())
        await anna.receive()
        await _talk(anna, denys, today)
        trip = await anna.create_event(*event(datetime.now(UTC), {"anna": anna.id, "denys": denys.id}))
        await anna.invite_to_event(trip, denys.id, "Tatra weekend")
        await _ask_claude(url, anna, today)
        while ctx.telegram_name is None:  # noqa: ASYNC110 - the bot asks for its name at the start
            await asyncio.sleep(0.05)
        invitation = await anna.invite_guest(trip)
    await _history(ctx, today, (anna.id, 5), (denys.id, 2))
    return {"event": trip, "invitation": invitation}


async def _talk(anna: Phone, denys: Phone, today: date) -> None:
    """Two debts: Denys has said yes to one, and hasn't seen the other yet."""
    at = int(datetime(today.year, today.month, today.day, tzinfo=UTC).timestamp() * 1000)
    debt = {"type": "debt", "version": 1, "kind": "expense", "owed_by": "receiver", "currency": "PLN", "at": at}
    await anna.write(
        denys.id, debt | {"debt": "sushi", "minor": 6_000, "bill": 18_000, "note": "Sushi", "category": "Restaurants"}
    )
    (sushi,) = await denys.receive()
    await denys.write(anna.id, {"type": "answer", "debt": sushi["debt"], "version": 1, "result": "accepted"})
    await anna.receive()
    await anna.write(denys.id, debt | {"debt": "taxi", "minor": 1_750, "bill": 3_500, "note": "Taxi home"})


async def _ask_claude(url: str, anna: Phone, today: date) -> None:
    """The restaurant bill that somebody has told Claude about. It waits for Anna's yes."""
    key = await anna.new_ai_key(secret=CLAUDE_SECRET)
    await anna.publish(records(today))
    split = [
        {"what": "chicken, potatoes, cola", "amount": "52.00", "for": {"Me": 1}},
        {"what": "chips, wine", "amount": "44.95", "for": {"Denys": 1}},
        {"what": "burger", "amount": "rest", "for": {"Vadym": 1}},
    ]
    bill = {"amount": "125.95", "account": "Main card", "category": "Restaurants", "note": "Dinner", "split": split}
    async with Client(StreamableHttpTransport(f"{url}/mcp", auth=key)) as claude:
        await claude.call_tool("save_transaction", bill)


async def join(ctx: Context, invitation: str, person: str = "vadym") -> str:
    """[person] has no Finora and comes with the link, and so does their pizza. Returns the event's page as Telegram opens it."""
    seat = await guests.take_seat(ctx, crypto.from_text(invitation.partition("?start=")[2]), VADYM, person, "en")
    if seat is None:
        raise LookupError(person)
    pizza = NewPurchase(12_000, "PLN", "Pizza", [Shared(people=dict.fromkeys(("anna", "denys", "vadym", "olena"), 1.0))])
    await taking_part.buy(ctx, await taking_part.view_of(ctx, seat), pizza)
    return page_of(ctx, seat.ticket)


def page_of(ctx: Context, ticket: bytes, language: str = "en") -> str:
    known = {"id": VADYM, "first_name": "Vadym", "language_code": language}
    return f"{ctx.settings.public_url}{MINI_APP}/#t={crypto.to_text(ticket)}&" + urlencode({"tgWebAppData": signed(TOKEN, known)})


async def _history(ctx: Context, today: date, *people: tuple[str, int]) -> None:
    """A month of use: a new server would have none to show."""
    dice = random.Random(7)
    busy: dict[What, float] = {"message": 0.4, "entry": 0.8, "request": 3, "suggestion": 0.7, "push": 1.5}
    async with ctx.db.tx() as db:
        for user_id, usual in people:
            for back in range(1, 30):
                if dice.random() < IDLE_DAYS:
                    continue
                day = (today - timedelta(days=back)).isoformat()
                for what, share in busy.items():
                    if times := max(0, round(dice.gauss(usual * share, usual * share / 2))):
                        db.add(DayCount(user_id=user_id, day=day, what=what, times=times))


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
            made = await fill(ctx, url)
            page = await join(ctx, made["invitation"])
            if arguments.guest:
                webbrowser.open(page)
            print(f"\nAdmin page   http://localhost:{settings.admin_port}\nFor Claude   {url}/mcp")
            print("The password and how to start Claude are in server/README.md, under Try it. Ctrl+C ends it.\n", flush=True)

        await run.serve(settings, ready, lambda ctx: TelegramBot(ctx, TOKEN, settings.telegram_api, FakeRequest(telegram)))


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--port", type=int, default=8080)
    parser.add_argument("--guest", action="store_true", help="opens the event as a friend sees it in Telegram")
    set_up_log("WARNING")
    asyncio.run(_main(parser.parse_args()))
