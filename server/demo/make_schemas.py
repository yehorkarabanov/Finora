"""Writes contract/*.schema.json and contract/openapi.json: what the app and the server send each other. A test notices when these are
out of date: `uv run demo/make_schemas.py`."""

import json
import secrets
from pathlib import Path

from pydantic import TypeAdapter

from finora_server import crypto
from finora_server.app import create_app
from finora_server.config import Settings
from finora_server.contract.copy import SyncCopy
from finora_server.contract.event import Entry
from finora_server.contract.message import Message
from finora_server.contract.suggestion import Suggestion
from finora_server.database import Database
from finora_server.server import Server
from finora_server.storage import memory_storage

CONTRACT = Path(__file__).parent.parent / "contract"


def files() -> dict[str, str]:
    inside = {"sync-copy": SyncCopy, "suggestion": Suggestion, "event-entry": Entry, "friend-message": Message}
    found = {f"{name}.schema.json": TypeAdapter(kind).json_schema() for name, kind in inside.items()}
    settings = Settings(server_key=crypto.to_text(secrets.token_bytes(32)))  # pyright: ignore[reportArgumentType]
    database = Database(":memory:")
    api = create_app(Server(settings, database, memory_storage())).openapi()
    database.close()
    # The server's version changes more often than what it says.
    api["info"] = {"title": "Finora server", "version": "1"}
    found["openapi.json"] = api
    return {name: json.dumps(schema, ensure_ascii=False, indent=1) + "\n" for name, schema in found.items()}


if __name__ == "__main__":
    for name, text in files().items():
        (CONTRACT / name).write_text(text, encoding="utf-8", newline="\n")
