"""the first tables."""

import sqlalchemy as sa
from alembic import op

revision = "0001"
down_revision = None


def upgrade() -> None:
    op.create_table(
        "meta",
        sa.Column("key", sa.Text(), nullable=False),
        sa.Column("value", sa.Text(), nullable=False),
        sa.PrimaryKeyConstraint("key", name=op.f("meta_id")),
    )
    op.execute("INSERT INTO meta (key, value) VALUES ('oldest_reader', '0001')")
    op.create_table(
        "users",
        sa.Column("id", sa.Text(), nullable=False),
        sa.Column("name", sa.LargeBinary(), nullable=False),
        sa.Column("state", sa.Text(), nullable=False),
        sa.Column("secret", sa.LargeBinary(), nullable=False),
        sa.Column("identity_key", sa.LargeBinary(), nullable=False),
        sa.Column("push", sa.LargeBinary(), nullable=True),
        sa.Column("created_at", sa.Integer(), nullable=False),
        sa.Column("approved_at", sa.Integer(), nullable=True),
        sa.Column("seen_at", sa.Integer(), nullable=False),
        sa.CheckConstraint("state IN ('waiting', 'active', 'blocked')", name=op.f("users_state")),
        sa.PrimaryKeyConstraint("id", name=op.f("users_id")),
        sa.UniqueConstraint("secret", name=op.f("users_secret_once")),
    )
    op.create_table(
        "day_counts",
        sa.Column("user_id", sa.Text(), nullable=False),
        sa.Column("day", sa.Text(), nullable=False),
        sa.Column("what", sa.Text(), nullable=False),
        sa.Column("times", sa.Integer(), nullable=False),
        sa.ForeignKeyConstraint(["user_id"], ["users.id"], name=op.f("day_counts_user_id_of"), ondelete="CASCADE"),
        sa.PrimaryKeyConstraint("user_id", "day", "what", name=op.f("day_counts_id")),
    )
    op.create_table(
        "day_problems",
        sa.Column("day", sa.Text(), nullable=False),
        sa.Column("place", sa.Text(), nullable=False),
        sa.Column("what", sa.Text(), nullable=False),
        sa.Column("times", sa.Integer(), nullable=False),
        sa.Column("last_at", sa.Integer(), nullable=False),
        sa.PrimaryKeyConstraint("day", "place", "what", name=op.f("day_problems_id")),
    )
    op.create_table(
        "ai_keys",
        sa.Column("user_id", sa.Text(), nullable=False),
        sa.Column("id", sa.Text(), nullable=False),
        sa.Column("name", sa.LargeBinary(), nullable=False),
        sa.Column("secret", sa.LargeBinary(), nullable=False),
        sa.Column("created_at", sa.Integer(), nullable=False),
        sa.Column("used_at", sa.Integer(), nullable=True),
        sa.ForeignKeyConstraint(["user_id"], ["users.id"], name=op.f("ai_keys_user_id_of"), ondelete="CASCADE"),
        sa.PrimaryKeyConstraint("user_id", name=op.f("ai_keys_id")),
        sa.UniqueConstraint("id", name=op.f("ai_keys_id_once")),
    )
    op.create_table(
        "extracts",
        sa.Column("key_id", sa.Text(), nullable=False),
        sa.Column("data", sa.LargeBinary(), nullable=False),
        sa.Column("saved_at", sa.Integer(), nullable=False),
        sa.ForeignKeyConstraint(["key_id"], ["ai_keys.id"], name=op.f("extracts_key_id_of"), ondelete="CASCADE"),
        sa.PrimaryKeyConstraint("key_id", name=op.f("extracts_id")),
    )
    op.create_table(
        "events",
        sa.Column("id", sa.Text(), nullable=False),
        sa.Column("owner_id", sa.Text(), nullable=False),
        sa.Column("created_at", sa.Integer(), nullable=False),
        sa.ForeignKeyConstraint(["owner_id"], ["users.id"], name=op.f("events_owner_id_of"), ondelete="CASCADE"),
        sa.PrimaryKeyConstraint("id", name=op.f("events_id")),
    )
    op.create_index("events_owner_id", "events", ["owner_id"])

    op.create_table(
        "friend_invites",
        sa.Column("code", sa.LargeBinary(), nullable=False),
        sa.Column("user_id", sa.Text(), nullable=False),
        sa.Column("expires_at", sa.Integer(), nullable=False),
        sa.ForeignKeyConstraint(["user_id"], ["users.id"], name=op.f("friend_invites_user_id_of"), ondelete="CASCADE"),
        sa.PrimaryKeyConstraint("code", name=op.f("friend_invites_id")),
    )
    op.create_index("friend_invites_user_id", "friend_invites", ["user_id"])

    op.create_table(
        "friendships",
        sa.Column("user_id", sa.Text(), nullable=False),
        sa.Column("friend_id", sa.Text(), nullable=False),
        sa.Column("since", sa.Integer(), nullable=False),
        sa.ForeignKeyConstraint(["friend_id"], ["users.id"], name=op.f("friendships_friend_id_of"), ondelete="CASCADE"),
        sa.ForeignKeyConstraint(["user_id"], ["users.id"], name=op.f("friendships_user_id_of"), ondelete="CASCADE"),
        sa.PrimaryKeyConstraint("user_id", "friend_id", name=op.f("friendships_id")),
    )
    op.create_table(
        "inbox",
        sa.Column("seq", sa.Integer(), autoincrement=True, nullable=False),
        sa.Column("id", sa.Text(), nullable=False),
        sa.Column("user_id", sa.Text(), nullable=False),
        sa.Column("kind", sa.Text(), nullable=False),
        sa.Column("from_user", sa.Text(), nullable=True),
        sa.Column("key_id", sa.Text(), nullable=True),
        sa.Column("body", sa.LargeBinary(), nullable=False),
        sa.Column("state", sa.Text(), nullable=False),
        sa.Column("created_at", sa.Integer(), nullable=False),
        sa.Column("closed_at", sa.Integer(), nullable=True),
        sa.CheckConstraint("state IN ('waiting', 'delivered', 'accepted', 'declined', 'withdrawn')", name=op.f("inbox_state")),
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
        sa.Column("seq", sa.Integer(), autoincrement=False, nullable=False),
        sa.Column("id", sa.Text(), nullable=False),
        sa.Column("author", sa.Text(), nullable=False),
        sa.Column("body", sa.LargeBinary(), nullable=False),
        sa.Column("created_at", sa.Integer(), nullable=False),
        sa.ForeignKeyConstraint(["event_id"], ["events.id"], name=op.f("event_entries_event_id_of"), ondelete="CASCADE"),
        sa.PrimaryKeyConstraint("event_id", "seq", name=op.f("event_entries_id")),
        sa.UniqueConstraint("event_id", "id", name=op.f("event_entries_event_id_id_once")),
    )
    op.create_table(
        "event_members",
        sa.Column("event_id", sa.Text(), nullable=False),
        sa.Column("user_id", sa.Text(), nullable=False),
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
        sa.Column("expires_at", sa.Integer(), nullable=False),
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
        sa.Column("joined_at", sa.Integer(), nullable=False),
        sa.ForeignKeyConstraint(["event_id"], ["events.id"], name=op.f("guests_event_id_of"), ondelete="CASCADE"),
        sa.PrimaryKeyConstraint("event_id", "chat_mark", name=op.f("guests_id")),
        sa.UniqueConstraint("event_id", "person_id", name=op.f("guests_event_id_person_id_once")),
    )
    op.create_index("guests_chat_mark", "guests", ["chat_mark"])
