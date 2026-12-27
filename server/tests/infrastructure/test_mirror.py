import pytest

from finora_server.infrastructure.config import Settings
from finora_server.infrastructure.database.engine import Database, SupersededError, set_meta
from finora_server.infrastructure.mirror import CURRENT, DAILY, Mirror, StartRefusedError
from finora_server.infrastructure.storage import StorageError, memory_storage
from helpers import DAY, KEY, KEY_TEXT


class Unreliable:
    """A storage that can go away."""

    def __init__(self):
        self.inner, self.away = memory_storage(), False

    def __getattr__(self, name):
        if self.away and name in ("put", "get", "delete", "objects"):

            async def fail(*_):
                raise StorageError("away")

            return fail
        return getattr(self.inner, name)


@pytest.fixture
async def machine(tmp_path):
    """`machine("a", storage)` is a server on a machine of its own, `machine("a", storage, url)` one with a provided database."""
    opened = []

    async def start(folder, storage, url=None, **more):
        mirror = Mirror(tmp_path / folder / "state.db", storage, more.pop("key", KEY), database_url=url, **more)
        await mirror.start()
        opened.append(mirror)
        return mirror

    yield start
    for mirror in opened:
        await mirror.db.close()


@pytest.fixture
def url(empty_postgres):
    return Settings(server_key=KEY_TEXT, database_url=empty_postgres).database


async def write(mirror, value):
    async with mirror.db.tx() as db:
        await set_meta(db, "test", str(value))


async def read(mirror):
    return await mirror.db.meta("test")


async def test_an_empty_machine_gets_everything_back(machine, storage):
    first = await machine("a", storage)
    await write(first, "Anna")
    assert await first.save()
    await first.db.close()
    assert await read(await machine("b", storage)) == "Anna"
    assert b"Anna" not in await storage.get(CURRENT)


async def test_the_machine_keeps_what_it_could_not_upload(machine):
    storage = memory_storage()
    first = await machine("a", storage)
    await write(first, "saved")
    await first.save()
    await write(first, "crashed before the upload")
    await first.db.close()
    assert await read(await machine("a", storage)) == "crashed before the upload"


async def test_the_server_started_last_wins_and_the_older_one_stops(machine, tmp_path):
    storage = memory_storage()
    old = await machine("old", storage)
    await write(old, "both know")
    await old.save()
    new = await machine("new", storage)
    await write(new, "new")
    await new.save()

    for i in range(20):
        await write(old, f"old {i}")
    assert not await old.save()
    assert old.status.superseded
    await old.db.close()
    await new.db.close()

    # Even though the old machine counted more changes, it continues with the new one's records.
    assert await read(await machine("old", storage)) == "new"
    aside = await Database.open(tmp_path / "old" / "replaced.db")
    assert await aside.meta("test") == "old 19"
    await aside.close()


async def test_the_wrong_key_changes_nothing(machine):
    storage = memory_storage()
    await machine("a", storage)
    before = await storage.get(CURRENT)
    with pytest.raises(StartRefusedError, match="FINORA_SERVER_KEY"):
        await machine("b", storage, key=b"x" * 32)
    assert await storage.get(CURRENT) == before


async def test_a_replaced_key_opens_the_old_records_and_locks_them_again(machine):
    storage = memory_storage()
    first = await machine("a", storage)
    await write(first, "Anna")
    await first.save()
    await machine("b", storage, key=b"n" * 32, previous_key=KEY)
    assert await read(await machine("c", storage, key=b"n" * 32)) == "Anna"


async def test_another_servers_storage_is_refused(machine):
    ours, theirs = memory_storage(), memory_storage()
    await (await machine("a", ours)).db.close()
    await machine("b", theirs)
    before = await theirs.get(CURRENT)
    with pytest.raises(StartRefusedError, match="another Finora server"):
        await machine("a", theirs)
    assert await theirs.get(CURRENT) == before


async def test_a_first_start_without_the_storage_is_refused(machine, tmp_path):
    storage = Unreliable()
    storage.away = True
    with pytest.raises(StartRefusedError, match="can't be reached"):
        await machine("a", storage)
    assert not (tmp_path / "a" / "state.db").exists()


