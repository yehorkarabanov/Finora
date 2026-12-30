"""What any route may ask for: the context, and from where the request came."""

from typing import Annotated, cast

from fastapi import Depends, Request

from finora_server.context import Context
from finora_server.interfaces.web.middleware import address_of


def get_context(request: Request) -> Context:
    return cast("Context", request.app.state.context)


def get_address(request: Request) -> str:
    return address_of(request.scope)


type Ctx = Annotated[Context, Depends(get_context)]
type Address = Annotated[str, Depends(get_address)]
