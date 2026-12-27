"""Writes a migration from what differs between the tables in `records.py` and the migrations so far.

    uv run demo/make_migration.py "guests have a colour"

Read and correct what comes out: it can't know what the old rows should get. See `migrations/__init__.py` for the rule to keep.
"""

import asyncio
import sys
import tempfile
from pathlib import Path

from alembic import command
from alembic.script import ScriptDirectory
from sqlalchemy import Connection

from finora_server.database import Database
from finora_server.migrations.upgrade import alembic_config


def write(connection: Connection, message: str) -> None:
    config = alembic_config(connection)
    number = len(list(ScriptDirectory.from_config(config).walk_revisions())) + 1
    command.revision(config, message, autogenerate=True, rev_id=f"{number:04}")


async def main(message: str) -> None:
    with tempfile.TemporaryDirectory(ignore_cleanup_errors=True) as folder:
        database = await Database.open(Path(folder) / "empty.db")
        async with database.begin() as connection:
            await connection.run_sync(write, message)
        await database.close()


if __name__ == "__main__":
    asyncio.run(main(sys.argv[1]))
