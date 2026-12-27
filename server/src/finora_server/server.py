"""What the features share. One of these lives in `app.state.server`."""

import asyncio
import time
from collections.abc import Callable
from dataclasses import dataclass, field
from typing import Annotated, cast

from fastapi import Depends, Request

from finora_server.config import Settings
from finora_server.database import Database
from finora_server.limits import Limits
from finora_server.mirror import MirrorStatus
from finora_server.storage import Storage
from finora_server.usage import Usage
from finora_server.vault import Vault


@dataclass(frozen=True, slots=True)
class News:
    """An entry that an event's guests have to hear about, and the key that opens it."""

    event_id: str
    seq: int
    event_key: bytes = field(repr=False)


@dataclass(slots=True)
class Server:
    settings: Settings
    db: Database
    storage: Storage
    mirror: MirrorStatus = field(default_factory=MirrorStatus)
    limits: Limits = field(default_factory=Limits)
    usage: Usage = field(default_factory=Usage)
    telegram_name: str | None = None
    """The bot's name, once Telegram has told it."""
    listeners: list[Callable[[News], None]] = field(default_factory=list)
    """Told about every new entry of an event that came with the event's key."""
    clock: Callable[[], float] = time.time
    uploads: asyncio.Semaphore = field(default_factory=lambda: asyncio.Semaphore(8))
    """Held while a copy is received: each takes up to 25 MB of the disk for that time."""
    opening: asyncio.Lock = field(default_factory=asyncio.Lock)
    """Held while a copy is open for Claude. One by one, because each needs up to 100 MB of memory, and Python wouldn't do two of them
    faster than one after the other."""

    vault: Vault = field(init=False)

    def __post_init__(self) -> None:
        self.vault = Vault(self.settings.key, self.settings.previous_key)

    def now(self) -> int:
        return int(self.clock())

    def tell(self, news: News) -> None:
        for listener in self.listeners:
            listener(news)


def get_server(request: Request) -> Server:
    return cast("Server", request.app.state.server)


type Ctx = Annotated[Server, Depends(get_server)]
