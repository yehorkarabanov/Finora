"""What the phone sends about a person, and what it gets."""

from pydantic import BaseModel

from finora_server.domains.common.schemas import Body, Key32, Name


class NewPerson(Body):
    name: Name
    """As friends will see it."""
    identity_key: Key32
    """The public one. Friends' phones work out the key of their messages with it."""
    token: Key32
    """The phone makes it: with the same one again nothing happens twice, when an answer was lost on the way."""


class NewToken(Body):
    token: Key32


class Connection(BaseModel):
    id: str
    code: str
    """The app shows it, and so does the admin's page: this is how the admin knows who is asking."""


class Rename(Body):
    name: Name


class Me(BaseModel):
    id: str
    code: str
    name: str
    state: str
    identity_key: Key32
    push: bool
    """Whether the server knows how to wake this phone. If not, the phone tells it again."""
