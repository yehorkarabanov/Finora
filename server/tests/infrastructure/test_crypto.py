import json

import pytest

from finora_server.infrastructure import crypto
from helpers import CONTRACT


def test_only_the_same_key_and_context_open_it():
    key = crypto.new_key()
    sealed = crypto.seal(key, b"125.95", "extract/anna")
    assert crypto.unseal(key, sealed, "extract/anna") == b"125.95"
    with pytest.raises(crypto.UnsealableError):
        crypto.unseal(crypto.new_key(), sealed, "extract/anna")
    with pytest.raises(crypto.UnsealableError):
        crypto.unseal(key, sealed, "extract/denys")


@pytest.mark.parametrize("position", [0, 4, 18, -1])
def test_a_changed_byte_is_noticed(position):
    key = crypto.new_key()
    sealed = bytearray(crypto.seal(key, b"125.95", "extract"))
    sealed[position] ^= 1
    with pytest.raises(crypto.UnsealableError):
        crypto.unseal(key, bytes(sealed), "extract")


@pytest.mark.parametrize("data", [b"", b"FNR1", b"FNR1" + b"x" * 40, b"SQLite format 3\0" + b"x" * 100])
def test_what_is_not_encrypted_is_refused(data):
    with pytest.raises(crypto.UnsealableError):
        crypto.unseal(crypto.new_key(), data, "extract")


def test_the_same_data_never_looks_the_same():
    key = crypto.new_key()
    assert crypto.seal(key, b"x", "extract") != crypto.seal(key, b"x", "extract")


@pytest.mark.parametrize("text", ["a", "ab=", "a b", "ab+/", "ab\n", "ä"])
def test_only_clean_base64url_is_read(text):
    with pytest.raises(ValueError, match="base64url"):
        crypto.from_text(text)


def test_the_vectors_for_the_phone_still_hold():
    """A change here, and phones and the server don't understand each other any more."""
    vectors = json.loads((CONTRACT / "crypto-vectors.json").read_text(encoding="utf-8"))
    for case in vectors["derive"]:
        assert crypto.derive(bytes.fromhex(case["secret"]), case["context"]).hex() == case["result"]
    for case in vectors["seal"]:
        opened = crypto.unseal(bytes.fromhex(case["key"]), bytes.fromhex(case["sealed"]), case["context"])
        assert opened.decode() == case["plain"]
