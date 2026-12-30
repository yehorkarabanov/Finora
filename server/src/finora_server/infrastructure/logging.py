"""The program's log: to the console, for Docker, and without anything private. What went wrong is also collected for the admin's page."""

import logging
import sys
import traceback
from dataclasses import dataclass
from pathlib import Path
from types import TracebackType
from typing import Final, override

_NOISY = ("alembic", "apscheduler", "httpcore", "httpx", "mcp", "telegram", "uvicorn.error")
_OWN: Final = "finora_server"
_MOST_KINDS: Final = 200

type ExceptionInfo = tuple[type[BaseException], BaseException, TracebackType | None] | tuple[None, None, None]


def _place(frame: traceback.FrameSummary) -> str:
    return f"{frame.name} ({frame.filename.rsplit('site-packages', 1)[-1]}:{frame.lineno})"


class PrivateFormatter(logging.Formatter):
    """Says what failed and where, but not the error's own words: those may quote what somebody sent."""

    @override
    def formatException(self, ei: ExceptionInfo) -> str:
        kind, _, trace = ei
        places = [_place(frame) for frame in traceback.extract_tb(trace)]
        return f"  {kind.__name__ if kind else 'Error'} in " + " > ".join(places[-6:])


@dataclass(frozen=True, slots=True)
class Problem:
    what: str
    place: str


class Problems(logging.Handler):
    """Warnings and errors since somebody last asked, each kind once and with how often it came."""

    def __init__(self) -> None:
        super().__init__(logging.WARNING)
        self._found: dict[Problem, tuple[int, float]] = {}

    @override
    def emit(self, record: logging.LogRecord) -> None:
        problem = _problem(record)
        if problem in self._found or len(self._found) < _MOST_KINDS:
            times, _ = self._found.get(problem, (0, 0))
            self._found[problem] = times + 1, record.created

    def take(self) -> dict[Problem, tuple[int, float]]:
        self.acquire()
        try:
            found, self._found = self._found, {}
        finally:
            self.release()
        return found


def _problem(record: logging.LogRecord) -> Problem:
    """Our own messages are written so that nothing private is in them. Of a library's only the kind of error is taken."""
    own = record.name.partition(".")[0] == _OWN
    words, place = [record.getMessage() if own else record.name], f"{Path(record.pathname).name}:{record.lineno}"
    kind, _, trace = record.exc_info or (None, None, None)
    if kind is not None:
        words.append(kind.__name__)
        frames = traceback.extract_tb(trace)
        # The last place in our own code says more than the depths of a library.
        frame = next((f for f in reversed(frames) if _OWN in Path(f.filename).parts), frames[-1] if frames else None)
        if frame is not None:
            place = f"{Path(frame.filename).name}:{frame.lineno}"
    return Problem(": ".join(words)[:200], place)


def set_up_log(level: str) -> None:
    handler = logging.StreamHandler(sys.stdout)
    handler.setFormatter(PrivateFormatter("%(asctime)s %(levelname)-7s %(message)s", "%Y-%m-%d %H:%M:%S"))
    logging.basicConfig(level=level, handlers=[handler], force=True)
    for noisy in _NOISY:
        logging.getLogger(noisy).setLevel(max(logging.WARNING, logging.getLevelNamesMapping()[level]))
