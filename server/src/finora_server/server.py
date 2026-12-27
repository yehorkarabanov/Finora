"""What the features share. One of these lives in `app.state.server`."""

import asyncio
import time
from collections.abc import Callable
from dataclasses import dataclass, field
from typing import Annotated

from fastapi import Depends, Request

from finora_server.config import Settings
from finora_server.database import Database
from finora_server.limits import Limits
from finora_server.mirror import MirrorStatus
from finora_server.storage import Storage
from finora_server.usage import Usage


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
    entry_added: list[Callable[[str, int], None]] = field(default_factory=list)
    """Told the event and the number of every entry that guests can see."""
    clock: Callable[[], float] = time.time
    heavy: asyncio.Semaphore = field(default_factory=lambda: asyncio.Semaphore(3))
    """Held while a whole copy is received or sent, so that a few phones at once don't need more memory than there is."""
    opening: asyncio.Semaphore = field(default_factory=lambda: asyncio.Semaphore(3))
    """Held while a copy is open for Claude. Separate, so that a slow upload doesn't hold Claude up."""

    def now(self) -> int:
        return int(self.clock())


def get_server(request: Request) -> Server:
    return request.app.state.server


type Ctx = Annotated[Server, Depends(get_server)]
