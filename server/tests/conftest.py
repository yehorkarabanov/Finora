import asyncio
import contextlib
import sqlite3
import time
from contextlib import asynccontextmanager

import httpx2
import pytest
import time_machine
from fastmcp import Client
from fastmcp.client.transports import StreamableHttpTransport

from finora_server.context import Context
from finora_server.domains.accounts.service import approve
from finora_server.infrastructure.config import Settings
from finora_server.infrastructure.database.engine import Database
from finora_server.interfaces.app import create_app
from helpers import ADMIN_PASSWORD, KEY_TEXT
from phone import Phone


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

    def phone(self, address="10.0.0.1"):
        return Phone(self.client(address))

    async def user(self, name, address="10.0.0.1"):
        """Somebody whom the admin has let in."""
        phone = self.phone(address)
        await phone.connect(name)
        assert await approve(self.ctx, phone.id)
        return phone

    def dump(self, *, settled=False):
        """What somebody finds who gets hold of the server's folder. [settled] is without what SQLite has still to tidy up."""
        if settled:
            with contextlib.closing(sqlite3.connect(self.ctx.settings.database_path)) as connection:
                connection.execute("PRAGMA wal_checkpoint(TRUNCATE)")
        return b"".join(file.read_bytes() for file in self.ctx.settings.data_dir.rglob("*") if file.is_file())


@pytest.fixture
def clock():
    with time_machine.travel(1_800_000_100, tick=False) as clock:
        yield clock


@pytest.fixture
async def world(tmp_path, clock):
    settings = Settings(server_key=KEY_TEXT, data_dir=tmp_path, admin_password=ADMIN_PASSWORD, registrations_per_day=1000)
    ctx = Context(settings, await Database.open(settings.database_path))
    made = World(ctx, clock)
    async with _running(made.app):
        yield made
    await ctx.db.close()


@pytest.fixture
async def friends(world):
    """Two people who have met."""
    anna, denys = await world.user("Anna"), await world.user("Denys")
    await denys.accept_friend(await anna.invite_friend())
    await anna.receive()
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
