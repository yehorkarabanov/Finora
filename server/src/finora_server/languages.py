"""The languages the server speaks to people: on the admin page, on the page of an invitation and in Telegram.

The keys of every translation are the English texts, so one that is missing shows English.
"""

import re
from collections.abc import Mapping
from typing import Literal

type Language = Literal["en", "ru", "uk"]
type Translations = Mapping[Language, Mapping[str, str]]


def language_of(wish: str | None) -> Language:
    """From `uk`, `uk-UA` or a browser's whole `uk-UA,uk;q=0.9,en;q=0.8`: the first one counts."""
    match re.split(r"[-_,;]", (wish or "").strip().lower(), maxsplit=1)[0]:
        case "ru":
            return "ru"
        case "uk":
            return "uk"
        case _:
            return "en"


def translate(translations: Translations, language: Language, text: str, values: Mapping[str, object]) -> str:
    known = translations.get(language)
    return (text if known is None else known.get(text, text)).format(**values)
