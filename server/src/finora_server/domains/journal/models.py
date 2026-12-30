"""What the admin may know: how much happened, and what went wrong."""

from sqlalchemy import ForeignKey
from sqlalchemy.orm import Mapped, mapped_column

from finora_server.infrastructure.database.base import Base


class DayCount(Base):
    __tablename__ = "day_counts"

    user_id: Mapped[str] = mapped_column(ForeignKey("users.id", ondelete="CASCADE"), primary_key=True)
    day: Mapped[str] = mapped_column(primary_key=True)
    what: Mapped[str] = mapped_column(primary_key=True)
    times: Mapped[int]


class DayProblem(Base):
    """The same one again only makes the number larger."""

    __tablename__ = "day_problems"

    day: Mapped[str] = mapped_column(primary_key=True)
    place: Mapped[str] = mapped_column(primary_key=True)
    what: Mapped[str] = mapped_column(primary_key=True)
    times: Mapped[int]
    last_at: Mapped[int]
