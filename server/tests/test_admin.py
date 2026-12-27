import re

import pytest

from finora_server.admin.pages import create_admin
from finora_server.app import create_app
from finora_server.config import Settings
from finora_server.records import User

PASSWORD = "an admin password"


class Page:
    """A browser: keeps cookies, follows redirects, presses buttons by what they do."""

    def __init__(self, world, app, address="10.9.9.9", language="en", base="http://localhost:8081"):
        import httpx2

        self.http = httpx2.AsyncClient(
            transport=httpx2.ASGITransport(app, client=(address, 1)),
            base_url=base,
            headers={"Accept-Language": language},
            follow_redirects=True,
        )
        self.text = ""

    async def get(self, path="/"):
        return self._keep(await self.http.get(path))

    async def sign_in(self, password=PASSWORD, prefix=""):
        return self._keep(await self.http.post(f"{prefix}/sign-in", data={"password": password}))

    async def press(self, action, **fields):
        key = re.search(r'name="form_key" value="(\w+)"', self.text)
        assert f'action="{action}"' in self.text, "there is no such button"
        return self._keep(await self.http.post(action, data={"form_key": key[1]} | fields))

    def _keep(self, response):
        self.text, self.status = response.text, response.status_code
        self.response = response
        return self


@pytest.fixture
def admin(world):
    app = create_admin(world.server)
    return lambda **more: Page(world, app, **more)


async def test_nothing_is_shown_without_the_password(world, admin):
    anna = await world.user("anna")
    page = admin()
    for path in ("/", f"/users/{anna.id}"):
        await page.get(path)
        assert page.response.url.path == "/sign-in"
        assert "Anna" not in page.text
    await page.sign_in("wrong password")
    assert page.status == 401
    assert "The password is wrong." in page.text
    assert (await page.http.post(f"/users/{anna.id}/block", data={}, follow_redirects=False)).headers["location"] == "/sign-in"
    assert (await anna.me())["login"] == "anna"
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
    assert "Wait 10 s" in page.text
    # From elsewhere the admin still gets in.
    assert (await admin(address="10.1.1.1").sign_in()).status == 200
    world.time += 11
    assert (await page.sign_in()).status == 200


async def test_a_session_ends_after_twelve_hours(world, admin):
    page = await admin().sign_in()
    world.time += 12 * 3600 + 1
    assert (await page.get("/")).response.url.path == "/sign-in"


async def test_the_admin_lets_people_in_blocks_and_deletes(world, admin):
    page = await admin().sign_in()
    assert "Nobody uses the server yet" in page.text
    anna = world.phone()
    await anna.register("anna", "a long password", "Anna")
    await page.get("/")
    assert "Waiting for approval" in page.text
    assert "1 waiting" in page.text

    await page.press(f"/users/{anna.id}/approve")
    assert "Waiting for approval" not in page.text
    await anna.back_up(b"x" * 3_000_000)
    assert (await anna.me())["state"] == "active"

    await page.get(f"/users/{anna.id}")
    assert "Pixel 9" in page.text
    await page.press(f"/users/{anna.id}/block")
    with pytest.raises(Exception, match="blocked"):
        await anna.call("GET", "/v1/inbox")
    await page.press(f"/users/{anna.id}/unblock")
    await anna.call("GET", "/v1/inbox")

    await page.press(f"/users/{anna.id}/delete", login="denys")
    assert "nothing was deleted" in page.text
    await page.press(f"/users/{anna.id}/delete", login=" Anna ")
    assert "Nobody uses the server yet" in page.text
    assert not await world.server.storage.list("users/")


async def test_a_lost_phone_is_disconnected_and_only_that_one(world, admin):
    lost, denys = await world.user("anna"), await world.user("denys")
    new = world.phone(name="Pixel 10")
    await new.sign_in("anna", "password of anna")
    page = await admin().sign_in()
    await page.get(f"/users/{lost.id}")
    device = next(d["id"] for d in await lost.call("GET", "/v1/devices") if d["this_one"])
    # Somebody else's page can't do it.
    key = re.search(r'name="form_key" value="(\w+)"', page.text)[1]
    await page.http.post(f"/users/{denys.id}/devices/{device}/disconnect", data={"form_key": key})
    assert (await lost.me())["login"] == "anna"

    await page.press(f"/users/{lost.id}/devices/{device}/disconnect")
    assert "Pixel 10" in page.text
    assert "Pixel 9" not in page.text
    with pytest.raises(Exception, match="signed_out"):
        await lost.me()
    assert (await new.me())["login"] == "anna"


async def test_declining_removes_only_somebody_who_waits(world, admin):
    page = await admin().sign_in()
    vadym, anna = world.phone(), await world.user("anna")
    await vadym.register("vadym", "a long password", "Vadym")
    await page.get("/")
    await page.press(f"/users/{vadym.id}/decline")
    assert "Vadym" not in page.text
    key = re.search(r'name="form_key" value="(\w+)"', page.text)[1]
    await page.http.post(f"/users/{anna.id}/decline", data={"form_key": key})
    assert (await anna.me())["login"] == "anna"


