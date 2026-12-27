"""The page as a guest has it: in a browser, with what its script does. It talks to nothing but this process."""

import asyncio
import os
import sys
from pathlib import Path
from urllib.parse import urlencode

import pytest
import uvicorn
from playwright.async_api import Error, async_playwright, expect
from pydantic import SecretStr

from conftest import POSTGRES
from fake_telegram import signed
from finora_server.domains.guests import service as guests
from finora_server.infrastructure import crypto
from helpers import purchase

pytestmark = [
    pytest.mark.browser,
    pytest.mark.skipif(sys.platform == "win32" and POSTGRES is not None, reason="see the loops in conftest.py"),
]

TOKEN, VADYM = "123:secret", 501
ASKED_FOR = ("Failed to load resource", "Response Status Error Code 4", "htmx:sendError", "htmx:afterRequest")
"""Said by the browser and by htmx when the server refuses something or isn't there, as some tests want it."""
TELEGRAM = (Path(__file__).parent.parent / "telegram.js").read_text(encoding="utf-8")


@pytest.fixture
async def browser():
    """The one that is installed: GitHub's machines have Chrome, and Windows has Edge."""
    async with async_playwright() as playwright:
        for channel in ("chrome", "msedge"):
            try:
                browser = await playwright.chromium.launch(channel=channel)
            except Error:
                continue
            yield browser
            await browser.close()
            return
        assert "CI" not in os.environ, "there is a browser on GitHub's machines"
        pytest.skip("needs Chrome or Edge")


@pytest.fixture
async def address(world):
    """Of the server, which has a port of its own here."""
    server = uvicorn.Server(uvicorn.Config(world.app, host="127.0.0.1", port=0, lifespan="off", log_config=None))
    running = asyncio.create_task(server.serve())
    while not server.started:  # noqa: ASYNC110 - uvicorn has nothing else to wait for
        await asyncio.sleep(0.01)
    yield f"http://127.0.0.1:{server.servers[0].sockets[0].getsockname()[1]}"
    server.should_exit = True
    await running


@pytest.fixture
async def party(world):
    world.ctx.settings.telegram_token = SecretStr(TOKEN)
    world.ctx.telegram_name = "finora_demo_bot"
    anna = await world.user("anna")
    anna.event = await anna.create_event(
        {"type": "event", "name": "New Year", "currency": "PLN", "currencies": {"PLN": 2}},
        {"type": "person", "id": "anna", "name": "Anna", "user": anna.id},
        {"type": "person", "id": "vadym", "name": "Vadym"},
        purchase("anna", 30000, "Auchan"),
    )
    code = crypto.from_text((await anna.invite_guest(anna.event)).partition("?start=")[2])
    seat = await guests.take_seat(world.ctx, code, VADYM, "vadym", "en")
    assert seat is not None
    anna.ticket = crypto.to_text(seat.ticket)
    return anna


@pytest.fixture
async def visit(browser, address, party):
    """Opens the page as Telegram does. In the end nothing in it may have complained."""
    complaints, contexts = [], []

    async def visit(language="en", scheme="dark", ticket=party.ticket, *, has_script=True):
        context = await browser.new_context(color_scheme=scheme, viewport={"width": 390, "height": 844}, has_touch=True)
        contexts.append(context)

        async def answer(route):
            if route.request.url.startswith(address):
                await route.continue_()
            elif route.request.url == "https://telegram.org/js/telegram-web-app.js" and has_script:
                await route.fulfill(body=TELEGRAM, content_type="text/javascript")
            else:
                await route.abort()

        await context.route("**/*", answer)
        page = await context.new_page()
        page.set_default_timeout(10_000)
        page.on("pageerror", lambda error: complaints.append(str(error)))
        page.on("console", lambda message: complaints.append(message.text))
        person = signed(TOKEN, {"id": VADYM, "first_name": "Vadym", "language_code": language})
        await page.goto(f"{address}/telegram/#t={ticket}&{urlencode({'tgWebAppData': person, 'tgWebAppVersion': '9.6'})}")
        return page

    yield visit
    for context in contexts:
        await context.close()
    assert [said for said in complaints if not said.startswith(ASKED_FOR)] == []


