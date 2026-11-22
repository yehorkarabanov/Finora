"""Transforms MoneyManager data into the Finora model (accounts, categories, operations)."""
from __future__ import annotations

import re
from dataclasses import dataclass
from datetime import date, datetime, time, timedelta, timezone
from decimal import Decimal
from zoneinfo import ZoneInfo

from . import mapping as m
from .rates import uah_to_pln
from .source import MmAccount, MmData, MmTransaction, MmTransfer

MERGED_KEY = "cash-in-pockets"
WARSAW = ZoneInfo("Europe/Warsaw")
EPOCH = datetime(1970, 1, 1, tzinfo=timezone.utc)


class MappingError(Exception):
    pass


@dataclass(frozen=True)
class FAccount:
    key: str
    name: str
    currency: str
    type: str
    icon: str
    color: int
    created_at: int


@dataclass(frozen=True)
class FCategory:
    key: str
    name: str
    type: str
    icon: str
    color: int
    parent_key: str | None


@dataclass(frozen=True)
class FEntry:
    account_key: str
    currency: str
    amount_minor: int


@dataclass(frozen=True)
class FOperation:
    type: str
    occurred_at: int
    category_key: str | None
    description: str | None
    created_at: int
    updated_at: int
    entries: tuple[FEntry, ...]
    tags: tuple[str, ...]
    source_uid: str


@dataclass(frozen=True)
class Conversion:
    source_uid: str
    date: date
    uah_minor: int
    mid: Decimal | None
    rate_date: date | None
    pln_minor: int
    how: str  # "nbp" | "exact-real" | "exact-transfer-leg"


@dataclass(frozen=True)
class TransformResult:
    accounts: tuple[FAccount, ...]
    categories: tuple[FCategory, ...]
    tags: tuple[str, ...]
    operations: tuple[FOperation, ...]
    conversions: tuple[Conversion, ...]
    conflicts: list[str]
    category_counts: dict[str, int]
    skipped: tuple[MmTransaction, ...] = ()


def _ms(iso: str) -> int:
    dt = datetime.fromisoformat(iso.replace("Z", "+00:00"))
    if dt.tzinfo is None:
        dt = dt.replace(tzinfo=timezone.utc)
    return (dt - EPOCH) // timedelta(milliseconds=1)


def _fmt_minor(n: int) -> str:
    sign = "-" if n < 0 else ""
    n = abs(n)
    return f"{sign}{n // 100}.{n % 100:02d}"


def _join(comment: str | None, note: str) -> str | None:
    text = (comment or "").strip()
    if text:
        return text + note
    return note.lstrip() if note else None


def _cat_key(type_: str, path: str) -> str:
    return f"{type_}:{path}"


def build_categories() -> tuple[FCategory, ...]:
    out: list[FCategory] = []
    for type_, tops in m.DEFAULTS.items():
        for top in tops:
            top_key = _cat_key(type_, top.name)
            out.append(FCategory(top_key, top.name, type_, top.icon, top.color, None))
            kids = list(top.children) + list(m.EXTENSIONS.get((type_, top.name), ()))
            for kid in kids:
                out.append(FCategory(f"{top_key}/{kid.name}", kid.name, type_, kid.icon, kid.color, top_key))
        for ext in m.EXTENSIONS.get((type_, ""), ()):
            out.append(FCategory(_cat_key(type_, ext.name), ext.name, type_, ext.icon, ext.color, None))
    return tuple(out)


def _is_merged(uid: str) -> bool:
    return uid in m.MERGED_UIDS


def _fkey(uid: str) -> str:
    return MERGED_KEY if _is_merged(uid) else m.ACCOUNT_ALIASES.get(uid, uid)


_CURRENCY_SUFFIX = re.compile(r"\s*\([A-Z]{3}\)$")


def account_name(title: str) -> str:
    """'My Erste(PLN)' -> 'My Erste'; currency lives in its own field."""
    return _CURRENCY_SUFFIX.sub("", title).strip() or title


def is_skipped(t: MmTransaction, accounts: dict[str, MmAccount]) -> bool:
    """Uncategorized expenses on investment accounts: they only zeroed the balance in MM."""
    acc = accounts.get(t.account_uid)
    return (acc is not None and acc.icon == "investments" and t.type == "Expense"
            and t.category_uid is None)


def conversion_dates(mm: MmData) -> set[date]:
    out: set[date] = set()
    for t in mm.transactions:
        if _is_merged(t.account_uid) and not (t.real_currency == "PLN" and t.real_amount_minor is not None):
            out.add(t.date)
    for tr in mm.transfers:
        if _is_merged(tr.from_uid) and not _is_merged(tr.to_uid) and tr.to_currency != "PLN":
            out.add(tr.date)
        elif _is_merged(tr.to_uid) and not _is_merged(tr.from_uid) and tr.from_currency != "PLN":
            out.add(tr.date)
    return out


