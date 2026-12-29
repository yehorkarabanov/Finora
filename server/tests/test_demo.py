import json

from finora_server.domains.assistants.service import key_text
from finora_server.infrastructure import crypto
from helpers import SERVER
from run import CLAUDE_SECRET, PASSWORD


def test_the_guide_has_the_demos_password_and_key():
    """The demo doesn't print them: a program that prints passwords is a bad habit, also when they are made up."""
    guide = (SERVER / "README.md").read_text(encoding="utf-8")
    assert f"password `{PASSWORD}`" in guide
    assert "--mcp-config demo/claude.json" in guide
    finora = json.loads((SERVER / "demo/claude.json").read_text(encoding="utf-8"))["mcpServers"]["finora"]
    key_id = crypto.fingerprint(CLAUDE_SECRET).hex()[:16]
    assert finora["headers"] == {"Authorization": f"Bearer {key_text(key_id, CLAUDE_SECRET)}"}
