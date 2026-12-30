"""Claude's key, and what it opens."""

from sqlalchemy import ForeignKey
from sqlalchemy.orm import Mapped, mapped_column

from finora_server.infrastructure.database.base import Base


class AiKey(Base):
    """Everybody has at most one."""

    __tablename__ = "ai_keys"

    user_id: Mapped[str] = mapped_column(ForeignKey("users.id", ondelete="CASCADE"), primary_key=True)
    id: Mapped[str] = mapped_column(unique=True)
    name: Mapped[bytes]
    secret: Mapped[bytes]
    created_at: Mapped[int]
    used_at: Mapped[int | None]


class Extract(Base):
    """The records Claude may read, encrypted with what only the key itself opens. It goes together with the key."""

    __tablename__ = "extracts"

    key_id: Mapped[str] = mapped_column(ForeignKey("ai_keys.id", ondelete="CASCADE"), primary_key=True)
    data: Mapped[bytes]
    saved_at: Mapped[int]
