"""Shared events and who may read them. App users have the event's key; Telegram guests have it too, in a way of their own."""

from collections import defaultdict
from collections.abc import Collection

from sqlalchemy import delete as delete_from
from sqlalchemy import func, select
from sqlalchemy.ext.asyncio import AsyncSession

from finora_server.context import Context, NewItem
from finora_server.domains.accounts.models import User
from finora_server.domains.common.errors import ConflictError, NotAllowedError, NotFoundError
from finora_server.domains.events.models import Event, EventEntry, EventMember
from finora_server.domains.events.schemas import EventInfo, Invitation, Member, NewEvent
from finora_server.domains.friends.service import check_friend
from finora_server.domains.inbox import service as inbox
from finora_server.infrastructure.limits import DAY

MOST_EVENTS = 200
MOST_PEOPLE = 100


async def create(ctx: Context, user_id: str, new: NewEvent) -> None:
    async with ctx.db.tx() as db:
        before = await db.get(Event, new.id)
        if before is not None:
            if before.owner_id == user_id:
                return
            raise ConflictError("id_taken", "Choose another id")
        if (await db.scalar(select(func.count()).where(Event.owner_id == user_id)) or 0) >= MOST_EVENTS:
            raise ConflictError("too_many_events", "Too many events")
        db.add(Event(id=new.id, owner_id=user_id, created_at=ctx.now()))
        await db.flush()
        db.add(EventMember(event_id=new.id, user_id=user_id, joined=True))


async def events(ctx: Context, user_id: str, with_guests: Collection[str]) -> list[EventInfo]:
    mine = select(EventMember.event_id).where(EventMember.user_id == user_id)
    async with ctx.db.read() as db:
        rows = await db.execute(
            select(Event, EventMember)
            .join(EventMember, EventMember.event_id == Event.id)
            .where(EventMember.user_id == user_id)
            .order_by(Event.created_at, Event.id)
        )
        found = rows.all()
        last = select(EventEntry.event_id, func.max(EventEntry.seq)).where(EventEntry.event_id.in_(mine))
        latest = dict((await db.execute(last.group_by(EventEntry.event_id))).all())
        members = defaultdict[str, list[Member]](list)
        for event_id, joined, member_id, name in await db.execute(
            select(EventMember.event_id, EventMember.joined, User.id, User.name)
            .join(User, User.id == EventMember.user_id)
            .where(EventMember.event_id.in_(mine))
        ):
            members[event_id].append(Member(id=member_id, name=ctx.vault.show("name", member_id, name), joined=joined))
    return [
        EventInfo(
            id=event.id,
            mine=event.owner_id == user_id,
            joined=member.joined,
            members=sorted(members[event.id], key=lambda m: (m.name.casefold(), m.id)),
            latest=latest.get(event.id, 0),
            guests=event.id in with_guests,
        )
        for event, member in found
    ]


async def check_member(db: AsyncSession, event_id: str, user_id: str, *, joined: bool = True) -> EventMember:
    member = await db.get(EventMember, (event_id, user_id))
    if member is None or (joined and not member.joined):
        raise NotFoundError("not_found", "No such event")
    return member


async def check_owner(db: AsyncSession, event_id: str, user_id: str) -> Event:
    await check_member(db, event_id, user_id)
    event = await db.get(Event, event_id)
    if event is None or event.owner_id != user_id:
        raise NotAllowedError("not_yours", "Only the one who made the event can do this")
    return event


async def invite(ctx: Context, user_id: str, event_id: str, invitation: Invitation) -> None:
    friend_id = invitation.friend_id
    async with ctx.db.tx() as db:
        await check_owner(db, event_id, user_id)
        await check_friend(db, user_id, friend_id)
        if (await db.scalar(select(func.count()).where(EventMember.event_id == event_id)) or 0) >= MOST_PEOPLE:
            raise ConflictError("too_many_people", "Too many people")
        if await db.get(EventMember, (event_id, friend_id)) is None:
            db.add(EventMember(event_id=event_id, user_id=friend_id, joined=False))
        note = inbox.ToDeliver(user_id=friend_id, kind="event", id=invitation.id, body=invitation.body, from_user=user_id)
        await inbox.add(db, ctx, note)
    ctx.tell(NewItem(friend_id))


async def join(ctx: Context, user_id: str, event_id: str) -> None:
    async with ctx.db.tx() as db:
        (await check_member(db, event_id, user_id, joined=False)).joined = True


async def remove_member(ctx: Context, user_id: str, event_id: str, member_id: str) -> None:
    """Oneself, or anybody by the owner."""
    async with ctx.db.tx() as db:
        if member_id != user_id:
            await check_owner(db, event_id, user_id)
        member = await check_member(db, event_id, member_id, joined=False)
        if await db.scalar(select(Event.owner_id).where(Event.id == event_id)) == member_id:
            raise ConflictError("owner_stays", "Delete the event instead")
        await db.delete(member)


async def delete(ctx: Context, user_id: str, event_id: str) -> None:
    async with ctx.db.tx() as db:
        await db.delete(await check_owner(db, event_id, user_id))


async def members_but(ctx: Context, event_id: str, author: str) -> list[str]:
    """Everybody whose phone wants to hear about something new of [author]."""
    others = select(EventMember.user_id).where(
        EventMember.event_id == event_id, EventMember.user_id != author, EventMember.joined.is_(True)
    )
    async with ctx.db.read() as db:
        return list(await db.scalars(others))


# What the server does by itself.


async def forget_old(db: AsyncSession, ctx: Context) -> None:
    """Events to which nobody has added anything for a long time. They stay on the phones."""
    before = ctx.now() - ctx.settings.event_days * DAY
    alive = select(EventEntry.event_id).where(EventEntry.created_at >= before)
    await db.execute(delete_from(Event).where(Event.created_at < before, Event.id.not_in(alive)))
