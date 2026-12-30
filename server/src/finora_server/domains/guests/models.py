"""People without Finora, who are in an event through Telegram."""

from sqlalchemy import ForeignKey, UniqueConstraint
from sqlalchemy.orm import Mapped, mapped_column

from finora_server.infrastructure.database.base import Base


class GuestInvite(Base):
    """The event's key is encrypted with the invitation link, which only the phone and the invited person have."""

    __tablename__ = "guest_invites"

    code: Mapped[bytes] = mapped_column(primary_key=True)
    event_id: Mapped[str] = mapped_column(ForeignKey("events.id", ondelete="CASCADE"), index=True)
    sealed_key: Mapped[bytes]
    person_id: Mapped[str | None]
    expires_at: Mapped[int]


class Guest(Base):
    """The event's key is encrypted with a key that is only in the buttons of this guest's chat."""

    __tablename__ = "guests"
    __table_args__ = (UniqueConstraint("event_id", "person_id"),)

    event_id: Mapped[str] = mapped_column(ForeignKey("events.id", ondelete="CASCADE"), primary_key=True)
    chat_mark: Mapped[bytes] = mapped_column(primary_key=True, index=True)
    chat: Mapped[bytes]
    person_id: Mapped[str]
    sealed_key: Mapped[bytes]
    language: Mapped[str]
    joined_at: Mapped[int]