def _build_accounts(mm: MmData) -> tuple[FAccount, ...]:
    keyed: list[tuple[tuple[int, str], FAccount]] = []
    merged = [a for a in mm.accounts if _is_merged(a.uid)]
    by_uid = {a.uid: a for a in mm.accounts}
    for src, dst in m.ACCOUNT_ALIASES.items():
        if src in by_uid and (dst not in by_uid or by_uid[src].currency != by_uid[dst].currency):
            raise MappingError(f"Account alias {src} -> {dst}: target missing or currency differs")
    for a in mm.accounts:
        if _is_merged(a.uid) or a.uid in m.DROPPED_UIDS or a.uid in m.ACCOUNT_ALIASES:
            continue
        if a.icon not in m.ACCOUNT_KIND:
            raise MappingError(f"Account {a.uid} ({a.title}): unknown icon {a.icon!r}")
        type_, icon = m.ACCOUNT_KIND[a.icon]
        keyed.append(((a.position, a.uid), FAccount(
            a.uid, account_name(a.title), a.currency, type_, icon,
            m.nearest_palette_color(a.color), _ms(a.created))))
    if merged:
        earliest = min(merged, key=lambda a: (a.created, a.uid))
        name, currency, type_, icon = m.MERGED_ACCOUNT
        keyed.append(((earliest.position, earliest.uid), FAccount(
            MERGED_KEY, name, currency, type_, icon,
            m.nearest_palette_color(earliest.color), _ms(earliest.created))))
    keyed.sort(key=lambda kv: kv[0])
    return tuple(a for _, a in keyed)


