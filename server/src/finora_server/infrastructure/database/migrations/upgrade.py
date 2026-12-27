"""Brings the tables up to date, with Alembic."""

from alembic import command
from alembic.config import Config
from alembic.script import ScriptDirectory
from alembic.util import CommandError
from sqlalchemy import Connection, select

from finora_server.infrastructure.database.base import Meta
from finora_server.infrastructure.database.engine import NewerDatabaseError


def alembic_config(connection: Connection) -> Config:
    config = Config()
    config.set_main_option("script_location", "finora_server.infrastructure.database:migrations")
    config.attributes["connection"] = connection
    return config


def upgrade(connection: Connection, current: str | None) -> None:
    """[current] is the revision the tables have, None when there are none yet."""
    config = alembic_config(connection)
    scripts = ScriptDirectory.from_config(config)
    if current is not None and not _knows(scripts, current):
        # An update was taken back, and this version meets the records of the newer one.
        oldest = connection.scalar(select(Meta.value).where(Meta.key == "oldest_reader"))
        if oldest is not None and _knows(scripts, oldest):
            return
        raise NewerDatabaseError("The records were written by a newer version of the server. Update this one.")
    command.upgrade(config, "head")


def _knows(scripts: ScriptDirectory, revision: str) -> bool:
    try:
        return scripts.get_revision(revision) is not None
    except CommandError:
        return False
