"""The ways to say no. Each interface says them in its own language: HTTP with a status, Claude's tools and the bot in words."""


class RefusedError(Exception):
    """[code] is for a program, which can act on it, and [message] for a person who reads a log."""

    def __init__(self, code: str, message: str) -> None:
        super().__init__(message)
        self.code, self.message = code, message


class SignedOutError(RefusedError):
    """Nobody knows who is asking."""


class NotAllowedError(RefusedError):
    """It is known who is asking, and they may not."""


class NotFoundError(RefusedError):
    pass


class ConflictError(RefusedError):
    """It doesn't fit what is there already."""


class InvalidError(RefusedError):
    pass


class TooLargeError(RefusedError):
    pass


class TooSlowError(RefusedError):
    pass


class NoSpaceError(RefusedError):
    pass


class FullError(RefusedError):
    """Too much is waiting already. The one who asks can do something about it."""


class UnavailableError(RefusedError):
    """Not now. Later it may work."""
