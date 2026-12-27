"""Who uses the server, and their phones."""

from typing import Literal

from sqlalchemy import CheckConstraint, ForeignKey, Text
from sqlalchemy.orm import Mapped, mapped_column

from finora_server.infrastructure.database.base import Base


class User(Base):
    __tablename__ = "users"
    __table_args__ = (CheckConstraint("state IN ('waiting', 'active', 'blocked')", name="state"),)

    id: Mapped[str] = mapped_column(primary_key=True)
    login_mark: Mapped[bytes] = mapped_column(unique=True)
    login: Mapped[bytes]
    name: Mapped[bytes]
    state: Mapped[Literal["waiting", "active", "blocked"]] = mapped_column(Text())
    kdf: Mapped[str]
    login_secret: Mapped[bytes]
    recovery_secret: Mapped[bytes]
    identity_key: Mapped[bytes]
    keyring: Mapped[str]
    keyring_version: Mapped[int] = mapped_column(default=1)
    sync_key_id: Mapped[str]
    created_at: Mapped[int]
    approved_at: Mapped[int | None]


class Device(Base):
    __tablename__ = "devices"

    id: Mapped[str] = mapped_column(primary_key=True)
    user_id: Mapped[str] = mapped_column(ForeignKey("users.id", ondelete="CASCADE"), index=True)
    name: Mapped[bytes]
    secret: Mapped[bytes] = mapped_column(unique=True)
    created_at: Mapped[int]
    seen_at: Mapped[int]
