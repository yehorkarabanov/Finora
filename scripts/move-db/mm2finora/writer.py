"""Writes a TransformResult into a Finora v4 backup SQLite file (restorable via Settings > Data > Import)."""
from __future__ import annotations

import json
import os
import re
import sqlite3
import time
from pathlib import Path

from .transform import TransformResult

SCHEMA_REL = "app/schemas/com.yehor.finora.data.db.FinoraDatabase/4.json"
REGISTRY_REL = "app/src/main/java/com/yehor/finora/domain/money/CurrencyRegistry.kt"
CURRENCY_RE = re.compile(r'Entry\("([A-Z]{3})", (\d), "([^"]*)", "([^"]*)"\)')


def _create_schema(con: sqlite3.Connection, repo_root: Path) -> None:
    schema = json.loads((repo_root / SCHEMA_REL).read_text(encoding="utf-8"))["database"]
    for e in schema["entities"]:
        con.execute(e["createSql"].replace("${TABLE_NAME}", e["tableName"]))
        for i in e.get("indices", []):
            con.execute(i["createSql"].replace("${TABLE_NAME}", e["tableName"]))
    for q in schema["setupQueries"]:
        con.execute(q)
    con.execute(f"PRAGMA user_version = {int(schema['version'])}")


def _insert_currencies(con: sqlite3.Connection, repo_root: Path) -> None:
    text = (repo_root / REGISTRY_REL).read_text(encoding="utf-8")
    rows = [(m[1], int(m[2]), m[3], m[4]) for m in CURRENCY_RE.finditer(text)]
    if len(rows) < 100:
        raise RuntimeError(f"currency parse failed: found {len(rows)} entries")
    con.executemany("INSERT INTO currency VALUES (?,?,?,?)", rows)


def _insert_accounts(con: sqlite3.Connection, result: TransformResult) -> dict[str, int]:
    ids: dict[str, int] = {}
    for i, a in enumerate(result.accounts, start=1):
        con.execute(
            "INSERT INTO account (id,name,currency_code,type,icon,color,description,status,created_at)"
            " VALUES (?,?,?,?,?,?,NULL,'ACTIVE',?)",
            (i, a.name, a.currency, a.type, a.icon, a.color, a.created_at))
        ids[a.key] = i
    return ids


def _insert_categories(con: sqlite3.Connection, result: TransformResult, now_ms: int) -> dict[str, int]:
    ids: dict[str, int] = {}
    for i, c in enumerate(result.categories, start=1):
        parent = ids[c.parent_key] if c.parent_key is not None else None
        con.execute(
            "INSERT INTO category (id,name,icon,color,type,parent_id,created_at) VALUES (?,?,?,?,?,?,?)",
            (i, c.name, c.icon, c.color, c.type, parent, now_ms))
        ids[c.key] = i
    return ids


def _insert_tags(con: sqlite3.Connection, result: TransformResult, now_ms: int) -> dict[str, int]:
    ids: dict[str, int] = {}
    for i, name in enumerate(result.tags, start=1):
        con.execute("INSERT INTO tag (id,name,color,created_at) VALUES (?,?,NULL,?)", (i, name, now_ms))
        ids[name] = i
    return ids


def _insert_operations(con: sqlite3.Connection, result: TransformResult, account_ids: dict[str, int],
                       category_ids: dict[str, int], tag_ids: dict[str, int]) -> None:
    entry_id = 0
    for op_id, op in enumerate(result.operations, start=1):
        con.execute(
            "INSERT INTO operation (id,type,occurred_at,category_id,description,opening_account_id,"
            "created_at,updated_at) VALUES (?,?,?,?,?,NULL,?,?)",
            (op_id, op.type, op.occurred_at,
             category_ids[op.category_key] if op.category_key is not None else None,
             op.description, op.created_at, op.updated_at))
        for e in op.entries:
            entry_id += 1
            con.execute(
                "INSERT INTO ledger_entry (id,operation_id,account_id,currency_code,amount_minor,occurred_at)"
                " VALUES (?,?,?,?,?,?)",
                (entry_id, op_id, account_ids[e.account_key], e.currency, e.amount_minor, op.occurred_at))
        for tag in op.tags:
            con.execute("INSERT OR IGNORE INTO operation_tag VALUES (?,?)", (op_id, tag_ids[tag]))


def write_finora_db(result: TransformResult, repo_root: Path, out_path: Path,
                    now_ms: int | None = None) -> None:
    now_ms = int(time.time() * 1000) if now_ms is None else now_ms
    out_path.parent.mkdir(parents=True, exist_ok=True)
    tmp = out_path.with_suffix(".tmp")
    journal = Path(f"{tmp}-journal")
    for f in (tmp, journal):
        f.unlink(missing_ok=True)
    try:
        con = sqlite3.connect(tmp, isolation_level=None)
        try:
            con.execute("PRAGMA journal_mode = DELETE")
            con.execute("PRAGMA foreign_keys = ON")
            _create_schema(con, repo_root)
            con.execute("BEGIN")
            _insert_currencies(con, repo_root)
            account_ids = _insert_accounts(con, result)
            category_ids = _insert_categories(con, result, now_ms)
            tag_ids = _insert_tags(con, result, now_ms)
            _insert_operations(con, result, account_ids, category_ids, tag_ids)
            con.execute("COMMIT")
        finally:
            con.close()
        os.replace(tmp, out_path)
    except BaseException:
        tmp.unlink(missing_ok=True)
        journal.unlink(missing_ok=True)
        raise
