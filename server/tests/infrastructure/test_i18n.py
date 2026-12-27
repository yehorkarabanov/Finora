import re
from datetime import date

import pytest
from babel.messages.pofile import read_po

from finora_server.infrastructure import i18n
from finora_server.infrastructure.i18n import LANGUAGES, LOCALES, gettext, language_of, ngettext, speaking

TRANSLATED = [language for language in LANGUAGES if language != "en"]


@pytest.mark.parametrize("language", TRANSLATED)
def test_every_text_is_translated_with_the_same_places(language):
    """That no text of the code is missing is checked by `pybabel update --check`, see docs/development.md."""
    with (LOCALES / language / "LC_MESSAGES" / "messages.po").open("rb") as file:
        catalog = read_po(file, language, abort_invalid=True)
    messages = [m for m in catalog if m.id]
    assert len(messages) > 100
    for message in messages:
        assert not message.fuzzy, message.id
        assert not list(message.check(catalog)), message.id
        places = _places(_forms(message.id)[-1])
        for translation in _forms(message.string):
            assert translation.strip(), message.id
            assert _places(translation) == places, message.id


def _forms(text):
    """A text that goes with a number has several."""
    return [text] if isinstance(text, str) else list(text)


def _places(text):
    return set(re.findall(r"%\(\w+\)s", text))


@pytest.mark.parametrize(
    ("wishes", "language"),
    [
        (("uk-UA,uk;q=0.9,en;q=0.8",), "uk"),
        (("ru",), "ru"),
        (("de-DE,de;q=0.9",), "en"),
        ((None, "uk"), "uk"),
        (("en", "uk"), "en"),
        (("nonsense;;;", "*"), "en"),
        ((), "en"),
    ],
)
def test_the_first_language_it_speaks_counts(wishes, language):
    assert language_of(*wishes) == language


def test_each_language_has_its_own_plurals_dates_and_sizes():
    said = {}
    for language in LANGUAGES:
        with speaking(language):
            said[language] = gettext("Menu"), i18n.ago(7200), i18n.short_date(date(2026, 12, 27)), i18n.size(3_250_586)
    assert said == {
        "en": ("Menu", "2 hours ago", "Dec 27", "3.1 MB"),
        "ru": ("Меню", "2 часа назад", "27 дек.", "3,1 МБ"),
        "uk": ("Меню", "2 години тому", "27 груд.", "3,1 МБ"),
    }
    assert ngettext("one", "%(count)s many", 5, count=5) == "5 many"
