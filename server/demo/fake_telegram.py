"""Telegram's Bot API in memory, for the tests and the demo: nothing leaves the machine. People press buttons and write; the bot answers."""

import asyncio
import json
from dataclasses import dataclass, field
from typing import Any, override
from urllib.parse import urlencode

from init_data_py import sign
from telegram.error import NetworkError
from telegram.request import BaseRequest, RequestData

BUTTON_BYTES = 64

type Said = tuple[int, str, str, list[list[dict[str, Any]]]]
"""(chat, "bot" or "person", text, buttons)"""


@dataclass
class FakeTelegram:
    username: str = "finora_demo_bot"
    broken: bool = False
    log: list[Said] = field(default_factory=list)
    updates: list[dict[str, Any]] = field(default_factory=list)
    calls: list[tuple[str, dict[str, Any]]] = field(default_factory=list)
    pinned: dict[int, list[Said]] = field(default_factory=dict)
    token: str | None = None
    """The only one that is right, when there is one."""
    _number: int = 0

    async def answer(self, url: str, values: dict[str, Any]) -> tuple[int, dict[str, Any]]:
        *_, token, method = url.split("/")
        self.calls.append((method, values))
        if self.broken:
            raise NetworkError(f"{url} is away")
        if self.token is not None and token != f"bot{self.token}":
            return 401, _refused(401, "Unauthorized")
        result: Any = True
        match method:
            case "getMe":
                result = self._bot()
            case "getUpdates":
                result = [u for u in self.updates if u["update_id"] >= values.get("offset", 0)]
                if not result:
                    await asyncio.sleep(0.2)
            case "sendMessage" | "editMessageText":
                buttons = values.get("reply_markup", {}).get("inline_keyboard", [])
                if any(len(b.get("callback_data", "").encode()) > BUTTON_BYTES for row in buttons for b in row):
                    return 400, _refused(400, "BUTTON_DATA_INVALID")
                if any(not b.get("web_app", {"url": "https:"})["url"].startswith("https:") for row in buttons for b in row):
                    return 400, _refused(400, "BUTTON_URL_INVALID")
                self.log.append((values["chat_id"], "bot", values["text"], buttons))
                result = self._message(values["chat_id"], len(self.log)) | {"from": self._bot(), "text": values["text"]}
            case "pinChatMessage":
                self.pinned.setdefault(values["chat_id"], []).append(self.log[values["message_id"] - 1])
            case _:
                pass
        return 200, {"ok": True, "result": result}

    # What people do. Each gives the update Telegram would send.

    def writes(self, person: int, text: str, language: str = "en", chat: str = "private") -> dict[str, Any]:
        self.log.append((person, "person", text, []))
        message = self._message(person, len(self.log), chat) | {"from": self._person(person, language), "text": text}
        if text.startswith("/"):
            message["entities"] = [{"type": "bot_command", "offset": 0, "length": len(text.split(maxsplit=1)[0])}]
        return self.update({"message": message})

    def presses(self, person: int, label: str, language: str = "en") -> dict[str, Any]:
        """The button that says [label] under the last message."""
        return self.presses_under(self._last(person), label, language)

    def presses_under(self, message: Said, label: str, language: str = "en") -> dict[str, Any]:
        """The same under an older message, such as a pinned one."""
        person, _, _, buttons = message
        data = next(b["callback_data"] for row in buttons for b in row if label in b["text"])
        self.log.append((person, "person", f"[{label}]", []))
        return self.sends_data(person, data, language)

    def sends_data(self, person: int, data: str, language: str = "en") -> dict[str, Any]:
        query = {"id": "1", "chat_instance": "1", "data": data, "from": self._person(person, language)}
        return self.update({"callback_query": query | {"message": self._message(person, 1)}})

    def opens(self, person: int, label: str, token: str, language: str = "en") -> str:
        """The address of the page behind the button that says [label], with what Telegram adds to it."""
        page = str(next(b["web_app"]["url"] for row in self._last(person)[3] for b in row if label in b["text"]))
        return page + "&" + urlencode({"tgWebAppData": signed(token, self._person(person, language))})

    def last(self, person: int) -> str:
        return self._last(person)[2]

    def buttons(self, person: int) -> list[str]:
        return [b["text"] for row in self._last(person)[3] for b in row]

    def update(self, content: dict[str, Any]) -> dict[str, Any]:
        self._number += 1
        return {"update_id": self._number} | content

    def _last(self, person: int) -> Said:
        return next(said for said in reversed(self.log) if said[0] == person and said[1] == "bot")

    def _message(self, chat: int, number: int, kind: str = "private") -> dict[str, Any]:
        return {"message_id": number, "date": 1_800_000_000, "chat": {"id": chat, "type": kind}}

    def _person(self, number: int, language: str) -> dict[str, Any]:
        return {"id": number, "is_bot": False, "first_name": f"Person {number}", "language_code": language}

    def _bot(self) -> dict[str, Any]:
        return {"id": 1, "is_bot": True, "first_name": "Finora", "username": self.username}


def signed(token: str, person: dict[str, Any]) -> str:
    """What Telegram tells a page about [person]."""
    return sign({"user": json.dumps(person, separators=(",", ":"))}, token)


def _refused(code: int, why: str) -> dict[str, Any]:
    return {"ok": False, "error_code": code, "description": why}


class FakeRequest(BaseRequest):
    """What the library `python-telegram-bot` calls instead of the network."""

    def __init__(self, telegram: FakeTelegram) -> None:
        self._telegram = telegram

    @property
    @override
    def read_timeout(self) -> float:
        return 5

    @override
    async def initialize(self) -> None:
        pass

    @override
    async def shutdown(self) -> None:
        pass

    @override
    async def do_request(
        self, url: str, method: str, request_data: RequestData | None = None, *_args: object, **_timeouts: object
    ) -> tuple[int, bytes]:
        status, answer = await self._telegram.answer(url, {} if request_data is None else request_data.parameters)
        return status, json.dumps(answer).encode()
