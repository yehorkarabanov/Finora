"""Shared events, who is in them, and their encrypted entries. The key of an event is only on the phones."""

from sqlalchemy import ForeignKey, UniqueConstraint
from sqlalchemy.orm import Mapped, mapped_column

from finora_server.infrastructure.database.base import Base


class Event(Base):
    __tablename__ = "events"

    id: Mapped[str] = mapped_column(primary_key=True)
    owner_id: Mapped[str] = mapped_column(ForeignKey("users.id", ondelete="CASCADE"), index=True)
    created_at: Mapped[int]


class EventMember(Base):
    __tablename__ = "event_members"

    event_id: Mapped[str] = mapped_column(ForeignKey("events.id", ondelete="CASCADE"), primary_key=True)
    user_id: Mapped[str] = mapped_column(ForeignKey("users.id", ondelete="CASCADE"), primary_key=True, index=True)
    joined: Mapped[bool]


class EventEntry(Base):
    __tablename__ = "event_entries"
    __table_args__ = (UniqueConstraint("event_id", "id"),)

    event_id: Mapped[str] = mapped_column(ForeignKey("events.id", ondelete="CASCADE"), primary_key=True)
    seq: Mapped[int] = mapped_column(primary_key=True, autoincrement=False)
    id: Mapped[str]
    author: Mapped[str]
    body: Mapped[bytes]
    created_at: Mapped[int]
