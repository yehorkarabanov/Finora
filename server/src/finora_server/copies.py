"""The two copies of a user's data. Both arrive encrypted; the server only counts bytes and dates."""

import asyncio
import contextlib
import logging
import os
import shutil
from collections.abc import AsyncGenerator, Callable, Iterable
from dataclasses import dataclass
from datetime import UTC, date, datetime
from pathlib import Path
from typing import Annotated, BinaryIO

from fastapi import APIRouter, Query, Request, Response
from fastapi.responses import StreamingResponse
from pydantic import BaseModel, Field
from sqlalchemy import func, select
from sqlalchemy.ext.asyncio import AsyncSession
from starlette.requests import ClientDisconnect

from finora_server import crypto, records
from finora_server.accounts import Body, Caller, Id, User, save_keyring_copy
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
async def _upload(request: Request, server: Server) -> AsyncGenerator[Upload]:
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
    target = await asyncio.to_thread(_create, file)
    try:
        async for piece in request.stream():
            if len(start) < crypto.OVERHEAD:
                start += piece[: crypto.OVERHEAD]
            size += len(piece)
            await asyncio.to_thread(target.write, piece)
    finally:
        await asyncio.to_thread(target.close)
    return start, size


def _create(file: Path) -> BinaryIO:
    return file.open("wb")


def _incoming(server: Server) -> Path:
    return server.settings.data_dir / "incoming"


def forget_uploads(server: Server) -> None:
    """At the start: what a crash in the middle of an upload left behind."""
    shutil.rmtree(_incoming(server), ignore_errors=True)


async def used_bytes(db: AsyncSession) -> dict[str, int]:
    """By user. Who keeps nothing isn't in it."""
    used: dict[str, int] = {}
    for table in (records.Backup, records.SyncCopy):
        for user_id, size in await db.execute(select(table.user_id, func.sum(table.size)).group_by(table.user_id)):
            used[user_id] = used.get(user_id, 0) + int(size)
    return used


async def _used_by(db: AsyncSession, user_id: str) -> int:
    backups = select(func.sum(records.Backup.size)).where(records.Backup.user_id == user_id)
    sync = select(records.SyncCopy.size).where(records.SyncCopy.user_id == user_id)
    return int(await db.scalar(backups) or 0) + (await db.scalar(sync) or 0)


async def _check_space(db: AsyncSession, server: Server, user_id: str, more: int) -> None:
    if await _used_by(db, user_id) + more > server.settings.max_user_mb * MB:
        raise ApiError(507, "no_space", f"All {server.settings.max_user_mb} MB are used, delete an old backup")


@router.get("/space")
async def space(who: User, server: Ctx) -> Space:
    async with server.db.read() as db:
        return Space(used=await _used_by(db, who.user_id), limit=server.settings.max_user_mb * MB)


# The sync copy: the current state, replaced every time.


class SyncQuery(Body):
    """What goes with the bytes of a sync copy."""

    copy_id: Id
    version: int = Field(ge=1)
    key_id: Id
    take_over: bool = False
    """This phone has the user's data now, whoever sent the copy before."""


@router.put("/sync", status_code=204)
async def save_sync(request: Request, who: User, server: Ctx, about: Annotated[SyncQuery, Query()]) -> None:
    """One phone sends it. When another one takes over, the first one learns it at its next try."""
    async with _upload(request, server) as data:
        async with server.db.read() as db:
            await _check_sync(db, server, who, about, data.size)
        name = f"users/{who.user_id}/sync/{new_id()}"
        await server.storage.put(name, data.file)
        try:
            async with server.db.tx() as db:
                # Again: another phone may have been faster while this one was uploading.
                before = await _check_sync(db, server, who, about, data.size)
                await db.merge(
                    records.SyncCopy(
                        user_id=who.user_id,
                        copy_id=about.copy_id,
                        version=about.version,
                        key_id=about.key_id,
                        device_id=who.device_id,
                        object=name,
                        size=data.size,
                        saved_at=server.now(),
                    )
                )
        except ApiError:
            await server.storage.delete(name)
            raise
        await asyncio.to_thread(_remember, server, who.user_id, name, data.file)
    if before is not None:
        await server.storage.delete(before)


async def _check_sync(db: AsyncSession, server: Server, who: Caller, new: SyncQuery, size: int) -> str | None:
    """The name of the object that will be replaced."""
    before = await db.get(records.SyncCopy, who.user_id)
    if before is not None and not new.take_over:
        if before.device_id not in (None, who.device_id):
            raise ApiError(409, "other_device", "Another phone sends the sync copy now")
        if new.version <= before.version:
            raise ApiError(409, "old_version", f"The server already has version {before.version}")
    if new.key_id != await db.scalar(select(records.User.sync_key_id).where(records.User.id == who.user_id)):
        raise ApiError(409, "keyring_changed", "The copy is encrypted with a key that was replaced")
    await _check_space(db, server, who.user_id, size - (before.size if before else 0))
    return before.object if before else None


@router.get("/sync/info")
async def sync_info(who: User, server: Ctx) -> SyncCopy:
    async with server.db.read() as db:
        found = await db.get(records.SyncCopy, who.user_id)
    if found is None:
        raise ApiError(404, "not_found", "No sync copy yet")
    return SyncCopy(
        copy_id=found.copy_id,
        version=found.version,
        key_id=found.key_id,
        size=found.size,
        saved_at=moment(found.saved_at),
        from_this_device=found.device_id == who.device_id,
    )


