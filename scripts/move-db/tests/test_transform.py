from datetime import date, datetime
from decimal import Decimal
from zoneinfo import ZoneInfo

import pytest

from mm2finora.source import MmAccount, MmCategory, MmData, MmTag, MmTransaction, MmTransfer
from mm2finora.transform import MappingError, conversion_dates, transform

POCKETS = "60f7c555-c91c-4bb8-acb7-155c2fe72185"
OTHERS = "e0ceab9f-96ff-49de-8aae-e82768a3f3a2"
D = date(2024, 9, 6)


class FakeRates:
    def rate_on(self, d):
        return Decimal("0.1"), d


def acc(uid, cur="UAH", icon="bank", removed=False, pos=0, created="2020-01-01T00:00:00Z"):
    return MmAccount(uid, uid, icon, 0xFF2563EB, cur, removed, pos, created)


def tx(uid, amount=1000, cur="UAH", type_="Expense", account="a", cat=None, tags=(), d=D,
       created="2024-09-06T10:00:00.123456Z", real=None, real_cur=None, comment=None):
    return MmTransaction(uid, type_, amount, cur, real, real_cur, d, created, created, comment,
                         account, cat, tuple(tags))


def tr(uid, frm, to, fa, fc, ta, tc, d=D, created="2024-09-06T10:00:00Z"):
    return MmTransfer(uid, d, created, created, None, frm, fa, fc, to, ta, tc)


CATS = (
    MmCategory("c-prod", "Продукты", "Expense", False),
    MmCategory("c-cafe", "Кафе", "Expense", False),
    MmCategory("c-home", "Дом", "Expense", False),
    MmCategory("c-health", "Здоровье", "Expense", False),
    MmCategory("c-games", "Games computer", "Expense", False),
    MmCategory("c-bad1", "Bad1", "Expense", False),
    MmCategory("c-bad2", "Bad2", "Expense", False),
)
TAGS = tuple(MmTag(f"t-{n}", n, False) for n in (
    "Бедронка", "Фастфуд", "Общага", "Лекарства", "Doctor", "Steam", "Debt", "Mystery"))


def data(accounts=(), txs=(), trs=()):
    return MmData(tuple(accounts), CATS, TAGS, tuple(txs), tuple(trs), {})


def run(accounts=(acc("a"),), txs=(), trs=()):
    return transform(data(accounts, txs, trs), FakeRates())


def test_tag_rule_beats_plain_row():
    r = run(txs=[
        tx("1", cat="c-prod", tags=["t-Бедронка"]),
        tx("2", cat="c-cafe", tags=["t-Фастфуд"], created="2024-09-06T10:01:00Z"),
        tx("3", cat="c-home", tags=["t-Общага"], created="2024-09-06T10:02:00Z"),
    ])
    by = {o.source_uid: o for o in r.operations}
    assert by["1"].category_key == "EXPENSE:Food/Groceries" and by["1"].tags == ("Biedronka",)
    assert by["2"].category_key == "EXPENSE:Food/Fast Food"
    assert by["3"].category_key == "EXPENSE:Housing/Rent" and by["3"].tags == ("Dormitory",)
    assert r.tags == ("Biedronka", "Dormitory", "Fast Food")


def test_multi_tag_conflict_reported():
    r = run(txs=[tx("1", cat="c-health", tags=["t-Лекарства", "t-Doctor"])])
    assert r.operations[0].category_key == "EXPENSE:Health/Pharmacy"
    assert len(r.conflicts) == 1 and "Health/Doctor" in r.conflicts[0] and "1" in r.conflicts[0]


def test_games_keep_steam_and_debt():
    r = run(txs=[tx("1", cat="c-games", tags=["t-Steam", "t-Debt"])])
    assert r.operations[0].category_key == "EXPENSE:Entertainment/Games"
    assert set(r.operations[0].tags) == {"Steam", "Debt"}
    assert r.category_counts == {"EXPENSE:Entertainment/Games": 1}


def test_unknown_category_fails_loudly():
    with pytest.raises(MappingError) as e:
        run(txs=[tx("1", cat="c-bad1"), tx("2", cat="c-bad2"), tx("3", tags=["t-Mystery"])])
    msg = str(e.value)
    assert "Bad1" in msg and "Bad2" in msg and "Mystery" in msg


