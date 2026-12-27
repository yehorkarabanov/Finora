import asyncio
import contextlib
import inspect
import re

import pytest
from pydantic import SecretStr
from sqlalchemy import select

from fake_telegram import FakeTelegram
from finora_server import crypto, guests
from finora_server.records import Guest, GuestInvite
from finora_server.telegram import bot as listening
from finora_server.telegram import talk
from finora_server.telegram.bot import Bot
from finora_server.telegram.client import Telegram, Update
from finora_server.telegram.texts import TRANSLATIONS, say
from test_accounts import refused
from test_events import purchase

VADYM, OLENA = 501, 502
TOKEN = "123:secret"


class Chats(FakeTelegram):
    """Telegram with the bot at its other end. What a person does gives what the bot has answered."""

    bot: Bot

    async def write(self, person, text, language="en"):
        return await self._hand_over(person, self.writes(person, text, language))

    async def press(self, person, label, language="en"):
        return await self._hand_over(person, self.presses(person, label, language))

    async def press_pinned(self, person, number, label):
        """The button under one of the pinned messages, counted from the oldest."""
        return await self._hand_over(person, self.presses_under(self.pinned[person][number], label))

    async def send_data(self, person, data):
        return await self._hand_over(person, self.sends_data(person, data))

    async def everybody_told(self):
        """Waits until the bot has passed on what was added."""
        async with asyncio.timeout(10):
            await self.bot._news.join()

    async def _hand_over(self, person, update):
        await self.bot.handle(Update.model_validate(update))
        return self.last(person)


@pytest.fixture
async def bot(world):
    chats = Chats()
    world.server.settings.telegram_token = SecretStr(TOKEN)
    world.server.telegram_name = chats.username
    telegram = Telegram(TOKEN, "https://api.telegram.org", chats.as_transport())
    chats.bot = Bot(world.server, telegram)
    news = asyncio.create_task(chats.bot.tell_news())
    yield chats
    news.cancel()
    with contextlib.suppress(asyncio.CancelledError):
        await news
    await telegram.close()


@pytest.fixture
async def party(world, bot):  # noqa: ARG001 - guests can only be invited while there is a bot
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


def key_in(bot, person):
    """What opens the event, from the buttons under the last message."""
    return next(b["callback_data"] for said in reversed(bot.log) if said[0] == person for row in said[3] for b in row)[:23]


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
    assert [text for _, _, text, _ in bot.pinned[OLENA]] == [
        "Welcome, Olena! You are in “New Year” now. Everything you add here, the others see.",
        "You are in “New Year” already, as Olena.",
    ]
    # The link gave her new buttons, so the old ones don't open the event any more.
    assert "button is too old" in await bot.press_pinned(OLENA, 0, "Summary")
    assert "Spent together" in await bot.press_pinned(OLENA, 1, "Summary")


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
    await bot.everybody_told()
    assert bot.last(OLENA) == "“New Year”\nVadym paid 120.00 PLN · pizza, large"
    assert "Saved" in bot.last(VADYM)
    event = await party.open_event(party.event)
    # Auchan was 300 for the two who were there, but nobody named them, so Olena shares it as well.
    assert event.balances() == {"PLN": {"anna": 20000, "vadym": -4000, event.present[2].id: -16000}}
    await party.add_entry(party.event, purchase("anna", 5000, "Taxi"))
    await bot.everybody_told()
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
    assert bot.buttons(VADYM) == ["My balance", "Summary", "History"]
    assert "Vadym gave Anna 150.00 PLN" in await bot.press(VADYM, "History")
    await bot.write(VADYM, "50 beer")
    assert len((await party.open_event(party.event)).purchases) == 1


async def test_two_events_each_with_its_own_pinned_message(party, bot):
    second = await party.create_event(
        {"type": "event", "name": "Skiing", "currency": "EUR", "currencies": {"EUR": 2}},
        {"type": "person", "id": "vadym", "name": "Vadym"},
    )
    for event in (party.event, second):
        await bot.write(VADYM, code_of(await party.invite_guest(event, "vadym")))
        await bot.press(VADYM, "Vadym")
    # What is written belongs to the event that was looked at last.
    await bot.write(VADYM, "12,50 € ski pass")
    await bot.press(VADYM, "Save")
    assert "Auchan" in await bot.press_pinned(VADYM, 0, "History")
    assert "ski pass" in await bot.press_pinned(VADYM, 1, "History")
    assert (await party.open_event(second)).balances() == {"EUR": {"vadym": 0}}
    assert "There are: EUR" in await bot.write(VADYM, "5 PLN beer")
    # A purchase that was begun in one event can't be saved into the other.
    await bot.write(VADYM, "7 tea")
    save = next(b["callback_data"] for row in bot.log[-1][3] for b in row if b["text"] == "Save")
    await bot.press_pinned(VADYM, 0, "Add a purchase")
    assert await bot.send_data(VADYM, save) == "“Skiing”"
    assert len((await party.open_event(party.event)).purchases) == 1
    assert len((await party.open_event(second)).purchases) == 1


