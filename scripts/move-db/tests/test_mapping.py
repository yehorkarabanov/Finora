import re
from pathlib import Path

from mm2finora import mapping as m

ROOT = Path(__file__).resolve().parents[3]
APP = ROOT / "app/src/main/java/com/yehor/finora"


def _read(p):
    return p.read_text(encoding="utf-8")


def _walk(cats):
    for c in cats:
        yield c
        yield from _walk(c.children)


def test_defaults_match_kotlin():
    text = _read(APP / "domain/category/DefaultCategories.kt")
    expected = re.findall(r'DefaultCategory\(\s*"([^"]+)",\s*"([^"]+)"', text)
    actual = [(c.name, c.icon) for t in ("EXPENSE", "INCOME", "TRANSFER") for c in _walk(m.DEFAULTS[t])]
    assert actual == expected


def test_default_colors_match_kotlin():
    text = _read(APP / "domain/category/DefaultCategories.kt")
    consts = {n: int(v, 16) for n, v in re.findall(r"const val (\w+) = 0x([0-9A-F]+)L", text)}
    found = re.findall(r'DefaultCategory\(\s*"[^"]+",\s*"[^"]+",\s*(\w+)', text)
    actual = [c.color for t in ("EXPENSE", "INCOME", "TRANSFER") for c in _walk(m.DEFAULTS[t])]
    assert actual == [consts[n] for n in found]


def test_palette_matches_kotlin():
    text = _read(APP / "ui/common/ColorPalette.kt")
    expected = [int("0xFF" + h, 16) for h in re.findall(r"0xFF([0-9A-F]{6})L, //", text)]
    assert len(expected) == 28
    assert list(m.PALETTE) == expected


def test_nearest_palette_exact_and_near():
    for c in m.PALETTE:
        assert m.nearest_palette_color(c) == c
    assert m.nearest_palette_color(4280431826) in m.PALETTE
    assert m.nearest_palette_color(0xFFDD2828) == 0xFFDC2626


def _resolve(t, path):
    top, _, child = path.partition("/")
    tops = {c.name: c for c in m.DEFAULTS[t]}
    assert top in tops, path
    if not child:
        return
    kids = [c.name for c in tops[top].children] + [c.name for c in m.EXTENSIONS.get((t, top), ())]
    assert child in kids, path


def test_every_rule_path_exists():
    assert m.CATEGORY_RULES
    for mm_type, _title, _tag, path in m.CATEGORY_RULES:
        t = {"Expense": "EXPENSE", "Income": "INCOME"}[mm_type]
        if t == "INCOME" and path in {c.name for c in m.EXTENSIONS.get(("INCOME", ""), ())}:
            continue
        _resolve(t, path)


def test_extension_icons_exist():
    keys = set(re.findall(r'"([a-z_]+)"', _read(APP / "designsystem/icon/IconKeys.kt")))
    icons = {c.icon for t in m.DEFAULTS.values() for c in _walk(t)}
    icons |= {c.icon for v in m.EXTENSIONS.values() for c in v}
    assert icons <= keys, icons - keys


def test_tag_merges():
    r = m.TAG_RENAMES
    assert r["Общага"] == r["Dormitory"] == "Dormitory"
    assert r["врач"] == r["врачи"] == r["Doctor"] == "Doctor"
    assert r["temu"] == r["Temu"] == "Temu"
    assert r["Бедронка"] == "Biedronka"
    assert r["Жабка"] == "Żabka"
    assert r["Play (phone)"] == "Play"
    assert r["Polish"] == "Polish"


def test_rule_order_tag_before_plain():
    rules = m.CATEGORY_RULES
    seen_plain = set()
    for t, title, tag, _p in rules:
        if tag is None:
            seen_plain.add((t, title))
        else:
            assert (t, title) not in seen_plain


def test_misc_constants():
    assert m.ACCOUNT_KIND["purse"] == ("CASH", "wallet")
    assert len(m.MERGED_UIDS) == 2
    assert m.MERGED_ACCOUNT == ("Cash in pockets", "PLN", "CASH", "wallet")
