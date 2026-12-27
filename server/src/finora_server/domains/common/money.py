"""Amounts are whole minor units, as in the app. Never a float."""

import re
from collections.abc import Mapping
from dataclasses import dataclass
from typing import Final

SYMBOLS: Final[Mapping[str, str]] = {
    "AUD": "A$",
    "BRL": "R$",
    "CAD": "CA$",
    "CNY": "CN¥",
    "CZK": "Kč",
    "EUR": "€",
    "GBP": "£",
    "HKD": "HK$",
    "HUF": "Ft",
    "ILS": "₪",
    "INR": "₹",
    "JPY": "¥",
    "KRW": "₩",
    "MXN": "MX$",
    "NZD": "NZ$",
    "PHP": "₱",
    "PLN": "zł",
    "TWD": "NT$",
    "UAH": "₴",
    "USD": "$",
    "VND": "₫",
}
"""As the app writes them. The other currencies go by their code there too."""


@dataclass(frozen=True, slots=True)
class Currency:
    code: str
    scale: int
    symbol: str = ""


class NotAnAmountError(ValueError):
    pass


_AMOUNT = re.compile(r"(\d{1,15})(?:([.,])(\d{1,4}))?")


def parse_amount(text: str, currency: Currency) -> int:
    """Reads "125.95", "125,95" or "125.95 PLN". What could be read in two ways, such as "1,000", is refused and not guessed;
    so is another currency.
    """
    number = text.strip()
    for unit in (currency.code, currency.symbol):
        if unit:
            number = re.sub(rf"^{re.escape(unit)}|{re.escape(unit)}$", "", number, flags=re.IGNORECASE).strip()
    found = _AMOUNT.fullmatch(number)
    if not found:
        raise NotAnAmountError(f'"{text[:40]}" is not an amount in {currency.code}. Write it like 1250.50, without separators')
    whole, separator, decimals = found.group(1), found.group(2), found.group(3) or ""
    if len(decimals) > (2 if separator == "," else max(2, currency.scale)):
        raise NotAnAmountError(f'"{text[:40]}" can be read in two ways. Write it like 1250.50, without separators')
    if decimals[currency.scale :].strip("0"):
        raise NotAnAmountError(f"{currency.code} has only {currency.scale} decimals")
    minor = int(whole + decimals[: currency.scale].ljust(currency.scale, "0"))
    if minor <= 0:
        raise NotAnAmountError("The amount has to be more than 0")
    return minor


def plain(minor: int, currency: Currency) -> str:
    """12595 → "125.95"."""
    digits = str(abs(minor)).rjust(currency.scale + 1, "0")
    text = f"{digits[: -currency.scale]}.{digits[-currency.scale :]}" if currency.scale else digits
    return f"-{text}" if minor < 0 else text


def with_code(minor: int, currency: Currency) -> str:
    return f"{plain(minor, currency)} {currency.code}"


def with_symbol(minor: int, currency: Currency) -> str:
    return f"{plain(minor, currency)} {currency.symbol or currency.code}"
