import pytest

from finora_server import crypto
from finora_server.app import housekeeping
from finora_server.copies import kept_backups
from phone import Refused
from test_accounts import refused

DAY = 86400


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
    for stored in await world.server.storage.list(""):
        assert b"Restaurant" not in await world.server.storage.get(stored.key)
    for file in world.server.settings.data_dir.rglob("*"):
        assert file.is_dir() or b"Restaurant" not in file.read_bytes()


async def test_a_backup_and_the_password_are_enough_without_the_server(world):
    import gzip
    import json

    from finora_server import crypto

    phone = await world.user("anna")
    made = await phone.back_up(b"everything")
    stored = {o.key.split("/", 2)[2]: await world.server.storage.get(o.key) for o in await world.server.storage.list("users/")}
    ring = json.loads(stored["keyring"])
    kdf = crypto.Kdf(crypto.from_text(ring["kdf"].pop("salt")), **ring["kdf"])
    slots = {k: crypto.from_text(v) for k, v in ring["keyring"].items()}
    account = crypto.unseal(crypto.password_keys("password of anna", kdf).wrap, slots["password"], "keyring/password")
    backup_key = crypto.from_text(json.loads(crypto.unseal(account, slots["keys"], "keyring/keys"))["backup"])
    sealed = stored[f"backups/{made['id']}"]
    assert gzip.decompress(crypto.unseal(backup_key, sealed, f"backup/{made['id']}")) == b"everything"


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
    assert len(await world.server.storage.list("users/")) == 1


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

    with pytest.raises(Refused) as error:
        await phone.call("POST", "/v1/backups", params={"id": "backup-1"}, content=endless())
    assert error.value.code == "too_large"


async def test_space_is_limited(world):
    import secrets

    world.server.settings.max_user_mb = 1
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
    from datetime import UTC, datetime, timedelta

    world.time = datetime.now(UTC).timestamp()
    phone = await world.user("anna")
    await phone.back_up(b"data")
    await world.server.storage.put("users/gone/backups/x", b"x")
    await housekeeping(world.server)
    world.time = (datetime.now(UTC) + timedelta(days=2)).timestamp()
    assert await world.server.storage.get("users/gone/backups/x")
    await housekeeping(world.server)
    assert await world.server.storage.get("users/gone/backups/x") is None
    assert len(await world.server.storage.list("users/")) == 2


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
    world.time -= 40 * 86400
    world.server.limits._full_at.clear()  # Outside the tests they count with a clock that never goes back.
    made = await anna.back_up(b"a machine that forgot the time")
    assert (await anna.call("GET", "/v1/backups"))[0]["id"] == made["id"]
    assert await anna.restore(made["id"]) == b"a machine that forgot the time"


async def test_a_backup_opens_without_the_server(world, tmp_path):
    """With two files from the bucket and the password."""
    from open_backup import open_backup

    anna = await world.user("anna")
    made = await anna.back_up(b"SQLite format 3 and so on")
    (tmp_path / "keyring").write_bytes(await world.server.storage.get(f"users/{anna.id}/keyring"))
    backup = tmp_path / made["id"]
    backup.write_bytes(await world.server.storage.get(f"users/{anna.id}/backups/{made['id']}"))
    for secret in ("password of anna", anna.code):
        assert open_backup(tmp_path / "keyring", backup, secret) == b"SQLite format 3 and so on"
    with pytest.raises(crypto.Unsealable):
        open_backup(tmp_path / "keyring", backup, "another password")
