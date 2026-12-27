"""The real thing: ports, files and signals."""

import asyncio
import logging
import signal
import socket

import httpx2
import pytest

from finora_server import cli
from finora_server.config import Settings
from finora_server.crypto import to_text
from finora_server.main import PrivateFormatter, serve
from finora_server.mirror import StartRefused


def free_port():
    with socket.socket() as probe:
        probe.bind(("127.0.0.1", 0))
        return probe.getsockname()[1]


@pytest.fixture
def settings(tmp_path):
    port = free_port()
    return Settings(
        server_key=to_text(b"k" * 32),
        admin_password="an admin password",
        data_dir=tmp_path,
        port=port,
        admin_port=free_port(),
        public_url=f"http://localhost:{port}",
    )


async def test_it_starts_answers_saves_and_stops(settings, caplog, monkeypatch):
    from phone import Phone

    async def register(server):
        async with httpx2.AsyncClient(base_url=f"http://127.0.0.1:{settings.port}") as http:
            phone = Phone(http)
            phone.KDF_MEMORY, phone.KDF_PASSES = 19 * 1024, 2
            await phone.register("anna", "a long password", "Anna")
            response = await http.get("/health")
            assert response.json()["status"] == "ok"
            assert "server" not in response.headers
        async with httpx2.AsyncClient(base_url=f"http://127.0.0.1:{settings.admin_port}") as http:
            assert "FINORA" in (await http.get("/sign-in")).text
        monkeypatch.setenv("FINORA_PORT", str(settings.port))
        assert await asyncio.to_thread(cli._healthcheck) == 0
        signal.raise_signal(signal.SIGTERM)

    caplog.set_level("INFO")
    await serve(settings, register)
    assert "POST /v1/accounts 200" in caplog.text or "POST /v1/accounts 201" in caplog.text
    assert "anna" not in caplog.text.lower()
    assert cli._healthcheck() == 1

    # A new machine with the same storage knows the account.
    (settings.data_dir / "state.db").unlink()
    found = []

    async def look(server):
        found.extend(row["login"] for row in server.db.all("SELECT login FROM user"))
        signal.raise_signal(signal.SIGTERM)

    await serve(settings, look)
    assert found == ["anna"]


async def test_a_taken_port_ends_the_server(settings):
    with socket.socket() as taken:
        taken.bind(("127.0.0.1", settings.admin_port))
        taken.listen()
        with pytest.raises(StartRefused, match=f"Port {settings.admin_port} can't be opened"):
            await serve(settings)
    assert not settings.database_path.exists()


def test_the_log_doesnt_quote_an_error():
    try:
        int("a secret note")
    except ValueError:
        import sys

        record = logging.LogRecord("x", logging.ERROR, "", 0, "It failed", (), sys.exc_info())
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


def test_init_prints_settings_that_work(monkeypatch, capsys, tmp_path):
    code, text, _ = run(monkeypatch, capsys, "init", "--url", "https://finora.example.com")
    assert code == 0
    values = dict(line.split("=", 1) for line in text.splitlines() if line and not line.startswith("#"))
    assert values["FINORA_PUBLIC_URL"] == "https://finora.example.com"
    for name, value in values.items():
        monkeypatch.setenv(name, value)
    settings = Settings.load()
    assert len(settings.key) == 32
    assert settings.storage == "folder"
    assert run(monkeypatch, capsys, "init")[1] != text


def test_a_wrong_setting_is_named_and_not_shown(monkeypatch, capsys):
    code, _, problem = run(monkeypatch, capsys, "check", SERVER_KEY="tooshortsecret", ADMIN_PASSWORD="short")
    assert code == 2
    assert "FINORA_SERVER_KEY is not a key" in problem
    assert "tooshortsecret" not in problem
    monkeypatch.delenv("FINORA_SERVER_KEY")
    assert "FINORA_SERVER_KEY is missing" in run(monkeypatch, capsys, "serve")[2]


def test_check_tries_the_storage_and_leaves_nothing(monkeypatch, capsys, tmp_path, s3_server):
    key = to_text(b"k" * 32)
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


async def test_accounts_from_the_command_line(world, monkeypatch, capsys, tmp_path):
    vadym = world.phone()
    await vadym.register("vadym", "a long password", "Vadym")
    before = world.server.db.seq
    environment = {"SERVER_KEY": to_text(b"k" * 32), "DATA_DIR": tmp_path}
    assert "waiting  vadym" in run(monkeypatch, capsys, "users", **environment)[1]
    assert "vadym can sign in now" in run(monkeypatch, capsys, "approve", "Vadym", **environment)[1].lower()
    assert (await vadym.me())["state"] == "active"
    assert world.server.db.seq > before, "the mirror has to notice"
    assert run(monkeypatch, capsys, "approve", "nobody", **environment)[0] == 1


async def test_the_demo_is_full_of_people(settings, tmp_path):
    from fake_telegram import FakeTelegram
    from finora_server.contract.event import Purchase
    from finora_server.events import read_event
    from finora_server.telegram.client import Telegram
    from run import fill

    telegram, seen = FakeTelegram(), {}
    settings = Settings(**settings.model_dump() | {"registrations_per_day": 100, "telegram_token": "1:demo"})

    async def look(server):
        try:
            known = await fill(server, settings.public_url)
            seen["states"] = [r["state"] for r in server.db.all("SELECT state FROM user ORDER BY state")]
            seen["event"] = read_event(server, known["event"])
        finally:
            signal.raise_signal(signal.SIGTERM)

    await serve(settings, look, Telegram("demo", settings.telegram_api, telegram.as_transport()))
    assert seen["states"] == ["active", "active", "blocked", "waiting", "waiting"]
    assert [p.name for p in seen["event"].present] == ["Anna", "Denys", "Vadym"]
    assert isinstance(seen["event"].purchases["cabin"], Purchase)
