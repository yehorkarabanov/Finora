"""Markdown report of what the conversion did."""
from __future__ import annotations

from collections import Counter
from pathlib import Path

from . import mapping as m
from .source import MmData
from .transform import MERGED_KEY, TransformResult


def _money(minor: int) -> str:
    sign = "-" if minor < 0 else ""
    return f"{sign}{abs(minor) // 100}.{abs(minor) % 100:02d}"


def render_report(mm: MmData, result: TransformResult, out_db: Path, removed_count: int = 0,
                  removed_transfers: int = 0) -> str:
    L: list[str] = ["# MoneyManager to Finora import report", ""]
    L += [f"Output: `{out_db.name}`", ""]

    L += ["## Totals", "",
          f"- Transactions: {len(mm.transactions)}",
          f"- Transfers: {len(mm.transfers)}",
          f"- Operations written: {len(result.operations)}",
          f"- Accounts: {len(result.accounts)}",
          f"- Categories used: {len(result.category_counts)}",
          f"- Tags: {len(result.tags)}", ""]

    L += ["## Finora categories", "", "| Category | Operations |", "|---|---|"]
    for key, n in sorted(result.category_counts.items()):
        L.append(f"| {key} | {n} |")
    L.append("")

    tag_counts = Counter(t for op in result.operations for t in op.tags)
    renames: dict[str, list[str]] = {}
    for tg in mm.tags:
        if tg.name in m.TAG_RENAMES:
            renames.setdefault(m.TAG_RENAMES[tg.name], []).append(tg.name)
    L += ["## Tags", "", "| Finora tag | MM names | Operations |", "|---|---|---|"]
    for new, olds in sorted(renames.items()):
        if new in tag_counts:
            L.append(f"| {new} | {', '.join(sorted(olds))} | {tag_counts[new]} |")
    L.append("")

    L += ["## Accounts", "", "| MoneyManager | Finora | Currency | Type | Color |", "|---|---|---|---|---|"]
    mm_names = {a.uid: a.title for a in mm.accounts}
    merged_names = ", ".join(sorted(mm_names[u] for u in m.MERGED_UIDS if u in mm_names))
    folded: dict[str, list[str]] = {}
    for src_uid, dst_uid in m.ACCOUNT_ALIASES.items():
        if src_uid in mm_names:
            folded.setdefault(dst_uid, []).append(mm_names[src_uid])
    for fa in result.accounts:
        src = merged_names if fa.key == MERGED_KEY else ", ".join(
            [mm_names.get(fa.key, fa.key), *sorted(folded.get(fa.key, []))])
        L.append(f"| {src} | {fa.name} | {fa.currency} | {fa.type} | #{fa.color & 0xFFFFFF:06X} |")
    L.append("")

    pockets = sum(e.amount_minor for op in result.operations for e in op.entries
                  if e.account_key == MERGED_KEY)
    L += ["## Cash in pockets conversions", "",
          "| Date | UAH | How | Mid | Rate date | PLN |", "|---|---|---|---|---|---|"]
    for c in result.conversions:
        mid = format(c.mid, "f") if c.mid is not None else ""
        rd = c.rate_date.isoformat() if c.rate_date else ""
        L.append(f"| {c.date.isoformat()} | {_money(c.uah_minor)} | {c.how} | {mid} | {rd} | {_money(c.pln_minor)} |")
    L += ["", f"Cash in pockets final balance: {_money(pockets)} PLN", ""]

    L += ["## Conflicts", ""]
    L += [f"- {c}" for c in result.conflicts] or ["None."]
    L.append("")

    dropped = [a.title for a in mm.accounts if a.uid in m.DROPPED_UIDS]
    L += ["## Dropped accounts (empty)", ""]
    L += [f"- {t}" for t in dropped] or ["None."]
    L.append("")

    removed_accts = [a.title for a in mm.accounts if a.removed and a.uid not in m.DROPPED_UIDS]
    L += ["## MoneyManager removed accounts imported as active", ""]
    L += [f"- {t}" for t in removed_accts] or ["None."]
    L.append("")

    L += ["## Skipped rows", "",
          "MoneyManager-deleted (isRemoved=1) rows:", "",
          f"- Transactions: {removed_count}",
          f"- Transfers: {removed_transfers}", "",
          "Uncategorized expenses on investment accounts (money stays in the account):", ""]
    L += [f"- {t.date.isoformat()} {mm_names.get(t.account_uid, t.account_uid)}: "
          f"{_money(abs(t.amount_minor))} {t.currency}" for t in result.skipped] or ["None."]
    L.append("")
    return "\n".join(L)
