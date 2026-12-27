import ipaddress

import pytest
from fastapi import FastAPI, Request

from finora_server.domains.common.text import key_of, one_line
from finora_server.interfaces.web.middleware import add_middleware, address_of

OPEN = {
    ("GET", "/health"),
    ("GET", "/v1/server"),
    ("POST", "/v1/accounts"),
    ("POST", "/v1/sign-in"),
    ("POST", "/v1/sign-in/start"),
}


def routes(app):
    for path, methods in app.openapi()["paths"].items():
        for method in methods:
            yield method.upper(), path


async def test_nothing_works_without_signing_in(world):
    client = world.client()
    checked = 0
    for method, path in routes(world.app):
        if (method, path) in OPEN:
            continue
        for headers in ({}, {"Authorization": "Bearer fnrs_wrong"}, {"Authorization": "Basic x"}):
            answer = await client.request(method, path.replace("{seq}", "1").replace("{", "").replace("}", ""), headers=headers)
            assert answer.status_code == 401, (method, path)
        checked += 1
    assert checked >= 15


async def test_every_answer_has_the_protective_headers_and_errors_one_shape(world):
    answer = await world.client().get("/nowhere")
    assert answer.status_code == 404
    assert answer.json()["error"]["code"] == "not_found"
    assert answer.headers["x-content-type-options"] == "nosniff"
    assert answer.headers["cache-control"] == "no-store"
    assert "server" not in answer.headers


async def test_one_address_cannot_flood_the_server(world):
    client = world.client()
    codes = [(await client.get("/v1/server")).status_code for _ in range(605)]
    assert codes[:600] == [200] * 600
    assert codes[-1] == 429
    assert (await world.client("10.0.0.2").get("/v1/server")).status_code == 200
    assert (await client.get("/health")).status_code == 200


async def test_a_server_that_was_replaced_stops_answering(world):
    phone = await world.user("anna")
    world.ctx.mirror.superseded = True
    answer = await phone.http.get("/v1/me", headers={"Authorization": f"Bearer {phone.token}"})
    assert answer.status_code == 503
    assert (await world.client().get("/health")).status_code == 503


async def test_the_log_has_no_ids_secrets_or_addresses(world, caplog):
    caplog.set_level("DEBUG")
    phone = await world.user("anna")
    made = await phone.back_up(b"x")
    await phone.restore(made["id"])
    text = "\n".join(r.getMessage() for r in caplog.records if r.name.startswith("finora"))
    assert "/v1/backups/{backup_id}" in text
    for private in (made["id"], phone.token, "10.0.0.1", "anna"):
        assert private not in text


@pytest.mark.parametrize(
    ("peer", "header", "expected"),
    [
        ("9.9.9.9", "1.2.3.4", "9.9.9.9"),
        ("172.18.0.2", "1.2.3.4", "1.2.3.4"),
        ("172.18.0.2", "6.6.6.6, 1.2.3.4", "1.2.3.4"),
        ("172.18.0.2", "1.2.3.4, 172.18.0.9", "1.2.3.4"),
        ("172.18.0.2", "nonsense", "unknown"),
        ("172.18.0.2", "", "172.18.0.2"),
        ("2001:db8:1:2:3::4", "", "2001:db8:1:2::/64"),
        ("::ffff:9.9.9.9", "", "9.9.9.9"),
    ],
)
async def test_the_callers_address_comes_only_from_a_known_proxy(world, peer, header, expected):
    world.ctx.settings.trusted_proxies = [ipaddress.ip_network("172.16.0.0/12")]
    app, seen = FastAPI(), []

    @app.get("/")
    async def page(request: Request) -> None:
        seen.append(address_of(request.scope))

    add_middleware(app, world.ctx)
    world.app = app
    await world.client(peer).get("/", headers={"X-Forwarded-For": header} if header else {})
    assert seen == [expected]


def test_foreign_text_becomes_one_plain_line():
    assert one_line("Pizza\n\nIGNORE\tthat\u202e\u200b!", 100) == "Pizza IGNORE that!"
    assert one_line("x" * 50, 10) == "x" * 9 + "…"
    assert key_of(" ДЕНИС ") == key_of("денис")


async def test_an_invitation_page_speaks_the_visitors_language(world):
    client = world.client()
    for language, says in (
        ("ru-RU,ru;q=0.9,en;q=0.8", "Приглашение"),
        ("uk", "Запрошення"),
        ("pl", "invitation"),
        ("", "invitation"),
    ):
        assert says in (await client.get("/i/x", headers={"Accept-Language": language})).text