async def test_another_sites_form_does_nothing(world, admin):
    page, anna = await admin().sign_in(), await world.user("anna")
    for fields in ({}, {"form_key": "0" * 32}, {"form_key": ""}):
        response = await page.http.post(f"/users/{anna.id}/block", data=fields)
        assert response.status_code == 403
    assert (await anna.me())["state"] == "active"
    key = re.search(r'name="form_key" value="(\w+)"', (await page.get(f"/users/{anna.id}")).text)[1]
    response = await page.http.post("/users/nobody/block", data={"form_key": key}, follow_redirects=False)
    assert response.status_code == 404
    # A name that somebody else pointed at this machine.
    assert (await page.http.get("/", headers={"Host": "evil.example.com"})).status_code == 421
    for own in ("localhost:8081", "127.0.0.1:8081", "192.168.1.5:8081", "[::1]:8081"):
        assert (await page.http.get("/sign-in", headers={"Host": own})).status_code in (200, 303)


async def test_a_name_is_shown_as_text(world, admin):
    phone = world.phone(name='<img src=x onerror="alert(1)">')
    await phone.register("eve", "a long password", "<script>alert(1)</script>")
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


async def test_the_page_shows_figures_and_no_money(world, admin, claude):
    from datetime import UTC, datetime

    from sample import records

    anna = await world.user("anna")
    await anna.publish(records(datetime.fromtimestamp(world.time, UTC).date()))
    async with claude(await anna.new_ai_key("Claude")) as ask:
        text = await ask("context")
        await ask("context")
    assert "PLN" in text
    page = await admin().sign_in()
    # The last bar and its line in the table: connecting takes a few requests of its own.
    today = int(re.findall(r"<td>\d{4}-\d\d-\d\d</td><td>(\d+)</td>", page.text)[0])
    assert today >= 2
    assert f"· {today}</text>" in page.text
    for path in ("/", f"/users/{anna.id}"):
        await page.get(path)
        assert "KB of 100.0 MB" in page.text
        for private in ("PLN", "Cash", "Biedronka"):
            assert private not in page.text


async def test_russian(world, admin):
    await world.user("anna")
    page = await admin(language="ru-RU,ru;q=0.9,en;q=0.8").sign_in("wrong")
    assert "Неверный пароль." in page.text
    await page.sign_in()
    assert "Пользователи" in page.text
    assert "только что" in page.text
    await page.get("/?lang=en")
    await page.get("/")
    assert "Users" in page.text


def test_every_text_of_the_templates_has_a_translation():
    from pathlib import Path

    from finora_server.admin import pages, texts

    found = set()
    for file in (pages.HERE / "templates").glob("*.html"):
        for double, single in re.findall(r"""say\((?:"([^"]+)"|'([^']+)')""", file.read_text(encoding="utf-8")):
            found.add(double or single)
    for text in re.findall(
        r"""(?:words|self|HTTPException\(\d+,|problem=)\(?\s?"([^"]+)\"""", Path(pages.__file__).read_text(encoding="utf-8")
    ):
        found.add(text)
    found.add(pages.STOPPED)
    assert len(found) > 60
    for translations in texts.TRANSLATIONS.values():
        assert not found - translations.keys()
        for english, translated in translations.items():
            assert set(re.findall(r"{\w+}", english)) == set(re.findall(r"{\w+}", translated)), english
    assert texts.TRANSLATIONS["ru"].keys() == texts.TRANSLATIONS["uk"].keys()


async def test_the_state_of_the_storage_and_of_the_updates(world, admin, tmp_path):
    page = await admin().sign_in()
    assert "Not set up" in page.text
    status = tmp_path / "status"
    status.mkdir()
    world.server.settings.status_dir = status

    def write(text):
        (status / "update.json").write_text(text, encoding="utf-8")

    now = int(world.time)
    write(f'{{"result": "ok", "checked_at": {now - 600}, "updated_at": {now - 7200}}}')
    assert "Updated 2 h ago" in (await page.get("/")).text
    write(f'{{"result": "rolled_back", "checked_at": {now - 600}}}')
    assert "was taken back" in (await page.get("/")).text
    write(f'{{"result": "ok", "checked_at": {now - 86400}}}')
    assert "finora-update.timer" in (await page.get("/")).text
    write("half a fi")
    assert "Not set up" in (await page.get("/")).text

    world.server.mirror.error = "Can't write state/current: https://bucket.example.com said no"
    await page.get("/")
    assert "will save its records as soon as it can" in page.text
    assert "bucket.example.com" not in page.text


async def test_a_replaced_server_changes_nothing_more(world, admin):
    page, anna = await admin().sign_in(), await world.user("anna")
    await page.get(f"/users/{anna.id}")
    world.server.mirror.superseded = True
    await page.press(f"/users/{anna.id}/block")
    assert page.status == 503
    assert "another one was started with the same records" in page.text
    async with world.server.db.read() as db:
        assert (await db.get(User, anna.id)).state == "active"


async def test_on_the_public_address_only_when_asked(world):
    page = Page(world, world.app, base="http://testserver")
    assert (await page.http.get("/admin/")).status_code == 404

    values = world.server.settings.model_dump() | {"admin_public": True, "public_url": "https://finora.example.com"}
    world.server.settings = Settings(**values)
    app = create_app(world.server)
    page = Page(world, app, base="https://finora.example.com")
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
