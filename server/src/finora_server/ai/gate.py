"""In front of the MCP server: no key, no answer. Counts and limits what every key asks for."""

from starlette.types import ASGIApp, Receive, Scope, Send

from finora_server.ai.keys import find_caller
from finora_server.limits import Rule, TooManyError
from finora_server.server import Server
from finora_server.web import error_response, too_many

ADDRESS = "/mcp"


class Gate:
    def __init__(self, server: Server, app: ASGIApp) -> None:
        self._server, self._app = server, app

    async def __call__(self, scope: Scope, receive: Receive, send: Send) -> None:
        scope.setdefault("state", {})["route"] = ADDRESS
        headers = dict(scope["headers"])
        given = headers.get(b"authorization") or headers.get(b"x-api-key") or b""
        caller = await find_caller(self._server, given.decode("latin-1"))
        if caller is None:
            text = "Give a key from Finora in the header `Authorization: Bearer fnra_…`"
            await error_response(401, "no_key", text, {"WWW-Authenticate": "Bearer"})(scope, receive, send)
            return
        try:
            self._server.limits.hit(Rule("claude", self._server.settings.ai_per_minute, 60), caller.key_id)
        except TooManyError as error:
            await too_many(error)(scope, receive, send)
            return
        self._server.usage.note(caller.user_id, caller.key_id, self._server.now())
        scope["state"]["claude"] = caller
        await self._app({**scope, "path": ADDRESS, "raw_path": ADDRESS.encode()}, receive, send)
