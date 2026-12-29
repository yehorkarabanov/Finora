"""Who uses the server."""

from typing import Literal

from sqlalchemy import CheckConstraint, Text
from sqlalchemy.orm import Mapped, mapped_column

from finora_server.infrastructure.database.base import Base


class User(Base):
    """A person and their one phone."""

    __tablename__ = "users"
    __table_args__ = (CheckConstraint("state IN ('waiting', 'active', 'blocked')", name="state"),)

    id: Mapped[str] = mapped_column(primary_key=True)
    name: Mapped[bytes]
    state: Mapped[Literal["waiting", "active", "blocked"]] = mapped_column(Text())
    secret: Mapped[bytes] = mapped_column(unique=True)
    """What recognizes the phone's token."""
    identity_key: Mapped[bytes]
    push: Mapped[bytes | None]
    """How to wake the phone, see [finora_server.domains.push]."""
    created_at: Mapped[int]
    approved_at: Mapped[int | None]
    seen_at: Mapped[int]
