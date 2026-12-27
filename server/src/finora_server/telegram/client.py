"""The little of Telegram's Bot API that the bot needs."""

import asyncio
import logging
from typing import Any

import httpx2

log = logging.getLogger(__name__)
# Telegram has the token in the address, and this logger writes addresses down.
logging.getLogger("httpx2").setLevel(logging.WARNING)

type Buttons = list[list[tuple[str, str]]]
"""Rows of (what it says, what it sends)."""


class TelegramAway(Exception):
    """Without the reason's text: it may have the token in it."""


class Telegram:
    WAIT_SECONDS = 50

    def __init__(self, token: str, api: str, transport: httpx2.AsyncBaseTransport | None = None) -> None:
        self._http = httpx2.AsyncClient(
            base_url=f"{api}/bot{token}/", timeout=httpx2.Timeout(15, read=self.WAIT_SECONDS + 15), transport=transport
        )

    async def close(self) -> None:
        await self._http.aclose()

    async def call(self, method: str, **values: Any) -> Any:
        for attempt in range(3):
            try:
                response = await self._http.post(method, json=values)
                answer = response.json()
            except (httpx2.HTTPError, ValueError) as error:
                raise TelegramAway(f"{method}: {type(error).__name__}") from None
            if answer.get("ok"):
                return answer["result"]
            wait = (answer.get("parameters") or {}).get("retry_after")
            if response.status_code == 429 and wait and attempt < 2:
                await asyncio.sleep(min(float(wait), 60))
                continue
            raise TelegramAway(f"{method}: {answer.get('error_code')} {str(answer.get('description'))[:100]}")
        raise TelegramAway(f"{method}: too many requests")

    async def name(self) -> str:
        return (await self.call("getMe"))["username"]

    async def updates(self, after: int) -> list[dict[str, Any]]:
        return await self.call(
            "getUpdates", offset=after, timeout=self.WAIT_SECONDS, allowed_updates=["message", "callback_query"]
        )

    async def send(self, chat: int, text: str, buttons: Buttons | None = None) -> None:
        """As plain text, so nothing in a name or a note can become formatting or a hidden link."""
        await self.call(
            "sendMessage", chat_id=chat, text=text[:4000], link_preview_options={"is_disabled": True}, **_markup(buttons)
        )

    async def edit(self, chat: int, message: int, text: str, buttons: Buttons | None = None) -> None:
        try:
            await self.call("editMessageText", chat_id=chat, message_id=message, text=text[:4000], **_markup(buttons))
        except TelegramAway as error:
            if "not modified" not in str(error):
                raise

    async def answer(self, query: str) -> None:
        """Stops the button's clock."""
        await self.call("answerCallbackQuery", callback_query_id=query)


def _markup(buttons: Buttons | None) -> dict[str, Any]:
    if not buttons:
        return {}
    return {
        "reply_markup": {
            "inline_keyboard": [[{"text": text[:60], "callback_data": data} for text, data in row] for row in buttons]
        }
    }