def test_merged_account_nbp():
    mm = data([acc(POCKETS)], [tx("1", 142344, account=POCKETS)])
    r = transform(mm, FakeRates())
    o = r.operations[0]
    assert o.entries[0].account_key == "cash-in-pockets"
    assert (o.entries[0].currency, o.entries[0].amount_minor) == ("PLN", -14234)
    assert r.conversions[0].how == "nbp"
    assert o.description == " [orig 1423.44 UAH @ NBP 0.1 2024-09-06]".lstrip()
    assert conversion_dates(mm) == {D}


def test_merged_account_exact_real():
    mm = data([acc(POCKETS)], [tx("1", 52500, account=POCKETS, real=5000, real_cur="PLN", comment=" hi ")])
    r = transform(mm, FakeRates())
    assert r.operations[0].entries[0].amount_minor == -5000
    assert r.conversions[0].how == "exact-real"
    assert r.operations[0].description == "hi [orig 525.00 UAH]"
    assert conversion_dates(mm) == set()


def test_merged_non_uah_fails():
    with pytest.raises(MappingError, match="7"):
        run([acc(POCKETS)], [tx("7", 100, cur="USD", account=POCKETS)])


def test_merged_transfer_uses_pln_leg():
    r = run([acc("pc", "PLN"), acc(OTHERS)], trs=[tr("1", "pc", OTHERS, 10000, "PLN", 105000, "UAH")])
    o = r.operations[0]
    assert [(e.account_key, e.currency, e.amount_minor) for e in o.entries] == [
        ("pc", "PLN", -10000), ("cash-in-pockets", "PLN", 10000)]
    assert r.conversions[0].how == "exact-transfer-leg"
    assert o.category_key == "TRANSFER:Own Account Transfer"


def test_merged_transfer_nbp():
    mm = data([acc("u"), acc(POCKETS)], trs=[tr("1", "u", POCKETS, 5000, "UAH", 5000, "UAH")])
    r = transform(mm, FakeRates())
    assert [e.amount_minor for e in r.operations[0].entries] == [-5000, 500]
    assert r.operations[0].entries[1].currency == "PLN"
    assert r.operations[0].category_key == "TRANSFER:Currency Exchange"
    assert conversion_dates(mm) == {D}


def test_transfer_same_account_fails():
    with pytest.raises(MappingError):
        run([acc(POCKETS), acc(OTHERS)], trs=[tr("1", POCKETS, OTHERS, 100, "UAH", 100, "UAH")])


def test_unchanged_accounts_exact():
    r = run([acc("pp")], [tx("1", 80634, account="pp")])
    e = r.operations[0].entries[0]
    assert (e.currency, e.amount_minor) == ("UAH", -80634)
    assert r.conversions == ()


def test_all_accounts_imported_active():
    accs = [acc("a", pos=2), acc("b", removed=True, pos=3),
            acc(POCKETS, pos=1, created="2021-01-01T00:00:00Z"),
            acc(OTHERS, pos=0, created="2022-01-01T00:00:00Z")]
    r = run(accs)
    assert len(r.accounts) == 3
    assert [a.key for a in r.accounts] == ["cash-in-pockets", "a", "b"]
    merged = r.accounts[0]
    assert (merged.currency, merged.name, merged.type) == ("PLN", "Cash in pockets", "CASH")
    assert merged.created_at == int(datetime(2021, 1, 1, tzinfo=ZoneInfo("UTC")).timestamp() * 1000)


def test_unknown_account_icon_fails():
    with pytest.raises(MappingError):
        run([acc("a", icon="weird")])


def test_transfer_categories():
    accs = [acc("p", "PLN"), acc("usd", "USD"), acc("inv", "USD", icon="investments")]
    r = run(accs, trs=[
        tr("1", "p", "inv", 100, "PLN", 25, "USD", created="2024-09-06T01:00:00Z"),
        tr("2", "inv", "p", 25, "USD", 100, "PLN", created="2024-09-06T02:00:00Z"),
        tr("3", "inv", "usd", 25, "USD", 25, "USD", created="2024-09-06T03:00:00Z"),
    ])
    assert [o.category_key for o in r.operations] == [
        "TRANSFER:Investment Deposit", "TRANSFER:Currency Exchange", "TRANSFER:Own Account Transfer"]


