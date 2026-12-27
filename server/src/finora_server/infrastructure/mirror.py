"""Keeps the server's own records in the storage, so that the machine can be thrown away.

With SQLite a few seconds after a change the database is uploaded as one encrypted object, and an empty machine starts from it. With
PostgreSQL the provider keeps the records, and the same object is a second copy, made a few times a day. It is always an SQLite file, so
a server can move from one to the other: it starts with the newer records of the two.

Of two servers with one storage the one that started last owns it: the other notices and stops.
"""

import asyncio
import contextlib
import gzip
import json
import logging
import secrets
import sqlite3
import time
from dataclasses import dataclass
from datetime import UTC, datetime
from pathlib import Path
from typing import Final, NamedTuple

from sqlalchemy import URL
from sqlalchemy.exc import DBAPIError
from sqlalchemy.exc import TimeoutError as PoolTimeout

from finora_server.infrastructure import crypto
from finora_server.infrastructure.database.engine import (
    DATABASE_AWAY,
    Database,
    SupersededError,
    copy_records,
    get_meta,
    reason,
    remove_file,
    set_meta,
)
from finora_server.infrastructure.storage import Storage, StorageError

log = logging.getLogger(__name__)

CURRENT: Final = "state/current"
OWNER: Final = "state/owner"
DAILY: Final = "state/daily/"
_CONTEXT: Final = "server/state"
_OWNER_CONTEXT: Final = "server/owner"


class StartRefusedError(Exception):
    """Going on would lose or overwrite something. The message says what to do."""


@dataclass(slots=True)
class MirrorStatus:
    saved_at: float | None = None
    size: int = 0
    error: str | None = None
    superseded: bool = False
    """Another server has taken over the storage."""


class Origin(NamedTuple):
    """Whose records these are, how many servers have had them, and how many changes there were. The larger one is newer."""

    lineage: str
    epoch: int
    seq: int

    def is_newer_than(self, other: Origin) -> bool:
        return (self.epoch, self.seq) > (other.epoch, other.seq)


