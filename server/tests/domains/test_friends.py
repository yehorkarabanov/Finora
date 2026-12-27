import re

import pytest

from finora_server.contract.message import Debt
from finora_server.domains.accounts.models import User
from finora_server.domains.inbox import service as inbox
from finora_server.infrastructure import crypto
from helpers import DAY, refused

TAXI = {
    "type": "debt",
    "debt": "taxi-1",
    "version": 1,
    "owed_by": "receiver",
    "minor": 5000,
    "currency": "PLN",
    "at": 1,
    "note": "Taxi",
}


async def test_a_debt_is_proposed_corrected_and_accepted(friends):
    anna, denys = friends
    Debt.model_validate(TAXI)
    await anna.write(denys.id, TAXI, "message-1")
    (item,) = await denys.inbox()
    assert (item["kind"], item["from_name"], item["from_user"]) == ("message", "Anna", anna.id)
    assert denys.read(item) == TAXI
    correction = TAXI | {"version": 2, "owed_by": "sender", "minor": 4000}
    await denys.write(anna.id, correction)
    await denys.close(item["seq"], "declined")
    (item,) = await anna.inbox()
    assert anna.read(item)["minor"] == 4000
    await anna.write(denys.id, {"type": "answer", "debt": "taxi-1", "version": 2, "result": "accepted"})
    assert denys.read((await denys.inbox())[0])["result"] == "accepted"


async def test_a_message_sent_twice_arrives_once(friends):
    anna, denys = friends
    for _ in range(2):
        await anna.write(denys.id, TAXI, "message-1")
    assert len(await denys.inbox()) == 1


async def test_the_server_can_neither_read_nor_forge(world, friends):
    anna, denys = friends
    await anna.write(denys.id, TAXI)
    assert b"Taxi" not in await world.dump()
    # Somebody with the machine passes a message off as another one's, or changes who it is from.
    (item,) = await denys.inbox()
    for change in ({"from_user": denys.id}, {"id": "another"}):
        with pytest.raises((crypto.UnsealableError, KeyError)):
            denys.read(item | change)
    # Or gives an own key instead of the friend's.
    async with world.ctx.db.tx() as db:
        (await db.get(User, anna.id)).identity_key = b"x" * 32
    vadym = await world.user("vadym")
    with pytest.raises(ValueError, match="another key"):
        await vadym.accept_friend(await anna.invite_friend())
    assert await vadym.call("GET", "/v1/friends") == []


async def test_an_invitation_works_once_and_not_forever(world, friends):
    anna, denys = friends
    link = await anna.invite_friend()
    vadym, max_ = await world.user("vadym"), await world.user("max")
    await refused(anna.accept_friend(link), "own_invite")
    await vadym.accept_friend(link)
    await refused(max_.accept_friend(link), "invite_gone")
    late = await anna.invite_friend()
    world.time += 8 * DAY
    await refused(max_.accept_friend(late), "invite_gone")
    assert {f["name"] for f in await anna.call("GET", "/v1/friends")} == {"Denys", "Vadym"}
    for _ in range(20):
        await anna.invite_friend()
    await refused(anna.invite_friend(), "too_many_invites")
    assert {f["name"] for f in await denys.call("GET", "/v1/friends")} == {"Anna"}


async def test_strangers_and_former_friends_cannot_write(world, friends):
    anna, denys = friends
    vadym = await world.user("vadym")
    vadym.friends[anna.id] = b"\x09" + bytes(31)
    await refused(vadym.write(anna.id, TAXI), "not_found")
    await denys.write(anna.id, TAXI)
    await anna.call("DELETE", f"/v1/friends/{denys.id}")
    assert await anna.inbox() == []
    await refused(denys.write(anna.id, TAXI), "not_found")
    assert await denys.call("GET", "/v1/friends") == []


async def test_a_full_inbox_refuses_politely(friends, monkeypatch):
    monkeypatch.setattr(inbox, "MOST_WAITING", 2)
    anna, denys = friends
    for _ in range(2):
        await anna.write(denys.id, TAXI)
    await refused(anna.write(denys.id, TAXI), "inbox_full")


async def test_the_page_behind_an_invitation_tells_nothing(world, friends):
    anna, _ = friends
    link = await anna.invite_friend()
    client = world.client()
    real, wrong = await client.get(link.partition("#")[0]), await client.get("/i/nonsense")
    assert real.status_code == wrong.status_code == 200
    different = re.compile(r'nonce="[\w-]+"')
    assert different.sub("", real.text) == different.sub("", wrong.text)
    assert "script" not in real.text


async def test_nobody_can_make_a_link_they_were_given_their_own(friends):
    anna, denys = friends
    code = (await anna.invite_friend()).partition("#")[0].rsplit("/", 1)[-1]
    await refused(denys.call("POST", "/v1/friends/invites", json={"code": code}), "id_taken")
    await anna.call("POST", "/v1/friends/invites", json={"code": code})
