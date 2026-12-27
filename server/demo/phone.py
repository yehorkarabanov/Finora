"""A phone in Python: everything the Android app has to do to use the server, in one readable file. The tests and the demo use it too.

The rule to keep when porting it: the password, the account key and anything readable stay in this object. What is sent is a secret
derived from the password, wrapped keys, and sealed copies.
"""

import base64
import gzip
import json
import secrets
from dataclasses import dataclass, field
from http import HTTPStatus
from typing import Any

import httpx2
from cryptography.hazmat.primitives.asymmetric.x25519 import X25519PrivateKey, X25519PublicKey

from finora_server.contract.event import ENTRY
from finora_server.domains.assistants.service import key_text, login_of, wrap_context, wrap_of
from finora_server.domains.events.shared_event import SharedEvent
from finora_server.domains.guests import service as guests
from finora_server.infrastructure import crypto


class RefusedError(Exception):
    def __init__(self, status: int, code: str, message: str) -> None:
        super().__init__(f"{status} {code}: {message}")
        self.status, self.code = status, code


@dataclass
class Keys:
    """What the account key opens. Kept behind the Android Keystore on a real phone."""

    account: bytes
    sync: bytes = field(default_factory=crypto.new_key)
    sync_id: str = field(default_factory=lambda: secrets.token_hex(8))
    backup: bytes = field(default_factory=crypto.new_key)
    identity: bytes = field(default_factory=crypto.new_key)
    ai: dict[str, bytes] = field(default_factory=dict)
    """Claude's keys: what each of them wraps the sync key with, so that a new sync key can reach them."""
    old_sync: dict[str, bytes] = field(default_factory=dict)
    """Replaced sync keys: a suggestion made just before may still be encrypted with one."""
    password_slot: bytes = b""
    recovery_slot: bytes = b""
    """The account key, wrapped with the password and with the recovery code."""

    def pack(self) -> bytes:
        inside = {
            "sync": {"id": self.sync_id, "key": crypto.to_text(self.sync)},
            "backup": crypto.to_text(self.backup),
            "identity": crypto.to_text(self.identity),
            "ai": {key_id: crypto.to_text(wrap) for key_id, wrap in self.ai.items()},
            "old_sync": {key_id: crypto.to_text(key) for key_id, key in self.old_sync.items()},
        }
        return json.dumps(inside).encode()

    @classmethod
    def unpack(cls, account: bytes, inside: dict[str, Any], password_slot: bytes, recovery_slot: bytes) -> Keys:
        return cls(
            account,
            crypto.from_text(inside["sync"]["key"]),
            inside["sync"]["id"],
            crypto.from_text(inside["backup"]),
            crypto.from_text(inside["identity"]),
            {key_id: crypto.from_text(wrap) for key_id, wrap in inside["ai"].items()},
            {key_id: crypto.from_text(key) for key_id, key in inside["old_sync"].items()},
            password_slot,
            recovery_slot,
        )


def new_recovery_code() -> str:
    """160 random bits in groups that can be written on paper."""
    text = base64.b32encode(secrets.token_bytes(20)).decode()
    return "-".join(text[i : i + 4] for i in range(0, len(text), 4))


def recovery_bytes(code: str) -> bytes:
    return base64.b32decode(code.replace("-", "").replace(" ", "").upper())


