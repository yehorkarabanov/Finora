"""Called by Alembic. The connection comes from [finora_server.infrastructure.database.engine]."""

from alembic import context

from finora_server.infrastructure.database.base import Base

context.configure(connection=context.config.attributes["connection"], target_metadata=Base.metadata, render_as_batch=True)
with context.begin_transaction():
    context.run_migrations()
