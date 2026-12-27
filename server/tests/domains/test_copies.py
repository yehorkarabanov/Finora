import secrets

import pytest
import time_machine

from finora_server.domains.copies.cache import cached, keep
from finora_server.domains.copies.retention import kept_backups
from finora_server.domains.copies.service import forget_uploads
from finora_server.domains.maintenance import housekeeping
from finora_server.infrastructure import crypto
from helpers import DAY, refused
from open_backup import open_backup
from phone import RefusedError


async def test_a_new_phone_gets_everything_back(world):
    old = await world.user("anna")
    made = await old.back_up(b"SQLite format 3 and Anna's money" * 100)
    new = world.phone()
    await new.sign_in("anna", "password of anna")
    assert [b["id"] for b in await new.call("GET", "/v1/backups")] == [made["id"]]
    assert (await new.restore(made["id"])).startswith(b"SQLite format 3 and Anna's")


async def test_nothing_readable_is_stored(world):
    phone = await world.user("anna")
    await phone.publish({"transactions": [{"note": "Restaurant"}]})
    await phone.back_up(b"Restaurant 125.95")
    for stored in await world.ctx.storage.objects(""):
        assert b"Restaurant" not in await world.ctx.storage.get(stored.key)
    for file in world.ctx.settings.data_dir.rglob("*"):
        assert file.is_dir() or b"Restaurant" not in file.read_bytes()


async def test_sending_a_backup_twice_makes_one(world):
    phone = await world.user("anna")
    for _ in range(2):
        await phone.back_up(b"data", backup_id="same-backup")
    assert len(await phone.call("GET", "/v1/backups")) == 1


async def test_only_one_phone_sends_the_sync_copy(world):
    old = await world.user("anna")
    await old.publish({"n": 1})
    new = world.phone("Pixel 10")
    await new.sign_in("anna", "password of anna")
    await refused(new.publish({"n": 2}), "other_device")
    await new.publish({"n": 2}, take_over=True)
    await refused(old.publish({"n": 3}), "other_device")
    info = await old.call("GET", "/v1/sync/info")
    assert info["version"] == 2
    assert not info["from_this_device"]
    assert len(await world.ctx.storage.objects("users/")) == 1


async def test_an_older_version_does_not_replace_a_newer_one(world):
    phone = await world.user("anna")
    await phone.publish({"n": 1})
    phone.version = 0
    phone.call_version = None
    await phone.publish({"n": 2})
    phone.version = 1
    await refused(phone.publish({"n": 3}), "old_version")


async def test_what_is_not_encrypted_or_too_large_is_refused(world):
    phone = await world.user("anna")
    await refused(phone.call("POST", "/v1/backups", params={"id": "backup-1"}, content=b"SQLite format 3" * 10), "not_encrypted")
    await refused(phone.call("POST", "/v1/backups", params={"id": "backup-1"}, content=b"x" * (26 * 1024 * 1024)), "too_large")
    await refused(phone.call("POST", "/v1/sign-in", content=b"x" * (2 * 1024 * 1024)), "too_large")


async def test_an_upload_without_a_length_is_cut_off_too(world):
    phone = await world.user("anna")

    async def endless():
        for _ in range(30):
            yield b"x" * 1024 * 1024

    with pytest.raises(RefusedError) as error:
        await phone.call("POST", "/v1/backups", params={"id": "backup-1"}, content=endless())
    assert error.value.code == "too_large"


async def test_space_is_limited(world):
    world.ctx.settings.max_user_mb = 1
    phone = await world.user("anna")
    await phone.back_up(secrets.token_bytes(700 * 1024))
    await refused(phone.back_up(secrets.token_bytes(700 * 1024)), "no_space")
    space = await phone.call("GET", "/v1/space")
    assert 700 * 1024 < space["used"] < space["limit"] == 1024 * 1024


def test_backups_thin_out_with_age():
    now = 1_800_000_000
    daily = [(f"d{i}", False, now - i * DAY) for i in range(400)]
    by_hand = [(f"h{i}", True, now - i * 1000) for i in range(9)]
    kept = kept_backups(daily + by_hand)
    assert {f"h{i}" for i in range(5)} <= kept
    assert "h5" not in kept
    ages = sorted(int(k[1:]) for k in kept if k[0] == "d")
    assert ages[:7] == [0, 1, 2, 3, 4, 5, 6]
    assert 120 < ages[-1] < 190
    assert len(ages) <= 7 + 4 + 6
    # A phone that was away for months still has all it had.
    assert kept_backups([(f"d{i}", False, now - (200 + i) * DAY) for i in range(3)]) == {"d0", "d1", "d2"}


