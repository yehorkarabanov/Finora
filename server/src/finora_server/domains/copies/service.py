"""The two copies of a user's data. Both arrive encrypted; the server only counts bytes and dates."""

import asyncio
import contextlib
import shutil
from collections.abc import AsyncGenerator, AsyncIterator, Iterable
from dataclasses import dataclass
from pathlib import Path

import anyio
from sqlalchemy import func, select
from sqlalchemy.ext.asyncio import AsyncSession

from finora_server.context import Context
from finora_server.domains.accounts.models import User
from finora_server.domains.accounts.service import Caller, save_keyring_copy
from finora_server.domains.common.errors import (
    ConflictError,
    InvalidError,
    NoSpaceError,
    NotFoundError,
    RefusedError,
    TooSlowError,
)
from finora_server.domains.common.schemas import moment
from finora_server.domains.common.text import new_id
from finora_server.domains.copies.cache import CopyCache
from finora_server.domains.copies.models import Backup, SyncCopy
from finora_server.domains.copies.retention import kept_backups
from finora_server.domains.copies.schemas import BackupInfo, BackupQuery, Space, SyncInfo, SyncQuery
from finora_server.infrastructure import crypto
from finora_server.infrastructure.config import MB
from finora_server.infrastructure.limits import DAY
from finora_server.infrastructure.storage import Stream

UPLOAD_SECONDS = 300


# Receiving.


@dataclass(frozen=True, slots=True)
class Upload:
    file: Path
    size: int


@contextlib.asynccontextmanager
async def _received(ctx: Context, pieces: AsyncIterator[bytes]) -> AsyncGenerator[Upload]:
    """In a file that is deleted afterwards: a few large backups at once would need more memory than there is."""
    folder = anyio.Path(_incoming(ctx))
    file = folder / new_id()
    async with ctx.uploads:
        await folder.mkdir(parents=True, exist_ok=True, mode=0o700)
        try:
            try:
                async with asyncio.timeout(UPLOAD_SECONDS):
                    start, size = await _receive(pieces, file)
            except TimeoutError:
                raise TooSlowError("too_slow", "The upload took too long") from None
            if not crypto.is_sealed(start):
                raise InvalidError("not_encrypted", "Copies have to be encrypted before they are sent")
            yield Upload(Path(file), size)
        finally:
            await file.unlink(missing_ok=True)


async def _receive(pieces: AsyncIterator[bytes], file: anyio.Path) -> tuple[bytes, int]:
    """The first bytes, and how many there were."""
    start, size = b"", 0
    async with await file.open("wb") as target:
        async for piece in pieces:
            if len(start) < crypto.OVERHEAD:
                start += piece[: crypto.OVERHEAD]
            size += len(piece)
            await target.write(piece)
    return start, size


def _incoming(ctx: Context) -> Path:
    return ctx.settings.data_dir / "incoming"


def forget_uploads(ctx: Context) -> None:
    """At the start: what a crash in the middle of an upload left behind."""
    shutil.rmtree(_incoming(ctx), ignore_errors=True)


# How much there is.


async def used_bytes(db: AsyncSession) -> dict[str, int]:
    """By user. Who keeps nothing isn't in it."""
    used: dict[str, int] = {}
    for table in (Backup, SyncCopy):
        for user_id, size in await db.execute(select(table.user_id, func.sum(table.size)).group_by(table.user_id)):
            used[user_id] = used.get(user_id, 0) + int(size)
    return used


async def _used_by(db: AsyncSession, user_id: str) -> int:
    backups = select(func.sum(Backup.size)).where(Backup.user_id == user_id)
    sync = select(SyncCopy.size).where(SyncCopy.user_id == user_id)
    return int(await db.scalar(backups) or 0) + (await db.scalar(sync) or 0)


async def _check_space(db: AsyncSession, ctx: Context, user_id: str, more: int) -> None:
    if await _used_by(db, user_id) + more > ctx.settings.max_user_mb * MB:
        raise NoSpaceError("no_space", f"All {ctx.settings.max_user_mb} MB are used, delete an old backup")


