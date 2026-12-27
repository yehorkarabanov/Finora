"""The numbers on the admin's page: who uses the server and how much. Nothing of a user's records is among them."""

from dataclasses import dataclass
from datetime import UTC, date, datetime, timedelta
from typing import Final

from sqlalchemy import func, select

from finora_server.context import Context
from finora_server.domains.accounts import service as accounts
from finora_server.domains.accounts.models import Device, User
from finora_server.domains.assistants.models import AiDay, AiKey
from finora_server.domains.assistants.service import day_of
from finora_server.domains.copies import service as copies
from finora_server.domains.copies.models import Backup, SyncCopy
from finora_server.domains.friends.models import Friendship
from finora_server.infrastructure.i18n import gettext_noop as N_

DAYS: Final = 30
STATES: Final = {"waiting": N_("waiting"), "active": N_("active"), "blocked": N_("blocked")}


@dataclass(frozen=True, slots=True)
class Person:
    id: str
    login: str
    name: str
    state: str
    created_at: int
    seen_at: int | None
    requests: int
    """Claude's, in the last days."""
    used: int
    """Bytes."""


@dataclass(frozen=True, slots=True)
class DeviceRow:
    id: str
    name: str
    created_at: int
    seen_at: int


@dataclass(frozen=True, slots=True)
class Details:
    devices: list[DeviceRow]
    backups: int
    latest_backup: int | None
    sync_at: int | None
    keys: int
    friends: int


@dataclass(frozen=True, slots=True)
class Day:
    day: date
    requests: int = 0
    suggestions: int = 0


async def people(ctx: Context) -> list[Person]:
    """The newest first."""
    since = (datetime.fromtimestamp(ctx.now(), UTC).date() - timedelta(days=DAYS - 1)).isoformat()
    async with ctx.db.read() as db:
        users = (await db.scalars(select(User).order_by(User.created_at.desc(), User.id))).all()
        seen_rows = await db.execute(select(Device.user_id, func.max(Device.seen_at)).group_by(Device.user_id))
        seen = dict(seen_rows.all())
        request_rows = await db.execute(
            select(AiDay.user_id, func.sum(AiDay.requests)).where(AiDay.day >= since).group_by(AiDay.user_id)
        )
        requests = {user_id: int(count) for user_id, count in request_rows}
        used = await copies.used_bytes(db)
    return [
        Person(
            id=u.id,
            login=ctx.vault.show("login", u.id, u.login),
            name=ctx.vault.show("name", u.id, u.name),
            state=u.state,
            created_at=u.created_at,
            seen_at=seen.get(u.id),
            requests=requests.get(u.id, 0),
            used=used.get(u.id, 0),
        )
        for u in users
    ]


async def details(ctx: Context, user_id: str) -> Details:
    devices = [
        DeviceRow(d.id, ctx.vault.show("device", d.id, d.name), d.created_at, d.seen_at)
        for d in await accounts.devices_of(ctx, user_id)
    ]
    async with ctx.db.read() as db:
        backups, latest = (
            await db.execute(select(func.count(), func.max(Backup.made_at)).where(Backup.user_id == user_id))
        ).one()
        sync = await db.get(SyncCopy, user_id)
        keys = await db.scalar(select(func.count()).where(AiKey.user_id == user_id))
        friends = await db.scalar(select(func.count()).where(Friendship.user_id == user_id))
    return Details(devices, backups, latest, sync.saved_at if sync else None, keys or 0, friends or 0)


async def days(ctx: Context, user_id: str | None = None) -> list[Day]:
    """The last days, also those without a request."""
    counted = select(AiDay.day, func.sum(AiDay.requests), func.sum(AiDay.suggestions)).group_by(AiDay.day)
    if user_id is not None:
        counted = counted.where(AiDay.user_id == user_id)
    async with ctx.db.read() as db:
        found = {day: (int(requests), int(suggestions)) for day, requests, suggestions in await db.execute(counted)}
    today = date.fromisoformat(day_of(ctx.now()))
    last = [today - timedelta(days=back) for back in range(DAYS - 1, -1, -1)]
    return [Day(day, *found.get(day.isoformat(), (0, 0))) for day in last]
