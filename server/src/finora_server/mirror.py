"""Keeps the server's own records in the storage, so that the machine can be thrown away.

A few seconds after a change the database is uploaded as one encrypted object. An empty machine starts from it. Of two servers
with one storage the one that started last owns it: the other notices before its next upload and stops.
"""

import asyncio
import contextlib
import gzip
import json
import logging
import os
import secrets
import sqlite3
import time
from collections.abc import Callable
from dataclasses import dataclass
from datetime import UTC, datetime
from pathlib import Path
from typing import Final

from finora_server import crypto
from finora_server.database import Database
from finora_server.storage import Storage, StorageError

log = logging.getLogger(__name__)

CURRENT: Final = "state/current"
OWNER: Final = "state/owner"
DAILY: Final = "state/daily/"
_CONTEXT: Final = "server/state"
_OWNER_CONTEXT: Final = "server/owner"


class StartRefused(Exception):
    """Going on would lose or overwrite something. The message says what to do."""


@dataclass(slots=True)
class MirrorStatus:
    saved_at: float | None = None
    size: int = 0
    error: str | None = None
    superseded: bool = False
    """Another server has taken over the storage."""


class Mirror:
    QUIET_SECONDS = 2.0
    LONGEST_SECONDS = 10.0
    OWNER_CHECK_SECONDS = 60.0
    DAILY_KEPT = 7

    def __init__(
        self, path: Path, storage: Storage, key: bytes, previous_key: bytes | None = None, now: Callable[[], float] = time.time
    ) -> None:
        self._path = path
        self.storage = storage
        self._key = key
        self._previous_key = previous_key
        self._now = now
        self._instance = secrets.token_hex(8)
        self._claimed = False
        self._previous_instance: str | None = None
        self._saved_seq = -1
        self._lock = asyncio.Lock()
        self.status = MirrorStatus()
        self.db: Database

    async def start(self) -> Database:
        """Opens the newer of the two databases, the machine's own and the storage's, and takes the storage over."""
        self._path.parent.mkdir(parents=True, exist_ok=True, mode=0o700)
        remote: bytes | None = None
        reachable = True
        try:
            sealed = await self.storage.get(CURRENT)
            remote = await asyncio.to_thread(self._unpack, sealed) if sealed is not None else None
        except StorageError as error:
            if not self._path.exists():
                raise StartRefused(
                    f"The storage can't be reached, and this machine has no records of its own yet. {error}"
                ) from error
            reachable = False
            self.status.error = str(error)
            log.warning("Starting with this machine's own records, the storage can't be reached. %s", error)
        if remote is not None:
            self._choose(remote)
        self.db = Database(self._path)
        with contextlib.suppress(OSError):
            self._path.chmod(0o600)
        with self.db.tx():
            if self.db.meta("lineage") is None:
                self.db.set_meta("lineage", secrets.token_hex(16))
            self._previous_instance = self.db.meta("instance")
            self.db.set_meta("epoch", self.db.meta("epoch") + 1)
            self.db.set_meta("instance", self._instance)
        if reachable:
            await self._claim()
            await self.save()
        return self.db

    def _choose(self, remote: bytes) -> None:
        """Puts [remote] in place of the machine's own database when it is newer."""
        incoming = self._path.with_name("incoming.db")
        incoming.write_bytes(remote)
        theirs, ours = _origin(incoming), _origin(self._path) if self._path.exists() else None
        if theirs is None:
            incoming.unlink()
            raise StartRefused("The storage holds something that isn't this server's records. Use another bucket or prefix.")
        if ours is not None and ours[0] != theirs[0]:
            incoming.unlink()
            raise StartRefused(
                f"The storage holds the records of another Finora server. Use another bucket or prefix, or remove {self._path} "
                "to continue as that server."
            )
        if ours is not None and ours[1:] >= theirs[1:]:
            incoming.unlink()
            return
        if ours is not None:
            log.warning("The storage has newer records than this machine. The old ones are kept in %s.", "replaced.db")
            _remove_with_journal(self._path.with_name("replaced.db"))
            _fold_journal(self._path)
            self._path.replace(self._path.with_name("replaced.db"))
        for suffix in ("-wal", "-shm"):
            Path(f"{self._path}{suffix}").unlink(missing_ok=True)
        incoming.replace(self._path)
        log.info("Records restored from the storage")

    async def run(self) -> None:
        """Uploads changes until cancelled."""
        seen, since, changed_at, checked_at = self.db.seq, None, 0.0, time.monotonic()
        while True:
            await asyncio.sleep(0.5)
            now, seq = time.monotonic(), self.db.seq
            if seq != seen:
                seen, changed_at = seq, now
            if seq == self._saved_seq and self.status.error is None:
                since = None
                if now - checked_at >= self.OWNER_CHECK_SECONDS:
                    checked_at = now
                    await self._check_owner_quietly()
                continue
            since = since or now
            if now - changed_at >= self.QUIET_SECONDS or now - since >= self.LONGEST_SECONDS:
                if await self.save():
                    since = None
                else:
                    await asyncio.sleep(self.LONGEST_SECONDS)

    async def save(self) -> bool:
        """Uploads the database now. False when that didn't work; it is tried again later."""
        async with self._lock:
            if self.status.superseded:
                return False
            try:
                if not await self._is_owner():
                    return False
                seq = self.db.seq
                sealed = await asyncio.to_thread(self._pack, self.db.snapshot())
                await self.storage.put(CURRENT, sealed)
                await self._save_daily(sealed)
            except (StorageError, StartRefused) as error:
                self.status.error = str(error)
                log.warning("The records are not saved to the storage yet. %s", error)
                return False
            self._saved_seq = seq
            self.status.saved_at, self.status.size, self.status.error = self._now(), len(sealed), None
            return True

    async def _save_daily(self, sealed: bytes) -> None:
        today = datetime.fromtimestamp(self._now(), UTC).date().isoformat()
        kept = sorted(o.key for o in await self.storage.list(DAILY)) if today != self.db.meta("daily") else None
        if kept is None:
            return
        await self.storage.put(DAILY + today, sealed)
        for key in [k for k in kept if k != DAILY + today][: -(self.DAILY_KEPT - 1) or None]:
            await self.storage.delete(key)
        with self.db.tx(quiet=True):
            self.db.set_meta("daily", today)

    async def _claim(self) -> None:
        owner = json.dumps({"instance": self._instance}).encode()
        await self.storage.put(OWNER, crypto.seal(self._key, owner, _OWNER_CONTEXT))
        self._claimed = True

    async def _is_owner(self) -> bool:
        sealed = await self.storage.get(OWNER)
        owner = json.loads(self._open(sealed, _OWNER_CONTEXT))["instance"] if sealed is not None else None
        if self._claimed and owner == self._instance:
            return True
        # Started while the storage was away: it is still ours if nobody but us was here before.
        if not self._claimed and owner in (None, self._previous_instance):
            await self._claim()
            return True
        self.status.superseded = True
        log.error("Another server has taken over this storage. This one stops changing anything.")
        return False

    async def _check_owner_quietly(self) -> None:
        async with self._lock:
            with contextlib.suppress(StorageError, StartRefused):
                await self._is_owner()

    def _pack(self, data: bytes) -> bytes:
        return crypto.seal(self._key, gzip.compress(data, 6), _CONTEXT)

    def _unpack(self, sealed: bytes) -> bytes:
        return gzip.decompress(self._open(sealed, _CONTEXT))

    def _open(self, sealed: bytes, context: str) -> bytes:
        for key in filter(None, (self._key, self._previous_key)):
            with contextlib.suppress(crypto.Unsealable):
                return crypto.unseal(key, sealed, context)
        raise StartRefused(
            "FINORA_SERVER_KEY doesn't open the records in the storage. Use the key they were made with; if you are replacing it, put "
            "the old one in FINORA_SERVER_KEY_PREVIOUS."
        )


def _origin(path: Path) -> tuple[str, int, int] | None:
    """Whose records these are, how many servers have had them, and how many changes there were."""
    connection = sqlite3.connect(path)
    try:
        meta = dict(connection.execute("SELECT key, value FROM meta").fetchall())
        return (meta["lineage"], meta["epoch"], meta["seq"]) if "lineage" in meta else None
    except sqlite3.DatabaseError:
        return None
    finally:
        connection.close()


def _fold_journal(path: Path) -> None:
    connection = sqlite3.connect(path)
    with contextlib.suppress(sqlite3.DatabaseError):
        connection.execute("PRAGMA wal_checkpoint(TRUNCATE)")
    connection.close()


def _remove_with_journal(path: Path) -> None:
    for suffix in ("", "-wal", "-shm"):
        with contextlib.suppress(FileNotFoundError):
            os.unlink(f"{path}{suffix}")  # noqa: PTH108
