"""Reads a MoneyManager .mmbackup (SQLite inside a ZIP with an 8-byte prefix)."""
from __future__ import annotations

import sqlite3
import zipfile
from dataclasses import dataclass
from datetime import date
from pathlib import Path


class SourceError(Exception):
    pass


@dataclass(frozen=True)
class MmAccount:
    uid: str
    title: str
    icon: str
    color: int
    currency: str
    removed: bool
    position: int
    created: str


@dataclass(frozen=True)
class MmCategory:
    uid: str
    title: str
    type: str  # "Income" | "Expense"
    removed: bool


@dataclass(frozen=True)
class MmTag:
    uid: str
    name: str
    removed: bool


@dataclass(frozen=True)
class MmTransaction:
    uid: str
    type: str
    amount_minor: int  # in the account currency
    currency: str
    real_amount_minor: int | None
    real_currency: str | None
    date: date
    created: str
    modified: str
    comment: str | None
    account_uid: str
    category_uid: str | None
    tag_uids: tuple[str, ...]


@dataclass(frozen=True)
class MmTransfer:
    uid: str
    date: date
    created: str
    modified: str
    comment: str | None
    from_uid: str
    from_amount: int
    from_currency: str
    to_uid: str
    to_amount: int
    to_currency: str


@dataclass(frozen=True)
class MmData:
    accounts: tuple[MmAccount, ...]
    categories: tuple[MmCategory, ...]
    tags: tuple[MmTag, ...]
    transactions: tuple[MmTransaction, ...]
    transfers: tuple[MmTransfer, ...]
    balances: dict[str, int]


def open_backup(path: Path, workdir: Path) -> Path:
    """Extract MyFinance.db from the backup into workdir and return its path."""
    try:
        with zipfile.ZipFile(path) as z:
            return Path(z.extract("MyFinance.db", workdir))
    except (zipfile.BadZipFile, KeyError) as e:
        raise SourceError(f"{path} is not a MoneyManager backup: {e}") from e


def _live_links(con: sqlite3.Connection) -> dict[tuple[str, str, str], list[str]]:
    links: dict[tuple[str, str, str], list[str]] = {}
    rows = con.execute(
        "SELECT entityType, entityUid, otherType, otherUid FROM sync_link "
        "WHERE isRemoved = 0 ORDER BY modified, otherUid"
    )
    for etype, euid, otype, ouid in rows:
        links.setdefault((etype, euid, otype), []).append(ouid)
    return links


def _one(links, etype: str, uid: str, otype: str) -> str:
    found = links.get((etype, uid, otype), [])
    if len(found) != 1:
        raise SourceError(f"{etype} {uid} has {len(found)} live {otype} links, expected exactly 1")
    return found[0]


def load(db_path: Path) -> MmData:
    con = sqlite3.connect(db_path)
    try:
        accounts = tuple(
            MmAccount(uid, title, icon, color, cur, bool(rem), pos, created)
            for uid, title, icon, color, cur, rem, pos, created in con.execute(
                "SELECT uid, title, icon, color, currencyCode, isRemoved, position, created "
                "FROM account ORDER BY position, created, uid"
            )
        )
        acc_currency = {a.uid: a.currency for a in accounts}
        categories = tuple(
            MmCategory(uid, title, type_, bool(rem))
            for uid, title, type_, rem in con.execute(
                "SELECT uid, title, type, isRemoved FROM category ORDER BY position, uid"
            )
        )
        tags = tuple(
            MmTag(uid, name, bool(rem))
            for uid, name, rem in con.execute("SELECT uid, name, isRemoved FROM tag ORDER BY uid")
        )
        balances = {uid: value for uid, value in con.execute("SELECT uid, value FROM account_balance")}
        links = _live_links(con)

        transactions = []
        tx_rows = con.execute(
            "SELECT uid, type, amountInRealCurrency, realCurrencyCode, amountInAccountCurrency, "
            "accountCurrencyCode, date, created, modified, comment "
            'FROM "transaction" WHERE isRemoved = 0 ORDER BY date, created, uid'
        ).fetchall()
        for uid, type_, real_amt, real_cur, acc_amt, acc_cur, d, created, modified, comment in tx_rows:
            account_uid = _one(links, "Transaction", uid, "Account")
            if acc_amt is not None:
                amount, currency = acc_amt, acc_cur or acc_currency.get(account_uid)
            else:
                amount, currency = real_amt, real_cur
                if real_amt is None or currency != acc_currency.get(account_uid):
                    raise SourceError(
                        f"Transaction {uid}: no account-currency amount and real amount "
                        f"{real_amt} {real_cur} does not match account currency "
                        f"{acc_currency.get(account_uid)}"
                    )
            if not currency:
                raise SourceError(f"Transaction {uid}: cannot determine currency")
            cats = links.get(("Transaction", uid, "Category"), [])
            if len(cats) > 1:
                raise SourceError(f"Transaction {uid} has {len(cats)} live Category links")
            has_acc = acc_amt is not None
            transactions.append(MmTransaction(
                uid=uid, type=type_, amount_minor=amount, currency=currency,
                real_amount_minor=real_amt if has_acc else None,
                real_currency=real_cur if has_acc else None,
                date=date.fromisoformat(d), created=created, modified=modified, comment=comment,
                account_uid=account_uid, category_uid=cats[0] if cats else None,
                tag_uids=tuple(links.get(("Transaction", uid, "Tag"), [])),
            ))

        transfers = []
        tr_rows = con.execute(
            "SELECT uid, created, modified, fromAmount, fromCurrencyCode, toAmount, toCurrencyCode, "
            "date, comment FROM transfer WHERE isRemoved = 0 ORDER BY date, created, uid"
        ).fetchall()
        for uid, created, modified, f_amt, f_cur, t_amt, t_cur, d, comment in tr_rows:
            transfers.append(MmTransfer(
                uid=uid, date=date.fromisoformat(d), created=created, modified=modified,
                comment=comment,
                from_uid=_one(links, "Transfer", uid, "FromAccount"), from_amount=f_amt,
                from_currency=f_cur,
                to_uid=_one(links, "Transfer", uid, "ToAccount"),
                to_amount=f_amt if t_amt is None else t_amt,
                to_currency=f_cur if t_amt is None or not t_cur else t_cur,
            ))
        return MmData(accounts, categories, tags, tuple(transactions), tuple(transfers), balances)
    finally:
        con.close()
