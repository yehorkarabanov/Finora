import re
from pathlib import Path

import pytest
from pydantic import ValidationError

from finora_server import crypto
from finora_server.config import Settings

KEY = crypto.to_text(b"k" * 32)


def test_secrets_come_from_files(tmp_path, monkeypatch):
    (tmp_path / "finora_server_key").write_text(KEY + "\n")
    (tmp_path / "finora_admin_password").write_text("a long password\n")
    monkeypatch.setenv("FINORA_SECRETS_DIR", str(tmp_path))
    monkeypatch.setenv("FINORA_TRUSTED_PROXIES", "10.0.0.0/8, 172.16.0.0/12")
    settings = Settings.load()
    assert settings.key == b"k" * 32
    assert len(settings.trusted_proxies) == 2
    assert KEY not in repr(settings)
    assert "a long password" not in repr(settings)


@pytest.mark.parametrize(
    ("values", "says"),
    [
        ({"server_key": " "}, "Field required"),
        ({"server_key": "short"}, "32 random bytes"),
        ({"public_url": "http://finora.example.com"}, "https://"),
        ({"public_url": "https://finora.example.com/path"}, "without a path"),
        ({"storage": "s3"}, "FINORA_S3_BUCKET"),
        ({"admin_password": "short"}, "12 characters"),
        ({"database_url": "mysql://anna:hidden-word@db.example.com/finora"}, "postgresql://user"),
        ({"database_url": "postgresql://anna:hidden-word@db.example.com/"}, "postgresql://user"),
        ({"database_url": "postgresql://anna:hidden-word@db.example.com/f?sslmode=prefer"}, "sslmode=require"),
        ({"database_url": "postgresql://anna:hidden-word@10.0.0.7/finora?sslmode=disable"}, "sslmode=require"),
    ],
)
def test_a_mistake_says_what_to_do(values, says):
    with pytest.raises(ValidationError, match=says) as error:
        Settings(**({"server_key": KEY} | values))
    assert "hidden-word" not in str(error.value)


@pytest.mark.parametrize(
    ("given", "opened"),
    [
        ("postgresql://a:b@db.example.com/finora", "postgresql+psycopg://a:b@db.example.com/finora?sslmode=require"),
        ("postgres://a:b@db.example.com:6543/finora", "postgresql+psycopg://a:b@db.example.com:6543/finora?sslmode=require"),
        (
            "postgresql://a:b@db.example.com/f?sslmode=verify-full",
            "postgresql+psycopg://a:b@db.example.com/f?sslmode=verify-full&sslrootcert=system",
        ),
        ("postgresql://a:b@postgres/finora", "postgresql+psycopg://a:b@postgres/finora"),
        ("postgresql://a:b@localhost:5432/finora", "postgresql+psycopg://a:b@localhost:5432/finora"),
    ],
)
def test_a_provided_database_is_reached_only_encrypted(given, opened):
    settings = Settings(server_key=KEY, database_url=given)
    assert settings.database is not None
    assert settings.database.render_as_string(hide_password=False) == opened
    assert "a:b@" not in repr(settings)


def test_without_a_provided_database_there_is_a_file(tmp_path):
    for nothing in (None, "", " "):
        assert Settings(server_key=KEY, data_dir=tmp_path, database_url=nothing).where == tmp_path / "state.db"


def test_every_setting_is_explained():
    text = (Path(__file__).parent.parent / "docs" / "settings.md").read_text(encoding="utf-8")
    explained = {name.removeprefix("FINORA_").lower() for name in re.findall(r"`(FINORA_\w+)`", text)}
    assert set(Settings.model_fields) == explained - {"local_port", "local_admin_port"}
