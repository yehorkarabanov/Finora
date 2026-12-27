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
        ({"server_key": ""}, "finora-server init"),
        ({"server_key": "short"}, "finora-server init"),
        ({"public_url": "http://finora.example.com"}, "https://"),
        ({"public_url": "https://finora.example.com/path"}, "without a path"),
        ({"storage": "s3"}, "FINORA_S3_BUCKET"),
        ({"admin_password": "short"}, "12 characters"),
    ],
)
def test_a_mistake_says_what_to_do(values, says):
    with pytest.raises(ValidationError, match=says):
        Settings(**({"server_key": KEY} | values))


def test_every_setting_is_explained():
    text = (Path(__file__).parent.parent / "docs" / "settings.md").read_text(encoding="utf-8")
    explained = {name.removeprefix("FINORA_").lower() for name in re.findall(r"`(FINORA_\w+)`", text)}
    assert set(Settings.model_fields) == explained - {"local_port", "local_admin_port"}
