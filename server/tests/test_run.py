"""The real thing: ports, files and signals."""

import asyncio
import logging
import signal
import socket
import subprocess
import sys
from urllib.parse import parse_qs

import httpx2
import psycopg
import pytest

from fake_telegram import FakeRequest, FakeTelegram
from finora_server.domains.events.entries import read_entries, shared_event
from finora_server.domains.guests.service import open_invite
from finora_server.infrastructure.config import Settings
from finora_server.infrastructure.crypto import LEAST_MEMORY_KIB, LEAST_PASSES, from_text
from finora_server.infrastructure.logging import PrivateFormatter
from finora_server.infrastructure.mirror import StartRefusedError
from finora_server.interfaces import cli
from finora_server.interfaces.admin import figures
from finora_server.interfaces.telegram.bot import TelegramBot
from finora_server.run import serve
from helpers import ADMIN_PASSWORD, KEY_TEXT
from phone import Phone
from run import TOKEN, fill, join


def free_port():
    with socket.socket() as probe:
        probe.bind(("127.0.0.1", 0))
        return probe.getsockname()[1]


@pytest.fixture
def settings(tmp_path, database_url):
    port = free_port()
    return Settings(
        server_key=KEY_TEXT,
        admin_password=ADMIN_PASSWORD,
        data_dir=tmp_path,
        database_url=database_url,
        port=port,
        admin_port=free_port(),
        public_url=f"http://localhost:{port}",
    )


async def test_it_starts_answers_saves_and_stops(settings, caplog):
    async def register(_):
        async with httpx2.AsyncClient(base_url=f"http://127.0.0.1:{settings.port}") as http:
            phone = Phone(http)
            phone.KDF_MEMORY, phone.KDF_PASSES = LEAST_MEMORY_KIB, LEAST_PASSES
            await phone.register("anna", "a long password", "Anna")
            response = await http.get("/health")
            assert response.json()["status"] == "ok"
            assert "server" not in response.headers
        async with httpx2.AsyncClient(base_url=f"http://127.0.0.1:{settings.admin_port}") as http:
            assert "FINORA" in (await http.get("/sign-in")).text
        signal.raise_signal(signal.SIGTERM)

    caplog.set_level("INFO")
    await serve(settings, register)
    assert "POST /v1/accounts 200" in caplog.text or "POST /v1/accounts 201" in caplog.text
    assert "anna" not in caplog.text.lower()

    # A new machine with the same storage knows the account.
    settings.database_path.unlink(missing_ok=True)
    found = []

    async def look(ctx):
        found.extend(p.login for p in await figures.people(ctx))
        signal.raise_signal(signal.SIGTERM)

    await serve(settings, look)
    assert found == ["anna"]


async def test_a_taken_port_ends_the_server(settings):
    with socket.socket() as taken:
        taken.bind(("127.0.0.1", settings.admin_port))
        taken.listen()
        with pytest.raises(StartRefusedError, match=f"Port {settings.admin_port} can't be opened"):
            await serve(settings)
    assert not settings.database_path.exists()


def test_the_log_doesnt_quote_an_error():
    with pytest.raises(ValueError, match="a secret note") as error:
        int("a secret note")
    record = logging.LogRecord("x", logging.ERROR, "", 0, "It failed", (), (error.type, error.value, error.tb))
    text = PrivateFormatter("%(message)s").format(record)
    assert "ValueError in test_the_log_doesnt_quote_an_error" in text
    assert "secret" not in text


def run(monkeypatch, capsys, *arguments, **environment):
    for name, value in environment.items():
        monkeypatch.setenv(f"FINORA_{name}", str(value))
    monkeypatch.setattr("sys.argv", ["finora-server", *arguments])
    with pytest.raises(SystemExit) as ended:
        cli.main()
    return ended.value.code, *capsys.readouterr()


def test_a_wrong_setting_is_named_and_not_shown(monkeypatch, capsys):
    code, _, problem = run(monkeypatch, capsys, "check", SERVER_KEY="tooshortsecret", ADMIN_PASSWORD="short")
    assert code == 2
    assert "FINORA_SERVER_KEY is not a key" in problem
    assert "tooshortsecret" not in problem
    monkeypatch.delenv("FINORA_SERVER_KEY")
    assert "FINORA_SERVER_KEY is missing" in run(monkeypatch, capsys, "serve")[2]


