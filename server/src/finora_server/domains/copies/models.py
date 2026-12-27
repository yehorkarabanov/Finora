"""What is known about the encrypted copies. The copies themselves are in the storage."""

from sqlalchemy import ForeignKey
from sqlalchemy.orm import Mapped, mapped_column

from finora_server.infrastructure.database.base import Base


class SyncCopy(Base):
    __tablename__ = "sync_copies"

    user_id: Mapped[str] = mapped_column(ForeignKey("users.id", ondelete="CASCADE"), primary_key=True)
    copy_id: Mapped[str]
    version: Mapped[int]
    key_id: Mapped[str]
    device_id: Mapped[str | None] = mapped_column(ForeignKey("devices.id", ondelete="SET NULL"))
    object: Mapped[str]
    size: Mapped[int]
    saved_at: Mapped[int]


class Backup(Base):
    __tablename__ = "backups"

    user_id: Mapped[str] = mapped_column(ForeignKey("users.id", ondelete="CASCADE"), primary_key=True)
    id: Mapped[str] = mapped_column(primary_key=True)
    by_hand: Mapped[bool]
    object: Mapped[str]
    size: Mapped[int]
    made_at: Mapped[int]
