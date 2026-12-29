import logging
import re
from datetime import UTC, date, datetime

import httpx2
import pytest

from finora_server.domains.assistants.records import reports
from finora_server.domains.maintenance import housekeeping
from finora_server.infrastructure.config import Settings
from finora_server.infrastructure.database.engine import Database, DatabaseAwayError
from finora_server.interfaces.admin.app import create_admin
from finora_server.interfaces.app import create_app
from helpers import ADMIN_PASSWORD, DAY, HOUR, MINUTE, refused
from sample import records


class Page:
    """A browser: keeps cookies, follows redirects, presses buttons by what they do."""

    def __init__(self, app, address="10.9.9.9", language="en", base="http://localhost:8081"):
        self.http = httpx2.AsyncClient(
            transport=httpx2.ASGITransport(app, client=(address, 1)),
            base_url=base,
            headers={"Accept-Language": language},
            follow_redirects=True,
        )
        self.text = ""

    async def get(self, path="/"):
        return self._keep(await self.http.get(path))

    async def sign_in(self, password=ADMIN_PASSWORD, prefix=""):
        return self._keep(await self.http.post(f"{prefix}/sign-in", data={"password": password}))

    async def press(self, action, **fields):
        assert f'action="{action}"' in self.text, "there is no such button"
        return self._keep(await self.http.post(action, data={"form_key": self.form_key} | fields))

    @property
    def form_key(self):
        found = re.search(r'name="form_key" value="(\w+)"', self.text)
        assert found is not None, "there is no form"
        return found[1]

    def _keep(self, response):
        self.text, self.status = response.text, response.status_code
        self.response = response
        return self


@pytest.fixture
def admin(world):
    app = create_admin(world.ctx)
    return lambda **more: Page(app, **more)


async def test_nothing_is_shown_without_the_password(world, admin):
    anna = await world.user("Anna")
    page = admin()
    for path in ("/", f"/users/{anna.id}"):
        await page.get(path)
        assert page.response.url.path == "/sign-in"
        assert "Anna" not in page.text
    await page.sign_in("wrong password")
    assert page.status == 401
    assert "The password is wrong." in page.text
    assert (await page.http.post(f"/users/{anna.id}/block", data={}, follow_redirects=False)).headers["location"] == "/sign-in"
    assert (await anna.me())["state"] == "active"
    await page.sign_in()
    assert page.status == 200
    assert "Anna" in page.text
    await page.press("/sign-out")
    assert page.response.url.path == "/sign-in"
    assert (await page.get("/")).response.url.path == "/sign-in"


async def test_guessing_gets_slow_for_one_address_and_for_all_together(world, admin):
    page = admin()
    for _ in range(5):
        await page.sign_in("a wrong guess")
    await page.sign_in()
    assert page.status == 429
    assert re.search(r"Wait \d+ minutes", page.text)
    # From elsewhere the admin still gets in.
    assert (await admin(address="10.1.1.1").sign_in()).status == 200
    world.time += 20 * MINUTE
    assert (await page.sign_in()).status == 200


async def test_a_session_ends_after_twelve_hours(world, admin):
    page = await admin().sign_in()
    world.time += 12 * HOUR + 1
    assert (await page.get("/")).response.url.path == "/sign-in"


async def test_a_session_that_was_ended_stays_ended(admin):
    """Also for somebody who has kept its cookie."""
    page = await admin().sign_in()
    kept = dict(page.http.cookies)
    await page.press("/sign-out")
    page.http.cookies.update(kept)
    assert (await page.get("/")).response.url.path == "/sign-in"
    # Nor does one that somebody has made up.
    page.http.cookies.clear()
    page.http.cookies.set("finora_admin", "eyJpZCI6ICJ4In0=.x.x")
    assert (await page.get("/")).response.url.path == "/sign-in"


