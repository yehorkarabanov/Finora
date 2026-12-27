import asyncio
import contextlib

import pytest
from pydantic import SecretStr

from fake_telegram import FakeTelegram
from finora_server.telegram.bot import Bot
from finora_server.telegram.client import Telegram
from finora_server.telegram.texts import RUSSIAN, say
from test_accounts import refused
from test_events import purchase

VADYM, OLENA = 501, 502
TOKEN = "123:secret"


@pytest.fixture
async def bot(world):
    fake = FakeTelegram()
    world.server.settings.telegram_token = SecretStr(TOKEN)
    world.server.telegram_name = fake.username
    telegram = Telegram(TOKEN, "https://api.telegram.org", fake.as_transport())
    running = Bot(world.server, telegram)
    news = asyncio.create_task(running._tell_news())

    async def writes(person, text, language="en"):
        await running.handle(fake.writes(person, text, language))
        return fake.last(person)

    async def presses(person, label, language="en"):
        await running.handle(fake.presses(person, label, language))
        return fake.last(person)

    fake.write, fake.press, fake.bot = writes, presses, running
    yield fake
    news.cancel()
    with contextlib.suppress(asyncio.CancelledError):
        await news
    await telegram.close()


@pytest.fixture
async def party(world, bot):
    anna = await world.user("anna")
    anna.event = await anna.create_event(
        {"type": "event", "name": "New Year", "currency": "PLN", "currencies": {"PLN": 2, "EUR": 2}},
        {"type": "person", "id": "anna", "name": "Anna", "user": anna.id},
        {"type": "person", "id": "vadym", "name": "Vadym"},
        purchase("anna", 30000, "Auchan"),
    )
    return anna


def code_of(link):
    return "/start " + link.partition("?start=")[2]


async def test_an_invitation_adds_a_person_for_good(party, bot):
    link = await party.invite_guest(party.event)
    assert link.startswith("https://t.me/finora_demo_bot?start=")
    assert await bot.write(VADYM, code_of(link)) == "You are invited to “New Year”. Who are you?"
    assert bot.buttons(VADYM) == ["Vadym", "Somebody else"], "Anna has the app"
    assert "Welcome, Vadym!" in await bot.press(VADYM, "Vadym")
    # The same link is for the whole chat; Vadym is taken now.
    await bot.write(OLENA, code_of(link))
    assert bot.buttons(OLENA) == ["Somebody else"]
    assert "What is your name?" in await bot.press(OLENA, "Somebody else")
    assert "has this name already" in await bot.write(OLENA, " anna ")
    assert "Welcome, Olena!" in await bot.write(OLENA, "Olena")
    assert [p.name for p in (await party.open_event(party.event)).present] == ["Anna", "Vadym", "Olena"]
    assert len(await party.call("GET", f"/v1/events/{party.event}/guests")) == 2
    assert "You are in “New Year” already, as Olena." in await bot.write(OLENA, code_of(link))


async def test_a_guest_adds_a_purchase_and_the_others_hear_of_it(party, bot):
    link = await party.invite_guest(party.event)
    for person, name in ((VADYM, "Vadym"), (OLENA, "Somebody else")):
        await bot.write(person, code_of(link))
        await bot.press(person, name)
    await bot.write(OLENA, "Olena")
    await bot.press(VADYM, "Add a purchase")
    assert "I don't understand" in await bot.write(VADYM, "pizza")
    assert "120.00 PLN · pizza, large" in await bot.write(VADYM, "120 pizza, large")
    assert bot.buttons(VADYM) == ["☑ Anna", "☑ Vadym", "☑ Olena", "Save", "Cancel"]
    await bot.press(VADYM, "Anna")
    assert bot.buttons(VADYM)[0] == "☐ Anna"
    assert "Saved: 120.00 PLN · pizza, large" in await bot.press(VADYM, "Save")
    await asyncio.sleep(0)
    await asyncio.sleep(0.05)
    assert bot.last(OLENA) == "“New Year”\nVadym paid 120.00 PLN · pizza, large"
    assert "Saved" in bot.last(VADYM)
    event = await party.open_event(party.event)
    # Auchan was 300 for the two who were there, but nobody named them, so Olena shares it as well.
    assert event.balances() == {"PLN": {"anna": 20000, "vadym": -4000, event.present[2].id: -16000}}
    await party.add_entry(party.event, purchase("anna", 5000, "Taxi"))
    await asyncio.sleep(0.05)
    assert bot.last(VADYM) == bot.last(OLENA) == "“New Year”\nAnna paid 50.00 PLN · Taxi"


