"""The two copies of a user's data. Both arrive encrypted; the server only counts bytes and dates."""

import asyncio
import contextlib
import logging
import os
import shutil
from collections.abc import AsyncIterator, Callable, Iterable
from dataclasses import dataclass
from datetime import UTC, date, datetime
from pathlib import Path
from typing import Annotated

from fastapi import APIRouter, Query, Request, Response
from fastapi.responses import StreamingResponse
from pydantic import BaseModel
from starlette.requests import ClientDisconnect

from finora_server import crypto
from finora_server.accounts import Id, User, save_keyring_copy
from finora_server.server import Ctx, Server
from finora_server.text import new_id
from finora_server.web import MB, ApiError, moment

log = logging.getLogger(__name__)
router = APIRouter(prefix="/v1", tags=["copies"])

UPLOAD_SECONDS = 300
CACHE_BYTES = 200 * MB


class SyncCopy(BaseModel):
    copy_id: str
    version: int
    key_id: str
    size: int
    saved_at: datetime
    from_this_device: bool


class Backup(BaseModel):
    id: str
    by_hand: bool
    size: int
    made_at: datetime


class Space(BaseModel):
    used: int
    limit: int


def is_large(path: str) -> bool:
    return path in ("/v1/sync", "/v1/backups")


@dataclass(frozen=True, slots=True)
class Upload:
    file: Path
    size: int


@contextlib.asynccontextmanager
async def _upload(request: Request, server: Server) -> AsyncIterator[Upload]:
    """Into a file that is deleted afterwards: a few large backups at once would need more memory than there is."""
    folder = _incoming(server)
    file = folder / new_id()
    async with server.uploads:
        await asyncio.to_thread(folder.mkdir, parents=True, exist_ok=True, mode=0o700)
        try:
            try:
                async with asyncio.timeout(UPLOAD_SECONDS):
                    start, size = await _receive(request, file)
            except TimeoutError, ClientDisconnect:
                raise ApiError(408, "too_slow", "The upload took too long or was broken off") from None
            if not crypto.is_sealed(start):
                raise ApiError(422, "not_encrypted", "Copies have to be encrypted before they are sent")
            yield Upload(file, size)
        finally:
            await asyncio.to_thread(file.unlink, missing_ok=True)


async def _receive(request: Request, file: Path) -> tuple[bytes, int]:
    """The first bytes, and how many there were."""
    start, size = b"", 0
    target = await asyncio.to_thread(file.open, "wb")
    try:
        async for piece in request.stream():
            if len(start) < crypto.OVERHEAD:
                start += piece[: crypto.OVERHEAD]
            size += len(piece)
            await asyncio.to_thread(target.write, piece)
    finally:
        await asyncio.to_thread(target.close)
    return start, size


def _incoming(server: Server) -> Path:
    return server.settings.data_dir / "incoming"


def forget_uploads(server: Server) -> None:
    """At the start: what a crash in the middle of an upload left behind."""
    shutil.rmtree(_incoming(server), ignore_errors=True)


def used_bytes(server: Server, user_id: str) -> int:
    return server.db.value(
        "SELECT (SELECT coalesce(sum(size), 0) FROM backup WHERE user_id = ?1) + (SELECT coalesce(sum(size), 0) FROM sync_copy WHERE user_id = ?1)",
        user_id,
    )


def _check_space(server: Server, user_id: str, more: int) -> None:
    if used_bytes(server, user_id) + more > server.settings.max_user_mb * MB:
        raise ApiError(507, "no_space", f"All {server.settings.max_user_mb} MB are used, delete an old backup")


@router.get("/space")
async def space(who: User, server: Ctx) -> Space:
    return Space(used=used_bytes(server, who.user_id), limit=server.settings.max_user_mb * MB)


# The sync copy: the current state, replaced every time.


@router.put("/sync", status_code=204)
async def save_sync(
    request: Request,
    who: User,
    server: Ctx,
    copy_id: Annotated[Id, Query()],
    version: Annotated[int, Query(ge=1)],
    key_id: Annotated[Id, Query()],
    take_over: bool = False,
) -> None:
    """One phone sends it. Another one that has the user's data now says [take_over], and the first one learns it at its next try."""
    async with _upload(request, server) as data:
        before = server.db.one("SELECT * FROM sync_copy WHERE user_id = ?", who.user_id)
        _check_sender(before, who.device_id, version, take_over)
        if key_id != server.db.value("SELECT sync_key_id FROM user WHERE id = ?", who.user_id):
            raise ApiError(409, "keyring_changed", "The copy is encrypted with a key that was replaced")
        _check_space(server, who.user_id, data.size - (before["size"] if before else 0))
        name = f"users/{who.user_id}/sync/{new_id()}"
        await server.storage.put(name, data.file)
        with server.db.tx() as db:
            db.run(
                "INSERT INTO sync_copy VALUES (?, ?, ?, ?, ?, ?, ?, ?) ON CONFLICT (user_id) DO UPDATE SET copy_id = excluded.copy_id, "
                "version = excluded.version, key_id = excluded.key_id, device_id = excluded.device_id, object = excluded.object, "
                "size = excluded.size, saved_at = excluded.saved_at",
                who.user_id,
                copy_id,
                version,
                key_id,
                who.device_id,
                name,
                data.size,
                server.now(),
            )
        await asyncio.to_thread(_remember, server, who.user_id, name, data.file)
    if before:
        await server.storage.delete(before["object"])