class Mirror:
    OWNER_CHECK_SECONDS = 60
    DAILY_KEPT = 7

    def __init__(
        self, path: Path, storage: Storage, key: bytes, *, previous_key: bytes | None = None, database_url: URL | None = None
    ) -> None:
        self._path = path
        self._url = database_url
        self.storage = storage
        self._keys = [crypto.derive(k, "server/seal") for k in (key, previous_key) if k is not None]
        self._instance = secrets.token_hex(8)
        self._claimed = False
        self._previous_instance: str | None = None
        self._saved_seq = -1
        self._lock = asyncio.Lock()
        self.status = MirrorStatus()
        self.db: Database

    @property
    def save_seconds(self) -> int:
        """How often to look for changes. PostgreSQL has the records already, so the storage gets a second copy only now and then."""
        return 5 if self._url is None else 6 * 3600

    async def start(self) -> Database:
        """Opens the newest of the records there are, here, in the storage or in PostgreSQL, and takes the storage over."""
        await asyncio.to_thread(self._path.parent.mkdir, parents=True, exist_ok=True, mode=0o700)
        reachable = await self._fetch()
        self.db = await (self._open_postgres(self._url) if self._url is not None else Database.open(self._path))
        if self._url is None:
            with contextlib.suppress(OSError):
                await asyncio.to_thread(self._path.chmod, 0o600)
        async with self.db.tx() as db:
            if await get_meta(db, "lineage") is None:
                await set_meta(db, "lineage", secrets.token_hex(16))
            self._previous_instance = await get_meta(db, "instance")
            await set_meta(db, "epoch", str(int(await get_meta(db, "epoch") or 0) + 1))
            await set_meta(db, "instance", self._instance)
        self.db.instance = self._instance
        if reachable:
            await self._claim()
            await self.save()
        return self.db

    async def _fetch(self) -> bool:
        """Puts the storage's records in place of this machine's file when they are newer. False when the storage is away."""
        try:
            sealed = await self.storage.get(CURRENT)
        except StorageError as error:
            if self._url is None and not self._path.exists():
                raise StartRefusedError(
                    f"The storage can't be reached, and this machine has no records of its own yet. {error}"
                ) from error
            self.status.error = str(error)
            log.warning("Starting without the storage, it can't be reached. %s", error)
            return False
        if sealed is not None:
            await asyncio.to_thread(self._choose, sealed)
        return True

    def _choose(self, sealed: bytes) -> None:
        incoming = self._path.with_name("incoming.db")
        incoming.write_bytes(self._unpack(sealed))
        theirs, ours = _origin(incoming), _origin(self._path) if self._path.exists() else None
        if theirs is None:
            incoming.unlink()
            raise StartRefusedError("The storage holds something that isn't this server's records. Use another bucket or prefix.")
        if ours is not None and ours.lineage != theirs.lineage:
            incoming.unlink()
            raise StartRefusedError(
                f"The storage holds the records of another Finora server. Use another bucket or prefix, or remove {self._path} "
                "to continue as that server."
            )
        if ours is not None and not theirs.is_newer_than(ours):
            incoming.unlink()
            return
        if ours is not None:
            log.warning("The storage has newer records than this machine. The old ones are kept in %s.", "replaced.db")
            self._put_aside()
        remove_file(self._path)
        incoming.replace(self._path)
        log.info("Records restored from the storage")

    def _put_aside(self) -> None:
        aside = self._path.with_name("replaced.db")
        remove_file(aside)
        _fold_journal(self._path)
        self._path.replace(aside)
        remove_file(self._path)

    async def _open_postgres(self, url: URL) -> Database:
        """What this machine or the storage has goes into an empty database. One that has records keeps them."""
        try:
            db = await Database.open(url)
        except (DBAPIError, PoolTimeout) as error:
            raise StartRefusedError(f"The database can't be opened. {reason(error)}") from None
        try:
            await self._move_in(db)
        except BaseException:
            await db.close()
            raise
        return db

    async def _move_in(self, db: Database) -> None:
        file = await asyncio.to_thread(_origin, self._path) if self._path.exists() else None
        if file is None:
            return
        lineage = await db.meta("lineage")
        if lineage is None:
            source = await Database.open(self._path)
            try:
                await copy_records(source, db)
            finally:
                await source.close()
            log.info("The records have moved into the PostgreSQL database")
        elif lineage != file.lineage:
            raise StartRefusedError(
                "The database and the storage hold the records of two different Finora servers. Use another of either."
            )
        elif file.epoch > int(await db.meta("epoch") or 0):
            raise StartRefusedError(
                "The storage has newer records than the database: this server has run without it since. To go on with the newer ones, "
                "delete the schema finora in the database. To go on with the older ones, delete state/current in the storage."
            )
        # From now on it would only grow old here.
        await asyncio.to_thread(self._put_aside)

    async def save_changes(self) -> None:
        """Called every few seconds. Without a change there is nothing to do."""
        if self.status.error is not None or await self.db.seq() != self._saved_seq:
            await self.save()

    async def check_owner(self) -> None:
        """Called every minute, so that a server that has been replaced notices it also when nobody changes anything."""
        async with self._lock:
            with contextlib.suppress(StorageError, StartRefusedError, *DATABASE_AWAY):
                if not self.status.superseded:
                    await self._is_owner()

    async def save(self) -> bool:
        """Uploads the records now. False when that didn't work; it is tried again later."""
        async with self._lock:
            if self.status.superseded:
                return False
            try:
                if not await self._is_owner():
                    return False
                seq = await self.db.seq()
                sealed = await asyncio.to_thread(self._pack, await self.db.snapshot(self._path.parent))
                await self.storage.put(CURRENT, sealed)
                await self._save_daily(sealed)
            except SupersededError:
                self._stop()
                return False
            except (StorageError, StartRefusedError, *DATABASE_AWAY) as error:
                problem = type(error).__name__ if isinstance(error, DATABASE_AWAY) else str(error)
                if problem != self.status.error:
                    log.warning("The records are not saved to the storage yet. %s", problem)
                self.status.error = problem
                return False
            self._saved_seq = seq
            self.status.saved_at, self.status.size, self.status.error = time.time(), len(sealed), None
            return True

    async def _save_daily(self, sealed: bytes) -> None:
        today = datetime.fromtimestamp(time.time(), UTC).date().isoformat()
        if today == await self.db.meta("daily"):
            return
        kept = sorted(o.key for o in await self.storage.objects(DAILY))
        await self.storage.put(DAILY + today, sealed)
        for key in [k for k in kept if k != DAILY + today][: -(self.DAILY_KEPT - 1) or None]:
            await self.storage.delete(key)
        async with self.db.tx(quiet=True) as db:
            await set_meta(db, "daily", today)

    async def _claim(self) -> None:
        owner = json.dumps({"instance": self._instance}).encode()
        await self.storage.put(OWNER, crypto.seal(self._keys[0], owner, _OWNER_CONTEXT))
        self._claimed = True

    async def _is_owner(self) -> bool:
        sealed = await self.storage.get(OWNER)
        owner = json.loads(self._open(sealed, _OWNER_CONTEXT))["instance"] if sealed is not None else None
        if await self.db.meta("instance") == self._instance:
            if self._claimed and owner == self._instance:
                return True
            # Started while the storage was away: it is still ours if nobody but us was here before.
            if not self._claimed and owner in (None, self._previous_instance):
                await self._claim()
                return True
        self._stop()
        return False

    def _stop(self) -> None:
        self.status.superseded = True
        log.error("Another server has taken over these records. This one stops changing anything.")

    def _pack(self, data: bytes) -> bytes:
        return crypto.seal(self._keys[0], gzip.compress(data, 6), _CONTEXT)

    def _unpack(self, sealed: bytes) -> bytes:
        return gzip.decompress(self._open(sealed, _CONTEXT))

    def _open(self, sealed: bytes, context: str) -> bytes:
        for key in self._keys:
            with contextlib.suppress(crypto.UnsealableError):
                return crypto.unseal(key, sealed, context)
        raise StartRefusedError(
            "FINORA_SERVER_KEY doesn't open the records in the storage. Use the key they were made with; if you are replacing it, put "
            "the old one in FINORA_SERVER_KEY_PREVIOUS."
        )


def _origin(path: Path) -> Origin | None:
    connection = sqlite3.connect(path)
    try:
        meta = dict(connection.execute("SELECT key, value FROM meta").fetchall())
        return Origin(meta["lineage"], int(meta["epoch"]), int(meta["seq"])) if "lineage" in meta else None
    except sqlite3.DatabaseError:
        return None
    finally:
        connection.close()


def _fold_journal(path: Path) -> None:
    connection = sqlite3.connect(path)
    with contextlib.suppress(sqlite3.DatabaseError):
        connection.execute("PRAGMA wal_checkpoint(TRUNCATE)")
    connection.close()
