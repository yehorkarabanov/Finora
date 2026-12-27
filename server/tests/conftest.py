import asyncio
import os
import time
import uuid
from contextlib import asynccontextmanager

import httpx2
import psycopg
import pytest
import time_machine
from fastmcp import Client
from fastmcp.client.transports import StreamableHttpTransport
from psycopg import sql
from sqlalchemy import make_url

from finora_server.context import Context
from finora_server.domains import tables as tables  # noqa: PLC0414 - all of them, for [Base]
from finora_server.domains.accounts.service import approve
from finora_server.infrastructure.config import Settings
from finora_server.infrastructure.crypto import LEAST_MEMORY_KIB, LEAST_PASSES
from finora_server.infrastructure.database.base import Base
from finora_server.infrastructure.database.engine import Database, new_loop
from finora_server.infrastructure.storage import folder_storage, memory_storage, s3_storage
from finora_server.interfaces.app import create_app
from helpers import ADMIN_PASSWORD, KEY_TEXT
from phone import Phone


@pytest.fixture(scope="session")
def s3_server():
    """A local S3 that lives in this process."""
    from moto.server import ThreadedMotoServer  # noqa: PLC0415 - takes seconds, and few tests need it

    server = ThreadedMotoServer(ip_address="127.0.0.1", port=0, verbose=False)
    server.start()
    host, port = server.get_host_and_port()
    yield f"http://{host}:{port}"
    server.stop()


@pytest.fixture(params=["memory", "folder", "s3"])
def storage(request, tmp_path):
    if request.param == "memory":
        return memory_storage()
    if request.param == "folder":
        return folder_storage(tmp_path)
    import boto3  # noqa: PLC0415 - as above

    endpoint, bucket = request.getfixturevalue("s3_server"), f"finora-{uuid.uuid4().hex[:12]}"
    access = {"aws_access_key_id": "test", "aws_secret_access_key": "test"}
    boto3.client("s3", endpoint_url=endpoint, region_name="us-east-1", **access).create_bucket(Bucket=bucket)
    return s3_storage(
        Settings(
            server_key=KEY_TEXT,
            storage="s3",
            s3_endpoint=endpoint,
            s3_region="us-east-1",
            s3_bucket=bucket,
            s3_access_key="test",
            s3_secret_key="test",
        )
    )


class World:
    """A running server, without a network: phones talk to it in memory. Its clock stands still until a test moves it."""

    def __init__(self, ctx, clock):
        self.ctx, self._clock = ctx, clock
        self.app = create_app(ctx)

    @property
    def time(self):
        return time.time()

    @time.setter
    def time(self, at):
        self._clock.move_to(at)

    def client(self, address="10.0.0.1"):
        return httpx2.AsyncClient(transport=httpx2.ASGITransport(self.app, client=(address, 1234)), base_url="http://testserver")

    def phone(self, name="Pixel 9", address="10.0.0.1"):
        phone = Phone(self.client(address), name)
        phone.KDF_MEMORY, phone.KDF_PASSES = LEAST_MEMORY_KIB, LEAST_PASSES
        return phone

    async def dump(self):
        """What somebody finds who gets hold of the server's records."""
        return await self.ctx.db.snapshot(self.ctx.settings.data_dir)

    async def user(self, login, name=None, address="10.0.0.1"):
        """Somebody with an approved account."""
        phone = self.phone(address=address)
        phone.code = await phone.register(login, f"password of {login}", name or login.title())
        assert await approve(self.ctx, phone.id)
        return phone


POSTGRES = os.environ.get("FINORA_TEST_DATABASE") or None
"""Such as postgresql://postgres:test@localhost:55432/postgres. With it everything is tested on PostgreSQL instead of SQLite."""


def pytest_asyncio_loop_factories(item):
    # On Windows only the usual loop can start a browser, and PostgreSQL needs the other one.
    return {"loop": asyncio.new_event_loop if item.get_closest_marker("browser") else new_loop}


def run_sql(url, *statements):
    with psycopg.connect(url, autocommit=True) as connection:
        for statement in statements:
            connection.execute(statement)