def transform(mm: MmData, rates) -> TransformResult:
    accounts = _build_accounts(mm)
    mm_acc: dict[str, MmAccount] = {a.uid: a for a in mm.accounts}
    cat_by_uid = {c.uid: c for c in mm.categories}
    tag_by_uid = {t.uid: t for t in mm.tags}

    rules: dict[tuple[str, str], list[tuple[str | None, str]]] = {}
    for rtype, title, tag, path in m.CATEGORY_RULES:
        rules.setdefault((rtype, title), []).append((tag, path))

    # --- resolve categories and tags of live transactions, collecting every unknown ---
    unknown_cats: list[str] = []
    unknown_tags: list[str] = []
    resolved: dict[str, tuple[str | None, tuple[str, ...]]] = {}
    conflicts: list[str] = []
    for t in mm.transactions:
        names: list[str] = []
        for tu in t.tag_uids:
            tg = tag_by_uid.get(tu)
            if tg is None:
                label = f"{tu} (missing)"
                if label not in unknown_tags:
                    unknown_tags.append(label)
                continue
            if tg.name not in m.TAG_RENAMES:
                if tg.name not in unknown_tags:
                    unknown_tags.append(tg.name)
                continue
            names.append(tg.name)
        renamed = tuple(sorted({m.TAG_RENAMES[n] for n in names}))

        key: str | None = None
        if t.category_uid is not None:
            cat = cat_by_uid.get(t.category_uid)
            if cat is None:
                label = f"{t.category_uid} (missing)"
                if label not in unknown_cats:
                    unknown_cats.append(label)
            else:
                crules = rules.get((cat.type, cat.title))
                plain = next((p for tg, p in crules or [] if tg is None), None)
                if plain is None:
                    label = f"{cat.type}/{cat.title}"
                    if label not in unknown_cats:
                        unknown_cats.append(label)
                else:
                    matches = [(tg, p) for tg, p in crules if tg is not None and tg in names]
                    path = plain
                    if matches:
                        path = matches[0][1]
                        other = next((p for _, p in matches[1:] if p != path), None)
                        if other is not None:
                            conflicts.append(
                                f"{t.uid} {t.date.isoformat()}: chose {path}, ignored {other}")
                    key = _cat_key("INCOME" if cat.type == "Income" else "EXPENSE", path)
        resolved[t.uid] = (key, renamed)
    if unknown_cats or unknown_tags:
        parts = []
        if unknown_cats:
            parts.append("unknown categories: " + ", ".join(unknown_cats))
        if unknown_tags:
            parts.append("unknown tags: " + ", ".join(unknown_tags))
        raise MappingError("; ".join(parts))

    # --- dropped accounts must be empty ---
    used = [t.account_uid for t in mm.transactions]
    used += [u for tr in mm.transfers for u in (tr.from_uid, tr.to_uid)]
    busy = sorted({mm_acc[u].title if u in mm_acc else u for u in used if u in m.DROPPED_UIDS})
    if busy:
        raise MappingError("dropped accounts have live rows: " + ", ".join(busy))

    # --- build items ---
    skipped = tuple(t for t in mm.transactions if is_skipped(t, mm_acc))
    items: list[tuple[date, str, str, object]] = []
    for t in mm.transactions:
        if is_skipped(t, mm_acc):
            continue
        items.append((t.date, t.created, t.uid, t))
    for tr in mm.transfers:
        items.append((tr.date, tr.created, tr.uid, tr))
    items.sort(key=lambda it: (it[0], it[1], it[2]))

    ops: list[FOperation] = []
    conversions: list[Conversion] = []
    counts: dict[str, int] = {}
    tags_used: set[str] = set()
    index_in_day: dict[date, int] = {}

    def occurred(d: date) -> int:
        i = index_in_day.get(d, 0)
        index_in_day[d] = i + 1
        base = datetime.combine(d, time(12, 0), tzinfo=WARSAW)
        return int(base.timestamp() * 1000) + i

    def nbp(uid: str, d: date, uah: int) -> tuple[int, str]:
        mid, rate_date = rates.rate_on(d)
        pln = uah_to_pln(abs(uah), mid)
        conversions.append(Conversion(uid, d, abs(uah), mid, rate_date, pln, "nbp"))
        return pln, f" [orig {_fmt_minor(abs(uah))} UAH @ NBP {format(mid, 'f')} {rate_date.isoformat()}]"

    for d, _, uid, item in items:
        if isinstance(item, MmTransaction):
            t = item
            if t.account_uid not in mm_acc:
                raise MappingError(f"Transaction {uid}: unknown account {t.account_uid}")
            amount, currency, note = abs(t.amount_minor), t.currency, ""
            if _is_merged(t.account_uid):
                if t.real_currency == "PLN" and t.real_amount_minor is not None:
                    amount, currency = abs(t.real_amount_minor), "PLN"
                    conversions.append(Conversion(uid, d, abs(t.amount_minor), None, None, amount, "exact-real"))
                    note = f" [orig {_fmt_minor(abs(t.amount_minor))} UAH]"
                elif t.currency != "UAH":
                    raise MappingError(f"Transaction {uid}: merged account item in {t.currency}, expected UAH")
                else:
                    amount, note = nbp(uid, d, t.amount_minor)
                    currency = "PLN"
            if t.type not in ("Income", "Expense"):
                raise MappingError(f"Transaction {uid}: unknown type {t.type!r}")
            income = t.type == "Income"
            cat_key, tags = resolved[uid]
            tags_used.update(tags)
            if cat_key is not None:
                counts[cat_key] = counts.get(cat_key, 0) + 1
            ops.append(FOperation(
                "INCOME" if income else "EXPENSE", occurred(d), cat_key, _join(t.comment, note),
                _ms(t.created), _ms(t.modified),
                (FEntry(_fkey(t.account_uid), currency, amount if income else -amount),),
                tags, uid))
        else:
            tr: MmTransfer = item
            for u in (tr.from_uid, tr.to_uid):
                if u not in mm_acc:
                    raise MappingError(f"Transfer {uid}: unknown account {u}")
            if _fkey(tr.from_uid) == _fkey(tr.to_uid):
                raise MappingError(f"Transfer {uid}: both legs map to the same Finora account")
            f_amt, f_cur = abs(tr.from_amount), tr.from_currency
            t_amt, t_cur = abs(tr.to_amount), tr.to_currency
            note = ""
            if _is_merged(tr.from_uid) or _is_merged(tr.to_uid):
                from_m = _is_merged(tr.from_uid)
                m_amt, o_amt, o_cur = (f_amt, t_amt, t_cur) if from_m else (t_amt, f_amt, f_cur)
                if o_cur == "PLN":
                    pln = o_amt
                    conversions.append(Conversion(uid, d, m_amt, None, None, pln, "exact-transfer-leg"))
                    note = f" [orig {_fmt_minor(m_amt)} UAH]"
                else:
                    m_cur = f_cur if from_m else t_cur
                    if m_cur != "UAH":
                        raise MappingError(f"Transfer {uid}: merged account leg in {m_cur}, expected UAH")
                    pln, note = nbp(uid, d, m_amt)
                if from_m:
                    f_amt, f_cur = pln, "PLN"
                else:
                    t_amt, t_cur = pln, "PLN"
            if mm_acc[tr.to_uid].icon == "investments":
                name = m.TRANSFER_INVEST
            elif f_cur != t_cur:
                name = m.TRANSFER_EXCHANGE
            else:
                name = m.TRANSFER_OWN
            cat_key = _cat_key("TRANSFER", name)
            counts[cat_key] = counts.get(cat_key, 0) + 1
            ops.append(FOperation(
                "TRANSFER", occurred(d), cat_key, _join(tr.comment, note),
                _ms(tr.created), _ms(tr.modified),
                (FEntry(_fkey(tr.from_uid), f_cur, -f_amt), FEntry(_fkey(tr.to_uid), t_cur, t_amt)),
                (), uid))

    ops.sort(key=lambda o: o.occurred_at)
    return TransformResult(
        accounts=accounts, categories=build_categories(), tags=tuple(sorted(tags_used)),
        operations=tuple(ops), conversions=tuple(conversions), conflicts=conflicts,
        category_counts=counts, skipped=skipped)
