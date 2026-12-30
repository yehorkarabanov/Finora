"""Friends and messages between them."""

from fastapi import APIRouter

from finora_server.domains.friends import service
from finora_server.domains.friends.schemas import Acceptance, Friend, FriendInviteLink, NewFriendInvite, NewMessage
from finora_server.interfaces.api.dependencies import User
from finora_server.interfaces.web.dependencies import Ctx

router = APIRouter(prefix="/v1/friends", tags=["friends"])


@router.post("/invites", status_code=201)
async def invite(body: NewFriendInvite, who: User, ctx: Ctx) -> FriendInviteLink:
    return await service.invite(ctx, who.user_id, body.code)


@router.post("/accept", status_code=201)
async def accept(body: Acceptance, who: User, ctx: Ctx) -> Friend:
    """Both are friends from now on. The phone has to compare the returned key with the one in the link."""
    return await service.accept(ctx, who.user_id, body)


@router.get("")
async def friends(who: User, ctx: Ctx) -> list[Friend]:
    return await service.friends(ctx, who.user_id)


@router.delete("/{friend_id}", status_code=204)
async def remove(friend_id: str, who: User, ctx: Ctx) -> None:
    """For both of them. What each has recorded stays."""
    await service.remove(ctx, who.user_id, friend_id)


@router.post("/{friend_id}/messages", status_code=202)
async def send(friend_id: str, body: NewMessage, who: User, ctx: Ctx) -> None:
    """The phone chooses the id, so a message that is sent again after a lost answer arrives once."""
    await service.send(ctx, who.user_id, friend_id, body)
