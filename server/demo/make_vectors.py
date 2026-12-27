"""Adds the missing examples to contract/crypto-vectors.json. The ones already there never change: old copies have to stay readable."""

import json
import secrets
from pathlib import Path

from pydantic import TypeAdapter

from finora_server import crypto

type Vectors = dict[str, list[dict[str, str | int]]]

PATH = Path(__file__).parent.parent / "contract" / "crypto-vectors.json"
CONTEXTS = [f"{who}/{use}" for who in ("password", "recovery", "ai", "guest") for use in ("login", "wrap")]
PASSWORDS = ["correct horse battery staple", "пароль с пробелами"]
SEALED = [("", "empty"), ("Чек на 125.95 zł", "sync/2f9c"), ('{"format":1}', "suggestion/7k2m")]


def main() -> None:
    vectors: Vectors = {"derive": [], "password": [], "seal": []}
    if PATH.exists():
        vectors = TypeAdapter[Vectors](Vectors).validate_json(PATH.read_bytes())
    key, secret = secrets.token_bytes(32), secrets.token_bytes(32)

    known = {case["context"] for case in vectors["derive"]}
    for context in CONTEXTS:
        if context not in known:
            vectors["derive"].append({"secret": secret.hex(), "context": context, "result": crypto.derive(secret, context).hex()})

    known = {case["password"] for case in vectors["password"]}
    for password in PASSWORDS:
        if password not in known:
            kdf = crypto.Kdf.new()
            keys = crypto.password_keys(password, kdf)
            vectors["password"].append(
                {
                    "password": password,
                    "salt": kdf.salt.hex(),
                    "memory_kib": kdf.memory_kib,
                    "passes": kdf.passes,
                    "lanes": kdf.lanes,
                    "login": keys.login.hex(),
                    "wrap": keys.wrap.hex(),
                }
            )

    known = {case["context"] for case in vectors["seal"]}
    for plain, context in SEALED:
        if context not in known:
            sealed = crypto.seal(key, plain.encode(), context).hex()
            vectors["seal"].append({"key": key.hex(), "context": context, "plain": plain, "sealed": sealed})

    PATH.write_text(json.dumps(vectors, ensure_ascii=False, indent=2) + "\n", encoding="utf-8", newline="\n")


if __name__ == "__main__":
    main()
