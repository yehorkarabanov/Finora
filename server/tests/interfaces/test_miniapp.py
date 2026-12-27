import re
from html import unescape

import pytest
from init_data_py import sign
from pydantic import SecretStr

from fake_telegram import signed
from finora_server.contract.event import Paid, Shared
from finora_server.domains.guests import service as guests
from finora_server.domains.guests.taking_part import ENTRIES
from finora_server.infrastructure import crypto
from finora_server.interfaces.web.addresses import event_page
from helpers import DAY, purchase

VADYM, OLENA = 501, 502
TOKEN = "123:secret"
PERSON = {"id": "", "name": ""}


class Page:
    """The page in a guest's Telegram: it asks for things the way page.js does."""

    def __init__(self, world, person, ticket, language="en"):
        self._client = world.client()
        self.headers = {
            "Authorization": f"tma {signed(TOKEN, {'id': person, 'first_name': 'X', 'language_code': language})}",
            "X-Event-Ticket": crypto.to_text(ticket),
            "Accept-Language": language,
        }

    async def ask(self, path="", method="GET", form=None, **headers):
        return await self._client.request(method, f"/telegram/event{path}", data=form, headers=self.headers | headers)

    async def see(self, path="", **more):
        answer = await self.ask(path, **more)
        assert answer.status_code == 200, answer.text
        return text_of(answer.text)

    async def refused(self, path="", **more):
        answer = await self.ask(path, **more)
        assert answer.status_code >= 400, answer.text
        return text_of(answer.text)


def text_of(html):
    """What a person reads, with a line between one element and the next."""
    lines = re.sub(r"<[^>]*>", "|", re.sub(r"</?small>", "", html))
    return re.sub(r"[\s|]*\|[\s|]*", "|", re.sub(r"\s+", " ", unescape(lines)))


@pytest.fixture
async def party(world):
    world.ctx.settings.telegram_token = SecretStr(TOKEN)
    world.ctx.telegram_name = "finora_demo_bot"
    anna = await world.user("anna")
    anna.event = await anna.create_event(
        {"type": "event", "name": "New Year", "currency": "PLN", "currencies": {"PLN": 2, "EUR": 2}},
        {"type": "person", "id": "anna", "name": "Anna", "user": anna.id},
        {"type": "person", "id": "vadym", "name": "Vadym"},
        {"type": "person", "id": "olena", "name": "Olena"},
        purchase("anna", 30000, "Auchan"),
    )
    anna.link = await anna.invite_guest(anna.event)
    return anna


async def seat(world, party, person, name):
    code = crypto.from_text(party.link.partition("?start=")[2])
    return await guests.take_seat(world.ctx, code, person, name, "en")


@pytest.fixture
async def vadym(world, party):
    return Page(world, VADYM, (await seat(world, party, VADYM, "vadym")).ticket)


def bought(amount="120", who=("anna", "vadym"), **more):
    return {"amount": amount, "currency": "PLN", "note": "Pizza", "who": list(who)} | more


# Who gets in.


async def test_the_button_is_there_only_with_https(world):
    assert event_page(world.ctx.settings, b"t" * 16) is None
    world.ctx.settings.public_url = "https://finora.example.com"
    page = event_page(world.ctx.settings, b"t" * 16)
    assert page == "https://finora.example.com/telegram/#t=" + crypto.to_text(b"t" * 16)


async def test_the_first_answer_is_the_same_for_everybody(world):
    answers = [await world.client().get("/telegram/", headers=headers) for headers in ({}, {"Authorization": "tma x"})]
    assert answers[0].text == answers[1].text
    assert "New Year" not in answers[0].text
    policy = answers[0].headers["content-security-policy"]
    assert "default-src 'none'" in policy
    assert "script-src 'self' https://telegram.org;" in policy
    assert "unsafe" not in policy
    assert "frame-ancestors https://web.telegram.org" in policy
    assert answers[0].headers["cache-control"] == "no-store"
    # A policy without "unsafe" would stop these.
    assert not re.search(r"<script(?![^>]*\ssrc=)|<style|\sstyle=|\son\w+=", answers[0].text)


async def test_its_files_are_there_and_kept(world):
    client = world.client()
    html = (await client.get("/telegram/")).text
    addresses = re.findall(r'(?:src|href)="((?:static|shared)/[^"]+)"', html)
    assert len(addresses) >= 8
    for address in addresses:
        answer = await client.get(f"/telegram/{address}")
        assert answer.status_code == 200, address
        assert "immutable" in answer.headers["cache-control"]


