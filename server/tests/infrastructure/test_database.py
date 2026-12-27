"""The records themselves, on SQLite and on PostgreSQL."""

import asyncio
import contextlib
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
from finora_server.infrastructure.config import Settings
from finora_server.infrastructure.database import migrations
from finora_server.infrastructure.database.base import Base, Meta
from finora_server.infrastructure.database.engine import (
    REVISION,
    Database,
    NewerDatabaseError,
    SupersededError,
    get_meta,
    set_meta,
    sqlite_url,
)
from helpers import KEY_TEXT


@pytest.fixture(params=["sqlite", "postgres"])
def where(request, tmp_path):
    if request.param == "sqlite":
        return tmp_path / "state.db"
    return Settings(server_key=KEY_TEXT, database_url=request.getfixturevalue("empty_postgres")).database


@pytest.fixture
async def database(where):
    opened = await Database.open(where)
    yield opened
    await opened.close()


async def test_a_failed_block_changes_nothing_and_quiet_changes_are_not_counted(database):
    with contextlib.suppress(ZeroDivisionError):
        async with database.tx() as db:
            await set_meta(db, "test", "1")
            raise ZeroDivisionError
    assert await database.meta("test") is None
    seq = await database.seq()
    async with database.tx(quiet=True) as db:
        await set_meta(db, "test", "1")
    async with database.tx() as db:
        assert await get_meta(db, "test") == "1"
    assert await database.seq() == seq
    async with database.tx() as db:
        await set_meta(db, "test", "2")
    assert await database.seq() == seq + 1


async def test_the_tables_are_what_the_code_expects(database):
    def differences(connection):
        if not database.is_sqlite:
            connection.execute(text("SET search_path TO finora"))
            connection.dialect.default_schema_name = "finora"
        return compare_metadata(MigrationContext.configure(connection), Base.metadata)

    async with database._engine.connect() as connection:
        assert await connection.run_sync(differences) == []


async def test_alembic_is_loaded_only_when_the_tables_are_not_up_to_date(where):
    """It would take a tenth of the server's memory for nothing."""
    assert ScriptDirectory(Path(migrations.__file__).parent).get_heads() == [REVISION]
    await (await Database.open(where)).close()
    code = """
import asyncio, sys
from sqlalchemy import make_url
from finora_server.infrastructure.database.engine import Database, new_loop
async def main():
    await (await Database.open(make_url(sys.stdin.read()))).close()
asyncio.run(main(), loop_factory=new_loop)
print("alembic" in sys.modules)
"""
    url = (sqlite_url(where) if isinstance(where, Path) else where).render_as_string(hide_password=False)
    ran = await asyncio.to_thread(
        subprocess.run, [sys.executable, "-c", code], input=url, capture_output=True, text=True, check=True
    )
    assert ran.stdout.strip() == "False"


async def test_records_of_a_newer_server_are_opened_only_when_it_allows_that(where):
    newer = await Database.open(where)
    stamp = "UPDATE alembic_version SET version_num = '9999'"
    if not newer.is_sqlite:
        stamp = "UPDATE finora.alembic_version SET version_num = '9999'"
    async with newer.tx() as db:
        await db.execute(text(stamp))
        await set_meta(db, "oldest_reader", "9998")
    with pytest.raises(NewerDatabaseError, match="Update this one"):
        await Database.open(where)
    async with newer.tx() as db:
        await set_meta(db, "oldest_reader", "0001")
    await newer.close()
    # An update that was taken back: the version before goes on with what the newer one left.
    older = await Database.open(where)
    assert await older.meta("oldest_reader") == "0001"
    await older.close()


async def test_a_server_that_was_replaced_can_not_write_any_more(where):
    first, second = await Database.open(where), await Database.open(where)
    first.instance = "first"
    async with second.tx() as db:
        await set_meta(db, "instance", "second")
    second.instance = "second"
    with pytest.raises(SupersededError):
        async with first.tx() as db:
            await set_meta(db, "test", "from the old one")
    assert await second.meta("test") is None
    await first.close()
    await second.close()


async def test_what_a_transaction_checks_stays_true_until_it_ends(database):
    """Twenty at once, and every one of them counts what the one before has written."""

    async def add_one():
        async with database.tx() as db:
            number = int(await get_meta(db, "count") or 0)
            await asyncio.sleep(0)
            await set_meta(db, "count", str(number + 1))

    await asyncio.gather(*(add_one() for _ in range(20)))
    assert await database.meta("count") == "20"


async def test_everything_goes_with_its_user(database):
    def person(name):
        fields = dict.fromkeys(("login", "name", "login_secret", "recovery_secret", "identity_key"), b"x")
        texts = {"state": "active", "kdf": "{}", "keyring": "{}", "sync_key_id": "k", "created_at": 1}
        return User(id=name, login_mark=name.encode(), **fields, **texts)

    async with database.tx() as db:
        db.add_all([person("anna"), person("denys")])
        await db.flush()
        for number, who in enumerate(("anna", "denys")):
            db.add(InboxItem(id=f"item-{number}", user_id=who, kind="message", from_name=b"x", body=b"x", created_at=1))
    async with database.tx() as db:
        await db.delete(await db.get(User, "anna"))
    async with database.read() as db:
        assert (await db.scalars(select(InboxItem.user_id))).all() == ["denys"]


async def test_a_number_never_comes_twice(database, tmp_path):
    """The phone asks for what is newer than the last one it saw. That has to work after a move to another database, too."""
    async with database.tx() as db:
        fields = dict.fromkeys(("login", "name", "login_secret", "recovery_secret", "identity_key"), b"x")
        db.add(User(id="anna", login_mark=b"a", state="active", kdf="", keyring="", sync_key_id="", created_at=1, **fields))

    async def add(to, name):
        async with to.tx() as db:
            item = InboxItem(id=name, user_id="anna", kind="message", from_name=b"x", body=b"x", created_at=1)
            db.add(item)
            await db.flush()
            return item.seq

    await add(database, "one")
    second = await add(database, "two")
    async with database.tx() as db:
        await db.delete(await db.get(InboxItem, second))
    assert await add(database, "three") > second
    copy = tmp_path / "copy.db"
    copy.write_bytes(await database.snapshot(tmp_path))
    moved = await Database.open(copy)
    assert await add(moved, "four") > second
    async with moved.read() as db:
        assert len((await db.scalars(select(Meta))).all()) > 2
    await moved.close()
