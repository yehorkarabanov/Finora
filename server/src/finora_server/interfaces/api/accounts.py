"""Connecting a phone, and what concerns only its owner."""

from fastapi import APIRouter

from finora_server.domains.accounts import service
from finora_server.domains.accounts.schemas import Connection, Me, NewPerson, NewToken, Rename
from finora_server.domains.push import service as push
from finora_server.domains.push.schemas import PushAddress
from finora_server.interfaces.api.dependencies import AnyUser, User
from finora_server.interfaces.web.dependencies import Address, Ctx

router = APIRouter(prefix="/v1", tags=["me"])


@router.post("/people", status_code=201)
async def connect(body: NewPerson, address: Address, ctx: Ctx) -> Connection:
    """The person waits for the admin, who compares the code. Until then the token is only good for asking whether they are approved."""
    return await service.connect(ctx, body, address)


@router.get("/me")
async def me(who: AnyUser, ctx: Ctx) -> Me:
    return await service.me(ctx, who.user_id)


@router.patch("/me", status_code=204)
async def rename(body: Rename, who: User, ctx: Ctx) -> None:
    await service.rename(ctx, who.user_id, body.name)


@router.delete("/me", status_code=204)
async def leave(who: AnyUser, ctx: Ctx) -> None:
    """Everything of this person on the server, at once."""
    await service.delete_user(ctx, who.user_id)


@router.put("/me/token", status_code=204)
async def take_over(body: NewToken, who: AnyUser, ctx: Ctx) -> None:
    """A phone that was restored from a backup changes the token it found there: the old phone's stops working. When the answer was lost,
    one of the two tokens works.
    """
    await service.take_over(ctx, who, body.token)


@router.put("/me/push", status_code=204)
async def wake_at(body: PushAddress, who: AnyUser, ctx: Ctx) -> None:
    """Where the phone can be woken when something is new, also that the admin has approved it. The push says only "look", never what."""
    await push.set_address(ctx, who.user_id, body)


@router.delete("/me/push", status_code=204)
async def let_sleep(who: AnyUser, ctx: Ctx) -> None:
    await push.forget_address(ctx, who.user_id)
