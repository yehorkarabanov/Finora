"""A phone in Python: everything the Android app has to do to use the server, in one readable file. The tests and the demo use it too.

The rule to keep when porting it: keys and anything readable stay in this object. The server gets what recognizes the phone and Claude, and
everything else encrypted.
"""

import gzip
import json
import secrets
from http import HTTPStatus
from typing import Any

import httpx2
from cryptography.hazmat.primitives.asymmetric.x25519 import X25519PrivateKey, X25519PublicKey

from finora_server.contract.event import ENTRY
from finora_server.domains.accounts.service import token_text
from finora_server.domains.assistants.service import data_key_of, extract_context, key_text, login_of
from finora_server.domains.events.shared_event import SharedEvent
from finora_server.domains.guests import service as guests
from finora_server.infrastructure import crypto


class RefusedError(Exception):
    def __init__(self, status: int, code: str, message: str) -> None:
        super().__init__(f"{status} {code}: {message}")
        self.status, self.code = status, code


class Phone:
    """What it remembers is all it needs, and all of it has to be in the phone's backup. A real one keeps it behind the Android Keystore."""

    def __init__(self, http: httpx2.AsyncClient) -> None:
        self.http = http
        self.token = crypto.new_key()
        self.identity = crypto.new_key()
        """The private key. Friends get the public one."""
        self.id = ""
        self.code = ""
        """On the screen, for the admin to compare."""
        self.invites: dict[str, bytes] = {}
        self.friends: dict[str, bytes] = {}
        """Their public keys, by their id."""
        self.events: dict[str, bytes] = {}
        """The events' keys."""
        self.with_guests: set[str] = set()
        """Events with Telegram guests: the bot tells them what is new, so a new entry comes with the event's key."""
        self.ai: dict[str, bytes] = {}
        """What Claude's key encrypts with, by the key's id. An old one stays until its suggestions are answered."""
        self.ai_key_id = ""
        self.records_id = secrets.token_hex(8)

    async def call(self, method: str, path: str, *, headers: dict[str, str] | None = None, **more: Any) -> Any:
        headers = {"Authorization": f"Bearer {token_text(self.token)}"} | (headers or {})
        response = await self.http.request(method, path, headers=headers, **more)
        if response.status_code >= HTTPStatus.BAD_REQUEST:
            if not response.headers.get("content-type", "").startswith("application/json"):
                # Of a proxy in front, or of the framework: a request that is too large doesn't even reach the server's own code.
                code = "too_large" if response.status_code == HTTPStatus.CONTENT_TOO_LARGE else "refused"
                raise RefusedError(response.status_code, code, response.reason_phrase)
            error = response.json()["error"]
            raise RefusedError(response.status_code, error["code"], error["message"])
        return response.json() if response.content else None

    # Connecting.

    async def connect(self, name: str) -> None:
        """Then the admin has to approve it. With the same token again nothing happens twice."""
        body = {"name": name, "identity_key": crypto.to_text(public_key(self.identity)), "token": crypto.to_text(self.token)}
        answer = await self.call("POST", "/v1/people", json=body)
        self.id, self.code = answer["id"], answer["code"]

    async def take_over(self) -> None:
        """After this phone was restored from a backup, which has the old phone's token in it. The old phone is disconnected."""
        new = crypto.new_key()
        await self.call("PUT", "/v1/me/token", json={"token": crypto.to_text(new)})
        self.token = new

    async def me(self) -> dict[str, Any]:
        return await self.call("GET", "/v1/me")

    async def leave(self) -> None:
        await self.call("DELETE", "/v1/me")

    async def wake_at(self, endpoint: str, p256dh: bytes, auth: bytes) -> None:
        """What Android's push service gave this phone, for the server's `push_key`."""
        body = {"endpoint": endpoint, "p256dh": crypto.to_text(p256dh), "auth": crypto.to_text(auth)}
        await self.call("PUT", "/v1/me/push", json=body)

    # Claude.

    async def new_ai_key(self, name: str = "Claude", secret: bytes | None = None) -> str:
        """The key to paste into Claude, in place of the one before. Shown once: the server keeps only what recognizes it. A real phone
        always makes a new [secret]; the demo has one that never changes.
        """
        secret = secret or crypto.new_key()
        key_id = crypto.fingerprint(secret).hex()[:16]
        await self.call("PUT", "/v1/ai-key", json={"id": key_id, "name": name, "login_secret": crypto.to_text(login_of(secret))})
        self.ai_key_id, self.ai[key_id] = key_id, data_key_of(secret)
        return key_text(key_id, secret)

    async def remove_ai_key(self) -> None:
        await self.call("DELETE", "/v1/ai-key")

    async def publish(self, records: dict[str, Any]) -> None:
        """Sends the extract: what Claude sees."""
        plain = gzip.compress(json.dumps(records | {"records_id": self.records_id}, ensure_ascii=False).encode())
        sealed = crypto.seal(self.ai[self.ai_key_id], plain, extract_context(self.id))
        await self.call("PUT", "/v1/extract", params={"key_id": self.ai_key_id}, content=sealed, headers=OCTETS)

    async def suggestions(self) -> list[tuple[int, dict[str, Any]]]:
        """What Claude wants to change, with the number to close each one by."""
        return [(i["seq"], self._open_suggestion(i)) for i in await self.inbox() if i["kind"] == "suggestion"]

    def _open_suggestion(self, item: dict[str, Any]) -> dict[str, Any]:
        context = f"suggestion/{self.id}/{item['id']}"
        return json.loads(crypto.unseal(self.ai[item["key_id"]], crypto.from_text(item["body"]), context))

    # Friends. Each phone remembers the other's public key from the moment they met.

    async def invite_friend(self) -> str:
        """The link to give to a friend, by hand. What is behind `#` never reaches the server."""
        code, secret = crypto.new_key(), crypto.new_key()
        answer = await self.call("POST", "/v1/friends/invites", json={"code": crypto.to_text(code)})
        self.invites[crypto.to_text(crypto.fingerprint(code))[:32]] = secret
        return f"{answer['url']}#{crypto.to_text(public_key(self.identity) + secret)}"

    async def accept_friend(self, link: str) -> str:
        """Returns the friend's id."""
        address, _, fragment = link.partition("#")
        behind = crypto.from_text(fragment)
        their_key, secret = behind[:32], behind[32:]
        proof = crypto.seal(secret, public_key(self.identity), "friend/proof")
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
        shared = exchange(self.identity, self.friends[friend_id])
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
        event_id = secrets.token_hex(8)
        self.events[event_id] = crypto.new_key()
        await self.call("POST", "/v1/events", json={"id": event_id})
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
        await self.call("POST", f"/v1/events/{event_id}/join")
        return event_id

    async def look_at_events(self) -> dict[str, int]:
        """The number of the last entry of each: whether there is something new."""
        found = await self.call("GET", "/v1/events")
        self.with_guests = {e["id"] for e in found if e["guests"]}
        return {e["id"]: e["latest"] for e in found}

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

    # What waits.

    async def inbox(self) -> list[dict[str, Any]]:
        return await self.call("GET", "/v1/inbox")

    async def close(self, seq: int, result: str) -> None:
        """A real phone keeps what came first, and closes several at once."""
        await self.call("POST", "/v1/inbox/close", json={"items": [{"seq": seq, "result": result}]})

    async def receive(self) -> list[dict[str, Any]]:
        """What friends have written. It is on this phone from now on, so the server can forget it."""
        found = []
        for item in await self.inbox():
            if item["kind"] == "friend":
                self.meet(item)
            elif item["kind"] != "suggestion":
                found.append(self.read(item))
            else:
                continue
            await self.close(item["seq"], "delivered")
        return found


OCTETS = {"Content-Type": "application/octet-stream"}


def public_key(private: bytes) -> bytes:
    return X25519PrivateKey.from_private_bytes(private).public_key().public_bytes_raw()


def exchange(private: bytes, public: bytes) -> bytes:
    return X25519PrivateKey.from_private_bytes(private).exchange(X25519PublicKey.from_public_bytes(public))
