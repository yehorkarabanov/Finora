"""The server's own records, through SQLAlchemy: in an SQLite file on this machine, or in a PostgreSQL database somebody provides.

All changes go through [Database.tx], one after another. That is no limit for a server of friends, and it means that what a
transaction has checked stays true until it ends. The server that started last owns the records: a transaction of an earlier one is
refused, so two of them can't write into each other's work.
"""

import asyncio
import sqlite3
import sys
from collections.abc import AsyncGenerator
from contextlib import AbstractAsyncContextManager, asynccontextmanager
from pathlib import Path
from typing import Any, Final, Self

from sqlalchemy import URL, Connection, delete, event, func, insert, inspect, select, text
from sqlalchemy.engine.default import DefaultExecutionContext
from sqlalchemy.engine.interfaces import DBAPIConnection, DBAPICursor, ExecutionContext
from sqlalchemy.exc import InterfaceError, OperationalError, SQLAlchemyError
from sqlalchemy.exc import TimeoutError as PoolTimeout
from sqlalchemy.ext.asyncio import AsyncConnection, AsyncSession, create_async_engine
from sqlalchemy.pool import ConnectionPoolEntry

from finora_server.infrastructure.database.base import Base, Meta

REVISION: Final = "0001"
"""The newest of the migrations, which the code below expects."""
SCHEMA = "finora"
"""Of its own in PostgreSQL. Some providers show the usual one, `public`, to the internet, and other programs keep their tables there."""
_ROWS_AT_ONCE = 500


DATABASE_AWAY: Final = (OperationalError, InterfaceError, PoolTimeout)
"""What a database on another machine raises when it can't be reached. It is there again a little later."""


class NewerDatabaseError(Exception):
    """The records were written by a newer version of the server."""


class SupersededError(Exception):
    """Another server has taken over these records."""


class Database:
    def __init__(self, url: URL) -> None:
        self.url = url
        self.is_sqlite = url.get_backend_name() == "sqlite"
        self.instance: str | None = None
        """Set once this process owns the records. Without it, as on the command line, a transaction doesn't ask who does."""
        self._turn = asyncio.Lock()
        self._engine = create_async_engine(url, hide_parameters=True, **_options(url))
        sync = self._engine.sync_engine
        if self.is_sqlite:
            event.listen(sync, "connect", _set_up_sqlite)
            event.listen(sync, "begin", _begin_sqlite)
        event.listen(sync, "after_cursor_execute", _note_change, named=True)
        self._reader = self._engine
        if not self.is_sqlite:
            self._reader = self._engine.execution_options(schema_translate_map={None: SCHEMA})
        self._writer = self._reader.execution_options(finora_writes=True)

    @classmethod
    async def open(cls, where: URL | Path) -> Self:
        """Brings the tables up to date first."""
        database = cls(sqlite_url(where) if isinstance(where, Path) else where)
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
        async with AsyncSession(self._reader, expire_on_commit=False) as session:
            yield session

    @asynccontextmanager
    async def tx(self, *, quiet: bool = False) -> AsyncGenerator[AsyncSession]:
        """All of the block's changes or none. Nothing else changes anything meanwhile, so wait for nothing but the database inside.

        [quiet] is for what may be lost with the machine, such as when a device was last seen: it is saved with the next change.
        """
        async with self._turn, AsyncSession(self._writer, expire_on_commit=False) as session, session.begin():
            # The lock also keeps out another process, such as the command line.
            rows = await session.scalars(
                select(Meta).where(Meta.key.in_(("instance", "seq"))).order_by(Meta.key).with_for_update()
            )
            meta = {row.key: row for row in rows}
            if self.instance is not None and meta["instance"].value != self.instance:
                raise SupersededError
            info = (await session.connection()).info
            info.pop("changed", None)
            yield session
            await session.flush()
            if info.get("changed") and not quiet:
                meta["seq"].value = str(int(meta["seq"].value) + 1)

    def begin(self) -> AbstractAsyncContextManager[AsyncConnection]:
        """A transaction that doesn't ask who owns the records, for when they are only being made."""
        return self._writer.begin()

    def connect(self) -> AsyncConnection:
        """For reading everything as it is at one moment."""
        if self.is_sqlite:
            return self._reader.connect()
        return self._reader.execution_options(isolation_level="REPEATABLE READ").connect()

    async def meta(self, key: str) -> str | None:
        async with self.read() as db:
            return await get_meta(db, key)

    async def seq(self) -> int:
        """Grows with every change, also with one from another process: that is how the mirror knows there is something to upload."""
        return int(await self.meta("seq") or 0)

    async def snapshot(self, folder: Path) -> bytes:
        """Everything as one SQLite file, whatever the records are kept in. [folder] is for a temporary file."""
        if self.is_sqlite:
            return await asyncio.to_thread(_serialize, Path(self.url.database or ""))
        file = folder / "snapshot.db"
        remove_file(file)
        copy = await Database.open(file)
        try:
            await copy_records(self, copy)
        finally:
            await copy.close()
        data = await asyncio.to_thread(_serialize, file)
        remove_file(file)
        return data


