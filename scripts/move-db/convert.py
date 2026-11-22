# /// script
# requires-python = ">=3.12"
# dependencies = ["tzdata"]
# ///
"""Convert a MoneyManager .mmbackup into a Finora backup DB."""
from __future__ import annotations

import argparse
import decimal
import sqlite3
import sys
import tempfile
from pathlib import Path

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE))

from mm2finora.checks import verify  # noqa: E402
from mm2finora.rates import NbpRates, RateError  # noqa: E402
from mm2finora.report import render_report  # noqa: E402
from mm2finora.source import SourceError, load, open_backup  # noqa: E402
from mm2finora.transform import MERGED_KEY, MappingError, conversion_dates, transform  # noqa: E402
from mm2finora.writer import write_finora_db  # noqa: E402

REPO_ROOT = Path(__file__).resolve().parents[2]


def _find_backup() -> Path:
    found = sorted(HERE.glob("*.mmbackup"))
    if len(found) != 1:
        raise SourceError(f"expected exactly one *.mmbackup in {HERE}, found {len(found)}")
    return found[0]


def _removed_counts(db_path: Path) -> tuple[int, int]:
    con = sqlite3.connect(db_path)
    try:
        return (
            con.execute('SELECT COUNT(*) FROM "transaction" WHERE isRemoved = 1').fetchone()[0],
            con.execute("SELECT COUNT(*) FROM transfer WHERE isRemoved = 1").fetchone()[0],
        )
    finally:
        con.close()


def main(argv: list[str] | None = None) -> int:
    for stream in (sys.stdout, sys.stderr):
        if hasattr(stream, "reconfigure"):
            stream.reconfigure(encoding="utf-8")
    ap = argparse.ArgumentParser(description=__doc__)
    ap.add_argument("backup", nargs="?", type=Path)
    ap.add_argument("--out", type=Path, default=HERE / "out")
    args = ap.parse_args(argv)
    out_dir: Path = args.out
    out_db = out_dir / "Finora-import.db"
    report_path = out_dir / "report.md"

    try:
        backup = args.backup or _find_backup()
        with tempfile.TemporaryDirectory() as work:
            db_path = open_backup(backup, Path(work))
            mm = load(db_path)
            removed = _removed_counts(db_path)
        out_dir.mkdir(parents=True, exist_ok=True)
        rates = NbpRates(out_dir / "nbp-uah.json")
        rates.prepare(conversion_dates(mm))
        result = transform(mm, rates)
    except (RateError, MappingError, SourceError, sqlite3.Error, decimal.InvalidOperation) as e:
        print(f"error: {e}", file=sys.stderr)
        return 1

    try:
        write_finora_db(result, REPO_ROOT, out_db)
        problems = verify(out_db, mm, result)
    except (sqlite3.Error, decimal.InvalidOperation) as e:
        out_db.unlink(missing_ok=True)
        print(f"error: {e}", file=sys.stderr)
        return 1
    except BaseException:
        out_db.unlink(missing_ok=True)
        raise
    if problems:
        out_db.unlink(missing_ok=True)
        report_path.unlink(missing_ok=True)
        print("verification FAILED:", file=sys.stderr)
        for p in problems:
            print(f"  {p}", file=sys.stderr)
        return 1

    report_path.write_text(render_report(mm, result, out_db, *removed), encoding="utf-8")
    pockets = sum(e.amount_minor for op in result.operations for e in op.entries
                  if e.account_key == MERGED_KEY)
    print(f"transactions: {len(mm.transactions)}, transfers: {len(mm.transfers)}, "
          f"operations: {len(result.operations)}, accounts: {len(result.accounts)}")
    print(f"conversions: {len(result.conversions)}, conflicts: {len(result.conflicts)}")
    print(f"Cash in pockets final balance: {pockets / 100:.2f} PLN")
    print("verify: OK")
    print(f"wrote {out_db} and {report_path}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
