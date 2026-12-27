"""Sync copies on this machine's disk, still encrypted, so that Claude's next question doesn't fetch them from the storage again."""

import contextlib
import os
from pathlib import Path
from typing import Final

from finora_server.infrastructure.config import MB

CACHE_BYTES: Final = 200 * MB


class CopyCache:
    """A full or broken disk only makes it slower."""

    def __init__(self, folder: Path) -> None:
        self._folder = folder

    def _path(self, user_id: str, name: str) -> Path:
        return self._folder / f"{user_id}.{name.rsplit('/', 1)[-1]}"

    def get(self, user_id: str, name: str) -> bytes | None:
        path = self._path(user_id, name)
        with contextlib.suppress(OSError):
            os.utime(path)
            return path.read_bytes()
        return None

    def put(self, user_id: str, name: str, data: bytes | Path) -> None:
        """In place of the user's copy before. A file is moved, not copied."""
        with contextlib.suppress(OSError):
            self._folder.mkdir(parents=True, exist_ok=True, mode=0o700)
            for old in self._folder.glob(f"{user_id}.*"):
                old.unlink(missing_ok=True)
            target = self._path(user_id, name)
            if isinstance(data, Path):
                data.replace(target)
            else:
                target.write_bytes(data)
            self._make_room()

    def _make_room(self) -> None:
        """What wasn't used for the longest time goes first."""
        files = sorted(((f.stat().st_mtime, f.stat().st_size, f) for f in self._folder.iterdir()), key=lambda f: f[0])
        total = sum(size for _, size, _ in files)
        for _, size, file in files:
            if total <= CACHE_BYTES:
                break
            file.unlink(missing_ok=True)
            total -= size
