import asyncio

import pytest

from finora_server.domains.accounts import service as accounts
from finora_server.infrastructure import crypto
from helpers import DAY, HOUR, MINUTE, refused


async def test_an_account_waits_for_the_admin(world):
    phone = world.phone()
    await phone.register("anna", "correct horse battery", "Anna")
    assert (await phone.me())["state"] == "waiting"
    await refused(phone.inbox(), "waiting")
    await accounts.approve(world.ctx, (await phone.me())["id"])
    assert await phone.inbox() == []


async def test_a_new_phone_gets_the_keys_with_the_password_or_the_recovery_code(world):
    old = await world.user("anna")
    new = world.phone("Pixel 10")
    await new.sign_in("Anna ", "password of anna")
    assert new.keys == old.keys
    third = world.phone("Pixel 11")
    await third.recover("anna", old.code.lower(), "another password")
    assert third.keys.backup == old.keys.backup
    await refused(world.phone().sign_in("anna", "password of anna"), "wrong_login")
    await world.phone().sign_in("anna", "another password")


async def test_a_new_password_signs_the_other_devices_out(world):
    old = await world.user("anna")
    new = world.phone()
    await new.sign_in("anna", "password of anna")
    await new.change_password("a much better one")
    await refused(old.me(), "signed_out")
    assert (await new.me())["login"] == "anna"


async def test_the_server_never_sees_the_password_or_a_key(world):
    phone = await world.user("anna")
    dump = await world.dump()
    keys = phone.keys
    for secret in (b"password of anna", keys.account, keys.sync, keys.backup, keys.identity, phone.token.encode()):
        assert secret not in dump


async def test_an_unknown_login_and_a_wrong_password_look_the_same(world):
    await world.user("anna")
    client = world.client()
    answers = []
    for login in ("anna", "nobody"):
        start = await client.post("/v1/sign-in/start", json={"login": login})
        again = await client.post("/v1/sign-in/start", json={"login": login})
        assert start.json() == again.json()
        body = {"login": login, "secret": "A" * 43, "device_name": "x"}
        answer = await client.post("/v1/sign-in", json=body)
        answers.append((start.status_code, sorted(start.json()), len(start.json()["salt"]), answer.status_code, answer.json()))
    assert answers[0] == answers[1]


async def test_guessing_ends_after_five_tries_but_never_locks_the_owner_out(world):
    await world.user("anna")
    thief = world.phone(address="6.6.6.6")
    for _ in range(5):
        await refused(thief.sign_in("anna", "a guess"), "wrong_login")
    await refused(thief.sign_in("anna", "password of anna"), "too_many")
    await world.phone(address="10.0.0.1").sign_in("anna", "password of anna")
    world.time += 20 * MINUTE
    await refused(thief.sign_in("anna", "another guess"), "wrong_login")


async def test_many_guesses_at_the_same_moment_are_all_counted(world):
    await world.user("anna")
    body = {"login": "anna", "secret": "A" * 43, "device_name": "x"}
    async with world.client("6.6.6.6") as http:
        answers = await asyncio.gather(*(http.post("/v1/sign-in", json=body) for _ in range(30)))
    assert sorted(a.status_code for a in answers) == [401] * 5 + [429] * 25


async def test_the_right_password_makes_the_wrong_ones_forgotten(world):
    await world.user("anna")
    for _ in range(3):
        for _ in range(4):
            await refused(world.phone().sign_in("anna", "a typo"), "wrong_login")
        await world.phone().sign_in("anna", "password of anna")


async def test_guessing_from_many_addresses_stops_every_password_but_not_the_owner(world):
    anna = await world.user("anna")
    body = {"login": "anna", "secret": "A" * 43, "device_name": "x"}
    codes = set()
    for i in range(301):
        async with world.client(f"6.6.{i // 250}.{i % 250 + 1}") as http:
            codes.add((await http.post("/v1/sign-in", json=body)).status_code)
    assert codes == {401, 429}
    # Even the right password, or the thief would know it by the answer.
    await refused(world.phone(address="7.7.7.7").sign_in("anna", "password of anna"), "too_many")
    await anna.me()
    await world.phone(address="8.8.8.8").recover("anna", anna.code, "a new long password")
    world.time += 2 * HOUR
    await world.phone(address="7.7.7.7").sign_in("anna", "a new long password")