async def get_meta(db: AsyncSession, key: str) -> str | None:
    return await db.scalar(select(Meta.value).where(Meta.key == key))


async def set_meta(db: AsyncSession, key: str, value: str) -> None:
    await db.merge(Meta(key=key, value=value))


async def copy_records(source: Database, target: Database) -> None:
    """Everything, into a database that has nothing yet. Also how a server moves from SQLite to PostgreSQL and back."""
    async with source.connect() as old, target.begin() as new:
        await old.run_sync(_check_all_known)
        await new.execute(delete(Meta))
        for table in Base.metadata.sorted_tables:
            rows = await old.stream(select(table))
            async for some in rows.mappings().partitions(_ROWS_AT_ONCE):
                await new.execute(insert(table), [dict(row) for row in some])
        if not target.is_sqlite:
            await _count_on(new)


def _check_all_known(connection: Connection) -> None:
    """The tables are declared by the domains. One that nobody has imported would be left behind without a word."""
    schema = None if connection.dialect.name == "sqlite" else SCHEMA
    there = set(inspect(connection).get_table_names(schema)) - {"alembic_version"}
    if there != set(Base.metadata.tables):
        raise RuntimeError(f"Not all tables are known here: {sorted(there ^ set(Base.metadata.tables))}")


async def _count_on(connection: AsyncConnection) -> None:
    """PostgreSQL doesn't notice that numbers were given from outside."""
    for table in Base.metadata.sorted_tables:
        column = table.autoincrement_column
        if column is not None and table.dialect_options["sqlite"]["autoincrement"]:
            sequence = func.pg_get_serial_sequence(f"{SCHEMA}.{table.name}", column.name)
            following = select(func.coalesce(func.max(column), 0) + 1).scalar_subquery()
            await connection.execute(select(func.setval(sequence, following, False)))  # noqa: FBT003 - SQL has no names


def reason(error: SQLAlchemyError) -> str:
    """In the database's own words: they name the host and the user, never the password."""
    text = str(getattr(error, "orig", None) or type(error).__name__).strip()
    return text.partition("\n")[0]


def new_loop() -> asyncio.AbstractEventLoop:
    """The usual one, except on Windows: its usual one can't wait for PostgreSQL."""
    return asyncio.SelectorEventLoop() if sys.platform == "win32" else asyncio.new_event_loop()


def sqlite_url(path: Path) -> URL:
    return URL.create("sqlite+aiosqlite", database=str(path))


def remove_file(path: Path) -> None:
    """A database file with its journal."""
    for suffix in ("", "-wal", "-shm"):
        path.with_name(path.name + suffix).unlink(missing_ok=True)


def _options(url: URL) -> dict[str, Any]:
    if url.get_backend_name() == "sqlite":
        return {}
    return {
        # Providers put an idle database to sleep and close its connections.
        "pool_pre_ping": True,
        "pool_recycle": 300,
        "pool_size": 5,
        "max_overflow": 5,
        "pool_timeout": 20,
        "connect_args": {
            # Prepared statements get lost in the poolers that providers put in front.
            "prepare_threshold": None,
            "connect_timeout": 15,
            # A connection that silently died must not hold everybody up for the quarter of an hour that TCP waits.
            "keepalives_idle": 30,
            "keepalives_interval": 10,
            "keepalives_count": 3,
            "tcp_user_timeout": 30_000,
        },
    }


def _set_up_sqlite(connection: DBAPIConnection, _: ConnectionPoolEntry) -> None:
    # Python's driver would start transactions by its own rules: [_begin_sqlite] does it instead.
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


def _begin_sqlite(connection: Connection) -> None:
    writes = connection.get_execution_options().get("finora_writes")
    connection.exec_driver_sql("BEGIN IMMEDIATE" if writes else "BEGIN")


def _note_change(*, conn: Connection, cursor: DBAPICursor, context: ExecutionContext | None, **_: object) -> None:
    writes = isinstance(context, DefaultExecutionContext) and (context.isinsert or context.isupdate or context.isdelete)
    if writes and cursor.rowcount != 0:
        conn.info["changed"] = True


def _migrate(connection: Connection) -> None:
    if connection.dialect.name != "sqlite":
        connection.execute(text(f"CREATE SCHEMA IF NOT EXISTS {SCHEMA}"))
        # Two processes that start at once must not both create the tables.
        connection.execute(text("SELECT pg_advisory_xact_lock(7037466)"))
        connection.execute(text(f"SET LOCAL search_path TO {SCHEMA}"))
        connection.dialect.default_schema_name = SCHEMA
    current = None
    if inspect(connection).has_table("alembic_version"):
        current = connection.scalar(text("SELECT version_num FROM alembic_version"))
    if current != REVISION:
        # Loaded only now: Alembic takes a tenth of the server's memory, and it is needed once.
        from finora_server.infrastructure.database.migrations.upgrade import upgrade  # noqa: PLC0415

        upgrade(connection, current)


def _serialize(path: Path) -> bytes:
    """The whole file, whatever is still in the write-ahead log included."""
    source = sqlite3.connect(path)
    copy = sqlite3.connect(":memory:")
    try:
        source.backup(copy)
        return copy.serialize()
    finally:
        copy.close()
        source.close()
