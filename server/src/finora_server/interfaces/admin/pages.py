"""The pages: signing in, everybody, one person, and the buttons on them."""

import asyncio
from typing import Annotated

from fastapi import APIRouter, Depends, Form, Request
from fastapi.responses import Response
from pydantic import BaseModel, ValidationError
from sqlalchemy import select
from starlette.exceptions import HTTPException

from finora_server.context import Context
from finora_server.domains.accounts import service as accounts
from finora_server.domains.accounts.models import User
from finora_server.domains.journal import service as journal
from finora_server.infrastructure.i18n import gettext as _
from finora_server.infrastructure.i18n import lasting
from finora_server.infrastructure.limits import DAY, HOUR, TooManyError
from finora_server.interfaces.admin import figures
from finora_server.interfaces.admin.chart import Chart, chart_of
from finora_server.interfaces.admin.site import OwnSite, WrongPasswordError, own_form, signed_in
from finora_server.interfaces.web.middleware import address_of

LATE_SECONDS = 6 * HOUR
MOST_PROBLEMS = 30

router = APIRouter()
looking = APIRouter(dependencies=[Depends(signed_in)])
changing = APIRouter(dependencies=[Depends(own_form)])


async def _known(user_id: str, site: OwnSite) -> str:
    """The id as the records have it, not as the address does."""
    async with site.ctx.db.read() as db:
        found = await db.scalar(select(User.id).where(User.id == user_id))
    if found is None:
        raise HTTPException(404)
    return found


type UserId = Annotated[str, Depends(_known)]


# Signing in.


@router.get("/sign-in")
async def sign_in_page(request: Request, site: OwnSite) -> Response:
    if site.form_key(request) is not None:
        return site.back("/")
    return site.page(request, "sign_in.html", problem=None)


@router.post("/sign-in")
async def sign_in(request: Request, site: OwnSite, password: Annotated[str, Form(max_length=1000)] = "") -> Response:
    try:
        await site.sign_in(request, password, address_of(request.scope))
    except WrongPasswordError:
        return site.page(request, "sign_in.html", 401, problem=_("The password is wrong."))
    except TooManyError as error:
        problem = _("Too many tries. Wait %(wait)s.", wait=lasting(error.retry_after))
        return site.page(request, "sign_in.html", 429, problem=problem)
    return site.back("/")


@changing.post("/sign-out")
async def sign_out(request: Request, site: OwnSite) -> Response:
    site.sign_out(request)
    return site.back("/sign-in")


# Looking.


@looking.get("/")
async def overview(request: Request, site: OwnSite) -> Response:
    ctx = site.ctx
    # So that what has just gone wrong is among them.
    await journal.write_problems_down(ctx)
    people, days, problems = await figures.people(ctx), await figures.days(ctx), await journal.problems(ctx, MOST_PROBLEMS)
    return site.page(
        request,
        "overview.html",
        waiting=[p for p in people if p.state == "waiting"],
        people=[p for p in people if p.state != "waiting"],
        days=days,
        charts=_charts(days),
        queue=await figures.queue(ctx),
        kinds=figures.KINDS,
        outcomes=figures.OUTCOMES,
        problems=problems,
        errors_today=sum(p.times for p in problems if ctx.now() - p.last_at < DAY),
        records_size=await asyncio.to_thread(ctx.settings.records_size),
        settings=ctx.settings,
        telegram_name=ctx.telegram_name,
        update=await asyncio.to_thread(_last_update, ctx),
        started_at=site.started_at,
    )


@looking.get("/users/{user_id}")
async def user(user_id: str, request: Request, site: OwnSite, problem: str = "") -> Response:
    ctx = site.ctx
    person = next((p for p in await figures.people(ctx) if p.id == user_id), None)
    if person is None:
        raise HTTPException(404)
    days = await figures.days(ctx, user_id)
    return site.page(
        request,
        "user.html",
        person=person,
        details=await figures.details(ctx, user_id),
        days=days,
        charts=_charts(days),
        mismatch=problem == "code",
    )


def _charts(days: list[figures.Day]) -> dict[str, Chart]:
    return {what: chart_of(days, what) for what in ("message", "entry", "request", "push")}


class LastUpdate(BaseModel):
    """What the update script on the machine wrote down last."""

    result: str
    checked_at: float
    updated_at: float | None = None
    late: bool = False


def _last_update(ctx: Context) -> LastUpdate | None:
    try:
        found = LastUpdate.model_validate_json((ctx.settings.status_dir / "update.json").read_bytes())
    except OSError, ValidationError:
        return None
    return found.model_copy(update={"late": ctx.now() - found.checked_at > LATE_SECONDS})


# Changing.


@changing.post("/users/{user_id}/approve")
async def approve(user_id: str, site: OwnSite) -> Response:
    await accounts.approve(site.ctx, user_id)
    return site.back("/")


@changing.post("/users/{user_id}/decline")
async def decline(user_id: str, site: OwnSite) -> Response:
    await accounts.delete_user(site.ctx, user_id, only="waiting")
    return site.back("/")


@changing.post("/users/{user_id}/block")
async def block(user_id: UserId, site: OwnSite) -> Response:
    await accounts.set_blocked(site.ctx, user_id, blocked=True)
    return site.back(f"/users/{user_id}")


@changing.post("/users/{user_id}/unblock")
async def unblock(user_id: UserId, site: OwnSite) -> Response:
    await accounts.set_blocked(site.ctx, user_id, blocked=False)
    return site.back(f"/users/{user_id}")


@changing.post("/users/{user_id}/delete")
async def delete(user_id: UserId, site: OwnSite, code: Annotated[str, Form()] = "") -> Response:
    if code.strip().upper() != accounts.code_of(user_id):
        return site.back(f"/users/{user_id}?problem=code")
    await accounts.delete_user(site.ctx, user_id)
    return site.back("/")


router.include_router(looking)
router.include_router(changing)