async def space(ctx: Context, user_id: str) -> Space:
    async with ctx.db.read() as db:
        return Space(used=await _used_by(db, user_id), limit=ctx.settings.max_user_mb * MB)


# The sync copy: the current state, replaced every time.


async def save_sync(ctx: Context, who: Caller, about: SyncQuery, pieces: AsyncIterator[bytes]) -> None:
    async with _received(ctx, pieces) as data:
        async with ctx.db.read() as db:
            await _check_sync(db, ctx, who, about, data.size)
        name = f"users/{who.user_id}/sync/{new_id()}"
        await ctx.storage.put(name, data.file)
        try:
            async with ctx.db.tx() as db:
                # Again: another phone may have been faster while this one was uploading.
                before = await _check_sync(db, ctx, who, about, data.size)
                await db.merge(
                    SyncCopy(
                        user_id=who.user_id,
                        copy_id=about.copy_id,
                        version=about.version,
                        key_id=about.key_id,
                        device_id=who.device_id,
                        object=name,
                        size=data.size,
                        saved_at=ctx.now(),
                    )
                )
        except RefusedError:
            await ctx.storage.delete(name)
            raise
        await asyncio.to_thread(_cache(ctx).put, who.user_id, name, data.file)
    if before is not None:
        await ctx.storage.delete(before)


async def _check_sync(db: AsyncSession, ctx: Context, who: Caller, new: SyncQuery, size: int) -> str | None:
    """The name of the object that will be replaced."""
    before = await db.get(SyncCopy, who.user_id)
    if before is not None and not new.take_over:
        if before.device_id not in (None, who.device_id):
            raise ConflictError("other_device", "Another phone sends the sync copy now")
        if new.version <= before.version:
            raise ConflictError("old_version", f"The server already has version {before.version}")
    if new.key_id != await db.scalar(select(User.sync_key_id).where(User.id == who.user_id)):
        raise ConflictError("keyring_changed", "The copy is encrypted with a key that was replaced")
    await _check_space(db, ctx, who.user_id, size - (before.size if before else 0))
    return before.object if before else None


async def _sync_of(ctx: Context, user_id: str) -> SyncCopy:
    async with ctx.db.read() as db:
        found = await db.get(SyncCopy, user_id)
    if found is None:
        raise NotFoundError("not_found", "No sync copy yet")
    return found


async def sync_info(ctx: Context, who: Caller) -> SyncInfo:
    found = await _sync_of(ctx, who.user_id)
    return SyncInfo(
        copy_id=found.copy_id,
        version=found.version,
        key_id=found.key_id,
        size=found.size,
        saved_at=moment(found.saved_at),
        from_this_device=found.device_id == who.device_id,
    )


async def open_sync(ctx: Context, user_id: str) -> Stream:
    return await _open(ctx, (await _sync_of(ctx, user_id)).object)


async def _open(ctx: Context, name: str) -> Stream:
    found = await ctx.storage.open(name)
    if found is None:
        raise NotFoundError("not_found", "The storage doesn't have it any more")
    return found


@dataclass(frozen=True, slots=True)
class LoadedSync:
    copy_id: str
    version: int
    key_id: str
    saved_at: int
    data: bytes


async def load_sync(ctx: Context, user_id: str) -> LoadedSync | None:
    """From this machine if it is still here, else from the storage. Encrypted in both."""
    cache = _cache(ctx)
    for _ in range(2):  # Once more if it was replaced while it was being read.
        async with ctx.db.read() as db:
            found = await db.get(SyncCopy, user_id)
        if found is None:
            return None
        data = await asyncio.to_thread(cache.get, user_id, found.object)
        if data is None and (data := await ctx.storage.get(found.object)) is not None:
            await asyncio.to_thread(cache.put, user_id, found.object, data)
        if data is not None:
            return LoadedSync(found.copy_id, found.version, found.key_id, found.saved_at, data)
    return None


