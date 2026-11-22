"""Static mapping tables: MoneyManager -> Finora (categories, tags, accounts, colors)."""
from __future__ import annotations

from dataclasses import dataclass


@dataclass(frozen=True)
class CatDef:
    name: str
    icon: str
    color: int
    children: tuple["CatDef", ...] = ()


RED, ORANGE, AMBER, GREEN = 0xFFDC2626, 0xFFEA6A0C, 0xFFD97706, 0xFF16A34A
TEAL, BLUE, INDIGO, PURPLE = 0xFF0D9488, 0xFF2563EB, 0xFF4F46E5, 0xFF9C3FE0
PINK, BROWN, GREY = 0xFFDB2777, 0xFF8D5B3A, 0xFF71717A


def _parent(name: str, icon: str, color: int, *kids: tuple[str, str]) -> CatDef:
    return CatDef(name, icon, color, tuple(CatDef(n, i, color) for n, i in kids))


# Mirrors domain/category/DefaultCategories.kt.
DEFAULTS: dict[str, tuple[CatDef, ...]] = {
    "EXPENSE": (
        _parent("Food", "restaurant", ORANGE, ("Groceries", "groceries"),
                ("Restaurants & Cafes", "coffee"), ("Fast Food", "fast_food"), ("Delivery", "delivery")),
        _parent("Housing", "home", BROWN, ("Rent", "rent"), ("Utilities", "utilities"),
                ("Maintenance", "repairs")),
        _parent("Transport", "car", BLUE, ("Public Transport", "bus"), ("Taxi", "taxi"),
                ("Fuel", "fuel"), ("Parking", "parking")),
        _parent("Phone & Internet", "phone", INDIGO, ("Mobile", "phone"), ("Internet", "internet")),
        _parent("Shopping", "shopping", PINK, ("Clothing", "clothing"),
                ("Electronics", "electronics"), ("Household", "furniture")),
        _parent("Health", "health", RED, ("Pharmacy", "pharmacy"), ("Doctor", "doctor"),
                ("Insurance", "insurance")),
        _parent("Personal Care", "beauty", PINK, ("Haircut", "haircut"), ("Hygiene", "hygiene")),
        _parent("Entertainment", "entertainment", PURPLE, ("Games", "games"), ("Events", "tickets"),
                ("Sports & Fitness", "fitness")),
        _parent("Education", "school", BLUE, ("Courses", "courses"), ("Books", "books")),
        _parent("Travel", "travel", TEAL, ("Flights", "flight"), ("Accommodation", "hotel")),
        _parent("Gifts & Donations", "gift", PINK, ("Gifts", "gift"), ("Charity", "charity")),
        CatDef("Subscriptions", "subscriptions", INDIGO),
        _parent("Fees & Charges", "fees", GREY, ("Bank Fees", "fees"), ("Taxes", "taxes")),
        CatDef("Other", "other", GREY),
    ),
    "INCOME": (
        CatDef("Salary", "salary", GREEN),
        CatDef("Bonus", "bonus", GREEN),
        CatDef("Freelance", "freelance", TEAL),
        CatDef("Investment Income", "dividends", GREEN),
        CatDef("Gifts", "gift", PINK),
        CatDef("Refunds", "refund", AMBER),
        CatDef("Other", "other", GREY),
    ),
    "TRANSFER": (
        CatDef("Own Account Transfer", "transfer", BLUE),
        CatDef("Currency Exchange", "exchange", TEAL),
        CatDef("Savings Transfer", "savings", GREEN),
        CatDef("Investment Deposit", "investments", INDIGO),
        CatDef("Other", "other", GREY),
    ),
}

# (type, parent name) -> extra children; the top-level income extension is under ("INCOME", "").
EXTENSIONS: dict[tuple[str, str], tuple[CatDef, ...]] = {
    ("EXPENSE", "Education"): (CatDef("Language Courses", "language", BLUE), CatDef("Tuition", "school", BLUE)),
    ("EXPENSE", "Health"): (CatDef("Dental", "doctor", RED), CatDef("Massage", "beauty", RED)),
    ("EXPENSE", "Entertainment"): (CatDef("Leisure", "events", PURPLE),),
    ("EXPENSE", "Fees & Charges"): (CatDef("Documents", "fees", GREY),),
    ("INCOME", ""): (CatDef("Scholarship", "school", GREEN),),
}

