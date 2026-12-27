import json
from decimal import Decimal
from pathlib import Path

import pytest

from finora_server.money import Currency, NotAnAmountError, parse_amount, plain
from finora_server.settle import fewest_transfers
from finora_server.split import Part, WrongSumError, divide, is_equal

CONTRACT = Path(__file__).parent.parent / "contract"
SPLITS = json.loads((CONTRACT / "split-examples.json").read_text(encoding="utf-8"))["examples"]
SETTLES = json.loads((CONTRACT / "settle-examples.json").read_text(encoding="utf-8"))["examples"]
PLN, JPY, KWD = Currency("PLN", 2, "zł"), Currency("JPY", 0, "¥"), Currency("KWD", 3, "KWD")
SCALES = {"PLN": 2, "EUR": 2, "JPY": 0}


@pytest.mark.parametrize("example", SPLITS, ids=lambda e: e["name"])
def test_shares_are_what_the_app_works_out(example):
    currency = Currency(example["currency"], SCALES[example["currency"]])
    parts = [
        Part(
            None if part["amount"] == "rest" else parse_amount(part["amount"], currency),
            {who: Decimal(weight) for who, weight in part["for"].items()},
        )
        for part in example["parts"]
    ]
    if "difference" in example:
        with pytest.raises(WrongSumError) as error:
            divide(example["total"], parts, example["payer"])
        assert error.value.difference == example["difference"]
    else:
        assert divide(example["total"], parts, example["payer"]) == example["shares"]
        assert sum(example["shares"].values()) == example["total"]
        assert is_equal(parts) == example["equal"]


@pytest.mark.parametrize("example", SETTLES, ids=lambda e: e["name"])
def test_payments_are_what_the_app_works_out(example):
    assert [list(p) for p in fewest_transfers(dict(enumerate(example["balances"])))] == example["payments"]


def test_many_people_are_settled_quickly():
    balances = {i: (i + 1) * (1 if i % 2 else -1) for i in range(40)}
    balances[40] = -sum(balances.values())
    left = dict(balances)
    for payer, receiver, minor in fewest_transfers(balances):
        left[payer] += minor
        left[receiver] -= minor
    assert not any(left.values())
    with pytest.raises(ValueError, match="add up"):
        fewest_transfers({1: 5})


@pytest.mark.parametrize(
    ("text", "currency", "minor"),
    [
        ("125.95", PLN, 12595),
        ("125,95 zł", PLN, 12595),
        ("35", PLN, 3500),
        (" 7.5 pln", PLN, 750),
        ("¥1000", JPY, 1000),
        ("1.250", KWD, 1250),
        ("5.00", JPY, 5),
    ],
)
def test_amounts_are_read(text, currency, minor):
    assert parse_amount(text, currency) == minor


@pytest.mark.parametrize(
    ("text", "currency"),
    [
        ("1,000", PLN),
        ("1.000", PLN),
        ("1 000", PLN),
        ("0", PLN),
        ("-5", PLN),
        ("5 EUR", PLN),
        ("", PLN),
        ("1e5", PLN),
        ("0.5", JPY),
        ("9" * 30, PLN),
    ],
)
def test_amounts_that_may_mean_something_else_are_refused(text, currency):
    with pytest.raises(NotAnAmountError):
        parse_amount(text, currency)


def test_amounts_are_written():
    assert [plain(m, PLN) for m in (12595, 5, 0, -7, -12345)] == ["125.95", "0.05", "0.00", "-0.07", "-123.45"]
    assert plain(1000, JPY) == "1000"
