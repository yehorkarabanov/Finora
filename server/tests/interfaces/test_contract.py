import json

from make_schemas import CONTRACT, files


def test_the_schemas_say_what_the_server_does():
    for name, text in files().items():
        assert (CONTRACT / name).read_text(encoding="utf-8") == text, f"{name} is out of date: uv run scripts/make_schemas.py"


def test_the_phone_uses_only_addresses_that_exist():
    paths = json.loads(files()["openapi.json"])["paths"]
    used = {"/v1/people", "/v1/me/token", "/v1/me/push", "/v1/inbox/close", "/v1/ai-key", "/v1/extract", "/v1/friends/accept"}
    assert used <= set(paths)