async def test_the_admin_lets_people_in_blocks_and_deletes(world, admin):
    page = await admin().sign_in()
    assert "Nobody uses the server yet" in page.text
    anna = world.phone()
    await anna.connect("Anna")
    await page.get("/")
    assert "Waiting for approval" in page.text
    assert "1 waiting" in page.text
    # The admin compares it with what is on Anna's phone.
    assert anna.code in page.text

    await page.press(f"/users/{anna.id}/approve")
    assert "Waiting for approval" not in page.text
    assert (await anna.me())["state"] == "active"
    await anna.new_ai_key()
    await anna.publish(records(date(2026, 12, 27)))

    await page.get(f"/users/{anna.id}")
    assert "Records for Claude, encrypted" in page.text
    assert "not used yet" in page.text
    await page.press(f"/users/{anna.id}/block")
    await refused(anna.inbox(), "blocked")
    await page.press(f"/users/{anna.id}/unblock")
    await anna.inbox()

    await page.press(f"/users/{anna.id}/delete", code="000-000")
    assert "nothing was deleted" in page.text
    await page.press(f"/users/{anna.id}/delete", code=f" {anna.code.lower()} ")
    assert "Nobody uses the server yet" in page.text
    await refused(anna.me(), "signed_out")


async def test_declining_removes_only_somebody_who_waits(world, admin):
    page = await admin().sign_in()
    vadym, anna = world.phone(), await world.user("Anna")
    await vadym.connect("Vadym")
    await page.get("/")
    await page.press(f"/users/{vadym.id}/decline")
    assert "Vadym" not in page.text
    key = page.form_key
    await page.http.post(f"/users/{anna.id}/decline", data={"form_key": key})
    assert (await anna.me())["state"] == "active"


async def test_another_sites_form_does_nothing(world, admin):
    page, anna = await admin().sign_in(), await world.user("Anna")
    for fields in ({}, {"form_key": "0" * 32}, {"form_key": ""}):
        response = await page.http.post(f"/users/{anna.id}/block", data=fields)
        assert response.status_code == 403
    assert (await anna.me())["state"] == "active"
    key = (await page.get(f"/users/{anna.id}")).form_key
    response = await page.http.post("/users/nobody/block", data={"form_key": key}, follow_redirects=False)
    assert response.status_code == 404
    # A name that somebody else pointed at this machine.
    assert (await page.http.get("/", headers={"Host": "evil.example.com"})).status_code == 400
    for own in ("localhost:8081", "127.0.0.1:8081", "[::1]:8081"):
        assert (await page.http.get("/sign-in", headers={"Host": own})).status_code in (200, 303)


async def test_a_name_is_shown_as_text(world, admin):
    phone = await world.user("<script>alert(1)</script><img src=x>")
    page = await admin().sign_in()
    for path in ("/", f"/users/{phone.id}"):
        await page.get(path)
        assert "&lt;script&gt;" in page.text
        assert "<script" not in page.text
        assert "<img" not in page.text
    policy = page.response.headers["content-security-policy"]
    assert "default-src 'none'" in policy
    assert "script-src" not in policy
    assert page.response.headers["cache-control"] == "no-store"


async def test_the_page_has_numbers_and_nothing_private(world, admin, claude, friends):
    anna, denys = friends
    await anna.write(denys.id, {"type": "withdrawn", "debt": "taxi-1"})
    await anna.write(denys.id, {"type": "withdrawn", "debt": "taxi-2"})
    await denys.close((await denys.inbox())[0]["seq"], "delivered")
    event = await anna.create_event({"type": "event", "name": "New Year", "currency": "PLN"})
    await anna.invite_to_event(event, denys.id, "New Year")
    key = await anna.new_ai_key("Claude")
    await anna.publish(records(datetime.fromtimestamp(world.time, UTC).date()))
    async with claude(key) as ask:
        await ask("save_transfer", amount="10", source="Cash", to="Vadym")
    page = await admin().sign_in()
    # The day's line in the table: connecting takes Claude a few requests of its own.
    ((messages, entries, requests, suggestions, pushes),) = re.findall(r"<tr><td>[^<]+</td>" + r"<td>(\d+)</td>" * 5, page.text)
    assert (messages, entries, suggestions, pushes) == ("2", "1", "1", "0")
    assert int(requests) >= 1
    assert f"· {requests}</text>" in page.text
    kinds = re.findall(r"<td>([^<]+)</td><td>([^<]+)</td></tr>", page.text.partition("Latest messages")[2].partition("Errors")[0])
    assert kinds == [
        ("Claude's suggestion", "waits"),
        ("Invitation to an event", "waits"),
        ("To a friend", "waits"),
        ("To a friend", "delivered"),
        ("New friend", "delivered"),
    ]
    # Who writes to whom isn't there, and nothing of what they write.
    about_messages = page.text.partition("Latest messages")[2]
    for name in ("Anna", "Denys"):
        assert name not in about_messages
    for path in ("/", f"/users/{anna.id}"):
        await page.get(path)
        for private in ("PLN", "Cash", "Biedronka", "New Year", "taxi"):
            assert private not in page.text
    assert "Denys" not in page.text