class Phone:
    KDF_MEMORY = 64 * 1024
    KDF_PASSES = 3

    def __init__(self, http: httpx2.AsyncClient, name: str = "Pixel 9") -> None:
        self.http, self.name = http, name
        self.token = ""
        self.id = ""
        self.keys: Keys
        self.invites: dict[str, bytes] = {}
        self.friends: dict[str, bytes] = {}
        self.events: dict[str, bytes] = {}
        self.with_guests: set[str] = set()
        """Events with Telegram guests: the bot tells them what is new, so a new entry comes with the event's key."""
        self.copy_id = secrets.token_hex(8)
        self.version = 0

    async def call(self, method: str, path: str, **more: Any) -> Any:
        headers = {"Authorization": f"Bearer {self.token}"} if self.token else {}
        response = await self.http.request(method, path, headers=headers, **more)
        if response.status_code >= HTTPStatus.BAD_REQUEST:
            if not response.headers.get("content-type", "").startswith("application/json"):
                # Of a proxy in front, or of the framework: a request that is too large doesn't even reach the server's own code.
                code = "too_large" if response.status_code == HTTPStatus.CONTENT_TOO_LARGE else "refused"
                raise RefusedError(response.status_code, code, response.reason_phrase)
            error = response.json()["error"]
            raise RefusedError(response.status_code, error["code"], error["message"])
        if response.headers.get("content-type") == "application/octet-stream":
            return response.content
        return response.json() if response.content else None

    # The key ring: two slots that open the account key, and the keys it opens.

    def _ring(self) -> dict[str, str]:
        packed = crypto.seal(self.keys.account, self.keys.pack(), "keyring/keys")
        return {
            "password": crypto.to_text(self.keys.password_slot),
            "recovery": crypto.to_text(self.keys.recovery_slot),
            "keys": crypto.to_text(packed),
        }

    def _open_ring(self, ring: dict[str, str], slot: str, wrap: bytes) -> None:
        account = crypto.unseal(wrap, crypto.from_text(ring[slot]), f"keyring/{slot}")
        inside = json.loads(crypto.unseal(account, crypto.from_text(ring["keys"]), "keyring/keys"))
        self.keys = Keys.unpack(account, inside, crypto.from_text(ring["password"]), crypto.from_text(ring["recovery"]))

    def _new_kdf(self) -> crypto.Kdf:
        return crypto.Kdf(secrets.token_bytes(16), self.KDF_MEMORY, self.KDF_PASSES)

    # Accounts.

    async def register(self, login: str, password: str, name: str) -> str:
        """Returns the recovery code, which the user has to write down."""
        code, kdf = new_recovery_code(), self._new_kdf()
        by_password, by_code = crypto.password_keys(password, kdf), crypto.recovery_keys(recovery_bytes(code))
        self.keys = Keys(crypto.new_key())
        self.keys.password_slot = crypto.seal(by_password.wrap, self.keys.account, "keyring/password")
        self.keys.recovery_slot = crypto.seal(by_code.wrap, self.keys.account, "keyring/recovery")
        answer = await self.call(
            "POST",
            "/v1/accounts",
            json={
                "login": login,
                "name": name,
                "kdf": _kdf(kdf),
                "login_secret": crypto.to_text(by_password.login),
                "recovery_secret": crypto.to_text(by_code.login),
                "identity_key": crypto.to_text(public_key(self.keys.identity)),
                "keyring": self._ring(),
                "sync_key_id": self.keys.sync_id,
                "device_name": self.name,
            },
        )
        self.token = answer["token"]
        self.id = (await self.me())["id"]
        return code

    async def sign_in(self, login: str, password: str) -> None:
        start = await self.call("POST", "/v1/sign-in/start", json={"login": login})
        kdf = crypto.Kdf(crypto.from_text(start["salt"]), start["memory_kib"], start["passes"], start["lanes"])
        if kdf.memory_kib < crypto.LEAST_MEMORY_KIB or kdf.passes < crypto.LEAST_PASSES:
            raise ValueError("The server asks for a weak derivation")
        keys = crypto.password_keys(password, kdf)
        await self._sign_in(login, keys, "password")

    async def recover(self, login: str, code: str, new_password: str) -> None:
        await self._sign_in(login, crypto.recovery_keys(recovery_bytes(code)), "recovery_code")
        await self.change_password(new_password)

    async def _sign_in(self, login: str, keys: crypto.PasswordKeys, by: str) -> None:
        self.token = ""
        body = {"login": login, "secret": crypto.to_text(keys.login), "by": by, "device_name": self.name}
        self.token = (await self.call("POST", "/v1/sign-in", json=body))["token"]
        me = await self.me()
        self.id = me["id"]
        self._open_ring(me["keyring"], "password" if by == "password" else "recovery", keys.wrap)

    async def me(self) -> dict[str, Any]:
        return await self.call("GET", "/v1/me")

    async def change_password(self, password: str) -> None:
        kdf = self._new_kdf()
        keys = crypto.password_keys(password, kdf)
        self.keys.password_slot = crypto.seal(keys.wrap, self.keys.account, "keyring/password")
        body = {
            "kdf": _kdf(kdf),
            "login_secret": crypto.to_text(keys.login),
            "keyring": self._ring(),
            "keyring_version": (await self.me())["keyring_version"],
        }
        await self.call("PUT", "/v1/me/password", json=body)

    # Copies.

    async def publish(self, data: dict[str, Any], *, take_over: bool = False) -> None:
        """Sends the sync copy: what Claude sees."""
        if self.version == 0 or take_over:
            try:
                self.version = (await self.call("GET", "/v1/sync/info"))["version"]
            except RefusedError as error:
                if error.status != HTTPStatus.NOT_FOUND:
                    raise
        self.version += 1
        plain = gzip.compress(json.dumps(data | {"copy_id": self.copy_id, "version": self.version}, ensure_ascii=False).encode())
        sealed = crypto.seal(self.keys.sync, plain, f"sync/{self.id}")
        query = {"copy_id": self.copy_id, "version": self.version, "key_id": self.keys.sync_id, "take_over": take_over}
        await self.call("PUT", "/v1/sync", params=query, content=sealed)

    async def back_up(self, database: bytes, *, by_hand: bool = False, backup_id: str | None = None) -> dict[str, Any]:
        backup_id = backup_id or secrets.token_hex(8)
        sealed = crypto.seal(self.keys.backup, gzip.compress(database), f"backup/{backup_id}")
        return await self.call("POST", "/v1/backups", params={"id": backup_id, "by_hand": by_hand}, content=sealed)

    async def restore(self, backup_id: str) -> bytes:
        sealed = await self.call("GET", f"/v1/backups/{backup_id}")
        return gzip.decompress(crypto.unseal(self.keys.backup, sealed, f"backup/{backup_id}"))

    # Claude.

    async def new_ai_key(self, name: str, *, read_only: bool = False, secret: bytes | None = None) -> str:
        """The key to paste into Claude. Shown once: the server keeps only what recognizes it. A real phone always makes a new
        [secret]; the demo has one that never changes.
        """
        secret = secret or crypto.new_key()
        key_id = crypto.fingerprint(secret).hex()[:16]
        self.keys.ai[key_id] = wrap_of(secret)
        await self._save_ring()
        body = {
            "id": key_id,
            "name": name,
            "login_secret": crypto.to_text(login_of(secret)),
            "wrapped_sync_key": self._wrapped_for(key_id),
            "sync_key_id": self.keys.sync_id,
            "read_only": read_only,
        }
        await self.call("POST", "/v1/ai-keys", json=body)
        return key_text(key_id, secret)

    async def remove_ai_key(self, key_id: str) -> None:
        """It stops working at once. The sync key it knew is replaced; the next [publish] sends the copy with the new one."""
        await self.call("DELETE", f"/v1/ai-keys/{key_id}")
        self.keys.ai.pop(key_id, None)
        self.keys.old_sync[self.keys.sync_id] = self.keys.sync
        self.keys.sync, self.keys.sync_id = crypto.new_key(), secrets.token_hex(8)
        await self._save_ring()

    def _wrapped_for(self, key_id: str) -> str:
        return crypto.to_text(crypto.seal(self.keys.ai[key_id], self.keys.sync, wrap_context(key_id)))

    async def _save_ring(self) -> None:
        body = {
            "keyring": self._ring(),
            "keyring_version": (await self.me())["keyring_version"],
            "sync_key_id": self.keys.sync_id,
            "ai_keys": [{"id": key_id, "wrapped_sync_key": self._wrapped_for(key_id)} for key_id in self.keys.ai],
        }
        await self.call("PUT", "/v1/me/keyring", json=body)

    async def suggestions(self) -> list[tuple[int, dict[str, Any]]]:
        """What Claude wants to change, with the number to close each one by."""
        return [(i["seq"], self._open_suggestion(i)) for i in await self.inbox() if i["kind"] == "suggestion"]

    def _open_suggestion(self, item: dict[str, Any]) -> dict[str, Any]:
        key = (self.keys.old_sync | {self.keys.sync_id: self.keys.sync})[item["key_id"]]
        return json.loads(crypto.unseal(key, crypto.from_text(item["body"]), f"suggestion/{self.id}/{item['id']}"))

    # Friends. Each phone remembers the other's public key from the moment they met.

    async def invite_friend(self) -> str:
        """The link to give to a friend, by hand. What is behind `#` never reaches the server."""
        code, secret = crypto.new_key(), crypto.new_key()
        answer = await self.call("POST", "/v1/friends/invites", json={"code": crypto.to_text(code)})
        self.invites[crypto.to_text(crypto.fingerprint(code))[:32]] = secret
        return f"{answer['url']}#{crypto.to_text(public_key(self.keys.identity) + secret)}"

    async def accept_friend(self, link: str) -> str:
        """Returns the friend's id."""
        address, _, fragment = link.partition("#")
        behind = crypto.from_text(fragment)
        their_key, secret = behind[:32], behind[32:]
        proof = crypto.seal(secret, public_key(self.keys.identity), "friend/proof")
        body = {"code": address.rsplit("/", 1)[-1], "proof": crypto.to_text(proof)}
        friend = await self.call("POST", "/v1/friends/accept", json=body)
        if friend["identity_key"] != crypto.to_text(their_key):
            await self.call("DELETE", f"/v1/friends/{friend['id']}")
            raise ValueError("The server gave another key than the one in the link")
        self.friends[friend["id"]] = their_key
        return str(friend["id"])

    def meet(self, item: dict[str, Any]) -> str:
        """A `friend` item of the inbox: somebody accepted the invitation. Only who had the link could make the proof."""
        secret, friend_id = self.invites.pop(item["id"]), str(item["from_user"])
        self.friends[friend_id] = crypto.unseal(secret, crypto.from_text(item["body"]), "friend/proof")
        return friend_id

    def _key_with(self, friend_id: str) -> bytes:
        """The same on both phones, and nobody else can work it out: neither read nor forge a message."""
        shared = exchange(self.keys.identity, self.friends[friend_id])
        return crypto.derive(shared, "friends/" + "/".join(sorted((self.id, friend_id))))

    def seal_for(self, friend_id: str, message: dict[str, Any], message_id: str) -> str:
        context = f"message/{self.id}/{friend_id}/{message_id}"
        return crypto.to_text(crypto.seal(self._key_with(friend_id), json.dumps(message).encode(), context))

    async def write(self, friend_id: str, message: dict[str, Any], message_id: str | None = None) -> None:
        message_id = message_id or secrets.token_hex(8)
        body = {"id": message_id, "body": self.seal_for(friend_id, message, message_id)}
        await self.call("POST", f"/v1/friends/{friend_id}/messages", json=body)

    def read(self, item: dict[str, Any]) -> dict[str, Any]:
        """A `message` or `event` item of the inbox."""
        context = f"message/{item['from_user']}/{self.id}/{item['id']}"
        return json.loads(crypto.unseal(self._key_with(item["from_user"]), crypto.from_text(item["body"]), context))

    # Shared events.

    async def create_event(self, *entries: dict[str, Any]) -> str:
        event_id, key = secrets.token_hex(8), crypto.new_key()
        self.events[event_id] = key
        await self.call("POST", "/v1/events", json={"id": event_id, "sealed_key": self._own_event_key(event_id)})
        for entry in entries:
            await self.add_entry(event_id, entry)
        return event_id

    async def invite_to_event(self, event_id: str, friend_id: str, name: str) -> None:
        message = {"type": "event", "event": event_id, "name": name, "key": crypto.to_text(self.events[event_id])}
        message_id = secrets.token_hex(8)
        body = {"friend_id": friend_id, "id": message_id, "body": self.seal_for(friend_id, message, message_id)}
        await self.call("POST", f"/v1/events/{event_id}/invite", json=body)

    async def join_event(self, invitation: dict[str, Any]) -> str:
        event_id = str(invitation["event"])
        self.events[event_id] = crypto.from_text(invitation["key"])
        await self.call("POST", f"/v1/events/{event_id}/join", json={"sealed_key": self._own_event_key(event_id)})
        return event_id

    def _own_event_key(self, event_id: str) -> str:
        return crypto.to_text(crypto.seal(self.keys.account, self.events[event_id], f"event/{event_id}/key"))

    async def load_events(self) -> None:
        """What is new, and on a new phone the event keys, which come back with the account key."""
        for event in await self.call("GET", "/v1/events"):
            (self.with_guests.add if event["guests"] else self.with_guests.discard)(event["id"])
            if event["joined"]:
                sealed = crypto.from_text(event["sealed_key"])
                self.events[event["id"]] = crypto.unseal(self.keys.account, sealed, f"event/{event['id']}/key")

    async def add_entry(self, event_id: str, entry: dict[str, Any], entry_id: str | None = None) -> int:
        entry_id = entry_id or secrets.token_hex(8)
        sealed = crypto.seal(self.events[event_id], json.dumps(entry).encode(), f"event/{event_id}/{entry_id}")
        body = {"id": entry_id, "body": crypto.to_text(sealed)}
        if event_id in self.with_guests:
            body["event_key"] = crypto.to_text(self.events[event_id])
        return int(await self.call("POST", f"/v1/events/{event_id}/entries", json=body))

    async def open_event(self, event_id: str) -> SharedEvent:
        rows = await self.call("GET", f"/v1/events/{event_id}/entries")
        key = self.events[event_id]
        return SharedEvent.of(
            (r["author"], ENTRY.validate_json(crypto.unseal(key, crypto.from_text(r["body"]), f"event/{event_id}/{r['id']}")))
            for r in rows
        )

    async def invite_guest(self, event_id: str, person_id: str | None = None) -> str:
        """A link to the Telegram bot. What opens the event is in the link; the server gets only what recognizes it."""
        code = secrets.token_bytes(guests.TICKET_SIZE)
        body = {
            "login": crypto.to_text(guests.login_of(code)),
            "sealed_key": crypto.to_text(crypto.seal(guests.wrap_of(code), self.events[event_id], guests.key_context(event_id))),
            "person_id": person_id,
        }
        bot = (await self.call("POST", f"/v1/events/{event_id}/guests/invites", json=body))["bot"]
        self.with_guests.add(event_id)
        return f"https://t.me/{bot}?start={crypto.to_text(code)}"

    # What waits for a yes.

    async def inbox(self) -> list[dict[str, Any]]:
        return await self.call("GET", "/v1/inbox")

    async def close(self, seq: int, result: str) -> None:
        await self.call("POST", f"/v1/inbox/{seq}/close", json={"result": result})


def public_key(private: bytes) -> bytes:
    return X25519PrivateKey.from_private_bytes(private).public_key().public_bytes_raw()


def exchange(private: bytes, public: bytes) -> bytes:
    return X25519PrivateKey.from_private_bytes(private).exchange(X25519PublicKey.from_public_bytes(public))


def _kdf(kdf: crypto.Kdf) -> dict[str, Any]:
    return {"salt": crypto.to_text(kdf.salt), "memory_kib": kdf.memory_kib, "passes": kdf.passes, "lanes": kdf.lanes}