def _check_sender(before: object, device_id: str, version: int, take_over: bool) -> None:
    if before is None or take_over:
        return
    row: dict = dict(before)  # pyright: ignore[reportCallIssue, reportArgumentType]
    if row["device_id"] not in (None, device_id):
        raise ApiError(409, "other_device", "Another phone sends the sync copy now")
    if version <= row["version"]:
        raise ApiError(409, "old_version", f"The server already has version {row['version']}")


@router.get("/sync/info")
async def sync_info(who: User, server: Ctx) -> SyncCopy:
    row = server.db.one("SELECT * FROM sync_copy WHERE user_id = ?", who.user_id)
    if row is None:
        raise ApiError(404, "not_found", "No sync copy yet")
    return SyncCopy(
        copy_id=row["copy_id"],
        version=row["version"],
        key_id=row["key_id"],
        size=row["size"],
        saved_at=moment(row["saved_at"]),
        from_this_device=row["device_id"] == who.device_id,
    )


@router.get("/sync", response_class=Response)
async def get_sync(who: User, server: Ctx) -> Response:
    name = server.db.value("SELECT object FROM sync_copy WHERE user_id = ?", who.user_id)
    return await _download(server, name, "No sync copy yet")


async def _download(server: Server, name: str | None, missing: str) -> Response:
    found = await server.storage.open(name) if name else None
    if found is None:
        raise ApiError(404, "not_found", missing)
    return StreamingResponse(found.pieces, media_type="application/octet-stream", headers={"Content-Length": str(found.size)})


@dataclass(frozen=True, slots=True)
class LoadedSync:
    copy_id: str
    version: int
    key_id: str
    saved_at: int
    data: bytes


async def load_sync(server: Server, user_id: str) -> LoadedSync | None:
    """From this machine if it is still here, else from the storage. Encrypted in both."""
    for _ in range(2):  # Once more if it was replaced while it was being read.
        row = server.db.one("SELECT * FROM sync_copy WHERE user_id = ?", user_id)
        if row is None:
            return None
        data = await asyncio.to_thread(_recall, server, user_id, row["object"])
        if data is None and (data := await server.storage.get(row["object"])) is not None:
            await asyncio.to_thread(_remember, server, user_id, row["object"], data)
        if data is not None:
            return LoadedSync(row["copy_id"], row["version"], row["key_id"], row["saved_at"], data)
    return None


def _cached(server: Server, user_id: str, name: str) -> os.PathLike[str]:
    return server.settings.cache_dir / f"{user_id}.{name.rsplit('/', 1)[-1]}"


def _recall(server: Server, user_id: str, name: str) -> bytes | None:
    path = server.settings.cache_dir / _cached(server, user_id, name)
    with contextlib.suppress(OSError):
        os.utime(path)
        return path.read_bytes()
    return None


def _remember(server: Server, user_id: str, name: str, data: bytes | Path) -> None:
    """A full disk only makes it slower."""
    folder = server.settings.cache_dir
    with contextlib.suppress(OSError):
        folder.mkdir(parents=True, exist_ok=True, mode=0o700)
        for old in folder.glob(f"{user_id}.*"):
            old.unlink(missing_ok=True)
        target = folder / _cached(server, user_id, name)
        if isinstance(data, Path):
            data.replace(target)
        else:
            target.write_bytes(data)
        files = sorted(((f.stat().st_mtime, f.stat().st_size, f) for f in folder.iterdir()), key=lambda f: f[0])
        total = sum(size for _, size, _ in files)
        for _, size, file in files:
            if total <= CACHE_BYTES:
                break
            file.unlink(missing_ok=True)
            total -= size


# Backups: added and expired, never changed.