async def test_what_went_wrong_is_there_without_details(world, admin, claude, monkeypatch):
    anna, page = await world.user("Anna"), await admin().sign_in()
    assert "None in the last 30 days." in page.text
    key = await anna.new_ai_key()
    await anna.publish(records(date(2026, 12, 27)))

    def broken(_):
        raise ValueError("Biedronka 125.95")

    monkeypatch.setattr(reports, "context", broken)
    logging.getLogger().addHandler(world.ctx.problems)
    try:
        async with claude(key) as ask:
            for _ in range(2):
                assert "Something went wrong on the server" in await ask("context")
    finally:
        logging.getLogger().removeHandler(world.ctx.problems)
    await page.get("/")
    assert re.search(r"A tool failed: ValueError<span[^>]*>\w+\.py:\d+</span></td><td>2</td>", page.text)
    assert "Biedronka" not in page.text
    assert b"Biedronka" not in world.dump()
    # The same one the next day is another line, and a month later there is none.
    world.time += 31 * DAY
    await housekeeping(world.ctx)
    assert "None in the last 30 days." in (await page.sign_in()).text


async def test_russian(world, admin):
    await world.user("Anna")
    page = await admin(language="ru-RU,ru;q=0.9,en;q=0.8").sign_in("wrong")
    assert "Неверный пароль." in page.text
    await page.sign_in()
    assert "Люди" in page.text
    assert "1 минуту назад" in page.text
    await page.get("/?lang=en")
    await page.get("/")
    assert "People" in page.text


async def test_the_state_of_the_updates(world, admin, tmp_path):
    page = await admin().sign_in()
    assert "Not set up" in page.text
    status = tmp_path / "status"
    status.mkdir()
    world.ctx.settings.status_dir = status

    def write(text):
        (status / "update.json").write_text(text, encoding="utf-8")

    now = int(world.time)
    write(f'{{"result": "ok", "checked_at": {now - 600}, "updated_at": {now - 7200}}}')
    assert "Updated 2 hours ago" in (await page.get("/")).text
    write(f'{{"result": "rolled_back", "checked_at": {now - 600}}}')
    assert "was taken back" in (await page.get("/")).text
    write(f'{{"result": "ok", "checked_at": {now - DAY}}}')
    assert "finora-update.timer" in (await page.get("/")).text
    write("half a fi")
    assert "Not set up" in (await page.get("/")).text


async def test_without_its_records_the_page_says_so(admin, monkeypatch):
    page = await admin().sign_in()

    def away(_):
        raise DatabaseAwayError("SELECT", {}, Exception("disk I/O error"))

    monkeypatch.setattr(Database, "read", away)
    await page.get("/")
    assert page.status == 503
    assert "Is the disk full?" in page.text


async def test_on_the_public_address_only_when_asked(world):
    page = Page(world.app, base="http://testserver")
    assert (await page.http.get("/admin/")).status_code == 404

    values = world.ctx.settings.model_dump() | {"admin_public": True, "public_url": "https://finora.example.com"}
    world.ctx.settings = Settings(**values)
    app = create_app(world.ctx)
    page = Page(app, base="https://finora.example.com")
    assert (await page.get("/admin/")).response.url.path == "/admin/sign-in"
    await page.sign_in(prefix="/admin")
    assert page.response.url.path == "/admin/"
    cookie = page.response.history[0].headers["set-cookie"].lower()
    for part in ("httponly", "samesite=strict", "secure", "path=/admin"):
        assert part in cookie
    assert "Not Found" in (await page.get("/admin/nothing")).text
    assert (await page.http.get("/admin/static/admin.css")).status_code == 200
    assert (await page.http.get("/admin/static/../pages.py")).status_code == 404
    assert "/admin/static/admin.css" in page.text