async def test_only_what_telegram_has_signed_counts(vadym):
    assert "New Year" in await vadym.see()
    person = '{"id":501,"first_name":"X"}'
    right = sign({"user": person}, TOKEN)
    for wrong in (
        "",
        "tma",
        "tma ",
        "Bearer x",
        "tma x",
        f"tma {sign({'user': person}, '123:another')}",
        f"tma {right.replace('501', '502')}",
        f"tma {right}&user=%7B%22id%22%3A501%7D",
        f"tma {sign({'query_id': '1'}, TOKEN)}",
    ):
        answer = await vadym.ask(Authorization=wrong)
        assert answer.status_code == 401, wrong
        assert "New Year" not in answer.text
    assert (await vadym.ask(Authorization=f"tma {right}")).status_code == 200


async def test_it_closes_after_a_day(world, vadym):
    world.time += DAY - 1
    assert "New Year" in await vadym.see()
    world.time += 2
    assert "open for too long" in await vadym.refused()


async def test_a_ticket_opens_only_its_own_chats_event(world, party, vadym):
    ticket = crypto.from_text(vadym.headers["X-Event-Ticket"])
    stranger = Page(world, 999, ticket)
    assert "button is too old" in await stranger.refused()
    olena = Page(world, OLENA, (await seat(world, party, OLENA, "olena")).ticket)
    assert "Vadym → me" not in await olena.see()
    assert "button is too old" in await Page(world, OLENA, ticket).refused()
    for wrong in ("", "x", "ґ".encode().hex(), "A" * 22, "A" * 500):
        assert (await vadym.ask(**{"X-Event-Ticket": wrong})).status_code in {401, 404}, wrong
    await party.call("DELETE", f"/v1/events/{party.event}/guests/vadym")
    assert "button is too old" in await vadym.refused()


async def test_without_a_bot_nobody_gets_in(world, vadym):
    world.ctx.settings.telegram_token = None
    assert (await vadym.ask()).status_code == 401


async def test_every_part_of_it_needs_both(world):
    """Also the ones that are added later."""
    app = next(route.app for route in world.app.routes if getattr(route, "path", "") == "/telegram")
    paths = [(m, path) for path, methods in app.openapi()["paths"].items() for m in methods if path != "/"]
    assert len(paths) >= 10
    for method, path in paths:
        address = "/telegram" + re.sub(r"\{\w+\}", "x", path)
        assert (await world.client().request(method.upper(), address)).status_code == 401, (method, path)


async def test_one_person_cannot_ask_for_it_all_the_time(vadym):
    codes = [(await vadym.ask("/payment-form")).status_code for _ in range(155)]
    assert codes[149:151] == [200, 429]
    assert "Wait a minute" in await vadym.refused()


async def test_nothing_private_gets_into_the_log(vadym, caplog):
    caplog.set_level("DEBUG")
    await vadym.see("/purchases", method="POST", form=bought())
    await vadym.refused("/purchases", method="POST", form=bought("x"))
    text = "\n".join(r.getMessage() for r in caplog.records if r.name.startswith("finora"))
    assert "/event/purchases" in text
    for private in ("Pizza", "501", vadym.headers["X-Event-Ticket"], "hash=", "New Year", "Vadym"):
        assert private not in text


# What it shows.


async def test_the_event_is_worked_out_as_in_the_app(vadym):
    seen = await vadym.see()
    assert "|New Year|Spent together|300.00 zł|My share|100.00 zł|You owe 100.00 zł|" in seen
    assert "|3 people, you included|Who paid what|" in seen
    assert "|Me → Anna|100.00 zł|" in seen
    assert "|Between the others|O|Olena → Anna|100.00 zł|" in seen
    assert "|Auchan|Anna paid ·|Jan 1|300.00 zł|my share 100.00 zł|" in seen
    assert "|Me|paid 0.00 zł ·|had 100.00 zł|-100.00 zł|" in seen
    assert "|Anna|paid 300.00 zł ·|had 100.00 zł|+200.00 zł|" in seen


async def test_currencies_are_never_added_together(party, vadym):
    await party.add_entry(party.event, purchase("vadym", 900, "Taxi", "EUR", parts=[{"people": {"anna": 1, "olena": 2}}]))
    seen = await vadym.see()
    assert "|300.00 zł|My share|100.00 zł|You owe 100.00 zł|" in seen
    assert "|9.00 €|My share|0.00 €|You get 9.00 €|" in seen
    assert "|Taxi|I paid ·|Jan 1|9.00 €|without me|" in seen
    assert "|Olena → me|6.00 €|" in seen


