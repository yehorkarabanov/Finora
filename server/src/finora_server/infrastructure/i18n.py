"""The languages the server speaks to people: on the admin page, on the page of an invitation and in Telegram.

The texts in the code are English. Their translations are in `locales/<language>/LC_MESSAGES/messages.po`, the usual files of gettext,
which every program for translators opens. After a change of a text: see docs/development.md.
"""

from collections.abc import Generator
from contextlib import contextmanager
from contextvars import ContextVar
from datetime import UTC, date, datetime, timedelta
from functools import cache
from io import BytesIO
from pathlib import Path
from typing import Final, Literal

from babel import negotiate_locale
from babel.dates import format_datetime, format_skeleton, format_timedelta
from babel.messages.mofile import write_mo
from babel.messages.pofile import read_po
from babel.support import NullTranslations, Translations
from babel.units import format_unit

type Language = Literal["en", "ru", "uk"]

LANGUAGES: Final[tuple[Language, ...]] = ("en", "ru", "uk")
LOCALES: Final = Path(__file__).parent.parent / "locales"
_KB, _MB = 1024, 1024 * 1024

_current: ContextVar[Language] = ContextVar("language", default="en")


def language_of(*wishes: str | None) -> Language:
    """From `uk`, `uk-UA` or a browser's whole `uk-UA,uk;q=0.9,en;q=0.8`. The first one that the server speaks counts."""
    preferred = [part.partition(";")[0].strip() for wish in wishes for part in (wish or "").split(",")]
    found = (negotiate_locale(preferred, LANGUAGES, sep="-") or "en").lower()
    return next((language for language in LANGUAGES if language == found), "en")


@contextmanager
def speaking(language: Language) -> Generator[None]:
    """Everything said inside is in [language]."""
    before = _current.set(language)
    try:
        yield
    finally:
        _current.reset(before)


def current_language() -> Language:
    return _current.get()


@cache
def _translations(language: Language) -> NullTranslations:
    """Compiled here and not when the program is built: so there is no second file that could be out of date."""
    file = LOCALES / language / "LC_MESSAGES" / "messages.po"
    if not file.exists():
        return NullTranslations()
    compiled = BytesIO()
    with file.open("rb") as source:
        write_mo(compiled, read_po(source, language))
    compiled.seek(0)
    return Translations(compiled)


def gettext(text: str, /, **values: object) -> str:
    """[text] in the current language, with `%(name)s` filled in from [values]."""
    said = _translations(_current.get()).gettext(text)
    return said % values if values else said


def ngettext(one: str, many: str, count: int, /, **values: object) -> str:
    """The form that goes with [count]: Russian and Ukrainian have three of them."""
    said = _translations(_current.get()).ngettext(one, many, count)
    return said % values if values else said


def gettext_noop(text: str) -> str:
    """Only marks a text that is translated later, where it is shown."""
    return text


# Dates, times and sizes, the way each language writes them.


def ago(seconds: float) -> str:
    """Such as "5 minutes ago"."""
    return format_timedelta(-timedelta(seconds=max(seconds, 1)), granularity="minute", add_direction=True, locale=_current.get())


def lasting(seconds: float) -> str:
    """Such as "5 minutes"."""
    return format_timedelta(timedelta(seconds=seconds), threshold=1.5, locale=_current.get())


def short_date(day: date) -> str:
    return format_skeleton("MMMd", datetime(day.year, day.month, day.day, tzinfo=UTC), locale=_current.get())


def date_and_time(at: float) -> str:
    return f"{format_datetime(datetime.fromtimestamp(at, UTC), locale=_current.get())} UTC"


def size(count: int) -> str:
    """Of [count] bytes."""
    unit, amount, digits = ("megabyte", count / _MB, "0.0") if count >= _MB else ("kilobyte", -(-count // _KB), "0")
    return format_unit(amount, f"digital-{unit}", "short", format=f"#,##{digits}", locale=_current.get())
