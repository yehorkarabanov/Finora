"""Writes contract/crypto-vectors.json. Run it only when the format gets a new version: old copies have to stay readable."""

import json
import secrets
from pathlib import Path

from finora_server import crypto


def main() -> None:
    key, secret = secrets.token_bytes(32), secrets.token_bytes(32)
    contexts = ["password/login", "password/wrap", "recovery/login", "recovery/wrap", "ai/login", "ai/wrap"]
    vectors: dict[str, list[dict[str, object]]] = {
        "derive": [{"secret": secret.hex(), "context": c, "result": crypto.derive(secret, c).hex()} for c in contexts],
        "password": [],
        "seal": [],
    }
    for password in ["correct horse battery staple", "пароль с пробелами"]:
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
    for plain, context in [("", "empty"), ("Чек на 125.95 zł", "sync/2f9c"), ('{"format":1}', "suggestion/7k2m")]:
        vectors["seal"].append(
            {"key": key.hex(), "context": context, "plain": plain, "sealed": crypto.seal(key, plain.encode(), context).hex()}
        )
    path = Path(__file__).parent.parent / "contract" / "crypto-vectors.json"
    path.write_text(json.dumps(vectors, ensure_ascii=False, indent=2) + "\n", encoding="utf-8", newline="\n")


if __name__ == "__main__":
    main()
