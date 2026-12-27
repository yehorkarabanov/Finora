"""Made-up records in the format of the sync copy, for the tests and the demo. Nobody in it is real."""

from datetime import date, datetime, timedelta
from typing import Any
from zoneinfo import ZoneInfo

ZONE = ZoneInfo("Europe/Warsaw")
CURRENCIES = [("PLN", 2, "zł"), ("EUR", 2, "€"), ("USD", 2, "$"), ("UAH", 2, "₴"), ("CZK", 2, "Kč"), ("JPY", 0, "¥")]
CARD, CASH, SAVINGS, EURO, DENYS, VADYM, ANNA, ANNA_EUR, OLD = 1, 2, 3, 4, 11, 12, 13, 14, 15
FOOD, GROCERIES, RESTAURANTS, COFFEE, TRANSPORT, TAXI, FUN, HOME, SALARY, GIFTS, PAYBACK = range(1, 12)


def records(today: date) -> dict[str, Any]:
    """Three months of one person's records up to [today]."""

    def at(days_ago: int, hour: int = 12, minute: int = 0) -> int:
        return int(datetime(today.year, today.month, today.day, hour, minute, tzinfo=ZONE).timestamp() - days_ago * 86400) * 1000

    transactions: list[dict[str, Any]] = []

    def add(
        days_ago: int, hour: int, kind: str, account: int, minor: int, category: int | None, note: str = "", **more: Any
    ) -> None:
        number = len(transactions) + 101
        moment = at(days_ago, hour)
        transactions.append(
            {
                "id": number,
                "kind": kind,
                "at": moment,
                "rev": moment,
                "account": account,
                "minor": minor,
                "category": category,
                "note": note,
            }
            | more
        )

    add(95, 0, "opening", CARD, 420_000, None)
    for month in range(3):
        add(88 - month * 30, 9, "income", CARD, 920_000, SALARY, "Salary")
        add(87 - month * 30, 10, "expense", CARD, 260_000, HOME, "Rent", schedule=1)
        add(86 - month * 30, 12, "transfer", CARD, 100_000, None, to=SAVINGS, received=100_000)
    for day in range(84, 1, -3):
        add(day, 18, "expense", CARD, 4_200 + day * 37 % 9_000, GROCERIES, "Groceries")
        if day % 2:
            add(day, 9, "expense", CASH, 1_500, COFFEE, "Coffee")
        if day % 5 == 0:
            add(day, 23, "expense", CARD, 3_500, TAXI, "Taxi home")
    add(40, 20, "expense", CARD, 18_000, RESTAURANTS, "Sushi", split=_split(6_000, (DENYS, 6_000), (ANNA, 6_000)), tags=[2])
    add(12, 21, "expense", CARD, 9_600, FUN, "Cinema", split=_split(3_200, (VADYM, 3_200), (ANNA, 3_200)))
    add(9, 13, "transfer", DENYS, 5_000, PAYBACK, "", to=CASH, received=5_000)
    add(4, 19, "expense", VADYM, 4_550, RESTAURANTS, "Pizza, Vadym paid")
    add(1, 19, "expense", CARD, 30_000, GROCERIES, "Auchan: food, drinks", event=1, tags=[1])
    add(1, 9, "expense", CASH, 1_500, COFFEE, "Coffee")
    auchan = transactions[-2]["id"]
    return {
        "format": 1,
        "made_at": at(0, 11, 40),
        "zone": "Europe/Warsaw",
        "language": "en",
        "currency": "PLN",
        "currencies": [{"code": code, "scale": scale, "symbol": symbol} for code, scale, symbol in CURRENCIES],
        "accounts": [
            _account(CARD, "Main card", "bank", 512_340),
            _account(CASH, "Cash", "cash", 23_500),
            _account(SAVINGS, "Savings", "savings", 1_300_000),
            _account(EURO, "Euro card", "bank", 41_000, "EUR"),
            _account(DENYS, "Denys", "debt", 1_000),
            _account(VADYM, "Vadym", "debt", -1_350),
            _account(ANNA, "Anna", "debt", 9_200),
            _account(ANNA_EUR, "Anna", "debt", 2_000, "EUR"),
            _account(OLD, "Old card", "bank", 0) | {"archived": True},
        ],
        "categories": [
            {"id": FOOD, "name": "Food", "kind": "expense"},
            {"id": GROCERIES, "name": "Groceries", "kind": "expense", "parent": FOOD},
            {"id": RESTAURANTS, "name": "Restaurants", "kind": "expense", "parent": FOOD},
            {"id": COFFEE, "name": "Coffee", "kind": "expense", "parent": FOOD},
            {"id": TRANSPORT, "name": "Transport", "kind": "expense"},
            {"id": TAXI, "name": "Taxi", "kind": "expense", "parent": TRANSPORT},
            {"id": FUN, "name": "Entertainment", "kind": "expense"},
            {"id": HOME, "name": "Home", "kind": "expense"},
            {"id": SALARY, "name": "Salary", "kind": "income"},
            {"id": GIFTS, "name": "Gifts", "kind": "income"},
            {"id": PAYBACK, "name": "Paid back", "kind": "transfer"},
        ],
        "tags": [{"id": 1, "name": "new year"}, {"id": 2, "name": "friends"}],
        "transactions": transactions,
        "events": [
            {
                "id": 1,
                "name": "New Year",
                "people": [
                    {"id": 1, "name": "Vadym", "account": VADYM},
                    {"id": 2, "name": "Anna", "account": ANNA},
                    {"id": 3, "name": "Denys", "account": DENYS},
                    {"id": 4, "name": "Max"},
                ],
                "purchases": [
                    {
                        "id": 1,
                        "payer": None,
                        "currency": "PLN",
                        "minor": 30_000,
                        "at": at(1, 19),
                        "note": "Auchan: food, drinks",
                        "category": GROCERIES,
                        "transaction": auchan,
                        "shares": [{"person": p, "minor": 6_000} for p in (None, 1, 2, 3, 4)],
                    },
                    {"id": 2, "payer": 1, "currency": "PLN", "minor": 12_000, "at": at(1, 21), "note": "Pizza"},
                ],
                "rev": 5,
            },
            {"id": 2, "name": "Tatra weekend", "settled": True, "people": [{"id": 5, "name": "Anna", "account": ANNA}], "rev": 2},
        ],
        "schedules": [
            {
                "id": 1,
                "name": "Rent",
                "kind": "expense",
                "account": CARD,
                "minor": 260_000,
                "category": HOME,
                "unit": "month",
                "every": 1,
                "start": (today - timedelta(days=400)).isoformat(),
                "next": (today + timedelta(days=5)).isoformat(),
                "rev": 1,
            }
        ],
    }


