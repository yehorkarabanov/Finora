"""Who is calling, for the routes that ask."""

from typing import Annotated

from fastapi import Depends
from fastapi.security import HTTPAuthorizationCredentials, HTTPBearer

from finora_server.domains.accounts.service import Caller, find_caller
from finora_server.domains.common.errors import NotAllowedError
from finora_server.interfaces.web.dependencies import Ctx

bearer = HTTPBearer(scheme_name="session", description="The token from signing in, `fnrs_…`", auto_error=False)


async def any_caller(ctx: Ctx, given: Annotated[HTTPAuthorizationCredentials | None, Depends(bearer)]) -> Caller:
    """The signed-in device, also of somebody who still waits for approval."""
    return await find_caller(ctx, "" if given is None else given.credentials)


async def caller(who: Annotated[Caller, Depends(any_caller)]) -> Caller:
    if who.state != "active":
        raise NotAllowedError("waiting", "The admin hasn't approved this account yet")
    return who


type AnyUser = Annotated[Caller, Depends(any_caller)]
type User = Annotated[Caller, Depends(caller)]