async def test_after_a_while_a_button_is_needed_first(world, party, bot):
    await bot.write(VADYM, code_of(await party.invite_guest(party.event)))
    await bot.press(VADYM, "Vadym")
    await bot.press(VADYM, "Add a purchase")
    world.time += 3600
    assert "Press a button there first" in await bot.write(VADYM, "45 pizza")
    await bot.press_pinned(VADYM, 0, "Add a purchase")
    assert "45.00 PLN · pizza" in await bot.write(VADYM, "45 pizza")
    world.time += 3600
    # Nothing is half saved.
    assert await bot.press(VADYM, "Save") == "“New Year”"
    assert len((await party.open_event(party.event)).purchases) == 1


async def test_the_records_alone_open_no_event(world, party, bot):
    """What is on the server, and what its admin has, isn't enough: the key is in the link and in the buttons."""
    link = await party.invite_guest(party.event)
    await bot.write(VADYM, code_of(link))
    await bot.press(VADYM, "Vadym")
    await bot.write(VADYM, "80 Barolo")
    await bot.press(VADYM, "Save")
    server, key = world.server, party.events[party.event]
    async with server.db.read() as db:
        (guest,), (invite,) = (await db.scalars(select(Guest))).all(), (await db.scalars(select(GuestInvite))).all()
    ticket = crypto.from_text(key_in(bot, VADYM)[1:])
    assert crypto.unseal(guests.wrap_of(ticket), guest.sealed_key, guests.key_context(party.event)) == key
    known_to_the_server = [server.settings.key, invite.code, guest.chat_mark, guests.login_of(ticket)]
    for tried in known_to_the_server:
        for sealed in (guest.sealed_key, invite.sealed_key):
            for opener in (tried, guests.wrap_of(tried)):
                with pytest.raises(crypto.UnsealableError):
                    crypto.unseal(opener, sealed, guests.key_context(party.event))
    dump = await world.dump()
    code = crypto.from_text(link.partition("?start=")[2])
    for secret in (key, ticket, code, crypto.to_text(ticket).encode(), b"Barolo", str(VADYM).encode()):
        assert secret not in dump


async def test_a_button_works_only_in_its_own_chat(party, bot):
    await bot.write(VADYM, code_of(await party.invite_guest(party.event)))
    await bot.press(VADYM, "Vadym")
    assert "Hello!" in await bot.send_data(OLENA, key_in(bot, VADYM) + "summary")


async def test_a_guest_takes_back_only_their_own(party, bot):
    await bot.write(VADYM, code_of(await party.invite_guest(party.event)))
    await bot.press(VADYM, "Vadym")
    await bot.write(VADYM, "80 wine")
    await bot.press(VADYM, "Save")
    await bot.press(VADYM, "History")
    await bot.press(VADYM, "Delete my last ones")
    assert bot.buttons(VADYM) == ["Vadym paid 80.00 PLN · wine", "Menu"]
    await bot.send_data(VADYM, key_in(bot, VADYM) + "drop:Auchan-30000")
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
    assert "doesn't work any more" in await bot.press(OLENA, "Vadym")
    assert "doesn't work any more" in await bot.write(OLENA, code_of(link))
    assert "doesn't work any more" in await bot.write(OLENA, "/start nonsense")
    # Vadym lost his messages: a new link brings him back, and nobody else in.
    again = await party.invite_guest(party.event, "vadym")
    assert "doesn't work any more" in await bot.write(OLENA, code_of(again))
    assert "You are in “New Year” already, as Vadym." in await bot.write(VADYM, code_of(again))
    late = await party.invite_guest(party.event)
    world.time += 31 * 86400
    assert "doesn't work any more" in await bot.write(OLENA, code_of(late))


async def test_a_removed_guest_sees_nothing(party, bot):
    await bot.write(VADYM, code_of(await party.invite_guest(party.event)))
    await bot.press(VADYM, "Vadym")
    await party.call("DELETE", f"/v1/events/{party.event}/guests/vadym")
    key = key_in(bot, VADYM)
    for data in ("summary", "history", "balance", "buy", "drop:Auchan-30000", "save", "left"):
        assert "Hello!" in await bot.send_data(VADYM, key + data), data
    assert "Hello!" in await bot.write(VADYM, "50 beer")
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
    assert await bot.press(VADYM, "Yes, leave") == "You have left “New Year”."
    assert "Hello!" in await bot.press_pinned(VADYM, 0, "Summary")
    assert await party.call("GET", f"/v1/events/{party.event}/guests") == []


