import json
from pathlib import Path

import pytest

from finora_server import crypto

CONTRACT = Path(__file__).parent.parent / "contract"


def test_only_the_same_key_and_context_open_it():
    key = crypto.new_key()
    sealed = crypto.seal(key, b"125.95", "sync/anna")
    assert crypto.unseal(key, sealed, "sync/anna") == b"125.95"
    with pytest.raises(crypto.UnsealableError):
        crypto.unseal(crypto.new_key(), sealed, "sync/anna")
    with pytest.raises(crypto.UnsealableError):
        crypto.unseal(key, sealed, "sync/denys")


@pytest.mark.parametrize("position", [0, 4, 40, -1])
def test_a_changed_byte_is_noticed(position):
    key = crypto.new_key()
    sealed = bytearray(crypto.seal(key, b"125.95", "sync"))
    sealed[position] ^= 1
    with pytest.raises(crypto.UnsealableError):
        crypto.unseal(key, bytes(sealed), "sync")


@pytest.mark.parametrize("data", [b"", b"FNR1", b"FNR1" + b"x" * 40, b"SQLite format 3\0" + b"x" * 100])
def test_what_is_not_encrypted_is_refused(data):
    with pytest.raises(crypto.UnsealableError):
        crypto.unseal(crypto.new_key(), data, "sync")


def test_the_same_data_never_looks_the_same():
    key = crypto.new_key()
    assert crypto.seal(key, b"x", "sync") != crypto.seal(key, b"x", "sync")


def test_the_login_secret_says_nothing_about_the_wrapping_key():
    keys = crypto.password_keys("correct horse battery", crypto.Kdf(b"s" * 16, memory_kib=1024, passes=1))
    assert keys.login != keys.wrap
    assert keys != crypto.password_keys("correct horse batterz", crypto.Kdf(b"s" * 16, memory_kib=1024, passes=1))


@pytest.mark.parametrize("text", ["a", "ab=", "a b", "ab+/", "ab\n", "ä"])
def test_only_clean_base64url_is_read(text):
    with pytest.raises(ValueError, match="base64url"):
        crypto.from_text(text)


def test_the_vectors_for_the_phone_still_hold():
    """A change here breaks every copy that phones have already made."""
    vectors = json.loads((CONTRACT / "crypto-vectors.json").read_text(encoding="utf-8"))
    for case in vectors["derive"]:
        assert crypto.derive(bytes.fromhex(case["secret"]), case["context"]).hex() == case["result"]
    for case in vectors["password"]:
        kdf = crypto.Kdf(bytes.fromhex(case["salt"]), case["memory_kib"], case["passes"], case["lanes"])
        keys = crypto.password_keys(case["password"], kdf)
        assert (keys.login.hex(), keys.wrap.hex()) == (case["login"], case["wrap"])
    for case in vectors["seal"]:
        opened = crypto.unseal(bytes.fromhex(case["key"]), bytes.fromhex(case["sealed"]), case["context"])
        assert opened.decode() == case["plain"]