@router.post("/backups", status_code=201)
async def add_backup(request: Request, who: User, server: Ctx, id: Annotated[Id, Query()], by_hand: bool = False) -> Backup:
    """The phone chooses the [id], so sending the same backup again after a lost answer makes no second one."""
    if (row := _backup(server, who.user_id, id)) is not None:
        return row
    async with _upload(request, server) as data:
        _check_space(server, who.user_id, data.size)
        await save_keyring_copy(server, who.user_id)
        name = f"users/{who.user_id}/backups/{id}"
        await server.storage.put(name, data.file)
        with server.db.tx() as db:
            # Always later than the one before, also when the machine's clock isn't set yet, or the newest could count as an old one.
            latest = db.value("SELECT max(made_at) FROM backup WHERE user_id = ?", who.user_id) or 0
            made_at = max(server.now(), latest + 1)
            db.run("INSERT OR IGNORE INTO backup VALUES (?, ?, ?, ?, ?, ?)", id, who.user_id, by_hand, name, data.size, made_at)
    await expire_backups(server, who.user_id)
    made = _backup(server, who.user_id, id)
    assert made  # noqa: S101 - the newest one is always kept
    return made


def _backup(server: Server, user_id: str, backup_id: str) -> Backup | None:
    row = server.db.one("SELECT * FROM backup WHERE user_id = ? AND id = ?", user_id, backup_id)
    return Backup(id=row["id"], by_hand=bool(row["by_hand"]), size=row["size"], made_at=moment(row["made_at"])) if row else None


@router.get("/backups")
async def backups(who: User, server: Ctx) -> list[Backup]:
    rows = server.db.all("SELECT * FROM backup WHERE user_id = ? ORDER BY made_at DESC, id", who.user_id)
    return [Backup(id=r["id"], by_hand=bool(r["by_hand"]), size=r["size"], made_at=moment(r["made_at"])) for r in rows]


@router.get("/backups/{backup_id}", response_class=Response)
async def get_backup(backup_id: str, who: User, server: Ctx) -> Response:
    name = server.db.value("SELECT object FROM backup WHERE user_id = ? AND id = ?", who.user_id, backup_id)
    return await _download(server, name, "No such backup")


@router.delete("/backups/{backup_id}", status_code=204)
async def delete_backup(backup_id: str, who: User, server: Ctx) -> None:
    if not await _delete_backups(server, who.user_id, [backup_id]):
        raise ApiError(404, "not_found", "No such backup")


async def _delete_backups(server: Server, user_id: str, ids: Iterable[str]) -> int:
    deleted = 0
    for backup_id in ids:
        name = server.db.value("SELECT object FROM backup WHERE user_id = ? AND id = ?", user_id, backup_id)
        if name is None:
            continue
        with server.db.tx() as db:
            deleted += db.run("DELETE FROM backup WHERE user_id = ? AND id = ?", user_id, backup_id)
        await server.storage.delete(name)
    return deleted


async def expire_backups(server: Server, user_id: str) -> None:
    rows = server.db.all("SELECT id, by_hand, made_at FROM backup WHERE user_id = ?", user_id)
    keep = kept_backups([(r["id"], bool(r["by_hand"]), r["made_at"]) for r in rows])
    await _delete_backups(server, user_id, [r["id"] for r in rows if r["id"] not in keep])


DAILY, WEEKLY, MONTHLY, BY_HAND = 7, 4, 6, 5


def kept_backups(made: Iterable[tuple[str, bool, int]]) -> set[str]:
    """Which of (id, by hand, when) stay: the newest of each of the last days, weeks and months that have one, and the last ones
    made by hand. Counted in days that have a backup, so a phone that was away for a month loses nothing by coming back."""
    newest = sorted(made, key=lambda b: (b[2], b[0]), reverse=True)
    by_itself = [b for b in newest if not b[1]]
    keep = {b[0] for b in [b for b in newest if b[1]][:BY_HAND]}

    def period(count: int, of: Callable[[date], object]) -> None:
        first: dict[object, str] = {}
        for backup_id, _, when in by_itself:
            first.setdefault(of(datetime.fromtimestamp(when, UTC).date()), backup_id)
        keep.update(list(first.values())[:count])

    period(DAILY, lambda day: day)
    period(WEEKLY, lambda day: day.isocalendar()[:2])
    period(MONTHLY, lambda day: (day.year, day.month))
    return keep


async def sweep_storage(server: Server) -> int:
    """Deletes objects that no record names: what an interrupted upload or deletion left behind."""
    known = {r[0] for r in server.db.all("SELECT object FROM backup UNION ALL SELECT object FROM sync_copy")}
    known |= {f"users/{r[0]}/keyring" for r in server.db.all("SELECT id FROM user")}
    yesterday = moment(server.now() - 86400)
    lost = [o.key for o in await server.storage.list("users/") if o.key not in known and o.changed_at < yesterday]
    for key in lost:
        await server.storage.delete(key)
    return len(lost)