async def test_looking_at_an_event(party, bot):
    await bot.write(VADYM, code_of(await party.invite_guest(party.event)))
    await bot.press(VADYM, "Vadym")
    assert await bot.press(VADYM, "My balance") == "You paid 0.00 PLN and had 150.00 PLN.\nYou give 150.00 PLN to Anna"
    await bot.press(VADYM, "Menu")
    summary = await bot.press(VADYM, "Summary")
    assert "Spent together: 300.00 PLN" in summary
    assert "Vadym → Anna: 150.00 PLN" in summary
    await bot.press(VADYM, "Menu")
    assert "Anna paid 300.00 PLN · Auchan" in await bot.press(VADYM, "History")
    assert "Delete my last ones" not in bot.buttons(VADYM), "Auchan is Anna's"
    await bot.press(VADYM, "Menu")
    await bot.press(VADYM, "I paid somebody back")
    await bot.press(VADYM, "Anna")
    assert "Saved: you gave Anna 150.00 PLN" in await bot.write(VADYM, "150")
    assert "You are even with everybody." in await bot.press(VADYM, "My balance")
    # Settled in the app: nothing can be added, everything can be read.
    await party.add_entry(party.event, {"type": "event", "name": "New Year", "settled": True, "currency": "PLN"})
    assert "is settled" in await bot.press(VADYM, "Menu")
    assert bot.buttons(VADYM) == ["My balance", "Summary", "History", "Other events"]
    assert "Vadym gave Anna 150.00 PLN" in await bot.press(VADYM, "History")
    await bot.write(VADYM, "50 beer")
    assert len((await party.open_event(party.event)).purchases) == 1


async def test_two_events_and_a_choice_between_them(party, bot):
    second = await party.create_event(
        {"type": "event", "name": "Skiing", "currency": "EUR", "currencies": {"EUR": 2}},
        {"type": "person", "id": "vadym", "name": "Vadym"},
    )
    for event in (party.event, second):
        await bot.write(VADYM, code_of(await party.invite_guest(event, "vadym")))
        await bot.press(VADYM, "Vadym")
    await bot.write(VADYM, "12,50 € ski pass")
    await bot.press(VADYM, "Save")
    await bot.press(VADYM, "Other events")
    assert bot.buttons(VADYM) == ["Skiing", "New Year"]
    assert await bot.press(VADYM, "New Year") == "“New Year”"
    assert "Auchan" in await bot.press(VADYM, "History")
    assert (await party.open_event(second)).balances() == {"EUR": {"vadym": 0}}
    await bot.press(VADYM, "Menu")
    await bot.press(VADYM, "Other events")
    await bot.press(VADYM, "Skiing")
    assert "There are: EUR" in await bot.write(VADYM, "5 PLN beer")


async def test_a_guest_takes_back_only_their_own(party, bot):
    await bot.write(VADYM, code_of(await party.invite_guest(party.event)))
    await bot.press(VADYM, "Vadym")
    await bot.write(VADYM, "80 wine")
    await bot.press(VADYM, "Save")
    await bot.press(VADYM, "History")
    await bot.press(VADYM, "Delete my last ones")
    assert bot.buttons(VADYM) == ["Vadym paid 80.00 PLN · wine", "Menu"]
    await bot.bot.handle(bot.sends_data(VADYM, "drop:Auchan-30000"))
    await bot.press(VADYM, "History")
    await bot.press(VADYM, "Delete my last ones")
    assert "Deleted: Vadym paid 80.00 PLN · wine" in await bot.press(VADYM, "wine")
    event = await party.open_event(party.event)
    assert [p.removed for p in event.purchases.values()] == [False, True]


async def test_an_invitation_for_one_person_works_once(world, party, bot):
    link = await party.invite_guest(party.event, "vadym")
    await bot.write(VADYM, code_of(link))
    assert bot.buttons(VADYM) == ["Vadym"]
    await bot.write(OLENA, code_of(link))
    await bot.press(VADYM, "Vadym")
    # Olena had the question open.
    await bot.press(OLENA, "Vadym")
    assert "Hello!" in bot.last(OLENA)
    assert "doesn't work any more" in await bot.write(OLENA, code_of(link))
    assert "doesn't work any more" in await bot.write(OLENA, "/start nonsense")
    late = await party.invite_guest(party.event)
    world.time += 31 * 86400
    assert "doesn't work any more" in await bot.write(OLENA, code_of(late))