async def test_it_speaks_the_guests_language(world, vadym):
    ticket = crypto.from_text(vadym.headers["X-Event-Ticket"])
    ukrainian = Page(world, VADYM, ticket, "uk")
    answer = await ukrainian.ask()
    assert answer.headers["content-language"] == "uk"
    assert "|Ви винні 100.00 zł|" in text_of(answer.text)
    assert "Введіть суму." in await ukrainian.refused("/purchases", method="POST", form=bought(""))


async def test_names_and_notes_stay_text(party, vadym):
    await party.add_entry(party.event, purchase("anna", 100, "<img src=x onerror=alert(1)>"))
    await party.add_entry(party.event, {"type": "person", "id": "olena", "name": '"><script>x</script>'})
    html = (await vadym.ask()).text
    assert "<img" not in html
    assert "<script" not in html


async def test_only_the_newest_purchases_come_at_once(party, vadym):
    for number in range(52):
        await party.add_entry(party.event, purchase("anna", 100 + number, f"Beer-{number}", at=2 + number))
    seen = await vadym.see()
    assert "|Beer-51|" in seen
    assert "Auchan" not in seen
    assert "|3 earlier ones|" in seen
    everything = await vadym.see("?everything=true")
    assert "Auchan" in everything
    assert "earlier" not in everything


# What a guest does there.


async def test_a_purchase_shared_equally(world, party, vadym):
    told = []
    world.ctx.listeners.append(told.append)
    seen = await vadym.see("/purchases", method="POST", form=bought())
    assert "|Saved: Pizza · 120.00 zł|" in seen
    assert "|Pizza|I paid ·|Jan 15|120.00 zł|my share 60.00 zł|" in seen
    (new,) = [p for p in (await party.open_event(party.event)).purchases.values() if p.note == "Pizza"]
    assert new.payer == "vadym"
    assert new.parts == [Shared(people={"anna": 1, "vadym": 1})], "named, so that somebody who joins later has no share"
    assert [news.event_id for news in told] == [party.event], "the bot tells the others"


async def test_exact_shares_stay_as_they_were_written(party, vadym):
    form = bought("100", ("anna", "vadym", "olena"), exact="1", **{"share-vadym": "33,33"})
    assert "The others: 33.33 zł each" in await vadym.see("/purchases/shares", method="POST", form=form)
    await vadym.see("/purchases", method="POST", form=form)
    event = await party.open_event(party.event)
    (new,) = [p for p in event.purchases.values() if p.note == "Pizza"]
    assert event.shares(new) == {"vadym": 3333, "anna": 3334, "olena": 3333}


@pytest.mark.parametrize(
    ("form", "says"),
    [
        (bought(""), "Enter the amount."),
        (bought("ten"), "“ten” is not an amount."),
        (bought("1,000"), "“1,000” is not an amount."),
        (bought("0"), "“0” is not an amount."),
        (bought(who=()), "Choose at least one person."),
        (bought(who=("somebody",)), "Choose at least one person."),
        (bought(exact="1", **{"share-anna": "130"}), "The shares are 10.00 zł more than the purchase."),
        (bought(exact="1", **{"share-anna": "50", "share-vadym": "50"}), "The shares are 20.00 zł less than the purchase."),
        (bought(exact="1", **{"share-anna": "120"}), "Nothing is left for those without an amount."),
        (bought(exact="1", **{"share-anna": "a lot"}), "“a lot” is not an amount."),
        (bought(currency="USD"), "Something has just changed."),
    ],
)
async def test_a_form_that_does_not_fit_says_why(party, vadym, form, says):
    before = await party.open_event(party.event)
    assert says in await vadym.refused("/purchases", method="POST", form=form)
    assert await party.open_event(party.event) == before


async def test_while_filling_in_a_mistake_is_only_said(vadym):
    for form, says in (
        (bought(""), "Everybody pays the same"),
        (bought("10"), "5.00 zł each"),
        (bought("10", exact="1", **{"share-anna": "4", "share-vadym": "6"}), "The shares add up."),
        (bought("10", exact="1", **{"share-anna": "11"}), "The shares are 1.00 zł more than the purchase."),
    ):
        assert says in await vadym.see("/purchases/shares", method="POST", form=form)