async def test_it_speaks_russian_and_ukrainian(party, bot):
    link = code_of(await party.invite_guest(party.event))
    assert await bot.write(VADYM, link, "ru") == "Вас пригласили в «New Year». Кто вы?"
    assert "Добро пожаловать, Vadym!" in await bot.press(VADYM, "Vadym", "ru")
    assert "Добавить покупку" in bot.buttons(VADYM)
    assert await bot.write(OLENA, link, "uk") == "Вас запросили до «New Year». Хто ви?"
    assert "Як вас звати?" in await bot.press(OLENA, "Мене тут немає", "uk")
    assert "Вітаємо, Olena!" in await bot.write(OLENA, "Olena", "uk")
    # What others add comes in the language of whoever reads it.
    await party.add_entry(party.event, purchase("anna", 5000, "Taxi"))
    await bot.everybody_told()
    assert bot.last(OLENA) == "«New Year»\nAnna: 50.00 PLN · Taxi"


def test_every_text_is_translated_with_the_same_places():
    source = inspect.getsource(talk) + inspect.getsource(listening)
    used = {t.replace("\\n", "\n") for t in re.findall(r'(?<!f)"((?:[^"\\\n]|\\.)*)"', source)}
    english = TRANSLATIONS["ru"].keys()
    assert english == TRANSLATIONS["uk"].keys()
    assert english <= used, "nothing is left over"
    assert set(re.findall(r'say\((?:self\._language, |language, )?"((?:[^"\\]|\\.)+)"', source)) <= {
        t.replace("\n", "\\n") for t in english
    }
    for translations in TRANSLATIONS.values():
        for text, translated in translations.items():
            assert set(re.findall(r"{\w+}", text)) == set(re.findall(r"{\w+}", translated))
    assert say("ru", "Menu") == "Меню"
    assert say("en", "Menu") == "Menu"


async def test_what_is_kept_is_encrypted_and_the_token_stays_secret(world, party, bot, caplog):
    caplog.set_level("DEBUG")
    await bot.write(VADYM, code_of(await party.invite_guest(party.event)))
    await bot.press(VADYM, "Vadym")
    await bot.write(VADYM, "80 Barolo")
    dump = await world.dump()
    for secret in (b"Barolo", b"Auchan", b"New Year", b"Vadym"):
        assert secret not in dump
    bot.broken = True
    listening = asyncio.create_task(bot.bot.listen())
    await asyncio.sleep(0.05)
    listening.cancel()
    assert "Telegram: getUpdates: ConnectError" in caplog.text
    server_side = "\n".join(r.getMessage() for r in caplog.records if r.name.startswith("finora"))
    for secret in (TOKEN, "Barolo", str(VADYM)):
        assert secret not in server_side


@pytest.mark.usefixtures("party")
async def test_groups_floods_and_nonsense(bot):
    before = len(bot.log)
    await bot.bot.handle(Update.model_validate(bot.writes(VADYM, "/start x", chat="group")))
    assert len(bot.log) == before + 1
    await bot.bot.handle(Update(update_id=1))
    ticket = crypto.to_text(bytes(16))
    for data in ("", "nothing", "summary", f"e{ticket}summary", f"e{ticket}", f"x{ticket}summary", f"e{ticket}who:x:y"):
        assert "Hello!" in await bot.send_data(OLENA, data)
    for data in ("am:x", "am:vadym", "new"):
        assert "doesn't work any more" in await bot.send_data(OLENA, f"i{ticket}{data}")
    for _ in range(45):
        await bot.write(OLENA, "hi")
    assert bot.last(OLENA) == "Too fast. Wait a minute."


async def test_a_strange_update_is_counted_and_skipped(bot):
    telegram = Telegram(TOKEN, "https://api.telegram.org", bot.as_transport())
    bot.updates = [{"update_id": 5, "message": {}}, {"update_id": 6, "callback_query": {"id": 1}}, bot.writes(VADYM, "hi")]
    bot.updates[-1]["update_id"] = 7
    found = await telegram.updates(0)
    assert [u.update_id for u in found] == [5, 6, 7]
    assert [u.message is None for u in found] == [True, True, False]
    await telegram.close()


async def test_guest_invites_need_a_bot_that_answers(world, party):
    world.server.telegram_name = None
    await refused(party.invite_guest(party.event), "telegram_away")