async def test_a_blocked_account_can_do_nothing(world):
    phone = await world.user("anna")
    await accounts.set_blocked(world.ctx, phone.id, blocked=True)
    await refused(phone.me(), "blocked")
    await refused(world.phone().sign_in("anna", "password of anna"), "blocked")
    await accounts.set_blocked(world.ctx, phone.id, blocked=False)
    await phone.me()


async def test_a_lost_phone_is_signed_out_from_another(world):
    lost = await world.user("anna")
    other = world.phone("Tablet")
    await other.sign_in("anna", "password of anna")
    devices = await other.call("GET", "/v1/devices")
    assert {d["name"]: d["this_one"] for d in devices} == {"Pixel 9": False, "Tablet": True}
    await other.call("DELETE", "/v1/devices/" + next(d["id"] for d in devices if not d["this_one"]))
    await refused(lost.me(), "signed_out")


async def test_a_session_ends_without_use_and_lives_with_it(world):
    phone = await world.user("anna")
    for _ in range(5):
        world.time += 60 * DAY
        await phone.me()
    world.time += 91 * DAY
    await refused(phone.me(), "signed_out")


async def test_registration_has_limits(world):
    world.ctx.settings.max_waiting = 2
    await world.phone().register("anna", "a long password", "Anna")
    await refused(world.phone().register("anna", "a long password", "Anna"), "login_taken")
    await world.phone().register("denys", "a long password", "Denys")
    await refused(world.phone().register("vadym", "a long password", "Vadym"), "too_many_waiting")
    world.time += 15 * DAY
    await world.phone().register("vadym", "a long password", "Vadym")
    world.ctx.settings.registration = False
    await refused(world.phone().register("max", "a long password", "Max"), "registration_closed")


@pytest.mark.parametrize(
    "change",
    [
        {"login": "a"},
        {"login": "анна"},
        {"login": "a b"},
        {"name": " \u202e "},
        {"login_secret": "short"},
        {"kdf": {"salt": "A" * 22, "memory_kib": 1024, "passes": 1, "lanes": 1}},
        {"keyring": {"password": "AAAA", "recovery": "AAAA", "keys": "AAAA"}},
        {"extra": 1},
    ],
)
async def test_a_broken_registration_is_refused_without_repeating_it(world, change):
    sent = {}
    phone = world.phone()

    async def catch(*_, **more):
        sent.update(more.get("json", {}))
        return {"token": "x", "id": "x"}

    phone.call = catch
    await phone.register("anna", "a long password", "Anna")
    answer = await world.client().post("/v1/accounts", json=sent | change)
    assert answer.status_code == 422
    assert answer.json()["error"]["code"] == "invalid"
    assert sent["login_secret"] not in answer.text


async def test_deleting_asks_for_the_password_and_leaves_nothing(world):
    phone = await world.user("anna")
    await phone.publish({"transactions": []})
    await phone.back_up(b"database")
    assert await world.ctx.storage.objects("users/")
    await refused(phone.call("POST", "/v1/me/delete", json={"login_secret": "A" * 43}), "wrong_login")
    me = await phone.me()
    kdf = crypto.Kdf(crypto.from_text(me["kdf"]["salt"]), me["kdf"]["memory_kib"], me["kdf"]["passes"], me["kdf"]["lanes"])
    secret = crypto.password_keys("password of anna", kdf).login
    await phone.call("POST", "/v1/me/delete", json={"login_secret": crypto.to_text(secret)})
    assert await world.ctx.storage.objects("users/") == []
    await refused(phone.me(), "signed_out")
