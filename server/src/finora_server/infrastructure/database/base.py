"""What all tables have in common. Each domain declares its own in its `models.py`.

There is nothing readable about anybody's money in them, and names only encrypted: see [finora_server.infrastructure.vault]. After a
change of a table: `uv run scripts/make_migration.py "what changes"`.
"""

from sqlalchemy import Integer, LargeBinary, MetaData, Text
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
    type_annotation_map = {int: Integer(), str: Text(), bytes: LargeBinary()}  # noqa: RUF012 - SQLAlchemy reads it from the class


class Meta(Base):
    """`oldest_reader` names the oldest migration whose version can still work with these tables."""

    __tablename__ = "meta"

    key: Mapped[str] = mapped_column(primary_key=True)
    value: Mapped[str]
