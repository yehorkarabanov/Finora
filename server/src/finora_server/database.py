"""The server's own records: who has an account, wrapped keys, the queue. Nothing readable about anybody's money.

One process, one connection, used from the event loop's thread. A transaction never waits for anything, so nothing else runs in
between. Every change makes [Database.seq] grow, also one from another process such as the command line: that is how the mirror
knows there is something to upload.
"""

import sqlite3
from collections.abc import Iterator
from contextlib import contextmanager
from pathlib import Path
from typing import Any, Self

# An update that doesn't start is taken back, and then the version before has to read these records. So a migration only adds, and
# names the oldest version that still can: INSERT OR REPLACE INTO meta VALUES ('oldest_reader', 1). What can't be done by adding takes
# two updates.
MIGRATIONS = [
    """
    CREATE TABLE meta (key TEXT PRIMARY KEY, value ANY NOT NULL) STRICT;
    INSERT INTO meta VALUES ('seq', 0), ('epoch', 0);

    CREATE TABLE user (
        id TEXT PRIMARY KEY,
        login TEXT NOT NULL UNIQUE,
        name TEXT NOT NULL,
        state TEXT NOT NULL CHECK (state IN ('waiting', 'active', 'blocked')),
        kdf TEXT NOT NULL,
        login_secret BLOB NOT NULL,
        recovery_secret BLOB NOT NULL,
        identity_key BLOB NOT NULL,
        keyring TEXT NOT NULL,
        keyring_version INTEGER NOT NULL DEFAULT 1,
        sync_key_id TEXT NOT NULL,
        created_at INTEGER NOT NULL,
        approved_at INTEGER
    ) STRICT;

    CREATE TABLE device (
        id TEXT PRIMARY KEY,
        user_id TEXT NOT NULL REFERENCES user ON DELETE CASCADE,
        name TEXT NOT NULL,
        secret BLOB NOT NULL UNIQUE,
        created_at INTEGER NOT NULL,
        seen_at INTEGER NOT NULL
    ) STRICT;
    CREATE INDEX device_user ON device (user_id);

    CREATE TABLE ai_key (
        id TEXT PRIMARY KEY,
        user_id TEXT NOT NULL REFERENCES user ON DELETE CASCADE,
        name TEXT NOT NULL,
        secret BLOB NOT NULL,
        wrapped_sync_key BLOB NOT NULL,
        sync_key_id TEXT NOT NULL,
        read_only INTEGER NOT NULL,
        created_at INTEGER NOT NULL,
        used_at INTEGER
    ) STRICT;
    CREATE INDEX ai_key_user ON ai_key (user_id);

    CREATE TABLE ai_day (
        user_id TEXT NOT NULL REFERENCES user ON DELETE CASCADE,
        day TEXT NOT NULL,
        requests INTEGER NOT NULL DEFAULT 0,
        suggestions INTEGER NOT NULL DEFAULT 0,
        PRIMARY KEY (user_id, day)
    ) STRICT, WITHOUT ROWID;

    CREATE TABLE sync_copy (
        user_id TEXT PRIMARY KEY REFERENCES user ON DELETE CASCADE,
        copy_id TEXT NOT NULL,
        version INTEGER NOT NULL,
        key_id TEXT NOT NULL,
        device_id TEXT REFERENCES device ON DELETE SET NULL,
        object TEXT NOT NULL,
        size INTEGER NOT NULL,
        saved_at INTEGER NOT NULL
    ) STRICT;

    CREATE TABLE backup (
        id TEXT NOT NULL,
        user_id TEXT NOT NULL REFERENCES user ON DELETE CASCADE,
        by_hand INTEGER NOT NULL,
        object TEXT NOT NULL,
        size INTEGER NOT NULL,
        made_at INTEGER NOT NULL,
        PRIMARY KEY (user_id, id)
    ) STRICT;

    CREATE TABLE inbox (
        seq INTEGER PRIMARY KEY AUTOINCREMENT,
        id TEXT NOT NULL,
        user_id TEXT NOT NULL REFERENCES user ON DELETE CASCADE,
        kind TEXT NOT NULL,
        from_user TEXT REFERENCES user ON DELETE CASCADE,
        from_name TEXT NOT NULL,
        key_id TEXT,
        body BLOB NOT NULL,
        state TEXT NOT NULL DEFAULT 'waiting' CHECK (state IN ('waiting', 'accepted', 'declined', 'withdrawn')),
        created_at INTEGER NOT NULL,
        closed_at INTEGER
    ) STRICT;
    CREATE UNIQUE INDEX inbox_once ON inbox (user_id, coalesce(from_user, ''), id);
    CREATE INDEX inbox_waiting ON inbox (user_id, state, seq);

    CREATE TABLE friend_invite (
        code BLOB PRIMARY KEY,
        user_id TEXT NOT NULL REFERENCES user ON DELETE CASCADE,
        expires_at INTEGER NOT NULL
    ) STRICT;

    CREATE TABLE friendship (
        user_id TEXT NOT NULL REFERENCES user ON DELETE CASCADE,
        friend_id TEXT NOT NULL REFERENCES user ON DELETE CASCADE,
        since INTEGER NOT NULL,
        PRIMARY KEY (user_id, friend_id)
    ) STRICT, WITHOUT ROWID;

    CREATE TABLE event (
        id TEXT PRIMARY KEY,
        owner_id TEXT NOT NULL REFERENCES user ON DELETE CASCADE,
        guest_key BLOB,
        created_at INTEGER NOT NULL
    ) STRICT;

    CREATE TABLE event_member (
        event_id TEXT NOT NULL REFERENCES event ON DELETE CASCADE,
        user_id TEXT NOT NULL REFERENCES user ON DELETE CASCADE,
        sealed_key BLOB NOT NULL,
        joined INTEGER NOT NULL,
        PRIMARY KEY (event_id, user_id)
    ) STRICT, WITHOUT ROWID;
    CREATE INDEX event_member_user ON event_member (user_id);

    CREATE TABLE event_entry (
        event_id TEXT NOT NULL REFERENCES event ON DELETE CASCADE,
        seq INTEGER NOT NULL,
        id TEXT NOT NULL,
        author TEXT NOT NULL,
        body BLOB NOT NULL,
        created_at INTEGER NOT NULL,
        PRIMARY KEY (event_id, seq),
        UNIQUE (event_id, id)
    ) STRICT, WITHOUT ROWID;

    CREATE TABLE guest_invite (
        code BLOB PRIMARY KEY,
        event_id TEXT NOT NULL REFERENCES event ON DELETE CASCADE,
        person_id TEXT,
        expires_at INTEGER NOT NULL
    ) STRICT;

    CREATE TABLE guest (
        event_id TEXT NOT NULL REFERENCES event ON DELETE CASCADE,
        telegram_id INTEGER NOT NULL,
        person_id TEXT NOT NULL,
        joined_at INTEGER NOT NULL,
        PRIMARY KEY (event_id, telegram_id),
        UNIQUE (event_id, person_id)
    ) STRICT, WITHOUT ROWID;

    CREATE TABLE telegram_chat (
        telegram_id INTEGER PRIMARY KEY,
        event_id TEXT REFERENCES event ON DELETE SET NULL,
        language TEXT NOT NULL,
        draft BLOB
    ) STRICT;
    """,
]


