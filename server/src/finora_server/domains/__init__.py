"""What the server does. It knows nothing of HTTP, of Telegram or of Claude's protocol: those are in [finora_server.interfaces].

The files are called the same in every domain: `models.py` are its tables, `schemas.py` is what comes in and goes out, `service.py` is what can be done.
Whoever uses one domain has the tables of all: they refer to each other.
"""

from finora_server.domains import tables as tables