async def asked(page):
    return await page.evaluate("asked")


async def test_it_opens_and_looks_like_telegram(visit):
    colours = []
    for scheme in ("dark", "light"):
        page = await visit(scheme=scheme)
        await expect(page.locator("h1")).to_have_text("New Year")
        await expect(page.locator(".state")).to_contain_text("You owe 150.00")
        colours.append(await page.evaluate("getComputedStyle(document.body).backgroundColor"))
        said = await asked(page)
        assert "ready" in said
        assert any(line.startswith("header #") for line in said)
    assert colours[0] != colours[1]


async def test_it_opens_without_telegrams_script(visit):
    page = await visit("uk", has_script=False)
    await expect(page.locator(".state")).to_contain_text("Ви винні")
    assert await page.evaluate("document.documentElement.lang") == "uk"


async def test_telegrams_back_button_closes_what_is_open(visit):
    page = await visit()
    await page.locator("[data-opens=people]").tap()
    await expect(page.locator("#people")).to_be_visible()
    assert (await asked(page)).index("back") > 0
    await page.evaluate("goBack()")
    await expect(page.locator("#people")).to_be_hidden()
    assert (await asked(page))[-2:] == ["no back", "no guard"]


async def test_adding_a_purchase(visit, party):
    page = await visit()
    await page.locator(".add").tap()
    form = page.locator("#new")
    await form.locator("[name=note]").fill("Lift tickets")
    # Without an amount it says so, and what was written stays.
    await form.locator(".primary").tap()
    await expect(form.locator(".wrong")).to_have_text("Enter the amount.")
    await expect(form.locator("[name=note]")).to_have_value("Lift tickets")
    await form.locator("[name=amount]").fill("85,50")
    await expect(form.locator("output")).to_contain_text("42.75")
    await form.locator(".switch").tap()
    await form.locator("[name=share-vadym]").fill("40")
    await expect(form.locator("output")).to_contain_text("45.50")
    assert "guard" in await asked(page), "Telegram asks before it closes a form that somebody has begun"
    await form.locator(".primary").tap()
    await expect(page.locator(".toast")).to_contain_text("Lift tickets")
    await expect(form).to_be_hidden()
    assert "notify success" in await asked(page)
    event = await party.open_event(party.event)
    (new,) = [p for p in event.purchases.values() if p.note == "Lift tickets"]
    assert event.shares(new) == {"vadym": 4000, "anna": 4550}


async def test_changing_and_deleting(visit, party):
    page = await visit()
    await page.locator("[hx-get^='event/payment-form?who']").first.tap()
    await page.locator("#form [name=amount]").fill("50")
    await page.locator("#form .primary").tap()
    await expect(page.locator(".state")).to_contain_text("You owe 100.00")
    await page.locator("[hx-get^='event/payments/']").tap()
    await page.locator("#sheet [hx-delete]").tap()
    await expect(page.locator(".state")).to_contain_text("You owe 150.00")
    assert any("Delete" in line for line in await asked(page)), "it asks first"
    assert [p.removed for p in (await party.open_event(party.event)).payments.values()] == [True]


async def test_it_says_when_it_cannot_go_on(visit, world):
    page = await visit(ticket="A" * 22)
    await expect(page.locator("main")).to_contain_text("button is too old")
    page = await visit()
    await expect(page.locator("h1")).to_be_visible()
    await page.context.set_offline(offline=True)
    await page.locator("[hx-get^='event/purchases/']").first.tap()
    await expect(page.locator(".toast")).to_contain_text("Something went wrong")
    await page.context.set_offline(offline=False)
    world.time += 2 * 86400
    await page.locator("[hx-get^='event/purchases/']").first.tap()
    await expect(page.locator(".toast").last).to_contain_text("open for too long")
