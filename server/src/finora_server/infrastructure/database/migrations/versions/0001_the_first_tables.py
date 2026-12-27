"""the first tables."""

import sqlalchemy as sa
from alembic import op

revision = "0001"
down_revision = None

NUMBER = sa.BigInteger().with_variant(sa.Integer(), "sqlite")


def upgrade() -> None:
    op.create_table(
        "meta",
        sa.Column("key", sa.Text(), nullable=False),
        sa.Column("value", sa.Text(), nullable=False),
        sa.PrimaryKeyConstraint("key", name=op.f("meta_id")),
    )
    op.execute("INSERT INTO meta (key, value) VALUES ('seq', '0'), ('epoch', '0'), ('oldest_reader', '0001')")
    op.create_table(
        "users",
        sa.Column("id", sa.Text(), nullable=False),
        sa.Column("login_mark", sa.LargeBinary(), nullable=False),
        sa.Column("login", sa.LargeBinary(), nullable=False),
        sa.Column("name", sa.LargeBinary(), nullable=False),
        sa.Column("state", sa.Text(), nullable=False),
        sa.Column("kdf", sa.Text(), nullable=False),
        sa.Column("login_secret", sa.LargeBinary(), nullable=False),
        sa.Column("recovery_secret", sa.LargeBinary(), nullable=False),
        sa.Column("identity_key", sa.LargeBinary(), nullable=False),
        sa.Column("keyring", sa.Text(), nullable=False),
        sa.Column("keyring_version", NUMBER, nullable=False),
        sa.Column("sync_key_id", sa.Text(), nullable=False),
        sa.Column("created_at", NUMBER, nullable=False),
        sa.Column("approved_at", NUMBER, nullable=True),
        sa.CheckConstraint("state IN ('waiting', 'active', 'blocked')", name=op.f("users_state")),
        sa.PrimaryKeyConstraint("id", name=op.f("users_id")),
        sa.UniqueConstraint("login_mark", name=op.f("users_login_mark_once")),
    )
    op.create_table(
        "ai_days",
        sa.Column("user_id", sa.Text(), nullable=False),
        sa.Column("day", sa.Text(), nullable=False),
        sa.Column("requests", NUMBER, nullable=False),
        sa.Column("suggestions", NUMBER, nullable=False),
        sa.ForeignKeyConstraint(["user_id"], ["users.id"], name=op.f("ai_days_user_id_of"), ondelete="CASCADE"),
        sa.PrimaryKeyConstraint("user_id", "day", name=op.f("ai_days_id")),
    )
    op.create_table(
        "ai_keys",
        sa.Column("id", sa.Text(), nullable=False),
        sa.Column("user_id", sa.Text(), nullable=False),
        sa.Column("name", sa.LargeBinary(), nullable=False),
        sa.Column("secret", sa.LargeBinary(), nullable=False),
        sa.Column("wrapped_sync_key", sa.LargeBinary(), nullable=False),
        sa.Column("sync_key_id", sa.Text(), nullable=False),
        sa.Column("read_only", sa.Boolean(), nullable=False),
        sa.Column("created_at", NUMBER, nullable=False),
        sa.Column("used_at", NUMBER, nullable=True),
        sa.ForeignKeyConstraint(["user_id"], ["users.id"], name=op.f("ai_keys_user_id_of"), ondelete="CASCADE"),
        sa.PrimaryKeyConstraint("id", name=op.f("ai_keys_id")),
    )
    op.create_index("ai_keys_user_id", "ai_keys", ["user_id"])

    op.create_table(
        "backups",
        sa.Column("user_id", sa.Text(), nullable=False),
        sa.Column("id", sa.Text(), nullable=False),
        sa.Column("by_hand", sa.Boolean(), nullable=False),
        sa.Column("object", sa.Text(), nullable=False),
        sa.Column("size", NUMBER, nullable=False),
        sa.Column("made_at", NUMBER, nullable=False),
        sa.ForeignKeyConstraint(["user_id"], ["users.id"], name=op.f("backups_user_id_of"), ondelete="CASCADE"),
        sa.PrimaryKeyConstraint("user_id", "id", name=op.f("backups_id")),
    )
    op.create_table(
        "devices",
        sa.Column("id", sa.Text(), nullable=False),
        sa.Column("user_id", sa.Text(), nullable=False),
        sa.Column("name", sa.LargeBinary(), nullable=False),
        sa.Column("secret", sa.LargeBinary(), nullable=False),
        sa.Column("created_at", NUMBER, nullable=False),
        sa.Column("seen_at", NUMBER, nullable=False),
        sa.ForeignKeyConstraint(["user_id"], ["users.id"], name=op.f("devices_user_id_of"), ondelete="CASCADE"),
        sa.PrimaryKeyConstraint("id", name=op.f("devices_id")),
        sa.UniqueConstraint("secret", name=op.f("devices_secret_once")),
    )
    op.create_index("devices_user_id", "devices", ["user_id"])

    op.create_table(
        "events",
        sa.Column("id", sa.Text(), nullable=False),
        sa.Column("owner_id", sa.Text(), nullable=False),
        sa.Column("created_at", NUMBER, nullable=False),
        sa.ForeignKeyConstraint(["owner_id"], ["users.id"], name=op.f("events_owner_id_of"), ondelete="CASCADE"),
        sa.PrimaryKeyConstraint("id", name=op.f("events_id")),
    )
    op.create_index("events_owner_id", "events", ["owner_id"])

    op.create_table(
        "friend_invites",
        sa.Column("code", sa.LargeBinary(), nullable=False),
        sa.Column("user_id", sa.Text(), nullable=False),
        sa.Column("expires_at", NUMBER, nullable=False),
        sa.ForeignKeyConstraint(["user_id"], ["users.id"], name=op.f("friend_invites_user_id_of"), ondelete="CASCADE"),
        sa.PrimaryKeyConstraint("code", name=op.f("friend_invites_id")),
    )
    op.create_index("friend_invites_user_id", "friend_invites", ["user_id"])

    op.create_table(
        "friendships",
        sa.Column("user_id", sa.Text(), nullable=False),
        sa.Column("friend_id", sa.Text(), nullable=False),
        sa.Column("since", NUMBER, nullable=False),
        sa.ForeignKeyConstraint(["friend_id"], ["users.id"], name=op.f("friendships_friend_id_of"), ondelete="CASCADE"),
        sa.ForeignKeyConstraint(["user_id"], ["users.id"], name=op.f("friendships_user_id_of"), ondelete="CASCADE"),
        sa.PrimaryKeyConstraint("user_id", "friend_id", name=op.f("friendships_id")),
    )
    op.create_table(
        "inbox",
        sa.Column("seq", NUMBER, autoincrement=True, nullable=False),
        sa.Column("id", sa.Text(), nullable=False),
        sa.Column("user_id", sa.Text(), nullable=False),
        sa.Column("kind", sa.Text(), nullable=False),
        sa.Column("from_user", sa.Text(), nullable=True),
        sa.Column("from_name", sa.LargeBinary(), nullable=False),
        sa.Column("key_id", sa.Text(), nullable=True),
        sa.Column("body", sa.LargeBinary(), nullable=False),
        sa.Column("state", sa.Text(), nullable=False),
        sa.Column("created_at", NUMBER, nullable=False),
        sa.Column("closed_at", NUMBER, nullable=True),
        sa.CheckConstraint("state IN ('waiting', 'accepted', 'declined', 'withdrawn')", name=op.f("inbox_state")),
        sa.ForeignKeyConstraint(["from_user"], ["users.id"], name=op.f("inbox_from_user_of"), ondelete="CASCADE"),
        sa.ForeignKeyConstraint(["user_id"], ["users.id"], name=op.f("inbox_user_id_of"), ondelete="CASCADE"),
        sa.PrimaryKeyConstraint("seq", name=op.f("inbox_id")),
        sqlite_autoincrement=True,
    )
    op.create_index("inbox_once", "inbox", ["user_id", sa.text("coalesce(from_user, '')"), "id"], unique=True)
    op.create_index("inbox_waiting", "inbox", ["user_id", "state", "seq"])

    op.create_table(
        "event_entries",
        sa.Column("event_id", sa.Text(), nullable=False),
        sa.Column("seq", NUMBER, autoincrement=False, nullable=False),
        sa.Column("id", sa.Text(), nullable=False),
        sa.Column("author", sa.Text(), nullable=False),
        sa.Column("body", sa.LargeBinary(), nullable=False),
        sa.Column("created_at", NUMBER, nullable=False),
        sa.ForeignKeyConstraint(["event_id"], ["events.id"], name=op.f("event_entries_event_id_of"), ondelete="CASCADE"),
        sa.PrimaryKeyConstraint("event_id", "seq", name=op.f("event_entries_id")),
        sa.UniqueConstraint("event_id", "id", name=op.f("event_entries_event_id_id_once")),
    )
    op.create_table(
        "event_members",
        sa.Column("event_id", sa.Text(), nullable=False),
        sa.Column("user_id", sa.Text(), nullable=False),
        sa.Column("sealed_key", sa.LargeBinary(), nullable=False),
        sa.Column("joined", sa.Boolean(), nullable=False),
        sa.ForeignKeyConstraint(["event_id"], ["events.id"], name=op.f("event_members_event_id_of"), ondelete="CASCADE"),
        sa.ForeignKeyConstraint(["user_id"], ["users.id"], name=op.f("event_members_user_id_of"), ondelete="CASCADE"),
        sa.PrimaryKeyConstraint("event_id", "user_id", name=op.f("event_members_id")),
    )
    op.create_index("event_members_user_id", "event_members", ["user_id"])

    op.create_table(
        "guest_invites",
        sa.Column("code", sa.LargeBinary(), nullable=False),
        sa.Column("event_id", sa.Text(), nullable=False),
        sa.Column("sealed_key", sa.LargeBinary(), nullable=False),
        sa.Column("person_id", sa.Text(), nullable=True),
        sa.Column("expires_at", NUMBER, nullable=False),
        sa.ForeignKeyConstraint(["event_id"], ["events.id"], name=op.f("guest_invites_event_id_of"), ondelete="CASCADE"),
        sa.PrimaryKeyConstraint("code", name=op.f("guest_invites_id")),
    )
    op.create_index("guest_invites_event_id", "guest_invites", ["event_id"])

    op.create_table(
        "guests",
        sa.Column("event_id", sa.Text(), nullable=False),
        sa.Column("chat_mark", sa.LargeBinary(), nullable=False),
        sa.Column("chat", sa.LargeBinary(), nullable=False),
        sa.Column("person_id", sa.Text(), nullable=False),
        sa.Column("sealed_key", sa.LargeBinary(), nullable=False),
        sa.Column("language", sa.Text(), nullable=False),
        sa.Column("joined_at", NUMBER, nullable=False),
        sa.ForeignKeyConstraint(["event_id"], ["events.id"], name=op.f("guests_event_id_of"), ondelete="CASCADE"),
        sa.PrimaryKeyConstraint("event_id", "chat_mark", name=op.f("guests_id")),
        sa.UniqueConstraint("event_id", "person_id", name=op.f("guests_event_id_person_id_once")),
    )
    op.create_index("guests_chat_mark", "guests", ["chat_mark"])

    op.create_table(
        "sync_copies",
        sa.Column("user_id", sa.Text(), nullable=False),
        sa.Column("copy_id", sa.Text(), nullable=False),
        sa.Column("version", NUMBER, nullable=False),
        sa.Column("key_id", sa.Text(), nullable=False),
        sa.Column("device_id", sa.Text(), nullable=True),
        sa.Column("object", sa.Text(), nullable=False),
        sa.Column("size", NUMBER, nullable=False),
        sa.Column("saved_at", NUMBER, nullable=False),
        sa.ForeignKeyConstraint(["device_id"], ["devices.id"], name=op.f("sync_copies_device_id_of"), ondelete="SET NULL"),
        sa.ForeignKeyConstraint(["user_id"], ["users.id"], name=op.f("sync_copies_user_id_of"), ondelete="CASCADE"),
        sa.PrimaryKeyConstraint("user_id", name=op.f("sync_copies_id")),
    )
