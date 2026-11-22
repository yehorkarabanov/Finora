"""Builds tiny invented MoneyManager databases/backups for tests."""
import sqlite3
import zipfile

SCHEMA = """
CREATE TABLE category (uid TEXT PRIMARY KEY, created TEXT, modified TEXT, title TEXT, type TEXT,
  icon TEXT, color INTEGER, useCount INTEGER, lastUse TEXT, isRemoved INTEGER, limitAmount INTEGER,
  position INTEGER, isArchived INTEGER NOT NULL DEFAULT 0);
CREATE TABLE `transaction` (uid TEXT PRIMARY KEY, created TEXT, modified TEXT, type TEXT,
  amountInDefaultCurrency INTEGER, amountInRealCurrency INTEGER, realCurrencyCode TEXT,
  amountInAccountCurrency INTEGER, accountCurrencyCode TEXT, date TEXT, comment TEXT, v INTEGER,
  isRemoved INTEGER);
CREATE TABLE sync_link (entityType TEXT, entityUid TEXT, otherType TEXT, otherUid TEXT,
  modified TEXT, isRemoved INTEGER, PRIMARY KEY (entityType, entityUid, otherType, otherUid));
CREATE TABLE account (uid TEXT PRIMARY KEY, created TEXT, modified TEXT, title TEXT, icon TEXT,
  color INTEGER, currencyCode TEXT, ignoreInBalance INTEGER, isActive INTEGER, isRemoved INTEGER,
  position INTEGER, comment TEXT, isArchived INTEGER NOT NULL DEFAULT 0,
  isFavorite INTEGER NOT NULL DEFAULT 0);
CREATE TABLE account_balance (uid TEXT PRIMARY KEY, value INTEGER);
CREATE TABLE transfer (uid TEXT PRIMARY KEY, created TEXT, modified TEXT, fromAmount INTEGER,
  fromCurrencyCode TEXT, toAmount INTEGER, toCurrencyCode TEXT, date TEXT, comment TEXT,
  isRemoved INTEGER);
CREATE TABLE tag (uid TEXT PRIMARY KEY, created TEXT, modified TEXT, isRemoved INTEGER, name TEXT,
  useCount INTEGER, lastUse TEXT);
"""

TS = "2024-01-01T10:00:00.000000Z"


def _insert(con, table, row):
    cols = ", ".join(f"`{c}`" for c in row)
    marks = ", ".join("?" for _ in row)
    con.execute(f"INSERT INTO `{table}` ({cols}) VALUES ({marks})", list(row.values()))


def _link(con, etype, euid, otype, ouid, removed, order):
    _insert(con, "sync_link", {"entityType": etype, "entityUid": euid, "otherType": otype,
                               "otherUid": ouid, "modified": f"2024-01-01T10:00:0{order}.000000Z",
                               "isRemoved": removed})


def make_mm_db(path, *, accounts, categories=(), tags=(), transactions=(), transfers=(), balances=None):
    """Rows are dicts using MM column names. Extra keys drive sync_link rows:
    transaction: account_uid, category_uid, tag_links=[(tag_uid, isRemoved), ...]
    transfer: from_uid, to_uid
    """
    con = sqlite3.connect(path)
    con.executescript(SCHEMA)
    for a in accounts:
        _insert(con, "account", {"created": TS, "modified": TS, "icon": "bank", "color": 4278190080,
                                 "isRemoved": 0, "position": 0, **a})
    for c in categories:
        _insert(con, "category", {"created": TS, "modified": TS, "icon": "food", "color": 4278190080,
                                  "isRemoved": 0, "position": 0, **c})
    for t in tags:
        _insert(con, "tag", {"created": TS, "modified": TS, "isRemoved": 0, **t})
    for t in transactions:
        t = dict(t)
        uid = t["uid"]
        account_uid = t.pop("account_uid", None)
        category_uid = t.pop("category_uid", None)
        tag_links = t.pop("tag_links", [])
        _insert(con, "transaction", {"created": TS, "modified": TS, "type": "Expense",
                                     "date": "2024-01-01", "isRemoved": 0, **t})
        if account_uid:
            _link(con, "Transaction", uid, "Account", account_uid, 0, 0)
        if category_uid:
            _link(con, "Transaction", uid, "Category", category_uid, 0, 0)
        for j, (tag_uid, removed) in enumerate(tag_links):
            _link(con, "Transaction", uid, "Tag", tag_uid, removed, j)
    for t in transfers:
        t = dict(t)
        uid = t["uid"]
        from_uid = t.pop("from_uid", None)
        to_uid = t.pop("to_uid", None)
        _insert(con, "transfer", {"created": TS, "modified": TS, "date": "2024-01-01",
                                  "isRemoved": 0, **t})
        if from_uid:
            _link(con, "Transfer", uid, "FromAccount", from_uid, 0, 0)
        if to_uid:
            _link(con, "Transfer", uid, "ToAccount", to_uid, 0, 0)
    for uid, value in (balances or {}).items():
        _insert(con, "account_balance", {"uid": uid, "value": value})
    con.commit()
    con.close()


def make_mmbackup(db_path, out_path):
    with open(out_path, "wb") as f:
        f.write(b"\x08" * 8)
        with zipfile.ZipFile(f, "w") as z:
            z.write(db_path, "MyFinance.db")
            z.writestr("backup_meta", "{}")
