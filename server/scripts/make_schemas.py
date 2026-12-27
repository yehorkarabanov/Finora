"""Writes contract/*.schema.json and contract/openapi.json: what the app and the server send each other. A test notices when these are
out of date: `uv run scripts/make_schemas.py`.
"""

import json
from pathlib import Path

from pydantic import SecretStr, TypeAdapter

from finora_server.context import Context
from finora_server.contract.copy import SyncCopy
from finora_server.contract.event import Entry
from finora_server.contract.message import Message
from finora_server.contract.suggestion import Suggestion
from finora_server.infrastructure import crypto
from finora_server.infrastructure.config import Settings
from finora_server.infrastructure.database.engine import Database, sqlite_url
from finora_server.infrastructure.storage import memory_storage
from finora_server.interfaces.app import create_app

CONTRACT = Path(__file__).parent.parent / "contract"


def files() -> dict[str, str]:
    inside = {"sync-copy": SyncCopy, "suggestion": Suggestion, "event-entry": Entry, "friend-message": Message}
    found = {f"{name}.schema.json": TypeAdapter(kind).json_schema() for name, kind in inside.items()}
    settings = Settings(server_key=SecretStr(crypto.to_text(crypto.new_key())))
    # Never opened: only the addresses are asked for.
    api = create_app(Context(settings, Database(sqlite_url(Path("none"))), memory_storage())).openapi()
    # The server's version changes more often than what it says.
    api["info"] = {"title": "Finora server", "version": "1"}
    found["openapi.json"] = api
    return {name: json.dumps(schema, ensure_ascii=False, indent=1) + "\n" for name, schema in found.items()}


if __name__ == "__main__":
    for name, text in files().items():
        (CONTRACT / name).write_text(text, encoding="utf-8", newline="\n")
