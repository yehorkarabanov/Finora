# Finora server

An optional server for [Finora](../README.md) that you run yourself. The app works without it, and nothing on the phone depends
on it. With it you get:

- **Copies that only you can open.** Backups and a current copy of your data, encrypted on the phone before they leave it.
- **Claude, or another AI assistant with MCP.** "I was at a restaurant, 125.95, here is the receipt, Denys had the wine." It becomes a
  suggestion in the app. Nothing is written until you say yes.
- **Friends.** You add a debt, your friend gets "Is that right?" and confirms, corrects or declines it.
- **Shared events.** Everybody adds what they paid. Friends without Finora join through a Telegram bot.

> **State:** the server is complete and tested. The Android app can't talk to it yet, that is the next step. Until then
> [`demo/phone.py`](demo/phone.py) plays the phone.

## Try it in a minute

You need [uv](https://docs.astral.sh/uv/). This starts a server full of made-up people and deletes everything at the end:

```bash
cd server
uv run demo/run.py
```

- **The admin page:** <http://localhost:8081>, password `a demo password`
- **Claude Code as Anna:**

  ```bash
  claude mcp add --transport http finora-demo http://localhost:8080/mcp \
    --header "Authorization: Bearer fnra_004a2ee3a6654772_8aDWuL6Iv8BmpaD3aXMm29a5y3DBcmIJGFMqsdnqT9I"
  ```

These two are the same for everybody and open nothing but the made-up people. A real server makes its own.

## How it works

```
phone, Claude, friends ── https ──► the way in ──► the server ──► storage          encrypted copies
                                                       │
Telegram ◄──────────── the bot asks for messages ──────┴────────► its own records  a file, or a PostgreSQL that somebody provides
```

**The way in** depends on the machine, and the three are equally good to install:

- **A machine with a public address,** such as a rented server: Caddy, which is included, gets a certificate for your domain and
  renews it. Nobody else is in between.
- **A machine behind a router,** such as a Raspberry Pi at home: a Cloudflare Tunnel, so no port has to be opened.
- **A machine that already has a web server:** that one passes requests on.

## Who can see what

| | Storage and database providers | You, the admin | Somebody who changes the running program |
|---|---|---|---|
| Passwords, backups, debts and events between app users | no | no | no |
| The current copy and Claude's suggestions | no | no | only while Claude is asking something |
| An event with Telegram guests | no | no | only while a guest, or a phone in that event, is doing something in it |
| Logins, names, devices | no | yes | yes |
| Times, sizes, who is connected with whom | storage: times and sizes; database: all of it, without names | yes | yes |

Three things follow, and your friends should know them before they join:

- **Claude can't decrypt anything itself,** so the server opens your copy in memory for the length of a request. Somebody with full
  control of the machine could change the program and catch that moment. Without a Claude key it never happens. What Claude reads,
  Anthropic gets as well.
- **A Telegram guest's key is in their chat, not on the server.** It comes with the invitation, then with every button they press, and the server
  forgets it after the answer.
- **Telegram itself sees what a guest reads and writes,** as in any chat with a bot. That event only, never accounts or balances.

How it works: [docs/encryption.md](docs/encryption.md).

## Install

You need a machine with [Docker](https://docs.docker.com/engine/install/), version 27 or newer. The smallest rented server or a Raspberry Pi 3 with a
64-bit system is enough: the server takes 130 to 150 MB of memory, and is never allowed more than 320.

**1. Run the script**

```bash
curl -fsSLO https://raw.githubusercontent.com/yehorkarabanov/Finora/master/server/deploy/install.sh
sudo sh install.sh
```

It installs into `/opt/finora`, makes the secrets, starts the server and looks for an update every hour. It asks for the address your phone will use, and how
the world reaches the machine:

| Your machine | Answer | What you need |
|---|---|---|
| has a public IP address | 1 | A name that points to it, and ports 80 and 443 open. Add an `A` record for the domain, and an `AAAA` one if the machine has IPv6. The certificate comes by itself. |
| is behind a router | 2 | A domain at Cloudflare. [Make a tunnel](https://one.dash.cloudflare.com) with the public hostname pointing to `http://server:8080`, and paste its token. |
| already has a web server | 3 | Pass the address on to `127.0.0.1:8080`: [an example for nginx](docs/operations.md#behind-a-web-server-of-your-own). |

No domain? The name your provider gave the machine often works, and [DuckDNS](https://www.duckdns.org) has free ones. A bare IP address doesn't.

If you can choose, take the first: Cloudflare decrypts the traffic on its way, so it could read what Claude asks.

**Save `FINORA_SERVER_KEY` from `/opt/finora/.env` in your password manager.** Without it nobody can open the server's records.

**2. Choose where the copies are kept.** The default is a folder on the same machine, fine for trying it out. For real use take storage
that outlives the machine. Any S3-compatible service works. With [Backblaze B2](https://www.backblaze.com/cloud-storage) (10 GB free, no
card):

1. Create a private bucket, choose a region near you, and keep all versions of a file for 30 days. If somebody steals the storage key and
   deletes everything, you can still get it back.
2. Create an application key **for this bucket only**.
3. Fill in the `FINORA_S3_…` lines in `/opt/finora/.env` and set `FINORA_STORAGE=s3`.
4. Start it again and try it:

   ```bash
   cd /opt/finora
   sudo docker compose up -d
   sudo docker compose exec server finora-server check
   ```

Backblaze promises free requests only to accounts with a card. If the admin page says one day that the storage can't be reached, look at the limits of your account
there first. Nothing is lost meanwhile: the server saves its records as soon as it can, and phones send their copies again.

The server's own records, such as logins and what waits for whom, are a file on the machine with a copy in the storage. You can keep them in a
[PostgreSQL that somebody provides](docs/operations.md#a-database-that-somebody-provides) instead.

**3. Let people in.** Somebody registers in the app, and you approve them. The admin page listens only on the machine itself, so open it
through SSH and go to <http://localhost:8081>. Its password is `FINORA_ADMIN_PASSWORD` in `.env`.

```bash
ssh -L 8081:localhost:8081 you@your-machine
```

Or without the page: `sudo docker compose exec server finora-server approve anna`.

## Connect Claude

The app makes the key: Server > AI assistants > New key. It is shown once.

- **Claude Code:** `claude mcp add --transport http finora https://finora.example.com/mcp --header "Authorization: Bearer fnra_…"`
- **Claude on the web, desktop and phone:** Settings > Connectors > Add custom connector, with the address `https://finora.example.com/mcp` and
  the request header `Authorization: Bearer fnra_…`
- **Codex:** in `~/.codex/config.toml`, with the key in the variable `FINORA_KEY`

  ```toml
  [mcp_servers.finora]
  url = "https://finora.example.com/mcp"
  bearer_token_env_var = "FINORA_KEY"
  ```

A key can be made read-only. Removing it in the app stops it at once. ChatGPT needs another kind of sign-in (OAuth), which isn't built.

## The rest

- [Settings](docs/settings.md)
- [Running it: updates, moving, replacing secrets, what to do if one leaked](docs/operations.md)
- [How the encryption works](docs/encryption.md)
- [How the phone talks to it](docs/api.md), for whoever builds the app's side

## Working on it

```bash
uv run pytest                                                             # everything, on SQLite
uv run ruff check && uv run ruff format --check && uv run ty check        # every rule of both; exceptions say why
docker build -t finora-server:dev . && deploy/test.sh finora-server:dev   # installs, updates and rolls back for real
uv run demo/make_schemas.py                                               # after a change of what is sent
```

The same tests on PostgreSQL, where they make databases of their own:

```bash
docker run --rm -d -p 127.0.0.1:55432:5432 -e POSTGRES_PASSWORD=test postgres:18-alpine
FINORA_TEST_DATABASE=postgresql://postgres:test@127.0.0.1:55432/postgres uv run pytest
```

The records are described in `records.py` (SQLAlchemy). A change of them needs a migration (Alembic), and a test fails when the two differ:
`uv run demo/make_migration.py "guests have a colour"` writes one to read and correct. The rule for them is in
[`migrations/__init__.py`](src/finora_server/migrations/__init__.py): the version before has to work with the new tables, in case an update is taken back.

`contract/` is what the app and the server have to agree on: schemas, and examples that the tests of both are run against.
