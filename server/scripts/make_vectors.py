"""Writes contract/crypto-vectors.json: examples by which another implementation, such as the app's, sees that it does the same.

    uv run scripts/make_vectors.py

What is encrypted there stays the same as long as the file has it: old copies have to stay readable.
"""

import json
from pathlib import Path
from typing import Any

from finora_server.infrastructure import crypto

PATH = Path(__file__).parent.parent / "contract" / "crypto-vectors.json"
NOTE = "Examples for tests. The keys are only counted up, 00 01 02 and so on, and nothing real was ever encrypted with them."
KEY, SECRET, SALT = bytes(range(32)), bytes(range(32, 64)), bytes(range(16))
CONTEXTS = [f"{who}/{use}" for who in ("password", "recovery", "ai", "guest") for use in ("login", "wrap")]
PASSWORDS = ["correct horse battery staple", "пароль с пробелами"]
SEALED = [("", "empty"), ("Чек на 125.95 zł", "sync/2f9c"), ('{"format":1}', "suggestion/7k2m")]


def _password(password: str) -> dict[str, Any]:
    kdf = crypto.Kdf(SALT)
    keys = crypto.password_keys(password, kdf)
    return {
        "password": password,
        "salt": kdf.salt.hex(),
        "memory_kib": kdf.memory_kib,
        "passes": kdf.passes,
        "lanes": kdf.lanes,
        "login": keys.login.hex(),
        "wrap": keys.wrap.hex(),
    }


def _sealed(plain: str, context: str, before: list[dict[str, Any]]) -> dict[str, Any]:
    case = {"key": KEY.hex(), "context": context, "plain": plain}
    # Every time it is encrypted it looks different, so one that is there already stays.
    same = next((b["sealed"] for b in before if case.items() <= b.items()), None)
    return case | {"sealed": same or crypto.seal(KEY, plain.encode(), context).hex()}


def main() -> None:
    before = json.loads(PATH.read_text(encoding="utf-8"))["seal"] if PATH.exists() else []
    vectors = {
        "note": NOTE,
        "derive": [{"secret": SECRET.hex(), "context": c, "result": crypto.derive(SECRET, c).hex()} for c in CONTEXTS],
        "password": [_password(p) for p in PASSWORDS],
        "seal": [_sealed(plain, context, before) for plain, context in SEALED],
    }
    PATH.write_text(json.dumps(vectors, ensure_ascii=False, indent=2) + "\n", encoding="utf-8", newline="\n")


if __name__ == "__main__":
    main()
