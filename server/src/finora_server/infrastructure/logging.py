"""The program's log: to the console, for Docker, and without anything private."""

import logging
import sys
import traceback
from types import TracebackType
from typing import override

_NOISY = ("alembic", "httpcore", "httpx", "mcp", "telegram", "uvicorn.error")


class PrivateFormatter(logging.Formatter):
    """Says what failed and where, but not the error's own words: those may quote what somebody sent."""

    @override
    def formatException(
        self, ei: tuple[type[BaseException], BaseException, TracebackType | None] | tuple[None, None, None]
    ) -> str:
        kind, _, trace = ei
        places = [
            f"{frame.name} ({frame.filename.rsplit('site-packages', 1)[-1]}:{frame.lineno})"
            for frame in traceback.extract_tb(trace)
        ]
        return f"  {kind.__name__ if kind else 'Error'} in " + " > ".join(places[-6:])


def set_up_log(level: str) -> None:
    handler = logging.StreamHandler(sys.stdout)
    handler.setFormatter(PrivateFormatter("%(asctime)s %(levelname)-7s %(message)s", "%Y-%m-%d %H:%M:%S"))
    logging.basicConfig(level=level, handlers=[handler], force=True)
    for noisy in _NOISY:
        logging.getLogger(noisy).setLevel(max(logging.WARNING, logging.getLevelNamesMapping()[level]))
    # It warns whenever saving takes longer than the pause between two looks for changes.
    logging.getLogger("apscheduler").setLevel(logging.ERROR)
