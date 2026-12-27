"""The tables. Nothing readable about anybody's money, and names only encrypted: see [finora_server.vault].

The same on SQLite and on PostgreSQL. After a change here: `uv run demo/make_migration.py "what changes"`.
"""

from typing import Literal

from sqlalchemy import (
    BigInteger,
    CheckConstraint,
    ForeignKey,
    Index,
    Integer,
    LargeBinary,
    MetaData,
    Text,
    UniqueConstraint,
    func,
)
from sqlalchemy.orm import DeclarativeBase, Mapped, mapped_column


class Base(DeclarativeBase):
    # Named, or a later migration couldn't refer to them.
    metadata = MetaData(
        naming_convention={
            "ix": "%(table_name)s_%(column_0_N_name)s",
            "uq": "%(table_name)s_%(column_0_N_name)s_once",
            "ck": "%(table_name)s_%(constraint_name)s",
            "fk": "%(table_name)s_%(column_0_N_name)s_of",
            "pk": "%(table_name)s_id",
        }
    )
    type_annotation_map = {  # noqa: RUF012 - SQLAlchemy reads it from the class
        # SQLite numbers rows by itself only in a column that is exactly INTEGER.
        int: BigInteger().with_variant(Integer(), "sqlite"),
        str: Text(),
        bytes: LargeBinary(),
    }


class Meta(Base):
    """`seq` counts the changes, `epoch` the starts, `lineage` tells one server's records from another's, `instance` is the process
    they belong to now, and `oldest_reader` names the oldest migration whose version can still work with these tables.
    """

    __tablename__ = "meta"

    key: Mapped[str] = mapped_column(primary_key=True)
    value: Mapped[str]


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
    user_id: Mapped[str] = mapped_column(ForeignKey(User.id, ondelete="CASCADE"), index=True)
    name: Mapped[bytes]
    secret: Mapped[bytes] = mapped_column(unique=True)
    created_at: Mapped[int]
    seen_at: Mapped[int]


class AiKey(Base):
    __tablename__ = "ai_keys"

    id: Mapped[str] = mapped_column(primary_key=True)
    user_id: Mapped[str] = mapped_column(ForeignKey(User.id, ondelete="CASCADE"), index=True)
    name: Mapped[bytes]
    secret: Mapped[bytes]
    wrapped_sync_key: Mapped[bytes]
    sync_key_id: Mapped[str]
    read_only: Mapped[bool]
    created_at: Mapped[int]
    used_at: Mapped[int | None]


class AiDay(Base):
    __tablename__ = "ai_days"

    user_id: Mapped[str] = mapped_column(ForeignKey(User.id, ondelete="CASCADE"), primary_key=True)
    day: Mapped[str] = mapped_column(primary_key=True)
    requests: Mapped[int] = mapped_column(default=0)
    suggestions: Mapped[int] = mapped_column(default=0)


class SyncCopy(Base):
    __tablename__ = "sync_copies"

    user_id: Mapped[str] = mapped_column(ForeignKey(User.id, ondelete="CASCADE"), primary_key=True)
    copy_id: Mapped[str]
    version: Mapped[int]
    key_id: Mapped[str]
    device_id: Mapped[str | None] = mapped_column(ForeignKey(Device.id, ondelete="SET NULL"))
    object: Mapped[str]
    size: Mapped[int]
    saved_at: Mapped[int]


class Backup(Base):
    __tablename__ = "backups"

    user_id: Mapped[str] = mapped_column(ForeignKey(User.id, ondelete="CASCADE"), primary_key=True)
    id: Mapped[str] = mapped_column(primary_key=True)
    by_hand: Mapped[bool]
    object: Mapped[str]
    size: Mapped[int]
    made_at: Mapped[int]


class InboxItem(Base):
    __tablename__ = "inbox"

    seq: Mapped[int] = mapped_column(primary_key=True, autoincrement=True)
    id: Mapped[str] = mapped_column()
    user_id: Mapped[str] = mapped_column(ForeignKey(User.id, ondelete="CASCADE"))
    kind: Mapped[Literal["suggestion", "message", "friend", "event"]] = mapped_column(Text())
    from_user: Mapped[str | None] = mapped_column(ForeignKey(User.id, ondelete="CASCADE"))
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


class FriendInvite(Base):
    __tablename__ = "friend_invites"

    code: Mapped[bytes] = mapped_column(primary_key=True)
    user_id: Mapped[str] = mapped_column(ForeignKey(User.id, ondelete="CASCADE"), index=True)
    expires_at: Mapped[int]


class Friendship(Base):
    __tablename__ = "friendships"

    user_id: Mapped[str] = mapped_column(ForeignKey(User.id, ondelete="CASCADE"), primary_key=True)
    friend_id: Mapped[str] = mapped_column(ForeignKey(User.id, ondelete="CASCADE"), primary_key=True)
    since: Mapped[int]


class Event(Base):
    __tablename__ = "events"

    id: Mapped[str] = mapped_column(primary_key=True)
    owner_id: Mapped[str] = mapped_column(ForeignKey(User.id, ondelete="CASCADE"), index=True)
    created_at: Mapped[int]


class EventMember(Base):
    __tablename__ = "event_members"

    event_id: Mapped[str] = mapped_column(ForeignKey(Event.id, ondelete="CASCADE"), primary_key=True)
    user_id: Mapped[str] = mapped_column(ForeignKey(User.id, ondelete="CASCADE"), primary_key=True, index=True)
    sealed_key: Mapped[bytes]
    joined: Mapped[bool]


class EventEntry(Base):
    __tablename__ = "event_entries"
    __table_args__ = (UniqueConstraint("event_id", "id"),)

    event_id: Mapped[str] = mapped_column(ForeignKey(Event.id, ondelete="CASCADE"), primary_key=True)
    seq: Mapped[int] = mapped_column(primary_key=True, autoincrement=False)
    id: Mapped[str]
    author: Mapped[str]
    body: Mapped[bytes]
    created_at: Mapped[int]


class GuestInvite(Base):
    """The event's key is encrypted with the invitation link, which only the phone and the invited person have."""

    __tablename__ = "guest_invites"

    code: Mapped[bytes] = mapped_column(primary_key=True)
    event_id: Mapped[str] = mapped_column(ForeignKey(Event.id, ondelete="CASCADE"), index=True)
    sealed_key: Mapped[bytes]
    person_id: Mapped[str | None]
    expires_at: Mapped[int]


class Guest(Base):
    """The event's key is encrypted with a key that is only in the buttons of this guest's chat."""

    __tablename__ = "guests"
    __table_args__ = (UniqueConstraint("event_id", "person_id"),)

    event_id: Mapped[str] = mapped_column(ForeignKey(Event.id, ondelete="CASCADE"), primary_key=True)
    chat_mark: Mapped[bytes] = mapped_column(primary_key=True, index=True)
    chat: Mapped[bytes]
    person_id: Mapped[str]
    sealed_key: Mapped[bytes]
    language: Mapped[str]
    joined_at: Mapped[int]
