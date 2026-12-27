"""Where encrypted data is kept: any S3-compatible service, or a folder. The rest of the server doesn't know which."""

import asyncio
from collections.abc import AsyncGenerator, AsyncIterator, Awaitable
from contextlib import asynccontextmanager, nullcontext
from dataclasses import dataclass
from datetime import datetime, timedelta
from pathlib import Path
from typing import TYPE_CHECKING, Protocol

import obstore
from obstore.exceptions import BaseError
from obstore.store import LocalStore, MemoryStore, S3Store

if TYPE_CHECKING:
    from finora_server.infrastructure.config import Settings

type Store = S3Store | LocalStore | MemoryStore


class StorageError(Exception):
    """The storage can't be reached or refuses. Trying again later may help."""


@dataclass(frozen=True, slots=True)
class StoredObject:
    key: str
    size: int
    changed_at: datetime


@dataclass(frozen=True, slots=True)
class Stream:
    """An object that comes in pieces, so that a large one doesn't have to fit in memory."""

    size: int
    pieces: AsyncIterator[bytes]


class Storage(Protocol):
    async def put(self, key: str, data: bytes | Path) -> None:
        """All of it or nothing: nobody ever sees half an object. A file is sent in pieces."""
        ...

    async def get(self, key: str) -> bytes | None: ...

    async def open(self, key: str) -> Stream | None: ...

    async def delete(self, key: str) -> None:
        """Deleting what isn't there is fine."""
        ...

    async def objects(self, prefix: str) -> list[StoredObject]: ...


class ObjectStorage:
    def __init__(self, store: Store) -> None:
        self._store = store
        self._files = asyncio.Semaphore(2)

    async def put(self, key: str, data: bytes | Path) -> None:
        # A file goes in parts of 5 MB, two at a time. Eight files at once would need a third of the server's memory.
        async with self._files if isinstance(data, Path) else nullcontext(), _errors("write", key):
            await obstore.put_async(self._store, key, data, max_concurrency=2)

    async def get(self, key: str) -> bytes | None:
        async with _errors("read", key):
            result = await _or_none(obstore.get_async(self._store, key))
            return bytes(await result.bytes_async()) if result is not None else None

    async def open(self, key: str) -> Stream | None:
        async with _errors("read", key):
            result = await _or_none(obstore.get_async(self._store, key))
        if result is None:
            return None

        async def pieces() -> AsyncIterator[bytes]:
            async with _errors("read", key):
                async for piece in result.stream(min_chunk_size=256 * 1024):
                    yield bytes(piece)

        return Stream(result.meta["size"], pieces())

    async def delete(self, key: str) -> None:
        async with _errors("delete", key):
            await _or_none(obstore.delete_async(self._store, key))

    async def objects(self, prefix: str) -> list[StoredObject]:
        async with _errors("list", prefix):
            found: list[StoredObject] = []
            async for batch in obstore.list(self._store, prefix):
                found += [StoredObject(o["path"], o["size"], o["last_modified"]) for o in batch]
            return found


async def _or_none[T](call: Awaitable[T]) -> T | None:
    """Every service has its own error for a missing object; they all mean None here."""
    try:
        return await call
    except FileNotFoundError:
        return None


@asynccontextmanager
async def _errors(what: str, key: str) -> AsyncGenerator[None]:
    try:
        yield
    except (BaseError, OSError) as error:
        # The message may have the address in it, never a secret.
        raise StorageError(f"Can't {what} {key}: {type(error).__name__}: {str(error).splitlines()[0][:300]}") from error


def open_storage(settings: Settings) -> Storage:
    if settings.storage == "s3":
        return s3_storage(settings)
    folder = settings.data_dir / "storage"
    folder.mkdir(parents=True, exist_ok=True, mode=0o700)
    return folder_storage(folder)


def folder_storage(folder: Path) -> Storage:
    return ObjectStorage(LocalStore(folder, automatic_cleanup=True))


def memory_storage() -> Storage:
    return ObjectStorage(MemoryStore())


def s3_storage(settings: Settings) -> Storage:
    if settings.s3_access_key is None or settings.s3_secret_key is None:
        raise ValueError("The settings let S3 through without its keys")
    endpoint = settings.s3_endpoint or ""
    return ObjectStorage(
        S3Store(
            settings.s3_bucket,
            prefix=settings.s3_prefix.strip("/") or None,
            region=settings.s3_region,
            access_key_id=settings.s3_access_key.get_secret_value(),
            secret_access_key=settings.s3_secret_key.get_secret_value(),
            virtual_hosted_style_request=False,
            client_options={
                "timeout": timedelta(seconds=60),
                "connect_timeout": timedelta(seconds=10),
                "allow_http": endpoint.startswith("http://"),
            },
            # The type stubs don't let `endpoint` be None.
            retry_config={"max_retries": 3, "retry_timeout": timedelta(seconds=30)},
            **({"endpoint": endpoint} if endpoint else {}),
        )
    )