@router.get("/sync", response_class=Response)
async def get_sync(who: User, server: Ctx) -> Response:
    async with server.db.read() as db:
        found = await db.get(records.SyncCopy, who.user_id)
    return await _download(server, found.object if found else None, "No sync copy yet")


async def _download(server: Server, name: str | None, missing: str) -> Response:
    found = None if name is None else await server.storage.open(name)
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
        async with server.db.read() as db:
            found = await db.get(records.SyncCopy, user_id)
        if found is None:
            return None
        data = await asyncio.to_thread(_recall, server, user_id, found.object)
        if data is None and (data := await server.storage.get(found.object)) is not None:
            await asyncio.to_thread(_remember, server, user_id, found.object, data)
        if data is not None:
            return LoadedSync(found.copy_id, found.version, found.key_id, found.saved_at, data)
    return None


def _cached(server: Server, user_id: str, name: str) -> Path:
    return server.settings.cache_dir / f"{user_id}.{name.rsplit('/', 1)[-1]}"


def _recall(server: Server, user_id: str, name: str) -> bytes | None:
    path = _cached(server, user_id, name)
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
        target = _cached(server, user_id, name)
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


class BackupQuery(Body):
    """What goes with the bytes of a backup."""

    id: Id
    """Chosen by the phone, so sending the same backup again after a lost answer makes no second one."""
    by_hand: bool = False


@router.post("/backups", status_code=201)
async def add_backup(request: Request, who: User, server: Ctx, about: Annotated[BackupQuery, Query()]) -> Backup:
    async with server.db.read() as db:
        before = await db.get(records.Backup, (who.user_id, about.id))
    if before is not None:
        return _shown(before)
    async with _upload(request, server) as data:
        async with server.db.read() as db:
            await _check_space(db, server, who.user_id, data.size)
        await save_keyring_copy(server, who.user_id)
        name = f"users/{who.user_id}/backups/{about.id}"
        await server.storage.put(name, data.file)
        async with server.db.tx() as db:
            made = await db.get(records.Backup, (who.user_id, about.id))
            if made is None:
                latest = await db.scalar(select(func.max(records.Backup.made_at)).where(records.Backup.user_id == who.user_id))
                made = records.Backup(
                    user_id=who.user_id,
                    id=about.id,
                    by_hand=about.by_hand,
                    object=name,
                    size=data.size,
                    # Later than the one before, also when the machine's clock isn't set yet, or the newest could count as an old one.
                    made_at=max(server.now(), (latest or 0) + 1),
                )
                db.add(made)
    await expire_backups(server, who.user_id)
    return _shown(made)


def _shown(backup: records.Backup) -> Backup:
    return Backup(id=backup.id, by_hand=backup.by_hand, size=backup.size, made_at=moment(backup.made_at))


@router.get("/backups")
async def backups(who: User, server: Ctx) -> list[Backup]:
    own = select(records.Backup).where(records.Backup.user_id == who.user_id)
    async with server.db.read() as db:
        return [_shown(b) for b in await db.scalars(own.order_by(records.Backup.made_at.desc(), records.Backup.id))]


@router.get("/backups/{backup_id}", response_class=Response)
async def get_backup(backup_id: str, who: User, server: Ctx) -> Response:
    async with server.db.read() as db:
        found = await db.get(records.Backup, (who.user_id, backup_id))
    return await _download(server, found.object if found else None, "No such backup")


@router.delete("/backups/{backup_id}", status_code=204)
async def delete_backup(backup_id: str, who: User, server: Ctx) -> None:
    if not await _delete_backups(server, who.user_id, [backup_id]):
        raise ApiError(404, "not_found", "No such backup")


async def _delete_backups(server: Server, user_id: str, ids: Iterable[str]) -> int:
    deleted = 0
    for backup_id in ids:
        async with server.db.tx() as db:
            found = await db.get(records.Backup, (user_id, backup_id))
            if found is not None:
                await db.delete(found)
        if found is not None:
            await server.storage.delete(found.object)
            deleted += 1
    return deleted


async def expire_backups(server: Server, user_id: str) -> None:
    async with server.db.read() as db:
        made = (await db.scalars(select(records.Backup).where(records.Backup.user_id == user_id))).all()
    keep = kept_backups((b.id, b.by_hand, b.made_at) for b in made)
    await _delete_backups(server, user_id, [b.id for b in made if b.id not in keep])


async def expire_all_backups(server: Server) -> None:
    async with server.db.read() as db:
        users = (await db.scalars(select(records.Backup.user_id).distinct())).all()
    for user_id in users:
        await expire_backups(server, user_id)


DAILY, WEEKLY, MONTHLY, BY_HAND = 7, 4, 6, 5


def kept_backups(made: Iterable[tuple[str, bool, int]]) -> set[str]:
    """Which of (id, by hand, when) stay: the newest of each of the last days, weeks and months that have one, and the last ones
    made by hand. Counted in days that have a backup, so a phone that was away for a month loses nothing by coming back.
    """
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
    async with server.db.read() as db:
        known = {*await db.scalars(select(records.Backup.object)), *await db.scalars(select(records.SyncCopy.object))}
        known |= {f"users/{user_id}/keyring" for user_id in await db.scalars(select(records.User.id))}
    yesterday = moment(server.now() - 86400)
    lost = [o.key for o in await server.storage.objects("users/") if o.key not in known and o.changed_at < yesterday]
    for key in lost:
        await server.storage.delete(key)
    return len(lost)
