"""Wakes a phone that is made up here, through a push service that is made up as well: nothing leaves this process."""

import asyncio
import json
import secrets

import http_ece
import httpx
import pytest
from cryptography.hazmat.primitives.asymmetric import ec
from cryptography.hazmat.primitives.serialization import Encoding, PublicFormat
from py_vapid import Vapid02
from sqlalchemy import select
from tenacity import wait_none

from finora_server.context import NewItem
from finora_server.domains.accounts import service as accounts
from finora_server.domains.accounts.models import User
from finora_server.domains.journal.models import DayCount
from finora_server.domains.push import service as push
from finora_server.infrastructure import crypto
from finora_server.infrastructure.webpush import WebPush, is_allowed
from helpers import purchase, refused

GOOGLE = "https://fcm.googleapis.com/fcm/send/"


class PushService:
    """Takes what the server sends, and refuses with [answers] first."""

    def __init__(self):
        self.taken, self.answers = [], []
        self.waker: push.Waker
        self.moment = asyncio.Event()

    async def everything_sent(self):
        """The moment in which news is collected is over now, not after a time that is too short on a busy machine."""
        await self.waker._news.join()
        self.moment.set()
        async with asyncio.timeout(20):
            while tasks := [
                task for task in asyncio.all_tasks() if getattr(task.get_coro(), "__qualname__", "") == "Waker._wake"
            ]:
                await asyncio.wait(tasks)
        self.moment.clear()

    def __call__(self, request):
        if self.answers:
            answer = self.answers.pop(0)
            if isinstance(answer, Exception):
                raise answer
            return answer
        self.taken.append(request)
        return httpx.Response(201)


class Android:
    """What the phone's system does for the app: it has an address, and opens what comes there."""

    def __init__(self, name):
        self.endpoint = GOOGLE + name
        self.key, self.auth = ec.generate_private_key(ec.SECP256R1()), secrets.token_bytes(16)
        self.p256dh = self.key.public_key().public_bytes(Encoding.X962, PublicFormat.UncompressedPoint)

    async def register(self, phone):
        await phone.wake_at(self.endpoint, self.p256dh, self.auth)

    def open(self, service):
        mine = [r for r in service.taken if str(r.url) == self.endpoint]
        return [json.loads(http_ece.decrypt(r.content, private_key=self.key, auth_secret=self.auth)) for r in mine]


@pytest.fixture
async def service(world, monkeypatch):
    made = PushService()
    monkeypatch.setattr(push, "_a_moment", made.moment.wait)
    monkeypatch.setattr(push, "_growing", wait_none())
    async with httpx.AsyncClient(transport=httpx.MockTransport(made)) as http:
        made.waker = push.Waker(world.ctx, WebPush(world.ctx.settings.key, world.ctx.settings.public_url), http)
        running = asyncio.create_task(made.waker.run())
        await asyncio.sleep(0)
        yield made
        running.cancel()
        await asyncio.gather(running, return_exceptions=True)


async def pushes_of(world, phone):
    async with world.ctx.db.read() as db:
        return await db.scalar(select(DayCount.times).where(DayCount.user_id == phone.id, DayCount.what == "push")) or 0


async def test_a_friends_message_wakes_the_phone_and_says_nothing(world, friends, service):
    anna, denys = friends
    android = Android("denys")
    await android.register(denys)
    assert (await denys.me())["push"]
    # Three things at once are one push.
    for number in range(3):
        await anna.write(denys.id, {"type": "withdrawn", "debt": f"taxi-{number}"})
    await service.everything_sent()
    assert android.open(service) == [{"look": "inbox"}]
    assert await pushes_of(world, denys) == 1
    (request,) = service.taken
    assert (request.headers["Urgency"], request.headers["Topic"], request.headers["TTL"]) == ("high", "inbox", "2419200")
    # The push service learns who sends it, and lets nobody else.
    key = (await world.client().get("/v1/server")).json()["push_key"]
    assert request.headers["Authorization"].endswith(f"k={key}")
    assert Vapid02.verify(request.headers["Authorization"])
    for private in (b"Anna", b"inbox", anna.id.encode(), denys.id.encode()):
        assert private not in request.content
    # Where Denys's phone is reached is nobody's business either.
    assert b"fcm.googleapis.com" not in world.dump()


