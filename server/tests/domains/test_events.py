import pytest

from finora_server.contract.event import ENTRY
from finora_server.domains.events.shared_event import SharedEvent
from finora_server.domains.maintenance import housekeeping
from helpers import DAY, purchase, refused

NEW_YEAR = [
    {"type": "event", "name": "New Year", "currency": "PLN"},
    {"type": "person", "id": "anna", "name": "Anna"},
    {"type": "person", "id": "denys", "name": "Denys"},
    {"type": "person", "id": "vadym", "name": "Vadym"},
]


async def test_friends_fill_an_event_together(world, friends):
    anna, denys = friends
    event = await anna.create_event(*NEW_YEAR, purchase("anna", 30000, "Auchan"))
    await refused(denys.call("GET", f"/v1/events/{event}/entries"), "not_found")
    await anna.invite_to_event(event, denys.id, "New Year")
    (item,) = await denys.inbox()
    assert item["kind"] == "event"
    await refused(denys.call("GET", f"/v1/events/{event}/entries"), "not_found")
    assert await denys.join_event(denys.read(item)) == event
    parts = [{"minor": 6000, "what": "wine", "people": {"denys": 1}}, {"people": {"anna": 1, "denys": 1, "vadym": 1}}]
    await denys.add_entry(event, purchase("denys", 12000, "Pizza", parts=parts))
    seen = await anna.open_event(event)
    assert seen.balances() == {"PLN": {"anna": 18000, "denys": -6000, "vadym": -12000}}
    assert seen == await denys.open_event(event)
    assert await anna.look_at_events() == await denys.look_at_events() == {event: 6}
    assert b"Pizza" not in world.dump()


async def test_an_event_goes_when_nobody_has_added_anything_for_half_a_year(world, friends):
    anna, denys = friends
    old, used, empty = await anna.create_event(*NEW_YEAR), await denys.create_event(*NEW_YEAR), await anna.create_event()
    world.time += 179 * DAY
    await denys.add_entry(used, purchase("denys", 100))
    await housekeeping(world.ctx)
    assert set(await anna.look_at_events()) == {old, empty}
    world.time += 2 * DAY
    await housekeeping(world.ctx)
    assert await anna.look_at_events() == {}
    assert await denys.look_at_events() == {used: 5}
    assert old.encode() not in world.dump(settled=True)


async def test_an_entry_sent_twice_is_there_once(friends):
    anna, _ = friends
    event = await anna.create_event(*NEW_YEAR)
    numbers = [await anna.add_entry(event, purchase("anna", 100), "entry-one") for _ in range(2)]
    assert numbers == [5, 5]
    rows = await anna.call("GET", f"/v1/events/{event}/entries", params={"after": 4})
    assert [r["seq"] for r in rows] == [5]


async def test_only_the_owner_decides_who_is_in(world, friends):
    anna, denys = friends
    event = await anna.create_event(*NEW_YEAR)
    await anna.invite_to_event(event, denys.id, "New Year")
    await denys.join_event(denys.read((await denys.inbox())[0]))
    vadym = await world.user("Vadym")
    vadym.events = anna.events
    await refused(vadym.call("POST", f"/v1/events/{event}/join"), "not_found")
    await refused(vadym.add_entry(event, purchase("vadym", 1)), "not_found")
    await refused(denys.call("DELETE", f"/v1/events/{event}"), "not_yours")
    await refused(denys.call("DELETE", f"/v1/events/{event}/members/{anna.id}"), "not_yours")
    await refused(anna.call("DELETE", f"/v1/events/{event}/members/{anna.id}"), "owner_stays")
    # Only friends are invited.
    anna.friends[vadym.id] = b"\x09" + bytes(31)
    await refused(anna.invite_to_event(event, vadym.id, "New Year"), "not_found")
    await anna.call("DELETE", f"/v1/events/{event}/members/{denys.id}")
    await refused(denys.open_event(event), "not_found")
    await anna.call("DELETE", f"/v1/events/{event}")
    assert await anna.call("GET", "/v1/events") == []


async def test_guests_need_the_bot(friends):
    anna, _ = friends
    event = await anna.create_event(*NEW_YEAR)
    await refused(anna.invite_guest(event), "telegram_off")


async def test_an_entry_has_a_limit(friends):
    anna, _ = friends
    event = await anna.create_event(*NEW_YEAR)
    await refused(anna.add_entry(event, purchase("anna", 1, "x" * 20000)), "too_large")


def fold(*entries):
    return SharedEvent.of((author, ENTRY.validate_python(entry)) for author, entry in entries)


def test_the_last_word_counts():
    people = [("u", e) for e in NEW_YEAR]
    event = fold(
        *people,
        ("u", purchase("anna", 100, id="first")),
        ("guest:vadym", purchase("anna", 300, id="first")),
        ("u", purchase("anna", 500, id="second")),
        ("u", purchase("anna", 500, id="second", removed=True)),
        ("u", NEW_YEAR[0] | {"settled": True}),
    )
    assert event.balances() == {"PLN": {"anna": 200, "denys": -100, "vadym": -100}}
    assert event.authors["first"] == "u"
    assert event.about.settled


def test_who_paid_and_who_had_what():
    taxi = purchase("vadym", 900, "Taxi", "EUR", parts=[{"people": {"anna": 1, "denys": 2}}])
    back = {"type": "paid", "id": "back", "payer": "denys", "receiver": "anna", "currency": "PLN", "minor": 60, "at": 1}
    event = fold(*(("u", entry) for entry in (*NEW_YEAR, purchase("anna", 300, "Pizza"), taxi, back)))
    assert event.spent() == {"PLN": 300, "EUR": 900}
    sums = {
        currency: {person: (s.paid, s.had, s.gave, s.got) for person, s in people.items()}
        for currency, people in event.sums().items()
    }
    assert sums == {
        "PLN": {"anna": (300, 100, 0, 60), "denys": (0, 100, 60, 0), "vadym": (0, 100, 0, 0)},
        "EUR": {"anna": (0, 300, 0, 0), "denys": (0, 600, 0, 0), "vadym": (900, 0, 0, 0)},
    }


def test_money_that_was_paid_back_settles_it():
    people = [("u", e) for e in NEW_YEAR]
    paid = {"type": "paid", "id": "back", "payer": "denys", "receiver": "anna", "minor": 100, "currency": "PLN", "at": 1}
    event = fold(*people, ("u", purchase("anna", 300)), ("u", purchase("vadym", 30, currency="EUR")), ("u", paid))
    assert event.to_be_even() == {"PLN": [("vadym", "anna", 100)], "EUR": [("anna", "vadym", 10), ("denys", "vadym", 10)]}


@pytest.mark.parametrize(
    "parts",
    [
        [{"minor": 999, "people": {"anna": 1}}],
        [{"people": {}}],
        [{"people": {"anna": -1}}],
        [{"people": {"anna": 1}}, {"people": {"denys": 1}}],
    ],
)
def test_parts_that_do_not_add_up_count_as_equal(parts):
    event = fold(*[("u", e) for e in NEW_YEAR], ("u", purchase("anna", 300, parts=parts)))
    assert event.balances() == {"PLN": {"anna": 200, "denys": -100, "vadym": -100}}
