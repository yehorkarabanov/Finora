import json
import sqlite3

import convert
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