def _account(number: int, name: str, kind: str, balance: int, currency: str = "PLN") -> dict[str, Any]:
    return {"id": number, "name": name, "type": kind, "currency": currency, "balance": balance, "rev": 1}


def _split(mine: int, *shares: tuple[int, int]) -> dict[str, Any]:
    return {
        "mine": mine,
        "rule": "equal",
        "shares": [{"account": account, "minor": minor, "rule": "equal"} for account, minor in shares],
    }


def event(now: datetime, users: dict[str, str]) -> list[dict[str, Any]]:
    """The entries of a shared event. [users] are those with an account on the server, by who they are in the event."""

    def purchase(days_ago: int, payer: str, minor: int, note: str, *who: str) -> dict[str, Any]:
        at = int((now - timedelta(days=days_ago)).timestamp() * 1000)
        parts = [{"people": dict.fromkeys(who, 1)}] if who else []
        entry = {"type": "purchase", "id": f"buy-{note.lower()}", "payer": payer, "currency": "PLN", "minor": minor, "at": at}
        return entry | {"note": note, "parts": parts}

    names = {"anna": "Anna", "denys": "Denys", "vadym": "Vadym", "olena": "Olena", "marek": "Marek"}
    paid = {"type": "paid", "id": "olena-anna", "payer": "olena", "receiver": "anna", "currency": "PLN", "minor": 10_000}
    return [
        {"type": "event", "name": "Tatra weekend", "currency": "PLN", "currencies": {"PLN": 2, "EUR": 2}},
        *({"type": "person", "id": person, "name": name, "user": users.get(person)} for person, name in names.items()),
        purchase(4, "anna", 60_000, "Cabin"),
        purchase(3, "denys", 24_000, "Fuel"),
        purchase(3, "anna", 18_640, "Supermarket"),
        purchase(2, "marek", 21_000, "Skis", "vadym", "marek", "olena"),
        paid | {"at": int((now - timedelta(days=1)).timestamp() * 1000)},
    ]
