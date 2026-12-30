"""Who may use the tools: whoever has a key from the app. FastMCP asks for it, and here it is recognized."""

from typing import override

from fastmcp.server.auth import AccessToken, TokenVerifier
from fastmcp.server.dependencies import get_access_token

from finora_server.context import Context
from finora_server.domains.assistants.service import AiCaller, find_caller


class KeyAccess(AccessToken):
    caller: AiCaller


class KeyVerifier(TokenVerifier):
    def __init__(self, ctx: Context) -> None:
        super().__init__()
        self._ctx = ctx

    @override
    async def verify_token(self, token: str) -> AccessToken | None:
        caller = await find_caller(self._ctx, token)
        if caller is None:
            return None
        return KeyAccess(token=token, client_id=caller.key_id, scopes=[], caller=caller)


def current_caller() -> AiCaller:
    access = get_access_token()
    if not isinstance(access, KeyAccess):
        raise TypeError("Somebody was let in without a key")
    return access.caller
