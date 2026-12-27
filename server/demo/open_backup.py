"""Opens a backup without any server: all it takes is two files from the storage and the password, or the recovery code.

    uv run demo/open_backup.py users/<id>/keyring users/<id>/backups/<backup> finora.db

The file it writes is the app's database, the same as in a backup file made by hand in the app.
"""

import argparse
import getpass
import gzip
import json
import re
from pathlib import Path

from finora_server.infrastructure import crypto
from phone import recovery_bytes


def open_backup(keyring: Path, backup: Path, secret: str) -> bytes:
    """The backup's file name has to be the one it had in the storage: it is a part of what was encrypted."""
    stored = json.loads(keyring.read_text(encoding="utf-8"))
    slots = {name: crypto.from_text(sealed) for name, sealed in stored["keyring"].items()}
    if re.fullmatch(r"([A-Z2-7]{4}-){7}[A-Z2-7]{4}", secret.strip().upper()):
        slot, wrap = "recovery", crypto.recovery_keys(recovery_bytes(secret)).wrap
    else:
        kdf = stored["kdf"]
        made = crypto.Kdf(crypto.from_text(kdf["salt"]), kdf["memory_kib"], kdf["passes"], kdf["lanes"])
        slot, wrap = "password", crypto.password_keys(secret, made).wrap
    account = crypto.unseal(wrap, slots[slot], f"keyring/{slot}")
    keys = json.loads(crypto.unseal(account, slots["keys"], "keyring/keys"))
    return gzip.decompress(crypto.unseal(crypto.from_text(keys["backup"]), backup.read_bytes(), f"backup/{backup.name}"))


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("keyring", type=Path)
    parser.add_argument("backup", type=Path)
    parser.add_argument("result", type=Path)
    files = parser.parse_args()
    try:
        files.result.write_bytes(open_backup(files.keyring, files.backup, getpass.getpass("Password or recovery code: ")))
    except crypto.UnsealableError as error:
        parser.exit(1, f"{error}\n")
    print(f"Saved to {files.result}")