async def test_an_entry_wakes_the_others_in_the_event(friends, service):
    anna, denys = friends
    phones = {phone: Android(name) for phone, name in ((anna, "anna"), (denys, "denys"))}
    for phone, android in phones.items():
        await android.register(phone)
    event = await anna.create_event({"type": "event", "name": "New Year", "currency": "PLN"})
    await anna.invite_to_event(event, denys.id, "New Year")
    await service.everything_sent()
    # Not for the event, which Denys hasn't joined yet, but for the invitation.
    assert phones[denys].open(service) == [{"look": "inbox"}]
    await denys.join_event((await denys.receive())[0])
    await anna.add_entry(event, purchase("anna", 100))
    await service.everything_sent()
    assert phones[denys].open(service)[1:] == [{"look": "events"}]
    assert service.taken[-1].headers["Urgency"] == "normal"
    assert phones[anna].open(service) == []


async def test_the_approval_wakes_a_phone_that_waits(world, service):
    phone, android = world.phone(), Android("anna")
    await phone.connect("Anna")
    await android.register(phone)
    await accounts.approve(world.ctx, phone.id)
    await service.everything_sent()
    assert android.open(service) == [{"look": "inbox"}]


async def test_a_push_service_that_is_away_is_asked_again(world, service, caplog):
    anna, android = await world.user("Anna"), Android("anna")
    await android.register(anna)
    service.answers = [httpx.ConnectError("no network"), httpx.Response(503), httpx.Response(429, headers={"Retry-After": "0"})]
    world.ctx.tell(NewItem(anna.id))
    await service.everything_sent()
    assert android.open(service) == [{"look": "inbox"}]
    # After six tries it gives up: the phone looks by itself now and then.
    service.answers = [httpx.Response(503) for _ in range(7)]
    world.ctx.tell(NewItem(anna.id))
    await service.everything_sent()
    assert len(service.answers) == 1
    assert "A push service doesn't answer: 503" in caplog.text
    assert (await anna.me())["push"]


async def test_an_address_that_is_gone_is_forgotten(world, service, caplog):
    anna = await world.user("Anna")
    await Android("old").register(anna)
    service.answers = [httpx.Response(410)]
    world.ctx.tell(NewItem(anna.id))
    await service.everything_sent()
    assert not (await anna.me())["push"]
    # What the push service refuses for another reason is something for the admin to see.
    await Android("new").register(anna)
    service.answers = [httpx.Response(403)]
    world.ctx.tell(NewItem(anna.id))
    await service.everything_sent()
    assert (await anna.me())["push"]
    assert "A push service refused a push: 403" in caplog.text
    assert GOOGLE not in caplog.text
    assert service.taken == []


async def test_nobody_is_woken_who_does_not_want_it(world, service):
    anna = await world.user("Anna")
    await Android("anna").register(anna)
    await anna.call("DELETE", "/v1/me/push")
    world.ctx.tell(NewItem(anna.id))
    # A blocked one neither, and one whose push service is off the list by now.
    blocked, other = await world.user("Denys"), await world.user("Vadym")
    for phone in (blocked, other):
        await Android("one").register(phone)
    await accounts.set_blocked(world.ctx, blocked.id, blocked=True)
    world.ctx.settings.push_hosts = ["push.example.com"]
    for phone in (blocked, other):
        world.ctx.tell(NewItem(phone.id))
    await service.everything_sent()
    assert service.taken == []


async def test_after_a_restore_the_old_phone_is_not_woken(world):
    anna = await world.user("Anna")
    await Android("old").register(anna)
    await anna.take_over()
    assert not (await anna.me())["push"]


@pytest.mark.parametrize(
    "endpoint",
    [
        "http://fcm.googleapis.com/x",
        "https://localhost/x",
        "https://192.168.1.1/x",
        "https://fcm.googleapis.com:8443/x",
        "https://fcm.googleapis.com@evil.example.com/x",
        "https://user@fcm.googleapis.com/x",
        "https://fcm.googleapis.com.evil.example.com/x",
        "https://[broken/x",
        "file:///etc/passwd",
        "",
    ],
)
async def test_the_server_calls_only_push_services(world, endpoint):
    assert not is_allowed(endpoint, world.ctx.settings.push_hosts)
    anna, android = await world.user("Anna"), Android("anna")
    await refused(anna.wake_at(endpoint, android.p256dh, android.auth), "push_host")
    async with world.ctx.db.read() as db:
        assert await db.scalar(select(User.push)) is None


async def test_a_broken_push_key_is_refused(world):
    anna, android = await world.user("Anna"), Android("anna")
    await refused(anna.wake_at(android.endpoint, b"\x04" + bytes(64), android.auth), "invalid")


def test_the_servers_push_key_stays_the_same():
    """Phones have given it to their push service."""
    first, again = (WebPush(b"k" * 32, "https://finora.example.com").public_key for _ in range(2))
    assert first == again
    assert len(crypto.from_text(first)) == 65
    assert first != WebPush(b"x" * 32, "https://finora.example.com").public_key
