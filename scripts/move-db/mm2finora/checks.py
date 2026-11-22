"""Post-write verification: the app's InvariantChecker SQL (ported verbatim) plus import-specific checks."""
from __future__ import annotations

import sqlite3
from pathlib import Path

from .source import MmData
from .mapping import ACCOUNT_ALIASES, DROPPED_UIDS, MERGED_UIDS
from .transform import TransformResult

# Ported verbatim from InvariantChecker.kt. Each query returns one row per violation.
INVARIANTS: list[tuple[str, str]] = [
    (
        "opening balance fields",
        """
        SELECT 'operation ' || o.id FROM operation o
        LEFT JOIN ledger_entry e ON e.operation_id = o.id
        WHERE o.type = 'OPENING_BALANCE'
        GROUP BY o.id
        HAVING o.opening_account_id IS NULL
            OR o.category_id IS NOT NULL
            OR COUNT(e.id) <> 1
            OR MIN(e.account_id) <> o.opening_account_id
            OR MIN(e.amount_minor) = 0
        """,
    ),
    (
        "opening_account_id on non-opening operation",
        """
        SELECT 'operation ' || id FROM operation
        WHERE type <> 'OPENING_BALANCE' AND opening_account_id IS NOT NULL
        """,
    ),
    (
        "tag on opening balance",
        """
        SELECT 'operation ' || ot.operation_id FROM operation_tag ot
        JOIN operation o ON o.id = ot.operation_id
        WHERE o.type = 'OPENING_BALANCE'
        """,
    ),
    (
        "ledger occurred_at mismatch",
        """
        SELECT 'entry ' || e.id FROM ledger_entry e
        JOIN operation o ON o.id = e.operation_id
        WHERE e.occurred_at <> o.occurred_at
        """,
    ),
    (
        "income entry not positive",
        """
        SELECT 'operation ' || o.id FROM operation o
        JOIN ledger_entry e ON e.operation_id = o.id
        GROUP BY o.id HAVING o.type = 'INCOME' AND (COUNT(e.id) <> 1 OR MIN(e.amount_minor) <= 0)
        """,
    ),
    (
        "expense entry not negative",
        """
        SELECT 'operation ' || o.id FROM operation o
        JOIN ledger_entry e ON e.operation_id = o.id
        GROUP BY o.id HAVING o.type = 'EXPENSE' AND (COUNT(e.id) <> 1 OR MAX(e.amount_minor) >= 0)
        """,
    ),
    (
        "transfer shape",
        """
        SELECT 'operation ' || o.id FROM operation o
        LEFT JOIN ledger_entry e ON e.operation_id = o.id
        GROUP BY o.id HAVING o.type = 'TRANSFER'
            AND (COUNT(e.id) <> 2 OR COUNT(DISTINCT e.account_id) <> 2)
        """,
    ),
    (
        "transfer entries have invalid signs",
        """
        SELECT 'operation ' || o.id FROM operation o
        JOIN ledger_entry e ON e.operation_id = o.id
        GROUP BY o.id HAVING o.type = 'TRANSFER'
            AND (MIN(e.amount_minor) >= 0 OR MAX(e.amount_minor) <= 0)
        """,
    ),
    (
        "category type mismatch",
        """
        SELECT 'operation ' || o.id FROM operation o
        JOIN category c ON c.id = o.category_id
        WHERE c.type <> o.type
        """,
    ),
    (
        "child category type differs from parent",
        """
        SELECT 'category ' || c.id FROM category c
        JOIN category p ON p.id = c.parent_id
        WHERE p.type <> c.type
        """,
    ),
    (
        "opening balance dated after an entry",
        """
        SELECT 'account ' || o.opening_account_id FROM operation o
        WHERE o.type = 'OPENING_BALANCE' AND EXISTS (
            SELECT 1 FROM ledger_entry e
            WHERE e.account_id = o.opening_account_id
              AND e.operation_id <> o.id
              AND e.occurred_at < o.occurred_at
        )
        """,
    ),
    # chain(start_id, cur_id, depth): cur_id is the depth-th ancestor of start_id. Bounded at 5,
    # so it terminates on any data, including cycles.
    (
        "category deeper than 3 levels",
        """
        WITH RECURSIVE chain(start_id, cur_id, depth) AS (
            SELECT id, parent_id, 1 FROM category
            UNION ALL
            SELECT chain.start_id, c.parent_id, chain.depth + 1
            FROM chain JOIN category c ON c.id = chain.cur_id
            WHERE chain.depth < 5
        )
        SELECT DISTINCT 'category ' || start_id FROM chain
        WHERE depth = 3 AND cur_id IS NOT NULL
        """,
    ),
    (
        "category cycle",
        """
        WITH RECURSIVE chain(start_id, cur_id, depth) AS (
            SELECT id, parent_id, 1 FROM category
            UNION ALL
            SELECT chain.start_id, c.parent_id, chain.depth + 1
            FROM chain JOIN category c ON c.id = chain.cur_id
            WHERE chain.depth < 5
        )
        SELECT DISTINCT 'category ' || start_id FROM chain
        WHERE cur_id = start_id
        """,
    ),
    (
        "exchange_rate same currency",
        """
        SELECT base_currency || '/' || quote_currency FROM exchange_rate
        WHERE base_currency = quote_currency
        """,
    ),
    (
        "exchange_rate invalid rate",
        """
        SELECT base_currency || '/' || quote_currency FROM exchange_rate
        WHERE rate GLOB '*[^0-9.]*' OR rate GLOB '*.*.*' OR rate NOT GLOB '*[1-9]*'
        """,
    ),
    (
        "exchange_rate invalid quote date",
        """
        SELECT base_currency || '/' || quote_currency FROM exchange_rate
        WHERE quote_date NOT GLOB '[0-9][0-9][0-9][0-9]-[0-9][0-9]-[0-9][0-9]'
        """,
    ),
    (
        "exchange_rate blank source",
        """
        SELECT base_currency || '/' || quote_currency FROM exchange_rate
        WHERE trim(source) = ''
        """,
    ),
    (
        "recurring amount not positive",
        """
        SELECT 'schedule ' || id FROM recurring_schedule
        WHERE amount_minor <= 0
        """,
    ),
    (
        "recurring bad interval",
        """
        SELECT 'schedule ' || id FROM recurring_schedule
        WHERE interval_count < 1 OR interval_count > 365
        """,
    ),
    (
        "recurring end before start",
        """
        SELECT 'schedule ' || id FROM recurring_schedule
        WHERE end_date IS NOT NULL AND end_date < start_date
        """,
    ),
    (
        "recurring next out of range",
        """
        SELECT 'schedule ' || id FROM recurring_schedule
        WHERE next_date IS NOT NULL AND (next_date < start_date OR (end_date IS NOT NULL AND next_date > end_date))
        """,
    ),
    (
        "recurring open-ended without next",
        """
        SELECT 'schedule ' || id FROM recurring_schedule
        WHERE next_date IS NULL AND end_date IS NULL
        """,
    ),
    (
        "recurring category type mismatch",
        """
        SELECT 'schedule ' || s.id FROM recurring_schedule s
        JOIN category c ON c.id = s.category_id
        WHERE c.type <> s.kind
        """,
    ),
    (
        "recurring occurrence not before next",
        """
        SELECT 'occurrence ' || o.id FROM recurring_occurrence o
        JOIN recurring_schedule s ON s.id = o.schedule_id
        WHERE s.next_date IS NOT NULL AND o.occurrence_date >= s.next_date
        """,
    ),
    (
        "recurring skipped with operation",
        """
        SELECT 'occurrence ' || id FROM recurring_occurrence
        WHERE status = 'SKIPPED' AND operation_id IS NOT NULL
        """,
    ),
    (
        "recurring generated operation mismatch",
        """
        SELECT 'occurrence ' || ro.id FROM recurring_occurrence ro
        JOIN recurring_schedule s ON s.id = ro.schedule_id
        JOIN operation o ON o.id = ro.operation_id
        WHERE ro.operation_id IS NOT NULL AND o.type <> s.kind
        """,
    ),
    (
        "account status domain",
        """
        SELECT 'account ' || id FROM account
        WHERE status NOT IN ('ACTIVE', 'ARCHIVED')
        """,
    ),
    (
        "category type domain",
        """
        SELECT 'category ' || id FROM category
        WHERE type NOT IN ('INCOME', 'EXPENSE', 'TRANSFER')
        """,
    ),
    (
        "operation type domain",
        """
        SELECT 'operation ' || id FROM operation
        WHERE type NOT IN ('INCOME', 'EXPENSE', 'TRANSFER', 'OPENING_BALANCE')
        """,
    ),
    (
        "recurring kind domain",
        """
        SELECT 'schedule ' || id FROM recurring_schedule
        WHERE kind NOT IN ('INCOME', 'EXPENSE')
        """,
    ),
    (
        "recurring unit domain",
        """
        SELECT 'schedule ' || id FROM recurring_schedule
        WHERE unit NOT IN ('DAY', 'WEEK', 'MONTH', 'YEAR')
        """,
    ),
    (
        "recurring status domain",
        """
        SELECT 'schedule ' || id FROM recurring_schedule
        WHERE status NOT IN ('ACTIVE', 'PAUSED')
        """,
    ),
    (
        "recurring occurrence status domain",
        """
        SELECT 'occurrence ' || id FROM recurring_occurrence
        WHERE status NOT IN ('GENERATED', 'SKIPPED')
        """,
    ),
    (
        "ledger amount storage class",
        """
        SELECT 'entry ' || id FROM ledger_entry
        WHERE typeof(amount_minor) <> 'integer'
        """,
    ),
    (
        "timestamp storage class",
        """
        SELECT 'operation ' || id FROM operation
        WHERE typeof(occurred_at) <> 'integer'
           OR typeof(created_at) <> 'integer'
           OR typeof(updated_at) <> 'integer'
        UNION
        SELECT 'entry ' || id FROM ledger_entry
        WHERE typeof(occurred_at) <> 'integer'
        """,
    ),
    (
        "recurring storage class",
        """
        SELECT 'schedule ' || id FROM recurring_schedule
        WHERE typeof(amount_minor) <> 'integer'
           OR typeof(start_date) <> 'integer'
           OR typeof(interval_count) <> 'integer'
           OR (end_date IS NOT NULL AND typeof(end_date) <> 'integer')
           OR (next_date IS NOT NULL AND typeof(next_date) <> 'integer')
        """,
    ),
]


