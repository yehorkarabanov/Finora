import pytest

from finora_server.infrastructure.config import Settings
from finora_server.infrastructure.storage import StorageError, s3_storage
from helpers import KEY_TEXT


async def test_what_is_put_comes_back(storage):
    await storage.put("users/a/one", b"\x00\xff" * 1000)
    await storage.put("users/a/one", b"new")
    assert await storage.get("users/a/one") == b"new"


async def test_what_is_missing_is_none_and_can_be_deleted(storage):
    assert await storage.get("users/a/none") is None
    await storage.delete("users/a/none")


async def test_listing_has_only_the_prefix(storage):
    for key in ["users/a/1", "users/a/2", "users/b/1"]:
        await storage.put(key, b"xyz")
    await storage.delete("users/a/2")
    found = await storage.objects("users/a/")
    assert [(o.key, o.size) for o in found] == [("users/a/1", 3)]
    assert found[0].changed_at.tzinfo is not None


async def test_a_storage_that_is_away_says_so_without_the_secret():
    away = s3_storage(
        Settings(
            server_key=KEY_TEXT,
            storage="s3",
            s3_endpoint="http://127.0.0.1:1",
            s3_bucket="finora",
            s3_access_key="access",
            s3_secret_key="very-secret",
        )
    )
    with pytest.raises(StorageError) as error:
        await away.put("x", b"x")
    assert "very-secret" not in str(error.value)
