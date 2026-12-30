"""What everybody works with: the settings, the database, the limits, and who hears what is new. There is one of these for the whole program."""

import asyncio
import time
from collections.abc import Callable
from dataclasses import dataclass, field

from finora_server.infrastructure.config import Settings
from finora_server.infrastructure.database.engine import Database
from finora_server.infrastructure.limits import Limits
from finora_server.infrastructure.logging import Problems
from finora_server.infrastructure.vault import Vault


@dataclass(frozen=True, slots=True)
class NewEntry:
    """In an event. With the event's key when guests have to hear about it, too."""

    event_id: str
    seq: int
    author: str
    event_key: bytes | None = field(default=None, repr=False)


@dataclass(frozen=True, slots=True)
class NewItem:
    """Something waits for a person."""

    user_id: str


type News = NewEntry | NewItem


@dataclass(slots=True)
class Context:
    settings: Settings
    db: Database
    limits: Limits = field(default_factory=Limits)
    telegram_name: str | None = None
    """The bot's name, once Telegram has told it."""
    listeners: list[Callable[[News], None]] = field(default_factory=list)
    """Told about everything new once it is written down: the bot, and whoever wakes the phones."""
    problems: Problems = field(default_factory=Problems)
    """What went wrong lately, for the admin."""
    opening: asyncio.Lock = field(default_factory=asyncio.Lock)
    """Held while records are open for Claude. One by one, because each needs up to 60 MB of memory, and Python wouldn't do two of them
    faster than one after the other."""

    vault: Vault = field(init=False)

    def __post_init__(self) -> None:
        self.vault = Vault(self.settings.key, self.settings.previous_key)

    def now(self) -> int:
        return int(time.time())

    def tell(self, news: News) -> None:
        """Only after the transaction: whoever hears it looks into the records at once."""
        for listener in self.listeners:
            listener(news)
