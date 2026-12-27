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

It prints the address of the admin page, its password, and the command that connects Claude Code.

## Who can see what

| | Storage provider | You, the admin | Somebody who changes the running program |
|---|---|---|---|
| Passwords, backups, debts and events between app users | no | no | no |
| The current copy and Claude's suggestions | no | no | only while Claude is asking something |
| An event with Telegram guests | no | yes | yes |
| Logins, names, devices, times, sizes, who is friends with whom | sizes and times | yes | yes |

Two things follow, and your friends should know them before they join:

- **Claude can't decrypt anything itself,** so the server opens your copy in memory for the length of a request. Somebody with full
  control of the machine could change the program and catch that moment. Without a Claude key it never happens. What Claude reads,
  Anthropic gets as well.
- **A Telegram guest has no key,** so the server can read an event that has guests. That event only, never accounts or balances.

How it works: [docs/encryption.md](docs/encryption.md).

## Install

You need a machine with [Docker](https://docs.docker.com/engine/install/): a Raspberry Pi 3 or newer with a 64-bit system is enough. The server
takes about 100 MB of memory.

**1. Get the files and make the secrets**

```bash
sudo mkdir -p /opt/finora && cd /opt/finora
base=https://raw.githubusercontent.com/yehorkarabanov/Finora/master/server/deploy
sudo curl -fsSLO "$base/compose.yaml" -O "$base/Caddyfile" -O "$base/update.sh" \
  -O "$base/finora-update.service" -O "$base/finora-update.timer"
sudo chmod +x update.sh
docker run --rm ghcr.io/yehorkarabanov/finora-server init --url https://finora.example.com | sudo tee .env >/dev/null
sudo chmod 600 .env
```

**Save `FINORA_SERVER_KEY` from `.env` in your password manager.** Without it nobody can open the server's records.

**2. Choose how the world reaches it** with `COMPOSE_PROFILES` in `.env`:

| Your machine | Setting | What else |
|---|---|---|
| has its own address and a domain | `caddy` | Open ports 80 and 443. The certificate comes by itself. |
| is at home behind a router | `tunnel` | In [Cloudflare](https://one.dash.cloudflare.com) make a tunnel with the public hostname pointing to `http://server:8080`, and put its token in `TUNNEL_TOKEN`. |
| already has a web server | leave it out | Point that server to `127.0.0.1:8080`. |

Caddy on your own machine is the more private choice: Cloudflare decrypts the traffic on its way, so it could read what Claude asks.

**3. Choose where the copies are kept.** The default is a folder on the same machine, fine for trying it out. For real use take storage
that outlives the machine. Any S3-compatible service works. With [Backblaze B2](https://www.backblaze.com/cloud-storage) (10 GB free, no
card):

1. Create a private bucket, choose a region near you, and keep all versions of a file for 30 days. If somebody steals the storage key and
   deletes everything, you can still get it back.
2. Create an application key **for this bucket only**.
3. Fill in the `FINORA_S3_…` lines in `.env` and set `FINORA_STORAGE=s3`.

Backblaze promises free requests only to accounts with a card. If the admin page says one day that the storage can't be reached, look at the limits of your account
there first. Nothing is lost meanwhile: the server saves its records as soon as it can, and phones send their copies again.

**4. Start it, with updates every hour**

```bash
sudo ./update.sh
docker compose exec server finora-server check
sudo cp finora-update.service finora-update.timer /etc/systemd/system/
sudo systemctl enable --now finora-update.timer
```

**5. Let people in.** Somebody registers in the app, and you approve them. The admin page listens only on the machine itself, so open it
through SSH and go to <http://localhost:8081>:

```bash
ssh -L 8081:localhost:8081 you@your-machine
```

Or without the page: `docker compose exec server finora-server approve anna`.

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
uv run pytest            # everything, half a minute
uv run ruff check && uv run ruff format --check && uv run pyright
docker build -t finora-server:dev . && deploy/test.sh finora-server:dev   # installs, updates and rolls back for real
uv run demo/make_schemas.py                                               # after a change of what is sent
```

`contract/` is what the app and the server have to agree on: schemas, and examples that the tests of both are run against.