def test_same_day_order():
    r = run(txs=[tx("late", created="2024-09-06T10:00:00Z"), tx("early", created="2024-09-06T09:00:00Z")])
    by = {o.source_uid: o for o in r.operations}
    assert by["late"].occurred_at - by["early"].occurred_at == 1
    base = int(datetime(2024, 9, 6, 12, tzinfo=ZoneInfo("Europe/Warsaw")).timestamp() * 1000)
    assert by["early"].occurred_at == base
    assert [o.source_uid for o in r.operations] == ["early", "late"]


def test_removed_tag_linked_by_live_transaction_is_kept():
    mm = MmData((acc("a"),), CATS, (MmTag("t-rm", "Бедронка", True), MmTag("t-fd", "Фастфуд", True)),
                (tx("1", cat="c-cafe", tags=["t-rm", "t-fd"]),), (), {})
    r = transform(mm, FakeRates())
    assert r.operations[0].category_key == "EXPENSE:Food/Fast Food"
    assert r.operations[0].tags == ("Biedronka", "Fast Food")


def test_missing_tag_uid_is_reported_unknown():
    with pytest.raises(MappingError, match=r"ghost \(missing\)"):
        run(txs=[tx("1", cat="c-prod", tags=["ghost"])])


def test_ms_is_exact_for_microseconds():
    from mm2finora.transform import _ms
    assert _ms("2024-09-06T10:00:00.123456Z") == 1725616800123
    assert _ms("2024-09-06T10:00:00.999999Z") == 1725616800999


def test_unknown_transaction_type_raises():
    with pytest.raises(MappingError, match=r"1.*Refund"):
        run(txs=[tx("1", type_="Refund")])


CASH_PLN = "2393d9a2-7fc5-499c-ade2-75f6666d2a78"
PRIVAT_MY = "8a1c74b2-fa0f-4270-baf0-5b8d5a64dc43"
MY_PRIVAT = "ad9defee-f01b-4196-866a-9c66cfe6bef2"


def test_account_name_strips_currency_suffix():
    from mm2finora.transform import account_name
    assert account_name("My Erste(PLN)") == "My Erste"
    assert account_name("Parents Cash (USD)") == "Parents Cash"
    assert account_name("Others(Cash in pockets)") == "Others(Cash in pockets)"
    assert run([MmAccount("a", "Bank(EUR)", "bank", 0, "EUR", False, 0, "2020-01-01T00:00:00Z")]
               ).accounts[0].name == "Bank"


def test_dropped_account_is_not_imported():
    r = run([acc("a"), acc(CASH_PLN, removed=True)])
    assert [a.key for a in r.accounts] == ["a"]


def test_dropped_account_with_rows_fails():
    with pytest.raises(MappingError, match="dropped"):
        run([acc("a"), acc(CASH_PLN, removed=True)], txs=[tx("1", account=CASH_PLN)])


def test_alias_folds_rows_into_target():
    r = run([acc(MY_PRIVAT), acc(PRIVAT_MY, pos=1), acc("a", pos=2)],
            txs=[tx("1", account=PRIVAT_MY)],
            trs=[tr("x", "a", PRIVAT_MY, 500, "UAH", 500, "UAH", created="2024-09-06T11:00:00Z")])
    assert [a.key for a in r.accounts] == [MY_PRIVAT, "a"]
    assert {e.account_key for op in r.operations for e in op.entries} == {MY_PRIVAT, "a"}


def test_alias_currency_mismatch_fails():
    with pytest.raises(MappingError, match="alias"):
        run([acc(MY_PRIVAT), acc(PRIVAT_MY, cur="PLN", pos=1)])


def test_uncategorized_investment_expense_skipped():
    accs = [acc("a", "PLN"), acc("inv", "PLN", icon="investments", pos=1)]
    r = run(accs, txs=[tx("e", 4000, "PLN", account="inv"),
                       tx("c", 100, "PLN", account="inv", cat="c-prod", created="2024-09-06T10:05:00Z")],
            trs=[tr("x", "a", "inv", 4000, "PLN", 4000, "PLN", created="2024-09-06T09:00:00Z")])
    assert [t.uid for t in r.skipped] == ["e"]
    assert sorted(op.source_uid for op in r.operations) == ["c", "x"]
