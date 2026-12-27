"""Telegram's Bot API in memory, for the tests and the demo: nothing leaves the machine. People press buttons and write; the bot answers."""

import asyncio
import json
from dataclasses import dataclass, field
from typing import Any, override

import httpx2

BUTTON_BYTES = 64

type Said = tuple[int, str, str, list[list[dict[str, str]]]]
"""(chat, "bot" or "person", text, buttons)"""


@dataclass
class FakeTelegram:
    username: str = "finora_demo_bot"
    broken: bool = False
    log: list[Said] = field(default_factory=list)
    updates: list[dict[str, Any]] = field(default_factory=list)
    calls: list[tuple[str, dict[str, Any]]] = field(default_factory=list)
    pinned: dict[int, list[Said]] = field(default_factory=dict)
    _number: int = 0

    async def handle_async_request(self, request: httpx2.Request) -> httpx2.Response:
        method = request.url.path.rsplit("/", 1)[-1]
        values = json.loads(await request.aread() or b"{}")
        self.calls.append((method, values))
        if self.broken:
            raise httpx2.ConnectError("https://api.telegram.org/bot123:secret/ is away")
        result: Any = True
        match method:
            case "getMe":
                result = {"username": self.username}
            case "getUpdates":
                result = [u for u in self.updates if u["update_id"] >= values["offset"]]
                if not result:
                    await asyncio.sleep(0.2)
            case "sendMessage" | "editMessageText":
                buttons = values.get("reply_markup", {}).get("inline_keyboard", [])
                if any(len(b["callback_data"].encode()) > BUTTON_BYTES for row in buttons for b in row):
                    return httpx2.Response(400, json={"ok": False, "error_code": 400, "description": "BUTTON_DATA_INVALID"})
                self.log.append((values["chat_id"], "bot", values["text"], buttons))
                result = {"message_id": len(self.log)}
            case "pinChatMessage":
                self.pinned.setdefault(values["chat_id"], []).append(self.log[values["message_id"] - 1])
            case _:
                pass
        return httpx2.Response(200, json={"ok": True, "result": result})

    def as_transport(self) -> httpx2.AsyncBaseTransport:
        fake = self

        class Transport(httpx2.AsyncBaseTransport):
            @override
            async def handle_async_request(self, request: httpx2.Request) -> httpx2.Response:
                return await fake.handle_async_request(request)

        return Transport()

    # What people do. Each gives the update Telegram would send.

    def writes(self, person: int, text: str, language: str = "en", chat: str = "private") -> dict[str, Any]:
        self.log.append((person, "person", text, []))
        return self._update(
            {"message": {"text": text, "chat": {"id": person, "type": chat}, "from": self._person(person, language)}}
        )

    def presses(self, person: int, label: str, language: str = "en") -> dict[str, Any]:
        """The button that says [label] under the last message."""
        return self.presses_under(self._last(person), label, language)

    def presses_under(self, message: Said, label: str, language: str = "en") -> dict[str, Any]:
        """The same under an older message, such as a pinned one."""
        person, _, _, buttons = message
        data = next(b["callback_data"] for row in buttons for b in row if label in b["text"])
        self.log.append((person, "person", f"[{label}]", []))
        return self.sends_data(person, data, language)

    def _last(self, person: int) -> Said:
        return next(said for said in reversed(self.log) if said[0] == person and said[1] == "bot")

    def sends_data(self, person: int, data: str, language: str = "en") -> dict[str, Any]:
        message = {"message_id": 1, "chat": {"id": person, "type": "private"}}
        return self._update(
            {"callback_query": {"id": "1", "data": data, "message": message, "from": self._person(person, language)}}
        )

    def last(self, person: int) -> str:
        return self._last(person)[2]

    def buttons(self, person: int) -> list[str]:
        return [b["text"] for row in self._last(person)[3] for b in row]

    def _person(self, number: int, language: str) -> dict[str, Any]:
        return {"id": number, "is_bot": False, "language_code": language}

    def _update(self, content: dict[str, Any]) -> dict[str, Any]:
        self._number += 1
        return {"update_id": self._number} | content
