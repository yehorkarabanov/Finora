import pytest

from finora_server.domains.accounts import service as accounts
from finora_server.infrastructure import crypto
from helpers import DAY, HOUR, refused


async def test_a_phone_waits_for_the_admin(world):
    phone = world.phone()
    await phone.connect("Anna")
    assert (await phone.me())["state"] == "waiting"
    for call in (phone.inbox(), phone.invite_friend(), phone.new_ai_key(), phone.create_event()):
        await refused(call, "waiting")
    assert await accounts.approve(world.ctx, phone.id)
    assert await phone.inbox() == []
    me = await phone.me()
    assert (me["name"], me["state"], me["code"], me["push"]) == ("Anna", "active", phone.code, False)
    assert me["code"] == accounts.code_of(phone.id)
    # Only somebody who waits can be approved.
    assert not await accounts.approve(world.ctx, phone.id)
    assert not await accounts.approve(world.ctx, "nobody")


async def test_a_lost_answer_does_not_make_a_second_person(world):
    phone = world.phone()
    await phone.connect("Anna")
    first = phone.id
    await phone.connect("Anna")
    assert phone.id == first
    # Also later, when nobody new is taken any more.
    world.ctx.settings.registration = False
    await phone.connect("Anna")
    assert phone.id == first


async def test_a_restored_phone_takes_over(world, friends):
    anna, denys = friends
    old, found_in_backup = anna, world.phone()
    vars(found_in_backup).update({name: value for name, value in vars(anna).items() if name != "http"})
    await found_in_backup.take_over()
    await refused(old.me(), "signed_out")
    assert (await found_in_backup.me())["id"] == old.id
    # Friends notice nothing.
    await denys.write(anna.id, {"type": "withdrawn", "debt": "taxi-1"})
    assert await found_in_backup.receive() == [{"type": "withdrawn", "debt": "taxi-1"}]
    # The answer was lost, and the phone asks again.
    body = {"token": crypto.to_text(found_in_backup.token)}
    await found_in_backup.call("PUT", "/v1/me/token", json=body)
    # Nobody gets the token of another one.
    await refused(denys.call("PUT", "/v1/me/token", json=body), "id_taken")


async def test_the_records_have_no_names_tokens_or_keys(world):
    phone = await world.user("Anna Kowalska")
    await phone.call("PATCH", "/v1/me", json={"name": "Anna Nowak"})
    assert (await phone.me())["name"] == "Anna Nowak"
    dump = world.dump()
    assert phone.id.encode() in dump
    for secret in (b"Kowalska", b"Nowak", phone.token, crypto.to_text(phone.token).encode(), phone.identity):
        assert secret not in dump


async def test_a_blocked_phone_can_do_nothing(world):
    phone = await world.user("Anna")
    assert await accounts.set_blocked(world.ctx, phone.id, blocked=True)
    await refused(phone.me(), "blocked")
    await refused(phone.take_over(), "blocked")
    await refused(phone.leave(), "blocked")
    assert await accounts.set_blocked(world.ctx, phone.id, blocked=False)
    await phone.me()


async def test_new_people_are_limited(world):
    settings = world.ctx.settings
    settings.max_waiting = 2
    for name in ("Anna", "Denys"):
        await world.phone().connect(name)
    await refused(world.phone().connect("Vadym"), "too_many_waiting")
    # Whom nobody lets in for two weeks is forgotten.
    world.time += 15 * DAY
    await world.phone().connect("Vadym")
    settings.registrations_per_day = 2
    for expected in (None, None, "too_many"):
        call = world.phone("6.6.6.6").connect("Somebody")
        settings.max_waiting += 1
        await (refused(call, expected) if expected else call)
    settings.registration = False
    await refused(world.phone().connect("Max"), "registration_closed")


async def test_one_phone_cannot_keep_the_server_busy(world):
    phone = await world.user("Anna")
    world.ctx.settings.app_per_minute = 5
    for _ in range(5):
        await phone.me()
    await refused(phone.me(), "too_many")
    world.time += HOUR
    await phone.me()


@pytest.mark.parametrize(
    "change",
    [
        {"name": " \u202e "},
        {"name": "x" * 1000},
        {"token": "short"},
        {"token": "A" * 42 + "="},
        {"identity_key": None},
        {"extra": 1},
    ],
)
async def test_a_broken_request_is_refused_without_repeating_it(world, change):
    sent = {"name": "Anna", "identity_key": "B" * 42 + "A", "token": "C" * 42 + "A"}
    answer = await world.client().post("/v1/people", json=sent | change)
    assert answer.status_code == 422
    assert answer.json()["error"]["code"] == "invalid"
    assert sent["token"] not in answer.text
    assert (await world.client().post("/v1/people", json=sent)).status_code == 201


async def test_leaving_takes_everything_along(world, friends):
    anna, denys = friends
    await anna.write(denys.id, {"type": "withdrawn", "debt": "taxi-1"})
    await anna.new_ai_key()
    await anna.publish({})
    event = await anna.create_event({"type": "event", "name": "New Year", "currency": "PLN"})
    await anna.leave()
    await refused(anna.me(), "signed_out")
    assert await denys.call("GET", "/v1/friends") == []
    assert await denys.inbox() == []
    dump = world.dump(settled=True)
    for gone in (anna.id, anna.ai_key_id, event):
        assert gone.encode() not in dump