def test_several_backups_a_day_count_as_one():
    kept = kept_backups([(f"d{i}", False, 1_800_000_000 + i * 60) for i in range(20)])
    assert kept == {"d19"}


async def test_what_was_left_behind_is_swept_up(world):
    # The storage writes down when something came, and has a clock of its own.
    world.time = time_machine.escape_hatch.time.time()
    phone = await world.user("anna")
    await phone.back_up(b"data")
    await world.ctx.storage.put("users/gone/backups/x", b"x")
    await housekeeping(world.ctx)
    world.time += 2 * DAY
    assert await world.ctx.storage.get("users/gone/backups/x")
    await housekeeping(world.ctx)
    assert await world.ctx.storage.get("users/gone/backups/x") is None
    assert len(await world.ctx.storage.objects("users/")) == 2


async def test_one_user_never_reaches_anothers_data(world):
    anna, denys = await world.user("anna"), await world.user("denys")
    made = await anna.back_up(b"Anna's")
    await anna.publish({"n": 1})
    await refused(denys.call("GET", f"/v1/backups/{made['id']}"), "not_found")
    await refused(denys.call("DELETE", f"/v1/backups/{made['id']}"), "not_found")
    await refused(denys.call("GET", "/v1/sync"), "not_found")
    device = (await anna.call("GET", "/v1/devices"))[0]["id"]
    await refused(denys.call("DELETE", f"/v1/devices/{device}"), "not_found")
    assert await anna.restore(made["id"]) == b"Anna's"


async def test_the_newest_backup_stays_when_the_clock_stands_or_goes_back(world):
    anna = await world.user("anna")
    for i in range(6):
        await anna.back_up(b"same second %d" % i)
    world.time -= 40 * DAY
    made = await anna.back_up(b"a machine that forgot the time")
    assert (await anna.call("GET", "/v1/backups"))[0]["id"] == made["id"]
    assert await anna.restore(made["id"]) == b"a machine that forgot the time"


async def test_a_backup_opens_without_the_server(world, tmp_path):
    """With two files from the bucket and the password."""
    anna = await world.user("anna")
    made = await anna.back_up(b"SQLite format 3 and so on")
    (tmp_path / "keyring").write_bytes(await world.ctx.storage.get(f"users/{anna.id}/keyring"))
    backup = tmp_path / made["id"]
    backup.write_bytes(await world.ctx.storage.get(f"users/{anna.id}/backups/{made['id']}"))
    for secret in ("password of anna", anna.code):
        assert open_backup(tmp_path / "keyring", backup, secret) == b"SQLite format 3 and so on"
    with pytest.raises(crypto.UnsealableError):
        open_backup(tmp_path / "keyring", backup, "another password")


async def test_uploads_leave_no_files_behind(world):
    anna = await world.user("anna")
    made = await anna.back_up(b"x" * 100_000)
    await anna.publish({"any": "thing"})
    with pytest.raises(RefusedError, match="not_encrypted"):
        await anna.call("POST", "/v1/backups", params={"id": "abcd1234"}, content=b"in the open")
    incoming = world.ctx.settings.data_dir / "incoming"
    assert not list(incoming.iterdir())
    assert await anna.restore(made["id"]) == b"x" * 100_000

    (incoming / "half").write_bytes(b"of an upload")
    forget_uploads(world.ctx)
    assert not incoming.exists()


def test_the_cache_has_only_the_newest_copy_of_each(tmp_path):
    folder = tmp_path / "cache"
    (tmp_path / "upload").write_bytes(b"from a file" * 10_000)
    keep(folder, "anna", "sync/1", b"the first")
    keep(folder, "denys", "sync/9", b"his")
    assert cached(folder, "anna", "sync/1") == b"the first"
    keep(folder, "anna", "sync/2", tmp_path / "upload")
    assert cached(folder, "anna", "sync/2") == b"from a file" * 10_000
    assert cached(folder, "anna", "sync/1") is None
    assert cached(folder, "denys", "sync/9") == b"his"
    assert cached(folder, "olena", "sync/3") is None


def test_a_broken_cache_only_makes_it_slower(tmp_path):
    (tmp_path / "file").write_text("where the folder should be")
    keep(tmp_path / "file", "anna", "sync/1", b"x")
    assert cached(tmp_path / "file", "anna", "sync/1") is None
    broken = tmp_path / "broken"
    broken.mkdir()
    (broken / "cache.db").write_bytes(b"not a database at all" * 100)
    keep(broken, "anna", "sync/1", b"x")
    assert cached(broken, "anna", "sync/1") is None