# (mm_type, mm_category_title, mm_tag_name | None, finora_path). A tag row precedes its plain row
# and beats it; tag names are the MM names (before TAG_RENAMES).
_E, _I = "Expense", "Income"
CATEGORY_RULES: tuple[tuple[str, str, str | None, str], ...] = (
    (_E, "Продукты", None, "Food/Groceries"),
    (_E, "Кафе", "Фастфуд", "Food/Fast Food"),
    (_E, "Кафе", "Макдональдс", "Food/Fast Food"),
    (_E, "Кафе", "Бургер Кинг", "Food/Fast Food"),
    (_E, "Кафе", "Food delivery", "Food/Delivery"),
    (_E, "Кафе", None, "Food/Restaurants & Cafes"),
    (_E, "Дом", "Rent", "Housing/Rent"),
    (_E, "Дом", "Общага", "Housing/Rent"),
    (_E, "Дом", "Dormitory", "Housing/Rent"),
    (_E, "Дом", "Electricity", "Housing/Utilities"),
    (_E, "Дом", None, "Housing"),
    (_E, "Транспорт", "Автобус", "Transport/Public Transport"),
    (_E, "Транспорт", "Taxi", "Transport/Taxi"),
    (_E, "Транспорт", None, "Transport"),
    (_E, "Путешествие", None, "Travel"),
    (_E, "Телефон", "MediaExpert", "Shopping/Electronics"),
    (_E, "Телефон", None, "Phone & Internet/Mobile"),
    (_E, "Интернет", None, "Phone & Internet/Internet"),
    (_E, "Образование", "Polish", "Education/Language Courses"),
    (_E, "Образование", "University", "Education/Tuition"),
    (_E, "Образование", None, "Education"),
    (_E, "Здоровье", "Лекарства", "Health/Pharmacy"),
    (_E, "Здоровье", "Doctor", "Health/Doctor"),
    (_E, "Здоровье", "врач", "Health/Doctor"),
    (_E, "Здоровье", "врачи", "Health/Doctor"),
    (_E, "Здоровье", "анализы", "Health/Doctor"),
    (_E, "Здоровье", "nfz", "Health/Doctor"),
    (_E, "Здоровье", "Stomatology", "Health/Dental"),
    (_E, "Здоровье", "Massage", "Health/Massage"),
    (_E, "Здоровье", None, "Health"),
    (_E, "Стрижка", None, "Personal Care/Haircut"),
    (_E, "Гигиена", None, "Personal Care/Hygiene"),
    (_E, "Одежда", None, "Shopping/Clothing"),
    (_E, "Компьютер", None, "Shopping/Electronics"),
    (_E, "Товары для дома", None, "Shopping/Household"),
    (_E, "Games computer", None, "Entertainment/Games"),
    (_E, "Компьютерные игры", None, "Entertainment/Games"),
    (_E, "Спорт", None, "Entertainment/Sports & Fitness"),
    (_E, "Досуг", None, "Entertainment/Leisure"),
    (_E, "Подарки", None, "Gifts & Donations/Gifts"),
    (_E, "Ai", None, "Subscriptions"),
    (_E, "Документы", None, "Fees & Charges/Documents"),
    (_E, "Другое", None, "Other"),
    (_I, "Зарплата", None, "Salary"),
    (_I, "Стипендия", None, "Scholarship"),
    (_I, "Возврат товара", None, "Refunds"),
    (_I, "Не моя часть покупки", None, "Refunds"),
    (_I, "Подарок", None, "Gifts"),
    (_I, "Другое", None, "Other"),
)

