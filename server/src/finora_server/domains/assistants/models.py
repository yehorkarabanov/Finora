"""Claude's keys, and how much it is used."""

from sqlalchemy import ForeignKey
from sqlalchemy.orm import Mapped, mapped_column

from finora_server.infrastructure.database.base import Base


class AiKey(Base):
    __tablename__ = "ai_keys"

    id: Mapped[str] = mapped_column(primary_key=True)
    user_id: Mapped[str] = mapped_column(ForeignKey("users.id", ondelete="CASCADE"), index=True)
    name: Mapped[bytes]
    secret: Mapped[bytes]
    wrapped_sync_key: Mapped[bytes]
    sync_key_id: Mapped[str]
    read_only: Mapped[bool]
    created_at: Mapped[int]
    used_at: Mapped[int | None]


class AiDay(Base):
    __tablename__ = "ai_days"

    user_id: Mapped[str] = mapped_column(ForeignKey("users.id", ondelete="CASCADE"), primary_key=True)
    day: Mapped[str] = mapped_column(primary_key=True)
    requests: Mapped[int] = mapped_column(default=0)
    suggestions: Mapped[int] = mapped_column(default=0)