@pytest.fixture(scope="session")
def postgres(worker_id):
    """The address of a database of this process's own."""
    if POSTGRES is None:
        pytest.skip("FINORA_TEST_DATABASE says where a PostgreSQL is")
    own = sql.Identifier(f"finora_{worker_id}")
    drop = sql.SQL("DROP DATABASE IF EXISTS {} WITH (FORCE)").format(own)
    run_sql(POSTGRES, drop, sql.SQL("CREATE DATABASE {}").format(own))
    yield make_url(POSTGRES).set(database=f"finora_{worker_id}").render_as_string(hide_password=False)
    run_sql(POSTGRES, drop)


@pytest.fixture
def empty_postgres(postgres):
    run_sql(postgres, "DROP SCHEMA IF EXISTS finora CASCADE")
    return postgres


@pytest.fixture
def database_url(request):
    """For the settings: a PostgreSQL database without records when the tests run on one, else nothing."""
    if POSTGRES is None:
        return None
    url = request.getfixturevalue("postgres")
    with psycopg.connect(url) as connection:
        has_tables = connection.execute("SELECT 1 FROM pg_tables WHERE schemaname = 'finora' AND tablename = 'meta'").fetchone()
    if has_tables is not None:
        # Emptied, because making the tables again takes a second.
        tables = sql.SQL(", ").join(sql.Identifier("finora", table) for table in Base.metadata.tables if table != "meta")
        run_sql(
            url,
            sql.SQL("TRUNCATE {} RESTART IDENTITY").format(tables),
            "DELETE FROM finora.meta WHERE key NOT IN ('seq', 'epoch', 'oldest_reader')",
            "UPDATE finora.meta SET value = '0' WHERE key IN ('seq', 'epoch')",
        )
    return url


@pytest.fixture
def clock():
    with time_machine.travel(1_800_000_100, tick=False) as clock:
        yield clock


@pytest.fixture
async def world(tmp_path, database_url, clock):
    settings = Settings(
        server_key=KEY_TEXT,
        data_dir=tmp_path,
        database_url=database_url,
        admin_password=ADMIN_PASSWORD,
        registrations_per_day=1000,
        sign_in_per_hour=1000,
    )
    ctx = Context(settings, await Database.open(settings.where), memory_storage())
    made = World(ctx, clock)
    async with _running(made.app):
        yield made
    await ctx.db.close()


@pytest.fixture
async def friends(world):
    """Two people who have met."""
    anna, denys = await world.user("anna"), await world.user("denys")
    await denys.accept_friend(await anna.invite_friend())
    (item,) = await anna.inbox()
    anna.meet(item)
    await anna.close(item["seq"], "accepted")
    return anna, denys


@asynccontextmanager
async def _running(app):
    """The app's start and end in one task: pytest runs the two halves of a fixture in different ones."""
    started, done = asyncio.Event(), asyncio.Event()

    async def live():
        async with app.router.lifespan_context(app):
            started.set()
            await done.wait()

    task = asyncio.create_task(live())
    await asyncio.wait({task, asyncio.create_task(started.wait())}, return_when=asyncio.FIRST_COMPLETED)
    yield
    done.set()
    await task


class Claude:
    """Calls tools as Claude does. Gives a tool's text, or REFUSED and why."""

    def __init__(self, connection, tools):
        self._connection, self.tools = connection, tools

    async def __call__(self, tool, **arguments):
        result = await self._connection.call_tool(tool, arguments, raise_on_error=False)
        text = result.content[0].text
        return f"REFUSED: {text}" if result.is_error else text


@pytest.fixture
def claude(world):
    """Opens a connection with a key. The [Claude] it gives calls the tools."""

    def client(headers=None, timeout=None, auth=None, **_):
        transport = httpx2.ASGITransport(world.app)
        return httpx2.AsyncClient(transport=transport, headers=headers, timeout=timeout, auth=auth, follow_redirects=True)

    @asynccontextmanager
    async def connect(key):
        address = StreamableHttpTransport("http://testserver/mcp", auth=key, httpx_client_factory=client)
        async with Client(address) as connection:
            yield Claude(connection, await connection.list_tools())

    return connect
