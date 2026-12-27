import asyncio
import contextlib

import pytest

from finora_server.database import MIGRATIONS, Database, NewerDatabase
from finora_server.mirror import DAILY, Mirror, StartRefused
from finora_server.storage import StorageError, memory_storage

KEY = b"k" * 32
DAY = 24 * 3600


class Unreliable:
    """A storage that can go away."""

    def __init__(self):
        self.inner, self.away = memory_storage(), False

    def __getattr__(self, name):
        if self.away and name in ("put", "get", "delete", "list"):

            async def fail(*_):
                raise StorageError("away")

            return fail
        return getattr(self.inner, name)


def write(db, value):
    with db.tx():
        db.set_meta("test", value)


async def test_an_empty_machine_gets_everything_back(tmp_path, storage):
    mirror = Mirror(tmp_path / "a" / "state.db", storage, KEY)
    write(await mirror.start(), "Anna")
    assert await mirror.save()
    mirror.db.close()

    moved = Mirror(tmp_path / "b" / "state.db", storage, KEY)
    db = await moved.start()
    assert db.meta("test") == "Anna"
    assert b"Anna" not in await storage.get("state/current")


async def test_the_machine_keeps_what_it_could_not_upload(tmp_path):
    storage = memory_storage()
    first = Mirror(tmp_path / "state.db", storage, KEY)
    write(await first.start(), "saved")
    await first.save()
    write(first.db, "crashed before the upload")
    first.db.close()
    second = Mirror(tmp_path / "state.db", storage, KEY)
    assert (await second.start()).meta("test") == "crashed before the upload"


async def test_the_server_started_last_wins_and_the_older_one_stops(tmp_path):
    storage = memory_storage()
    old = Mirror(tmp_path / "old" / "state.db", storage, KEY)
    write(await old.start(), "both know")
    await old.save()
    new = Mirror(tmp_path / "new" / "state.db", storage, KEY)
    write(await new.start(), "new")
    await new.save()

    for i in range(20):
        write(old.db, f"old {i}")
    assert not await old.save()
    assert old.status.superseded
    old.db.close()
    new.db.close()

    # Even though the old machine counted more changes, it continues with the new one's records.
    back = Mirror(tmp_path / "old" / "state.db", storage, KEY)
    assert (await back.start()).meta("test") == "new"
    assert Database(tmp_path / "old" / "replaced.db").meta("test") == "old 19"


async def test_the_wrong_key_changes_nothing(tmp_path):
    storage = memory_storage()
    await Mirror(tmp_path / "a" / "state.db", storage, KEY).start()
    before = await storage.get("state/current")
    with pytest.raises(StartRefused, match="FINORA_SERVER_KEY"):
        await Mirror(tmp_path / "b" / "state.db", storage, b"x" * 32).start()
    assert await storage.get("state/current") == before


async def test_a_replaced_key_opens_the_old_records_and_locks_them_again(tmp_path):
    storage = memory_storage()
    first = Mirror(tmp_path / "a" / "state.db", storage, KEY)
    write(await first.start(), "Anna")
    await first.save()
    await Mirror(tmp_path / "b" / "state.db", storage, b"n" * 32, previous_key=KEY).start()
    third = Mirror(tmp_path / "c" / "state.db", storage, b"n" * 32)
    assert (await third.start()).meta("test") == "Anna"


async def test_another_servers_storage_is_refused(tmp_path):
    ours, theirs = memory_storage(), memory_storage()
    mirror = Mirror(tmp_path / "a" / "state.db", ours, KEY)
    (await mirror.start()).close()
    await Mirror(tmp_path / "b" / "state.db", theirs, KEY).start()
    before = await theirs.get("state/current")
    with pytest.raises(StartRefused, match="another Finora server"):
        await Mirror(tmp_path / "a" / "state.db", theirs, KEY).start()
    assert await theirs.get("state/current") == before


async def test_a_first_start_without_the_storage_is_refused(tmp_path):
    storage = Unreliable()
    storage.away = True
    with pytest.raises(StartRefused, match="can't be reached"):
        await Mirror(tmp_path / "state.db", storage, KEY).start()
    assert not (tmp_path / "state.db").exists()


async def test_the_storage_may_go_away_and_come_back(tmp_path):
    storage = Unreliable()
    first = Mirror(tmp_path / "state.db", storage, KEY)
    (await first.start()).close()
    storage.away = True
    second = Mirror(tmp_path / "state.db", storage, KEY)
    write(await second.start(), "offline")
    assert not await second.save()
    assert second.status.error == "away"
    storage.away = False
    assert await second.save()
    assert second.status.error is None
    assert (await Mirror(tmp_path / "other" / "state.db", storage, KEY).start()).meta("test") == "offline"


async def test_started_without_the_storage_it_does_not_overwrite_a_newer_server(tmp_path):
    storage = Unreliable()
    old = Mirror(tmp_path / "old" / "state.db", storage, KEY)
    (await old.start()).close()
    await Mirror(tmp_path / "new" / "state.db", storage, KEY).start()
    storage.away = True
    again = Mirror(tmp_path / "old" / "state.db", storage, KEY)
    await again.start()
    storage.away = False
    assert not await again.save()
    assert again.status.superseded


async def test_a_week_of_daily_versions_is_kept(tmp_path):
    storage, clock = memory_storage(), [1_800_000_000.0]
    mirror = Mirror(tmp_path / "state.db", storage, KEY, now=lambda: clock[0])
    await mirror.start()
    for day in range(12):
        clock[0] += DAY
        write(mirror.db, day)
        await mirror.save()
        await mirror.save()
    assert len(await storage.list(DAILY)) == 7


async def test_changes_are_uploaded_by_themselves(tmp_path):
    storage = memory_storage()
    mirror = Mirror(tmp_path / "state.db", storage, KEY)
    mirror.QUIET_SECONDS = 0.1
    await mirror.start()
    task = asyncio.create_task(mirror.run())
    before = await storage.get("state/current")
    write(mirror.db, "changed")
    async with asyncio.timeout(5):
        while await storage.get("state/current") == before:  # noqa: ASYNC110 - the storage doesn't tell
            await asyncio.sleep(0.05)
    task.cancel()
    with contextlib.suppress(asyncio.CancelledError):
        await task


def test_a_failed_block_changes_nothing_and_quiet_changes_are_not_counted(tmp_path):
    db = Database(tmp_path / "state.db")
    with contextlib.suppress(ZeroDivisionError), db.tx():
        db.set_meta("test", 1)
        _ = 1 / 0
    assert db.meta("test") is None
    seq = db.seq
    with db.tx(quiet=True):
        db.set_meta("test", 1)
    with db.tx():
        db.one("SELECT 1")
    assert db.seq == seq


def test_records_of_a_newer_server_are_opened_only_when_it_allows_that(tmp_path):
    path = tmp_path / "state.db"
    newer = Database(path)
    newer.run(f"PRAGMA user_version = {len(MIGRATIONS) + 1}")
    with pytest.raises(NewerDatabase, match="Update the server"):
        Database(path)
    newer.set_meta("oldest_reader", len(MIGRATIONS))
    newer.close()
    # An update that was taken back: the version before goes on with what the newer one left.
    older = Database(path)
    assert older.meta("oldest_reader") == len(MIGRATIONS)
    older.close()
