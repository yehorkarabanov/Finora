"""Sync copies on this machine's disk, still encrypted, so that Claude's next question doesn't fetch them from the storage again.

The library `diskcache` keeps them. When there are too many, the one that wasn't used for the longest time goes.
"""

import contextlib
import functools
import sqlite3
from pathlib import Path
from typing import Final

from diskcache import Cache, Timeout

from finora_server.infrastructure.config import MB

CACHE_BYTES: Final = 200 * MB
_BROKEN: Final = (OSError, sqlite3.Error, Timeout)
"""A full or broken disk only makes it slower."""


@functools.cache
def _open(folder: Path) -> Cache:
    return Cache(folder, size_limit=CACHE_BYTES, eviction_policy="least-recently-used", sqlite_mmap_size=0)


def cached(folder: Path, user_id: str, name: str) -> bytes | None:
    """The user's copy, if it is still the one with this name."""
    with contextlib.suppress(*_BROKEN):
        data, found = _open(folder).get(user_id, tag=True)
        return bytes(data) if found == name else None
    return None


def keep(folder: Path, user_id: str, name: str, data: bytes | Path) -> None:
    """In place of the user's copy before."""
    with contextlib.suppress(*_BROKEN):
        if isinstance(data, Path):
            with data.open("rb") as file:
                _open(folder).set(user_id, file, read=True, tag=name)
        else:
            _open(folder).set(user_id, data, tag=name)