def _cache(ctx: Context) -> CopyCache:
    return CopyCache(ctx.settings.cache_dir)


# Backups: added and expired, never changed.


async def add_backup(ctx: Context, user_id: str, about: BackupQuery, pieces: AsyncIterator[bytes]) -> BackupInfo:
    async with ctx.db.read() as db:
        before = await db.get(Backup, (user_id, about.id))
    if before is not None:
        return _shown(before)
    async with _received(ctx, pieces) as data:
        async with ctx.db.read() as db:
            await _check_space(db, ctx, user_id, data.size)
        await save_keyring_copy(ctx, user_id)
        name = f"users/{user_id}/backups/{about.id}"
        await ctx.storage.put(name, data.file)
        async with ctx.db.tx() as db:
            made = await db.get(Backup, (user_id, about.id))
            if made is None:
                latest = await db.scalar(select(func.max(Backup.made_at)).where(Backup.user_id == user_id))
                made = Backup(
                    user_id=user_id,
                    id=about.id,
                    by_hand=about.by_hand,
                    object=name,
                    size=data.size,
                    # Later than the one before, also when the machine's clock isn't set yet, or the newest could count as an old one.
                    made_at=max(ctx.now(), (latest or 0) + 1),
                )
                db.add(made)
    await _expire(ctx, user_id)
    return _shown(made)


def _shown(backup: Backup) -> BackupInfo:
    return BackupInfo(id=backup.id, by_hand=backup.by_hand, size=backup.size, made_at=moment(backup.made_at))


async def backups(ctx: Context, user_id: str) -> list[BackupInfo]:
    own = select(Backup).where(Backup.user_id == user_id)
    async with ctx.db.read() as db:
        return [_shown(b) for b in await db.scalars(own.order_by(Backup.made_at.desc(), Backup.id))]


async def open_backup(ctx: Context, user_id: str, backup_id: str) -> Stream:
    async with ctx.db.read() as db:
        found = await db.get(Backup, (user_id, backup_id))
    if found is None:
        raise NotFoundError("not_found", "No such backup")
    return await _open(ctx, found.object)


async def delete_backup(ctx: Context, user_id: str, backup_id: str) -> None:
    if not await _delete(ctx, user_id, [backup_id]):
        raise NotFoundError("not_found", "No such backup")


async def _delete(ctx: Context, user_id: str, ids: Iterable[str]) -> int:
    deleted = 0
    for backup_id in ids:
        async with ctx.db.tx() as db:
            found = await db.get(Backup, (user_id, backup_id))
            if found is not None:
                await db.delete(found)
        if found is not None:
            await ctx.storage.delete(found.object)
            deleted += 1
    return deleted


# What the server does by itself.


async def _expire(ctx: Context, user_id: str) -> None:
    async with ctx.db.read() as db:
        made = (await db.scalars(select(Backup).where(Backup.user_id == user_id))).all()
    keep = kept_backups((b.id, b.by_hand, b.made_at) for b in made)
    await _delete(ctx, user_id, [b.id for b in made if b.id not in keep])


async def expire_backups(ctx: Context) -> None:
    async with ctx.db.read() as db:
        users = (await db.scalars(select(Backup.user_id).distinct())).all()
    for user_id in users:
        await _expire(ctx, user_id)


async def sweep_storage(ctx: Context) -> int:
    """Deletes objects that no record names: what an interrupted upload or deletion left behind."""
    async with ctx.db.read() as db:
        known = {*await db.scalars(select(Backup.object)), *await db.scalars(select(SyncCopy.object))}
        known |= {f"users/{user_id}/keyring" for user_id in await db.scalars(select(User.id))}
    yesterday = moment(ctx.now() - DAY)
    lost = [o.key for o in await ctx.storage.objects("users/") if o.key not in known and o.changed_at < yesterday]
    for key in lost:
        await ctx.storage.delete(key)
    return len(lost)