def test_check_tries_the_storage_and_leaves_nothing(monkeypatch, capsys, tmp_path, s3_server):
    key = KEY_TEXT
    code, text, _ = run(monkeypatch, capsys, "check", SERVER_KEY=key, DATA_DIR=tmp_path)
    assert code == 0
    assert "ok   Storage: folder" in text
    assert not [f for f in (tmp_path / "storage").rglob("*") if f.is_file()]
    code, text, _ = run(
        monkeypatch,
        capsys,
        "check",
        STORAGE="s3",
        S3_ENDPOINT=s3_server,
        S3_BUCKET="no-such-bucket",
        S3_ACCESS_KEY="an access key",
        S3_SECRET_KEY="a secret key",
    )
    assert code == 1
    assert "BAD  Storage: Can't write" in text
    assert "secret key" not in text


def test_a_command_beside_the_server_is_light():
    # It shares the container's memory with the server: loading everything twice could end them both.
    code = "import sys; import finora_server.interfaces.cli; print(*sys.modules)"
    ran = subprocess.run([sys.executable, "-c", code], capture_output=True, text=True, check=True)  # noqa: S603 - our own line
    loaded = ran.stdout.split()
    assert "sqlalchemy" in loaded
    assert not {"fastapi", "fastmcp", "telegram", "uvicorn", "jinja2"} & set(loaded)


async def test_accounts_from_the_command_line(world, monkeypatch, capsys, tmp_path, database_url):
    vadym = world.phone()
    await vadym.register("vadym", "a long password", "Vadym")
    before = await world.ctx.db.seq()
    environment = {"SERVER_KEY": KEY_TEXT, "DATA_DIR": tmp_path, "DATABASE_URL": database_url or ""}

    async def command(*arguments):
        return await asyncio.to_thread(run, monkeypatch, capsys, *arguments, **environment)

    assert "waiting  vadym" in (await command("users"))[1]
    assert "vadym can sign in now" in (await command("approve", "Vadym"))[1].lower()
    assert (await vadym.me())["state"] == "active"
    assert await world.ctx.db.seq() > before, "the mirror has to notice"
    assert (await command("approve", "nobody"))[0] == 1


async def test_check_tries_the_database_and_creates_nothing(monkeypatch, capsys, tmp_path, empty_postgres):
    async def check(address):
        environment = {"SERVER_KEY": KEY_TEXT, "DATA_DIR": tmp_path, "DATABASE_URL": address}
        return await asyncio.to_thread(run, monkeypatch, capsys, "check", **environment)

    code, text, _ = await check(empty_postgres)
    assert code == 0
    assert "ok   Database: PostgreSQL" in text
    with psycopg.connect(empty_postgres) as connection:
        assert not connection.execute("SELECT 1 FROM pg_namespace WHERE nspname = 'finora'").fetchall()
    code, text, _ = await check("postgresql://nobody:hidden-word@localhost:1/finora")
    assert code == 1
    assert "BAD  Database: " in text
    assert "hidden-word" not in text


async def test_the_demo_is_full_of_people(settings):
    telegram, seen = FakeTelegram(), {}
    settings = Settings(**settings.model_dump() | {"registrations_per_day": 100, "telegram_token": TOKEN})

    async def look(ctx):
        try:
            known = await fill(ctx, settings.public_url)
            seen["states"] = sorted(p.state for p in await figures.people(ctx))
            code = from_text(known["invitation"].partition("?start=")[2])
            invite = await open_invite(ctx, code, 1)
            assert invite is not None
            page, _, launch = (await join(ctx, known["invitation"])).partition("#")
            seen["event"] = shared_event(await read_entries(ctx, invite.event_id, invite.event_key))
            given = parse_qs(launch)
            headers = {"Authorization": f"tma {given['tgWebAppData'][0]}", "X-Event-Ticket": given["t"][0]}
            async with httpx2.AsyncClient() as http:
                seen["page"] = (await http.get(page + "event", headers=headers)).text
        finally:
            signal.raise_signal(signal.SIGTERM)

    await serve(settings, look, lambda ctx: TelegramBot(ctx, TOKEN, settings.telegram_api, FakeRequest(telegram)))
    assert seen["states"] == ["active", "active", "blocked", "waiting", "waiting"]
    assert [p.name for p in seen["event"].present] == ["Anna", "Denys", "Vadym", "Olena", "Marek"]
    assert [p.note for p in seen["event"].purchases.values()] == ["Cabin", "Fuel", "Supermarket", "Skis", "Pizza"]
    assert "Tatra weekend" in seen["page"]
    assert "Me → Anna" in seen["page"]
