"""All tables of all domains. SQLAlchemy and Alembic know a table once its module is imported."""

from finora_server.domains.accounts import models as accounts
from finora_server.domains.assistants import models as assistants
from finora_server.domains.events import models as events
from finora_server.domains.friends import models as friends
from finora_server.domains.guests import models as guests
from finora_server.domains.inbox import models as inbox
from finora_server.domains.journal import models as journal

__all__ = ["accounts", "assistants", "events", "friends", "guests", "inbox", "journal"]
