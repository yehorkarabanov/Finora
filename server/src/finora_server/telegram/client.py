"""The little of Telegram's Bot API that the bot needs."""

import asyncio
import logging
from collections.abc import Mapping
from typing import Final

import httpx2
from pydantic import BaseModel, Field, ValidationError

log = logging.getLogger(__name__)
# Telegram has the token in the address, and this logger writes addresses down.
logging.getLogger("httpx2").setLevel(logging.WARNING)

type Buttons = list[list[tuple[str, str]]]
"""Rows of (what it says, what it sends)."""

_TRIES: Final = 3


class TelegramAwayError(Exception):
    """Without the reason's text: it may have the token in it."""


class Sender(BaseModel):
    id: int
    is_bot: bool = False
    language_code: str | None = None


class Chat(BaseModel):
    id: int
    type: str


class Message(BaseModel):
    message_id: int = 0
    chat: Chat
    sender: Sender | None = Field(default=None, alias="from")
    text: str = ""


class Query(BaseModel):
    """Somebody pressed a button under [message]."""

    id: str
    sender: Sender = Field(alias="from")
    message: Message | None = None
    data: str = ""


class Update(BaseModel):
    update_id: int
    message: Message | None = None
    callback_query: Query | None = None


class _Bot(BaseModel):
    username: str


class _Sent(BaseModel):
    message_id: int


class _Pause(BaseModel):
    retry_after: float = 0


class _Answer(BaseModel):
    ok: bool = False
    result: object = None
    error_code: int = 0
    description: str = ""
    parameters: _Pause = _Pause()


class Telegram:
    WAIT_SECONDS = 50

    def __init__(self, token: str, api: str, transport: httpx2.AsyncBaseTransport | None = None) -> None:
        self._http = httpx2.AsyncClient(
            base_url=f"{api}/bot{token}/", timeout=httpx2.Timeout(15, read=self.WAIT_SECONDS + 15), transport=transport
        )

    async def close(self) -> None:
        await self._http.aclose()

    async def _call(self, method: str, values: Mapping[str, object]) -> object:
        for last in (False,) * (_TRIES - 1) + (True,):
            try:
                response = await self._http.post(method, json=values)
                answer = _Answer.model_validate_json(response.content)
            except (httpx2.HTTPError, ValidationError) as error:
                raise TelegramAwayError(f"{method}: {type(error).__name__}") from None
            if answer.ok:
                return answer.result
            if last or not answer.parameters.retry_after:
                raise TelegramAwayError(f"{method}: {answer.error_code} {answer.description[:100]}")
            await asyncio.sleep(min(answer.parameters.retry_after, 60))
        raise AssertionError

    async def name(self) -> str:
        return _read(_Bot, "getMe", await self._call("getMe", {})).username

    async def updates(self, after: int) -> list[Update]:
        found = await self._call(
            "getUpdates",
            {"offset": after, "timeout": self.WAIT_SECONDS, "allowed_updates": ["message", "callback_query"]},
        )
        return [_known(one) for one in found] if isinstance(found, list) else []

    async def send(self, chat: int, text: str, buttons: Buttons | None = None) -> int:
        """As plain text, so nothing in a name or a note can become formatting or a hidden link. Returns the message's number."""
        values = {"chat_id": chat, "text": text[:4000], "link_preview_options": {"is_disabled": True}, **_markup(buttons)}
        return _read(_Sent, "sendMessage", await self._call("sendMessage", values)).message_id

    async def pin(self, chat: int, message: int) -> None:
        await self._call("pinChatMessage", {"chat_id": chat, "message_id": message, "disable_notification": True})

    async def edit(self, chat: int, message: int, text: str, buttons: Buttons | None = None) -> None:
        values = {"chat_id": chat, "message_id": message, "text": text[:4000], **_markup(buttons)}
        try:
            await self._call("editMessageText", values)
        except TelegramAwayError as error:
            if "not modified" not in str(error):
                raise

    async def answer(self, query: str) -> None:
        """Stops the button's clock."""
        await self._call("answerCallbackQuery", {"callback_query_id": query})


def _known(update: object) -> Update:
    """One that doesn't look as expected still has to be counted, or it would come again and again."""
    try:
        return Update.model_validate(update)
    except ValidationError:
        number = update.get("update_id") if isinstance(update, dict) else None
        return Update(update_id=number if isinstance(number, int) else 0)


def _read[Model: BaseModel](model: type[Model], method: str, result: object) -> Model:
    try:
        return model.model_validate(result)
    except ValidationError:
        raise TelegramAwayError(f"{method}: an unexpected answer") from None


def _markup(buttons: Buttons | None) -> dict[str, object]:
    if buttons is None:
        return {}
    rows = [[{"text": text[:60], "callback_data": data} for text, data in row] for row in buttons]
    return {"reply_markup": {"inline_keyboard": rows}}