async def test_a_removed_guest_sees_nothing(party, bot):
    await bot.write(VADYM, code_of(await party.invite_guest(party.event)))
    await bot.press(VADYM, "Vadym")
    await party.call("DELETE", f"/v1/events/{party.event}/guests/vadym")
    for data in ("summary", "history", "balance", "buy", f"event:{party.event}", "drop:Auchan-30000", "save", "left"):
        await bot.bot.handle(bot.sends_data(VADYM, data))
        assert "Hello!" in bot.last(VADYM), data
    await bot.write(VADYM, code_of(await party.invite_guest(party.event)))
    await bot.press(VADYM, "Vadym")
    await party.call("DELETE", f"/v1/events/{party.event}/guests")
    assert "Hello!" in await bot.write(VADYM, "/menu")
    assert "Hello!" in await bot.write(OLENA, "/start")


async def test_leaving(party, bot):
    await bot.write(VADYM, code_of(await party.invite_guest(party.event)))
    await bot.press(VADYM, "Vadym")
    await bot.press(VADYM, "History")
    assert "Leave?" in await bot.press(VADYM, "Leave the event")
    await bot.press(VADYM, "Yes, leave")
    assert "Hello!" in bot.last(VADYM)
    assert await party.call("GET", f"/v1/events/{party.event}/guests") == []


async def test_it_speaks_russian(party, bot):
    assert await bot.write(VADYM, code_of(await party.invite_guest(party.event)), "ru") == "Вас пригласили в «New Year». Кто вы?"
    assert "Добро пожаловать, Vadym!" in await bot.press(VADYM, "Vadym", "ru")
    assert "Добавить покупку" in bot.buttons(VADYM)


def test_every_text_is_translated_with_the_same_places():
    import inspect
    import re

    from finora_server.telegram import bot as module

    source = inspect.getsource(module)
    for english, russian in RUSSIAN.items():
        assert english.replace("\n", "\\n") in source, english
        assert set(re.findall(r"{\w+}", english)) == set(re.findall(r"{\w+}", russian))
    used = re.findall(r'say\(\s*"((?:[^"\\]|\\.)+)"', source)
    assert len(used) > 30
    assert {t.replace("\\n", "\n") for t in used} <= RUSSIAN.keys()
    assert say("ru", "Menu") == "Меню"
    assert say("de", "Menu") == "Menu"


async def test_what_is_kept_is_encrypted_and_the_token_stays_secret(world, party, bot, caplog):
    caplog.set_level("DEBUG")
    await bot.write(VADYM, code_of(await party.invite_guest(party.event)))
    await bot.press(VADYM, "Vadym")
    await bot.write(VADYM, "80 Barolo")
    dump = world.server.db.snapshot()
    for secret in (b"Barolo", b"Auchan", b"New Year", party.events[party.event]):
        assert secret not in dump
    bot.broken = True
    listening = asyncio.create_task(bot.bot._listen())
    await asyncio.sleep(0.05)
    listening.cancel()
    assert "Telegram: getUpdates: ConnectError" in caplog.text
    server_side = "\n".join(r.getMessage() for r in caplog.records if r.name.startswith("finora"))
    for secret in (TOKEN, "Barolo", str(VADYM)):
        assert secret not in server_side


async def test_groups_floods_and_nonsense(party, bot):
    before = len(bot.log)
    await bot.bot.handle(bot.writes(VADYM, "/start x", chat="group"))
    assert len(bot.log) == before + 1
    for update in ({"update_id": 1}, {"update_id": 2, "message": {}}, {"update_id": 3, "callback_query": {"id": "1"}}):
        await bot.bot.handle(update)
    for data in ("", "nothing", "who:x", "to:x", "am:x", "am:vadym", "new", "save"):
        await bot.bot.handle(bot.sends_data(OLENA, data))
        assert "Hello!" in bot.last(OLENA)
    for _ in range(45):
        await bot.write(OLENA, "hi")
    assert bot.last(OLENA) == "Too fast. Wait a minute."


async def test_guest_invites_need_a_bot_that_answers(world, party, bot):
    world.server.telegram_name = None
    await refused(party.invite_guest(party.event), "telegram_away")