TAG_RENAMES: dict[str, str] = {
    "Бедронка": "Biedronka", "Жабка": "Żabka", "Фастфуд": "Fast Food", "Автобус": "Bus",
    "Киевстар": "Kyivstar", "Лекарства": "Medicine", "Макдональдс": "McDonald's",
    "Бургер Кинг": "Burger King", "Пепко": "Pepco", "спортзал": "Gym", "Rossman": "Rossmann",
    "allegro": "Allegro", "анализы": "Lab Tests", "Аренда велосипеда": "Bike Rental",
    "nfz": "NFZ", "beer": "Beer",
    "Общага": "Dormitory", "Dormitory": "Dormitory",
    "врач": "Doctor", "врачи": "Doctor", "Doctor": "Doctor",
    "temu": "Temu", "Temu": "Temu",
    "Play (phone)": "Play",
    **{n: n for n in (
        "Polish", "Debt", "Auchan", "Aldi", "Rent", "Taxi", "Steam", "Massage", "IBM", "Train",
        "MediaExpert", "Electricity", "University", "Stomatology", "Food delivery", "Restaurant",
    )},
}

ACCOUNT_KIND: dict[str, tuple[str, str]] = {
    "bank": ("BANK", "bank"),
    "cash": ("CASH", "cash"),
    "purse": ("CASH", "wallet"),
    "piggy_bank": ("SAVINGS", "savings"),
    "investments": ("INVESTMENT", "investments"),
}

MERGED_UIDS = frozenset({"60f7c555-c91c-4bb8-acb7-155c2fe72185", "e0ceab9f-96ff-49de-8aae-e82768a3f3a2"})
MERGED_ACCOUNT = ("Cash in pockets", "PLN", "CASH", "wallet")

# MoneyManager-deleted, empty leftovers: Cash(PLN), Cash(USD), the second My Erste(EUR).
# The transform fails if any of them has a live row.
DROPPED_UIDS = frozenset({
    "2393d9a2-7fc5-499c-ade2-75f6666d2a78",
    "6f8ab723-5247-4e7e-ac66-40f71ab595b4",
    "f375dd25-6dec-4e63-935e-71b94daa8a66",
})

# Same-currency duplicates folded into another account: Privat My(UAH) -> My Privat(UAH).
ACCOUNT_ALIASES: dict[str, str] = {
    "8a1c74b2-fa0f-4270-baf0-5b8d5a64dc43": "ad9defee-f01b-4196-866a-9c66cfe6bef2",
}

# Copy of ui/common/ColorPalette.kt, file order.
PALETTE: tuple[int, ...] = (
    0xFFDC2626, 0xFFE5533D, 0xFFEA6A0C, 0xFFD97706, 0xFFB7860B, 0xFF779A0B, 0xFF4D9A12,
    0xFF16A34A, 0xFF0E9F6E, 0xFF0D9488, 0xFF0891B2, 0xFF0A8FD8, 0xFF1E88E5, 0xFF2563EB,
    0xFF4F46E5, 0xFF6B5CE7, 0xFF7C3AED, 0xFF9C3FE0, 0xFFC026D3, 0xFFD1288F, 0xFFDB2777,
    0xFFE11D48, 0xFF8D5B3A, 0xFF6D4C41, 0xFF5F8A6E, 0xFF64748B, 0xFF71717A, 0xFF52525B,
)

TRANSFER_EXCHANGE = "Currency Exchange"
TRANSFER_INVEST = "Investment Deposit"
TRANSFER_OWN = "Own Account Transfer"


def _lab(argb: int) -> tuple[float, float, float]:
    def lin(c: int) -> float:
        v = c / 255
        return v / 12.92 if v <= 0.04045 else ((v + 0.055) / 1.055) ** 2.4

    r, g, b = lin((argb >> 16) & 255), lin((argb >> 8) & 255), lin(argb & 255)
    x = (0.4124564 * r + 0.3575761 * g + 0.1804375 * b) / 0.95047
    y = 0.2126729 * r + 0.7151522 * g + 0.0721750 * b
    z = (0.0193339 * r + 0.1191920 * g + 0.9503041 * b) / 1.08883

    def f(t: float) -> float:
        return t ** (1 / 3) if t > 216 / 24389 else (24389 / 27 * t + 16) / 116

    fx, fy, fz = f(x), f(y), f(z)
    return 116 * fy - 16, 500 * (fx - fy), 200 * (fy - fz)


def nearest_palette_color(argb: int) -> int:
    """Palette entry with minimal CIELAB deltaE76; ties go to the earlier entry (min is stable)."""
    lab = _lab(argb)
    return min(PALETTE, key=lambda p: sum((a - b) ** 2 for a, b in zip(lab, _lab(p))))