class NewerDatabase(Exception):
    """The records were written by a newer version of the server."""


class Database:
    def __init__(self, path: Path | str) -> None:
        self.path = path
        self._connection = sqlite3.connect(path, isolation_level=None)
        self._connection.row_factory = sqlite3.Row
        for pragma in (
            "journal_mode = WAL",
            "synchronous = NORMAL",
            "foreign_keys = ON",
            "busy_timeout = 5000",
            "secure_delete = ON",
        ):
            self._connection.execute(f"PRAGMA {pragma}")
        self._migrate()

    def _migrate(self) -> None:
        version: int = self._connection.execute("PRAGMA user_version").fetchone()[0]
        if version > len(MIGRATIONS):
            oldest = self.meta("oldest_reader")
            if oldest is not None and oldest <= len(MIGRATIONS):
                return
            self.close()
            raise NewerDatabase(
                f"The records have version {version}, this server knows up to {len(MIGRATIONS)}. Update the server."
            )
        for number, script in enumerate(MIGRATIONS[version:], version + 1):
            self._connection.executescript(f"BEGIN IMMEDIATE; {script} PRAGMA user_version = {number}; COMMIT;")

    @contextmanager
    def tx(self, *, quiet: bool = False) -> Iterator[Self]:
        """All of the block's changes or none. Never wait for anything inside.

        [quiet] is for what may be lost with the machine, such as when a device was last seen: it is uploaded with the next change.
        """
        self._connection.execute("BEGIN IMMEDIATE")
        try:
            before = self._connection.total_changes
            yield self
            if not quiet and self._connection.total_changes != before:
                self._connection.execute("UPDATE meta SET value = value + 1 WHERE key = 'seq'")
        except BaseException:
            self._connection.execute("ROLLBACK")
            raise
        self._connection.execute("COMMIT")

    def run(self, sql: str, *values: Any) -> int:
        """Returns how many rows changed."""
        return self._connection.execute(sql, values).rowcount

    def one(self, sql: str, *values: Any) -> sqlite3.Row | None:
        return self._connection.execute(sql, values).fetchone()

    def all(self, sql: str, *values: Any) -> list[sqlite3.Row]:
        return self._connection.execute(sql, values).fetchall()

    def value(self, sql: str, *values: Any) -> Any:
        row = self.one(sql, *values)
        return row[0] if row else None

    def meta(self, key: str) -> Any:
        return self.value("SELECT value FROM meta WHERE key = ?", key)

    def set_meta(self, key: str, value: Any) -> None:
        self.run("INSERT INTO meta VALUES (?, ?) ON CONFLICT DO UPDATE SET value = excluded.value", key, value)

    @property
    def seq(self) -> int:
        return self.meta("seq")

    def snapshot(self) -> bytes:
        """The whole database as one file, whatever is still in the write-ahead log included."""
        with sqlite3.connect(":memory:") as copy:
            self._connection.backup(copy)
            data = copy.serialize()
        copy.close()
        return data

    def close(self) -> None:
        self._connection.close()
