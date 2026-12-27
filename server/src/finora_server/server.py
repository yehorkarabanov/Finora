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


@dataclass(slots=True)
class Server:
    settings: Settings
    db: Database
    storage: Storage
    mirror: MirrorStatus = field(default_factory=MirrorStatus)
    limits: Limits = field(default_factory=Limits)
    clock: Callable[[], float] = time.time
    heavy: asyncio.Semaphore = field(default_factory=lambda: asyncio.Semaphore(3))
    """Held while a whole copy is in memory, so that a few phones at once don't need more than there is."""

    def now(self) -> int:
        return int(self.clock())


def get_server(request: Request) -> Server:
    return request.app.state.server


type Ctx = Annotated[Server, Depends(get_server)]
