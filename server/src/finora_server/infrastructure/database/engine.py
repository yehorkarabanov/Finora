"""The server's records, through SQLAlchemy: one SQLite file on this machine.

All changes go through [Database.tx], one after another. That is no limit for a server of friends, and it means that what a
transaction has checked stays true until it ends.
"""

import asyncio
from collections.abc import AsyncGenerator
from contextlib import AbstractAsyncContextManager, asynccontextmanager
from pathlib import Path
from typing import Final, Self

from sqlalchemy import URL, Connection, event, inspect, text
from sqlalchemy.engine.interfaces import DBAPIConnection
from sqlalchemy.exc import OperationalError
from sqlalchemy.ext.asyncio import AsyncConnection, AsyncSession, create_async_engine
from sqlalchemy.pool import ConnectionPoolEntry

REVISION: Final = "0001"
"""The newest of the migrations, which the code below expects."""

DatabaseAwayError = OperationalError
"""What a full or broken disk raises, or another process that holds the file for too long."""


class NewerDatabaseError(Exception):
    """The records were written by a newer version of the server."""


class Database:
    def __init__(self, path: Path) -> None:
        self._turn = asyncio.Lock()
        self._engine = create_async_engine(URL.create("sqlite+aiosqlite", database=str(path)), hide_parameters=True)
        event.listen(self._engine.sync_engine, "connect", _set_up)
        event.listen(self._engine.sync_engine, "begin", _begin)
        self._writer = self._engine.execution_options(finora_writes=True)

    @classmethod
    async def open(cls, path: Path) -> Self:
        """Brings the tables up to date first."""
        database = cls(path)
        try:
            async with database.begin() as connection:
                await connection.run_sync(_migrate)
        except BaseException:
            await database.close()
            raise
        return database

    async def close(self) -> None:
        await self._engine.dispose()

    @asynccontextmanager
    async def read(self) -> AsyncGenerator[AsyncSession]:
        """For looking. What was read may have changed by the time something is done with it: whoever decides and writes uses [tx]."""
        async with AsyncSession(self._engine, expire_on_commit=False) as session:
            yield session

    @asynccontextmanager
    async def tx(self) -> AsyncGenerator[AsyncSession]:
        """All of the block's changes or none. Nothing else changes anything meanwhile, so wait for nothing but the database inside."""
        async with self._turn, AsyncSession(self._writer, expire_on_commit=False) as session, session.begin():
            yield session

    def begin(self) -> AbstractAsyncContextManager[AsyncConnection]:
        """For what needs a bare connection, such as a migration."""
        return self._writer.begin()


def _set_up(connection: DBAPIConnection, _: ConnectionPoolEntry) -> None:
    # Python's driver would start transactions by its own rules: [_begin] does it instead.
    connection.isolation_level = None
    cursor = connection.cursor()
    for pragma in (
        "journal_mode = WAL",
        "synchronous = NORMAL",
        "foreign_keys = ON",
        "busy_timeout = 5000",
        "secure_delete = ON",
    ):
        cursor.execute(f"PRAGMA {pragma}")
    cursor.close()


def _begin(connection: Connection) -> None:
    """One that writes takes the file at once: then the command line, another process, can't change what this one has just read."""
    writes = connection.get_execution_options().get("finora_writes")
    connection.exec_driver_sql("BEGIN IMMEDIATE" if writes else "BEGIN")


def _migrate(connection: Connection) -> None:
    current = None
    if inspect(connection).has_table("alembic_version"):
        current = connection.scalar(text("SELECT version_num FROM alembic_version"))
    if current != REVISION:
        # Loaded only now: Alembic takes a tenth of the server's memory, and it is needed once.
        from finora_server.infrastructure.database.migrations.upgrade import upgrade  # noqa: PLC0415

        upgrade(connection, current)