def verify(out_path: Path, mm: MmData, result: TransformResult) -> list[str]:
    """Checks the written backup; an empty list means it is good."""
    problems: list[str] = []
    con = sqlite3.connect(f"file:{out_path.as_posix()}?mode=ro", uri=True)
    try:
        expected_ops = len(mm.transactions) + len(mm.transfers) - len(result.skipped)
        (ops,) = con.execute("SELECT COUNT(*) FROM operation").fetchone()
        if ops != expected_ops:
            problems.append(f"operation count: expected {expected_ops}, found {ops}")

        # Expected Finora balance per account key: MM balances of every source folded into it,
        # with the skipped expenses added back.
        expected: dict[str, int] = {}
        titles: dict[str, str] = {}
        for acc in mm.accounts:
            if acc.uid in MERGED_UIDS:
                continue
            if acc.uid in DROPPED_UIDS:
                if mm.balances.get(acc.uid, 0):
                    problems.append(f"balance of {acc.title}: dropped account is not empty")
                continue
            key = ACCOUNT_ALIASES.get(acc.uid, acc.uid)
            expected[key] = expected.get(key, 0) + mm.balances.get(acc.uid, 0)
            titles.setdefault(key, acc.title)
        for t in result.skipped:
            key = ACCOUNT_ALIASES.get(t.account_uid, t.account_uid)
            expected[key] = expected.get(key, 0) + abs(t.amount_minor)

        account_ids = {a.key: i for i, a in enumerate(result.accounts, start=1)}
        for key, want in expected.items():
            if key not in account_ids:
                problems.append(f"balance of {titles[key]}: account missing from output")
                continue
            (actual,) = con.execute(
                "SELECT COALESCE(SUM(amount_minor), 0) FROM ledger_entry WHERE account_id = ?",
                (account_ids[key],)).fetchone()
            if actual != want:
                problems.append(f"balance of {titles[key]}: expected {want} minor, got {actual}")

        for row in con.execute("PRAGMA foreign_key_check").fetchall():
            problems.append(f"foreign key violation: {row}")

        for name, sql in INVARIANTS:
            for (subject,) in con.execute(sql).fetchall():
                problems.append(f"{name}: {subject}")

        (version,) = con.execute("PRAGMA user_version").fetchone()
        if version != 4:
            problems.append(f"user_version: expected 4, got {version}")
    finally:
        con.close()
    return problems
