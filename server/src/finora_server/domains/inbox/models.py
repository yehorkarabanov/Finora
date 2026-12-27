"""What waits for a user's answer."""

from typing import Literal

from sqlalchemy import CheckConstraint, ForeignKey, Index, Text, func
from sqlalchemy.orm import Mapped, mapped_column

from finora_server.infrastructure.database.base import Base


class InboxItem(Base):
    __tablename__ = "inbox"

    seq: Mapped[int] = mapped_column(primary_key=True, autoincrement=True)
    id: Mapped[str] = mapped_column()
    user_id: Mapped[str] = mapped_column(ForeignKey("users.id", ondelete="CASCADE"))
    kind: Mapped[Literal["suggestion", "message", "friend", "event"]] = mapped_column(Text())
    from_user: Mapped[str | None] = mapped_column(ForeignKey("users.id", ondelete="CASCADE"))
    from_name: Mapped[bytes]
    key_id: Mapped[str | None]
    body: Mapped[bytes]
    state: Mapped[Literal["waiting", "accepted", "declined", "withdrawn"]] = mapped_column(Text(), default="waiting")
    created_at: Mapped[int]
    closed_at: Mapped[int | None]

    __table_args__ = (
        CheckConstraint("state IN ('waiting', 'accepted', 'declined', 'withdrawn')", name="state"),
        Index("inbox_once", user_id, func.coalesce(from_user, ""), "id", unique=True),
        Index("inbox_waiting", user_id, state, seq),
        # The phone asks for what is newer than the last number it saw, so no number may come twice.
        {"sqlite_autoincrement": True},
    )
