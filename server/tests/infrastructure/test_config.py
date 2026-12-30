import re

import pytest
from pydantic import ValidationError

from finora_server.infrastructure.config import Settings
from helpers import KEY, KEY_TEXT, SERVER


def test_secrets_come_from_files(tmp_path, monkeypatch):
    (tmp_path / "finora_server_key").write_text(KEY_TEXT + "\n")
    (tmp_path / "finora_admin_password").write_text("a long password\n")
    monkeypatch.setenv("FINORA_SECRETS_DIR", str(tmp_path))
    monkeypatch.setenv("FINORA_TRUSTED_PROXIES", "10.0.0.0/8, 172.16.0.0/12")
    settings = Settings.load()
    assert settings.key == KEY
    assert len(settings.trusted_proxies) == 2
    assert KEY_TEXT not in repr(settings)
    assert "a long password" not in repr(settings)


@pytest.mark.parametrize(
    ("values", "says"),
    [
        ({"server_key": " "}, "Field required"),
        ({"server_key": "short"}, "32 random bytes"),
        ({"public_url": "http://finora.example.com"}, "https://"),
        ({"public_url": "https://finora.example.com/path"}, "without a path"),
        ({"admin_password": "short"}, "12 characters"),
    ],
)
def test_a_mistake_says_what_to_do(values, says):
    with pytest.raises(ValidationError, match=says) as error:
        Settings(**({"server_key": KEY_TEXT} | values))
    assert "short" not in str(error.value)


def test_only_known_push_services_are_asked(tmp_path):
    settings = Settings(server_key=KEY_TEXT, push_hosts="fcm.googleapis.com, push.example.com")
    assert settings.push_hosts == ["fcm.googleapis.com", "push.example.com"]
    assert "fcm.googleapis.com" in Settings(server_key=KEY_TEXT, push_hosts=" ").push_hosts
    assert Settings(server_key=KEY_TEXT, data_dir=tmp_path).database_path == tmp_path / "finora.db"


def test_the_size_has_what_is_not_in_the_main_file_yet(tmp_path):
    settings = Settings(server_key=KEY_TEXT, data_dir=tmp_path)
    assert settings.records_size() == 0
    (tmp_path / "finora.db").write_bytes(b"x" * 4096)
    (tmp_path / "finora.db-wal").write_bytes(b"x" * 1000)
    assert settings.records_size() == 5096


def test_every_setting_is_explained():
    text = (SERVER / "docs" / "settings.md").read_text(encoding="utf-8")
    explained = {name.removeprefix("FINORA_").lower() for name in re.findall(r"`(FINORA_\w+)`", text)}
    assert set(Settings.model_fields) == explained - {"local_port", "local_admin_port"}
