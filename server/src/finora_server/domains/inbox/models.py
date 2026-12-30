"""What waits for a person's phone."""

from typing import Literal

from sqlalchemy import CheckConstraint, ForeignKey, Index, Text, func
from sqlalchemy.orm import Mapped, mapped_column

from finora_server.infrastructure.database.base import Base

type State = Literal["waiting", "delivered", "accepted", "declined", "withdrawn"]


class InboxItem(Base):
    """Once it doesn't wait any more, [body] is empty. The rest stays for a while: so nothing arrives twice."""

    __tablename__ = "inbox"

    seq: Mapped[int] = mapped_column(primary_key=True, autoincrement=True)
    id: Mapped[str] = mapped_column()
    user_id: Mapped[str] = mapped_column(ForeignKey("users.id", ondelete="CASCADE"))
    kind: Mapped[Literal["suggestion", "message", "friend", "event"]] = mapped_column(Text())
    from_user: Mapped[str | None] = mapped_column(ForeignKey("users.id", ondelete="CASCADE"))
    key_id: Mapped[str | None]
    body: Mapped[bytes]
    state: Mapped[State] = mapped_column(Text(), default="waiting")
    created_at: Mapped[int]
    closed_at: Mapped[int | None]

    __table_args__ = (
        CheckConstraint("state IN ('waiting', 'delivered', 'accepted', 'declined', 'withdrawn')", name="state"),
        Index("inbox_once", user_id, func.coalesce(from_user, ""), "id", unique=True),
        Index("inbox_waiting", user_id, state, seq),
        # The phone asks for what is newer than the last number it saw, so no number may come twice.
        {"sqlite_autoincrement": True},
    )
