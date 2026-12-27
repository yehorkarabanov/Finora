"""Accounts, signing in, devices."""

from fastapi import APIRouter

from finora_server.domains.accounts import service
from finora_server.domains.accounts.schemas import (
    Confirmation,
    DeviceInfo,
    KdfBody,
    Me,
    NewPassword,
    Registration,
    Rename,
    Session,
    SignIn,
    SignInStart,
)
from finora_server.domains.assistants.schemas import NewKeyring
from finora_server.domains.assistants.service import replace_keyring as replace
from finora_server.interfaces.api.dependencies import AnyUser, User
from finora_server.interfaces.web.dependencies import Address, Ctx

router = APIRouter(prefix="/v1", tags=["accounts"])


@router.post("/accounts", status_code=201)
async def register(body: Registration, address: Address, ctx: Ctx) -> Session:
    """The account waits for the admin. The session works at once, but only to ask whether it is approved."""
    return await service.register(ctx, body, address)


@router.post("/sign-in/start")
async def start_sign_in(body: SignInStart, ctx: Ctx) -> KdfBody:
    """How to turn the password into a secret. An unknown login gets an answer that looks the same, and always the same one."""
    return await service.kdf_of(ctx, body.login)


@router.post("/sign-in")
async def sign_in(body: SignIn, address: Address, ctx: Ctx) -> Session:
    return await service.sign_in(ctx, body, address)


@router.get("/me")
async def me(who: AnyUser, ctx: Ctx) -> Me:
    return await service.me(ctx, who.user_id)


@router.patch("/me", status_code=204)
async def rename(body: Rename, who: User, ctx: Ctx) -> None:
    await service.rename(ctx, who.user_id, body.name)


@router.put("/me/password", status_code=204)
async def change_password(body: NewPassword, who: User, ctx: Ctx) -> None:
    """Every other device is signed out. The backups open with the new password from now on."""
    await service.change_password(ctx, who, body)


@router.put("/me/keyring", status_code=204)
async def replace_keyring(body: NewKeyring, who: User, ctx: Ctx) -> None:
    """After a Claude key was removed. The sync copy has to be sent again, encrypted with the new key."""
    await replace(ctx, who.user_id, body)


@router.post("/me/delete", status_code=204)
async def delete_me(body: Confirmation, address: Address, who: AnyUser, ctx: Ctx) -> None:
    """The account and everything of it on the server. Asks for the password again: a found phone is not enough."""
    await service.delete_me(ctx, who, body.login_secret, address)


@router.get("/devices")
async def devices(who: User, ctx: Ctx) -> list[DeviceInfo]:
    return await service.devices(ctx, who)


@router.delete("/devices/{device_id}", status_code=204)
async def sign_out(device_id: str, who: AnyUser, ctx: Ctx) -> None:
    await service.disconnect(ctx, who.user_id, device_id)
