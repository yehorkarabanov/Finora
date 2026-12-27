"""Text that came from somebody else: names, notes, receipts."""

import unicodedata
import uuid


def one_line(text: str, limit: int) -> str:
    """[text] on one line, without characters that hide something or change the direction of what follows."""
    visible = "".join(
        " " if unicodedata.category(c) in ("Cc", "Zl", "Zp") else c
        for c in text
        if unicodedata.category(c) not in ("Cf", "Cs", "Co")
    )
    line = " ".join(visible.split())
    return line if len(line) <= limit else line[: limit - 1].rstrip() + "…"


def key_of(name: str) -> str:
    """Two names with the same key are the same name to a person."""
    return one_line(unicodedata.normalize("NFKC", name), 200).casefold()


def new_id() -> str:
    return uuid.uuid4().hex