async def test_a_form_sent_twice_is_one_purchase_and_can_be_changed(party, vadym):
    form = bought(id="form-one")
    for _ in range(2):
        await vadym.see("/purchases", method="POST", form=form)
    sheet = await vadym.see("/purchases/form-one")
    assert "|Pizza|I paid ·" in sheet
    assert "|Edit|Delete|" in sheet
    html = (await vadym.ask("/purchases/form-one/form")).text
    assert 'value="120.00"' in html
    assert 'value="form-one"' in html
    await vadym.see("/purchases", method="POST", form=form | {"amount": "90"})
    event = await party.open_event(party.event)
    assert [p.minor for p in event.purchases.values()] == [30000, 9000]


async def test_what_others_have_added_stays_theirs(party, vadym):
    before = await party.open_event(party.event)
    sheet = await vadym.see("/purchases/Auchan-30000")
    assert "Auchan" in sheet
    assert "Delete" not in sheet
    # Neither with the id of somebody else's purchase in the form, nor without the button.
    assert "just changed" in await vadym.refused("/purchases", method="POST", form=bought(id="Auchan-30000"))
    await vadym.see("/entries/Auchan-30000", method="DELETE")
    assert await party.open_event(party.event) == before
    assert "just changed" in await vadym.refused("/purchases/nothing")


async def test_taking_back(party, vadym):
    await vadym.see("/purchases", method="POST", form=bought(id="form-one"))
    assert "|Deleted: Pizza · 120.00 zł|" in await vadym.see("/entries/form-one", method="DELETE")
    assert [p.removed for p in (await party.open_event(party.event)).purchases.values()] == [False, True]
    assert "just changed" in await vadym.refused("/purchases/form-one")


async def test_money_paid_back(party, vadym):
    html = (await vadym.ask("/payment-form?who=anna&currency=PLN")).text
    assert "You give 100.00 zł to Anna" in text_of(html)
    assert 'value="100.00"' in html
    form = {"who": "anna", "currency": "PLN", "direction": "gave", "id": "back-one"}
    assert "Enter the amount." in await vadym.refused("/payments", method="POST", form=form)
    seen = await vadym.see("/payments", method="POST", form=form | {"amount": "60"})
    assert "|Saved: Me → Anna · 60.00 zł|" in seen
    assert "|You owe 40.00 zł|" in seen
    assert "|Paid back|A|Me → Anna|Jan 15|60.00 zł|" in seen
    # Who got it may write it down as well, and nobody else.
    await vadym.see("/payments", method="POST", form=form | {"id": "back-two", "direction": "got", "who": "olena", "amount": "5"})
    payments = list((await party.open_event(party.event)).payments.values())
    assert [(type(p), p.payer, p.receiver, p.minor) for p in payments] == [
        (Paid, "vadym", "anna", 6000),
        (Paid, "olena", "vadym", 500),
    ]
    for who in ("vadym", "nobody", ""):
        assert "Choose the person." in await vadym.refused("/payments", method="POST", form=form | {"who": who, "amount": "1"})
    assert "Delete" in await vadym.see("/payments/back-one")
    assert "|Deleted: Me → Anna · 60.00 zł|" in await vadym.see("/entries/back-one", method="DELETE")


async def test_a_settled_event_can_only_be_looked_at(party, vadym):
    await vadym.see("/purchases", method="POST", form=bought(id="form-one"))
    await party.add_entry(party.event, {"type": "event", "name": "New Year", "currency": "PLN", "settled": True})
    seen = await vadym.see()
    assert "“New Year” is settled" in seen
    for offer in ("Add a purchase", "Note money paid back"):
        assert offer not in seen
    assert "Delete" not in await vadym.see("/purchases/form-one")
    before = await party.open_event(party.event)
    assert "just changed" in await vadym.refused("/purchases", method="POST", form=bought())
    assert "just changed" in await vadym.refused("/entries/form-one", method="DELETE")
    assert await party.open_event(party.event) == before


async def test_leaving(party, vadym):
    assert "You have left “New Year”." in await vadym.see("/leave", method="POST")
    assert "button is too old" in await vadym.refused()
    assert "vadym" in (await party.open_event(party.event)).people, "what they added stays"


async def test_there_is_a_limit_to_what_one_guest_adds(world, party, vadym):
    person = f"{party.event}/vadym"
    for _ in range(100):
        await world.ctx.limits.hit(ENTRIES, person)
    assert "Wait a minute" in await vadym.refused("/purchases", method="POST", form=bought())


async def test_a_server_that_was_replaced_does_not_answer_here_either(world, vadym):
    world.ctx.mirror.superseded = True
    assert (await vadym.ask()).status_code == 503