async def test_the_storage_may_go_away_and_come_back(machine):
    storage = Unreliable()
    await (await machine("a", storage)).db.close()
    storage.away = True
    second = await machine("a", storage)
    await write(second, "offline")
    assert not await second.save()
    assert second.status.error == "away"
    storage.away = False
    assert await second.save()
    assert second.status.error is None
    assert await read(await machine("b", storage)) == "offline"


async def test_started_without_the_storage_it_does_not_overwrite_a_newer_server(machine):
    storage = Unreliable()
    await (await machine("old", storage)).db.close()
    await machine("new", storage)
    storage.away = True
    again = await machine("old", storage)
    storage.away = False
    assert not await again.save()
    assert again.status.superseded


async def test_a_week_of_daily_versions_is_kept(machine, clock):
    storage = memory_storage()
    mirror = await machine("a", storage)
    for day in range(12):
        clock.shift(DAY)
        await write(mirror, day)
        await mirror.save()
        await mirror.save()
    assert len(await storage.objects(DAILY)) == 7


async def test_only_changes_are_uploaded(machine):
    storage = memory_storage()
    mirror = await machine("a", storage)
    await mirror.save_changes()
    before = await storage.get(CURRENT)
    await mirror.save_changes()
    assert await storage.get(CURRENT) == before, "encrypted again it would look different"
    await write(mirror, "changed")
    await mirror.save_changes()
    assert await storage.get(CURRENT) != before


async def test_a_replaced_server_notices_it_without_a_change(machine):
    storage = memory_storage()
    old = await machine("old", storage)
    await old.check_owner()
    assert not old.status.superseded
    await machine("new", storage)
    await old.check_owner()
    assert old.status.superseded


# With a provided PostgreSQL database.


async def test_the_records_move_into_a_provided_database_and_back(machine, url, tmp_path):
    storage = memory_storage()
    before = await machine("a", storage)
    await write(before, "from the file")
    await before.db.close()

    # The same machine: its file wasn't uploaded yet, and nothing of it is lost.
    provided = await machine("a", storage, url)
    assert await read(provided) == "from the file"
    assert not provided.db.is_sqlite
    assert not (tmp_path / "a" / "state.db").exists(), "it would only grow old there"
    await write(provided, "from PostgreSQL")
    await provided.save()
    await provided.db.close()

    # Another machine needs only the address of the database.
    other = await machine("b", storage, url)
    assert await read(other) == "from PostgreSQL"
    await write(other, "the last")
    await other.save()
    await other.db.close()

    # Without the address it goes on with the copy in the storage.
    assert await read(await machine("b", storage)) == "the last"


async def test_an_empty_machine_with_a_new_database_starts_from_the_storage(machine, url):
    storage = memory_storage()
    first = await machine("a", storage)
    await write(first, "Anna")
    await first.save()
    await first.db.close()
    assert await read(await machine("b", storage, url)) == "Anna"


async def test_newer_records_in_the_storage_are_not_overwritten_by_the_database(machine, url):
    storage = memory_storage()
    await (await machine("a", storage, url)).db.close()
    alone = await machine("a", storage)
    await write(alone, "without the database")
    await alone.save()
    await alone.db.close()
    before = await storage.get(CURRENT)
    with pytest.raises(StartRefusedError, match="newer records than the database"):
        await machine("a", storage, url)
    assert await storage.get(CURRENT) == before


async def test_the_database_of_another_server_is_refused(machine, url):
    await (await machine("a", memory_storage(), url)).db.close()
    theirs = memory_storage()
    await machine("b", theirs)
    with pytest.raises(StartRefusedError, match="two different Finora servers"):
        await machine("c", theirs, url)


async def test_two_servers_with_one_database(machine, url):
    storage = memory_storage()
    old = await machine("a", storage, url)
    new = await machine("b", storage, url)
    with pytest.raises(SupersededError):
        await write(old, "too late")
    assert not await old.save()
    assert old.status.superseded
    await write(new, "goes on")
    assert await new.save()


async def test_a_database_that_can_not_be_reached(machine, url):
    with pytest.raises(StartRefusedError, match="database can't be opened") as error:
        await machine("a", memory_storage(), url.set(port=1, password="hidden-word"))
    assert "hidden-word" not in str(error.value)
