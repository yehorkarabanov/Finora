import sqlite3
from pathlib import Path

import pytest

from mm2finora import writer
from mm2finora.checks import verify
from mm2finora.source import MmData
from mm2finora.transform import transform
from mm2finora.writer import write_finora_db
from test_transform import CATS, FakeRates, TAGS, acc, tr, tx

REPO = Path(__file__).resolve().parents[3]
NOW = 1_700_000_000_000


def build(tmp_path):
    accounts = (acc("acct-a", "PLN"), acc("acct-b", "PLN", pos=1))
    txs = (
        tx("t1", 1500, "PLN", "Expense", "acct-a", cat="c-prod", tags=("t-Бедронка",)),
        tx("t2", 9000, "PLN", "Income", "acct-a"),
    )
    trs = (tr("x1", "acct-a", "acct-b", 2000, "PLN", 2000, "PLN"),)
    mm = MmData(accounts, CATS, TAGS, txs, trs, {"acct-a": 5500, "acct-b": 2000})
    result = transform(mm, FakeRates())
    out = tmp_path / "out" / "Finora.db"
    write_finora_db(result, REPO, out, now_ms=NOW)
    return mm, result, out


def test_written_db_has_room_identity(tmp_path):
    _, _, out = build(tmp_path)
    con = sqlite3.connect(out)
    assert con.execute("SELECT identity_hash FROM room_master_table WHERE id=42").fetchone()[0] \
        == "ac53589c37c83623dc57104706da2af7"
    assert con.execute("PRAGMA user_version").fetchone()[0] == 4
    assert con.execute("SELECT COUNT(*) FROM currency").fetchone()[0] >= 100
    assert con.execute("SELECT COUNT(*) FROM operation_tag").fetchone()[0] == 1
    assert not out.with_suffix(".tmp").exists()


def test_verify_passes_on_good_db(tmp_path):
    mm, result, out = build(tmp_path)
    assert verify(out, mm, result) == []


def test_write_is_deterministic(tmp_path):
    _, result, out = build(tmp_path)
    other = tmp_path / "again.db"
    write_finora_db(result, REPO, other, now_ms=NOW)
    a, b = sqlite3.connect(out), sqlite3.connect(other)
    for q in ("SELECT * FROM ledger_entry ORDER BY id", "SELECT * FROM operation ORDER BY id",
              "SELECT * FROM account ORDER BY id", "SELECT * FROM category ORDER BY id"):
        assert a.execute(q).fetchall() == b.execute(q).fetchall()


def test_verify_catches_balance_mismatch(tmp_path):
    mm, result, out = build(tmp_path)
    con = sqlite3.connect(out)
    con.execute("UPDATE ledger_entry SET amount_minor = amount_minor + 1 "
                "WHERE id = (SELECT MIN(id) FROM ledger_entry WHERE account_id = 1)")
    con.commit()
    con.close()
    msgs = verify(out, mm, result)
    assert any("acct-a" in m and "5500" in m and "5501" in m for m in msgs)


def test_verify_catches_invariant(tmp_path):
    mm, result, out = build(tmp_path)
    con = sqlite3.connect(out)
    con.execute("UPDATE ledger_entry SET amount_minor = -9000 "
                "WHERE operation_id = (SELECT id FROM operation WHERE type='INCOME')")
    con.commit()
    con.close()
    assert any("income entry not positive" in m for m in verify(out, mm, result))


def test_write_is_atomic(tmp_path, monkeypatch):
    _, result, out = build(tmp_path)
    before = out.read_bytes()

    def boom(*a, **k):
        raise RuntimeError("boom")

    monkeypatch.setattr(writer, "_insert_operations", boom)
    with pytest.raises(RuntimeError):
        write_finora_db(result, REPO, out, now_ms=NOW)
    assert out.read_bytes() == before
    assert not out.with_suffix(".tmp").exists()


def test_verify_accounts_for_alias_and_skipped(tmp_path):
    from test_transform import MY_PRIVAT, PRIVAT_MY
    accounts = (acc(MY_PRIVAT), acc(PRIVAT_MY, pos=1), acc("inv", "PLN", icon="investments", pos=2),
                acc("pl", "PLN", pos=3))
    txs = (tx("t1", 300, "UAH", "Income", PRIVAT_MY), tx("t2", 100, "UAH", "Income", MY_PRIVAT),
           tx("t3", 4000, "PLN", "Expense", "inv"))
    trs = (tr("x1", "pl", "inv", 4000, "PLN", 4000, "PLN", created="2024-09-06T09:00:00Z"),)
    mm = MmData(accounts, CATS, TAGS, txs, trs,
                {MY_PRIVAT: 100, PRIVAT_MY: 300, "inv": 0, "pl": -4000})
    result = transform(mm, FakeRates())
    out = tmp_path / "Finora.db"
    write_finora_db(result, REPO, out, now_ms=NOW)
    assert verify(out, mm, result) == []
