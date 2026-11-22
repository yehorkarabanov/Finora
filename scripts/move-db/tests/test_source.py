import pytest

from mmfixture import make_mm_db, make_mmbackup
from mm2finora.source import SourceError, load, open_backup

ACCOUNTS = [
    {"uid": "acc-uah", "title": "Card", "currencyCode": "UAH"},
    {"uid": "acc-pln", "title": "Wallet", "currencyCode": "PLN"},
]


def _db(tmp_path, **kw):
    p = tmp_path / "MyFinance.db"
    make_mm_db(p, accounts=ACCOUNTS, **kw)
    return p


def _tx(uid="t1", account="acc-uah", **kw):
    return {"uid": uid, "account_uid": account, **kw}


def test_open_backup_skips_prefix(tmp_path):
    db = _db(tmp_path)
    bk = tmp_path / "x.mmbackup"
    make_mmbackup(db, bk)
    out = tmp_path / "out"
    out.mkdir()
    data = load(open_backup(bk, out))
    assert {a.uid for a in data.accounts} == {"acc-uah", "acc-pln"}


def test_native_amount_prefers_account_amount(tmp_path):
    db = _db(tmp_path, transactions=[_tx(
        amountInAccountCurrency=52500, accountCurrencyCode="UAH",
        amountInRealCurrency=5000, realCurrencyCode="PLN")])
    t = load(db).transactions[0]
    assert (t.amount_minor, t.currency, t.real_amount_minor, t.real_currency) == (52500, "UAH", 5000, "PLN")


def test_native_amount_falls_back_to_real(tmp_path):
    db = _db(tmp_path, transactions=[_tx(
        account="acc-pln", amountInRealCurrency=4900, realCurrencyCode="PLN")])
    t = load(db).transactions[0]
    assert (t.amount_minor, t.currency) == (4900, "PLN")


def test_inconsistent_amount_fails(tmp_path):
    db = _db(tmp_path, transactions=[_tx(
        uid="bad-uid", account="acc-pln", amountInRealCurrency=4900, realCurrencyCode="USD")])
    with pytest.raises(SourceError, match="bad-uid"):
        load(db)


def test_removed_links_ignored_and_multi_tags_kept(tmp_path):
    db = _db(tmp_path,
             tags=[{"uid": "g1", "name": "a"}, {"uid": "g2", "name": "b"}, {"uid": "g3", "name": "c"}],
             transactions=[_tx(amountInAccountCurrency=100, accountCurrencyCode="UAH",
                               tag_links=[("g1", 0), ("g3", 1), ("g2", 0)])])
    assert load(db).transactions[0].tag_uids == ("g1", "g2")


def test_transfer_same_currency_fills_to_amount(tmp_path):
    db = _db(tmp_path, transfers=[{"uid": "x1", "fromAmount": 1000, "fromCurrencyCode": "UAH",
                                   "from_uid": "acc-uah", "to_uid": "acc-pln"}])
    t = load(db).transfers[0]
    assert (t.to_amount, t.to_currency, t.from_uid, t.to_uid) == (1000, "UAH", "acc-uah", "acc-pln")


def test_transfer_missing_link_fails(tmp_path):
    db = _db(tmp_path, transfers=[{"uid": "x2", "fromAmount": 1, "fromCurrencyCode": "UAH",
                                   "from_uid": "acc-uah"}])
    with pytest.raises(SourceError, match="x2"):
        load(db)


def test_balances_and_removed_flags(tmp_path):
    p = tmp_path / "m.db"
    make_mm_db(p, accounts=[{"uid": "a", "title": "A", "currencyCode": "PLN", "isRemoved": 1}],
               balances={"a": 1234})
    d = load(p)
    assert d.balances == {"a": 1234} and d.accounts[0].removed is True
