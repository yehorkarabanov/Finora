import asyncio
import contextlib
import sqlite3
import subprocess
import sys
from pathlib import Path

import pytest
from alembic.autogenerate import compare_metadata
from alembic.runtime.migration import MigrationContext
from alembic.script import ScriptDirectory
from sqlalchemy import select, text

from finora_server.domains import tables as tables  # noqa: PLC0414 - all of them, for [Base]
from finora_server.domains.accounts.models import User
from finora_server.domains.inbox.models import InboxItem
from finora_server.infrastructure.database import migrations
from finora_server.infrastructure.database.base import Base, Meta
from finora_server.infrastructure.database.engine import REVISION, Database, DatabaseAwayError, NewerDatabaseError


@pytest.fixture
def path(tmp_path):
    return tmp_path / "finora.db"


@pytest.fixture
async def database(path):
    opened = await Database.open(path)
    yield opened
    await opened.close()


def person(name):
    return User(id=name, name=b"x", state="active", secret=name.encode(), identity_key=b"x", created_at=1, seen_at=1)


def item(name, user_id):
    return InboxItem(id=name, user_id=user_id, kind="message", body=b"x", created_at=1)


async def test_a_failed_block_changes_nothing(database):
    with contextlib.suppress(ZeroDivisionError):
        async with database.tx() as db:
            db.add(person("anna"))
            await db.flush()
            raise ZeroDivisionError
    async with database.read() as db:
        assert (await db.scalars(select(User))).all() == []


async def test_the_tables_are_what_the_code_expects(database):
    async with database.begin() as connection:
        found = await connection.run_sync(lambda c: compare_metadata(MigrationContext.configure(c), Base.metadata))
    assert found == []


async def test_alembic_is_loaded_only_when_the_tables_are_not_up_to_date(path):
    """It would take a tenth of the server's memory for nothing."""
    assert ScriptDirectory(Path(migrations.__file__).parent).get_heads() == [REVISION]
    await (await Database.open(path)).close()
    code = """
import asyncio, sys
from pathlib import Path
from finora_server.infrastructure.database.engine import Database
async def main():
    await (await Database.open(Path(sys.argv[1]))).close()
asyncio.run(main())
print("alembic" in sys.modules)
"""
    ran = await asyncio.to_thread(
        subprocess.run, [sys.executable, "-c", code, str(path)], capture_output=True, text=True, check=True
    )
    assert ran.stdout.strip() == "False"


async def test_records_of_a_newer_server_are_opened_only_when_it_allows_that(path):
    newer = await Database.open(path)
    async with newer.tx() as db:
        await db.execute(text("UPDATE alembic_version SET version_num = '9999'"))
        await db.merge(Meta(key="oldest_reader", value="9998"))
    with pytest.raises(NewerDatabaseError, match="Update this one"):
        await Database.open(path)
    async with newer.tx() as db:
        await db.merge(Meta(key="oldest_reader", value="0001"))
        db.add(person("anna"))
    await newer.close()
    # An update that was taken back: the version before goes on with what the newer one left.
    older = await Database.open(path)
    async with older.read() as db:
        assert await db.get(User, "anna") is not None
    await older.close()


async def test_what_a_transaction_checks_stays_true_until_it_ends(database):
    """Twenty at once, and every one of them counts what the one before has written."""

    async def add_one():
        async with database.tx() as db:
            count = await db.get(Meta, "count")
            number = int(count.value) if count else 0
            await asyncio.sleep(0)
            await db.merge(Meta(key="count", value=str(number + 1)))

    await asyncio.gather(*(add_one() for _ in range(20)))
    async with database.read() as db:
        assert (await db.get(Meta, "count")).value == "20"


async def test_a_command_beside_the_server_sees_and_changes_the_same(path, database):
    """Two processes in fact, and each has the file for itself only as long as a change takes."""
    beside = await Database.open(path)
    async with beside.tx() as db:
        db.add(person("anna"))
    async with database.tx() as db:
        db.add(item("one", "anna"))
    async with beside.read() as db:
        assert (await db.scalars(select(InboxItem.id))).all() == ["one"]
    await beside.close()


async def test_a_file_that_somebody_holds_is_a_problem_with_a_name(path, database):
    async with database.read() as db:
        await db.execute(text("PRAGMA busy_timeout = 0"))
    with contextlib.closing(sqlite3.connect(path, isolation_level=None)) as other:
        other.execute("BEGIN IMMEDIATE")
        with pytest.raises(DatabaseAwayError):
            async with database.tx() as db:
                db.add(person("anna"))
        other.execute("ROLLBACK")
    async with database.tx() as db:
        db.add(person("anna"))


async def test_everything_goes_with_its_user(database):
    async with database.tx() as db:
        db.add_all([person("anna"), person("denys")])
        await db.flush()
        db.add_all([item("one", "anna"), item("two", "denys")])
    async with database.tx() as db:
        await db.delete(await db.get(User, "anna"))
    async with database.read() as db:
        assert (await db.scalars(select(InboxItem.user_id))).all() == ["denys"]


async def test_a_number_never_comes_twice(database):
    """The phone asks for what is newer than the last one it saw."""

    async def add(name):
        async with database.tx() as db:
            new = item(name, "anna")
            db.add(new)
            await db.flush()
            return new.seq

    async with database.tx() as db:
        db.add(person("anna"))
    await add("one")
    second = await add("two")
    async with database.tx() as db:
        await db.delete(await db.get(InboxItem, second))
    assert await add("three") > second
