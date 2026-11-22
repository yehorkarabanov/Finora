import json
import sqlite3

import pytest

import convert
from mm2finora.source import SourceError
from mmfixture import make_mm_db, make_mmbackup

POCKETS = "60f7c555-c91c-4bb8-acb7-155c2fe72185"
CATS = [{"uid": "c1", "title": "Продукты", "type": "Expense"}]
ACCS = [
    {"uid": "a1", "title": "Card", "currencyCode": "PLN", "isActive": 1},
    {"uid": POCKETS, "title": "Pockets", "currencyCode": "UAH", "isActive": 1},
]


def build(tmp_path, category="c1"):
    txs = [
        {"uid": "t1", "amountInAccountCurrency": -1500, "accountCurrencyCode": "PLN",
         "account_uid": "a1", "category_uid": category, "date": "2024-03-04"},
        {"uid": "t2", "amountInAccountCurrency": -10000, "accountCurrencyCode": "UAH",
         "account_uid": POCKETS, "category_uid": "c1", "date": "2024-03-05"},
    ]
    db = tmp_path / "src.db"
    make_mm_db(db, accounts=ACCS, categories=CATS, transactions=txs,
               balances={"a1": -1500, POCKETS: 0})
    backup = tmp_path / "b.mmbackup"
    make_mmbackup(db, backup)
    out = tmp_path / "out"
    out.mkdir()
    (out / "nbp-uah.json").write_text(json.dumps({
        "covered": ["2024-02-01", "2024-03-05"],
        "rates": {"2024-03-05": "0.1"}}), encoding="utf-8")
    return backup, out


def test_cli_end_to_end_fixture(tmp_path):
    backup, out = build(tmp_path)
    assert convert.main([str(backup), "--out", str(out)]) == 0
    assert (out / "Finora-import.db").exists()
    assert "Cash in pockets" in (out / "report.md").read_text(encoding="utf-8")


def test_cli_no_partial_output_on_failure(tmp_path):
    backup, out = build(tmp_path, category="c-unknown")
    assert convert.main([str(backup), "--out", str(out)]) == 1
    assert not (out / "Finora-import.db").exists()
    assert not (out / "report.md").exists()


def test_cli_rerun_is_deterministic(tmp_path):
    backup, out = build(tmp_path)
    snaps = []
    for _ in range(2):
        assert convert.main([str(backup), "--out", str(out)]) == 0
        con = sqlite3.connect(out / "Finora-import.db")
        snaps.append([con.execute(f"SELECT * FROM {t} ORDER BY id").fetchall()
                      for t in ("operation", "ledger_entry")])
        con.close()
    assert snaps[0] == snaps[1]


def _raising_rates(monkeypatch):
    real = convert.NbpRates

    def boom(url):
        raise OSError("offline")

    monkeypatch.setattr(convert, "NbpRates", lambda path: real(path, fetch=boom))


def test_cli_nbp_unreachable_without_cache(tmp_path, monkeypatch, capsys):
    backup, out = build(tmp_path)
    (out / "nbp-uah.json").unlink()
    _raising_rates(monkeypatch)
    assert convert.main([str(backup), "--out", str(out)]) == 1
    assert "NBP" in capsys.readouterr().err
    assert not (out / "Finora-import.db").exists()
    assert not (out / "report.md").exists()


def test_cli_failure_keeps_prior_output(tmp_path):
    backup, out = build(tmp_path)
    assert convert.main([str(backup), "--out", str(out)]) == 0
    db, report = out / "Finora-import.db", out / "report.md"
    before = (db.read_bytes(), report.read_bytes())
    (tmp_path / "bad").mkdir()
    bad_backup, _ = build(tmp_path / "bad", category="c-unknown")
    assert convert.main([str(bad_backup), "--out", str(out)]) == 1
    assert (db.read_bytes(), report.read_bytes()) == before
    assert not list(out.glob("*.tmp")) and not list(out.glob("*-journal"))


def test_cli_unknown_tags_all_listed(tmp_path, capsys):
    db = tmp_path / "src.db"
    txs = [{"uid": "t1", "amountInAccountCurrency": -1500, "accountCurrencyCode": "PLN",
            "account_uid": "a1", "category_uid": "c1", "tag_links": [("g1", 0), ("g2", 0)]}]
    make_mm_db(db, accounts=ACCS[:1], categories=CATS, transactions=txs,
               tags=[{"uid": "g1", "name": "Zzz1"}, {"uid": "g2", "name": "Zzz2"}],
               balances={"a1": -1500})
    backup = tmp_path / "b.mmbackup"
    make_mmbackup(db, backup)
    out = tmp_path / "out"
    assert convert.main([str(backup), "--out", str(out)]) == 1
    err = capsys.readouterr().err
    assert "Zzz1" in err and "Zzz2" in err
    assert not (out / "Finora-import.db").exists()


def test_find_backup_zero_or_many(tmp_path, monkeypatch):
    monkeypatch.setattr(convert, "HERE", tmp_path)
    with pytest.raises(SourceError):
        convert._find_backup()
    (tmp_path / "a.mmbackup").write_bytes(b"")
    assert convert._find_backup().name == "a.mmbackup"
    (tmp_path / "b.mmbackup").write_bytes(b"")
    with pytest.raises(SourceError):
        convert._find_backup()
    assert convert.main(["--out", str(tmp_path / "o")]) == 1


def test_cli_report_counts_removed_transactions_and_transfers(tmp_path):
    db = tmp_path / "src.db"
    txs = [{"uid": "t1", "amountInAccountCurrency": -1500, "accountCurrencyCode": "PLN",
            "account_uid": "a1", "category_uid": "c1"},
           {"uid": "t2", "amountInAccountCurrency": -100, "accountCurrencyCode": "PLN",
            "account_uid": "a1", "category_uid": "c1", "isRemoved": 1}]
    trs = [{"uid": "x1", "fromAmount": 5, "fromCurrencyCode": "PLN", "from_uid": "a1",
            "to_uid": "a2", "isRemoved": 1},
           {"uid": "x2", "fromAmount": 5, "fromCurrencyCode": "PLN", "from_uid": "a1",
            "to_uid": "a2", "isRemoved": 1}]
    accs = [ACCS[0], {"uid": "a2", "title": "B", "currencyCode": "PLN", "isActive": 1}]
    make_mm_db(db, accounts=accs, categories=CATS, transactions=txs, transfers=trs,
               balances={"a1": -1500})
    backup = tmp_path / "b.mmbackup"
    make_mmbackup(db, backup)
    out = tmp_path / "out"
    assert convert.main([str(backup), "--out", str(out)]) == 0
    rep = (out / "report.md").read_text(encoding="utf-8")
    assert "- Transactions: 1" in rep.split("## Skipped rows")[1]
    assert "- Transfers: 2" in rep.split("## Skipped rows")[1]


def test_cli_sqlite_error_in_write_is_clean(tmp_path, monkeypatch, capsys):
    backup, out = build(tmp_path)

    def boom(*a, **k):
        raise sqlite3.OperationalError("disk full")

    monkeypatch.setattr(convert, "write_finora_db", boom)
    assert convert.main([str(backup), "--out", str(out)]) == 1
    assert "error: disk full" in capsys.readouterr().err
    assert not (out / "Finora-import.db").exists()
