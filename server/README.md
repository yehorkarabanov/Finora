# Finora server

An optional server for [Finora](../README.md) that you run yourself. The app works without it, and nothing on the phone depends
on it. It is a postman: everybody's records stay on their own phone, and the server carries what the phones say to each other. With it you get:

- **Friends.** You split a bill, and your friend gets "Restaurant, your part 44.95. Is that right?" They accept, correct or decline it, and you hear the answer.
- **Claude, or another AI assistant with MCP.** "I was at a restaurant, 125.95, here is the receipt, Denys had the wine." It becomes a
  suggestion in the app. Nothing is written until you say yes.
- **Shared events.** Everybody adds what they paid. Friends without Finora join through a Telegram bot, and see the event there on a page that looks like
  the app's.

> **State:** the server is complete and tested. The Android app can't talk to it yet, that is the next step. Until then
> [`demo/phone.py`](demo/phone.py) plays the phone.

## Try it in a minute

You need [uv](https://docs.astral.sh/uv/). This starts a server full of made-up people and deletes everything at the end:

```bash
cd server
uv run demo/run.py
```

- **The admin page:** <http://localhost:8081>, password `a demo password`
- **Claude Code as Anna,** in a second terminal:

  ```bash
  claude --strict-mcp-config --mcp-config demo/claude.json
  ```

  Ask "Who owes me money?" or tell it about a bill. This Claude has Finora only until you close it, nothing is added to your settings.
- **The event as a friend sees it inside Telegram:** `uv run demo/run.py --guest` opens the page in your browser.

The password and the key are the same for everybody and open nothing but the made-up people. A real server makes its own.

## How it works

```
phones, Claude ── https ──► the way in ──► the server ──► one file: what isn't delivered yet, shared events,
                                              │                      what Claude may read. All of it encrypted
Telegram ◄──── the bot asks for messages ─────┤
phones ◄────── Google passes on "look" ───────┘
```

A message is deleted as soon as the other phone has it. No phone has to keep a connection open: the server wakes it through the channel that Android has open anyway,
which costs next to no battery.

**The way in** depends on the machine, and the three are equally good to install:

- **A machine with a public address,** such as a rented server: Caddy, which is included, gets a certificate for your domain and
  renews it. Nobody else is in between.
- **A machine behind a router,** such as a Raspberry Pi at home: a Cloudflare Tunnel, so no port has to be opened.
- **A machine that already has a web server:** that one passes requests on.

## Who can see what

| | Somebody with the server's file | You, the admin | Somebody who changes the running program |
|---|---|---|---|
| Debts and events between app users | no | no | no |
| What Claude may read, and its suggestions | no | no | only while Claude is asking something |
| An event with Telegram guests | no | no | only while a guest, or a phone in that event, is doing something in it |
| Names | no | yes | yes |
| Who is connected with whom, times, sizes | yes | not on the admin page | yes |

Three things follow, and your friends should know them before they join:

- **Claude can't decrypt anything itself,** so the server opens an extract of your records in memory for the length of a request: names, balances and the last year. Somebody with full
  control of the machine could change the program and catch that moment. Without a Claude key it never happens. What Claude reads,
  Anthropic gets as well.
- **A Telegram guest's key is in their chat, not on the server.** It comes with the invitation, then with every button they press, and the server
  forgets it after the answer.
- **Telegram itself sees what a guest reads and writes,** as in any chat with a bot. That event only, never accounts or balances.

How it works: [docs/encryption.md](docs/encryption.md).

## Install

You need a machine with [Docker](https://docs.docker.com/engine/install/), version 27 or newer. The smallest rented server or a Raspberry Pi 3 with a
64-bit system is enough: the server takes about 170 MB of memory, and is never allowed more than 320.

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

If you can choose, take the first: Cloudflare decrypts the traffic on its way, so it could read what Claude asks and what Telegram guests see.

**2. Let people in.** Somebody connects in the app, and their phone shows a code. You compare it and approve them. The admin page listens only on the machine itself, so
open it through SSH and go to <http://localhost:8081>. Its password is `FINORA_ADMIN_PASSWORD` in `/opt/finora/.env`.

```bash
ssh -L 8081:localhost:8081 you@your-machine
```

Or without the page: `sudo docker compose exec server finora-server users` shows who waits, and `… finora-server approve 3F9-A1C` lets them in.

There is nothing to back up: [why, and how to move to another machine](docs/operations.md#what-it-keeps-and-copies-of-it).

## Let friends in through Telegram

1. Write `/newbot` to [@BotFather](https://t.me/BotFather) and choose a name. It answers with a token.
2. Put the token in `/opt/finora/.env` as `FINORA_TELEGRAM_TOKEN` and run `sudo docker compose up -d` in that folder.

Whoever creates an event in the app can invite people with a link then. They add purchases by writing to the bot, or with its button **Open the event**: a page
inside Telegram with who owes whom, all purchases, exact shares and money paid back. There is nothing to set up for the page. It only needs the server to
have an `https://` address.

## Connect Claude

The app makes the key: Server > Claude > New key. It is shown once. There is one key for all your assistants, and it can read and suggest everything.

- **Claude Code:** `claude mcp add --transport http finora https://finora.example.com/mcp --header "Authorization: Bearer fnra_…"`
- **Claude on the web, desktop and phone:** Settings > Connectors > Add custom connector, with the address `https://finora.example.com/mcp` and
  the request header `Authorization: Bearer fnra_…`
- **Codex:** in `~/.codex/config.toml`, with the key in the variable `FINORA_KEY`

  ```toml
  [mcp_servers.finora]
  url = "https://finora.example.com/mcp"
  bearer_token_env_var = "FINORA_KEY"
  ```

Then ask "What did I spend this month?", or give it a receipt and say who had what. What it suggests waits in the app for your yes.
[What it can do, and what it can't](docs/mcp.md).

A new key stops the old one at once. ChatGPT needs another kind of sign-in (OAuth), which isn't built.

## The rest

- [Settings](docs/settings.md)
- [What Claude can do](docs/mcp.md): the tools, what is left out, how to add a feature
- [Running it: updates, moving, replacing secrets, what to do if one leaked](docs/operations.md)
- [How the encryption works](docs/encryption.md)
- [How the phone talks to it](docs/api.md), for whoever builds the app's side
- [Working on the server](docs/development.md): what is in which folder, the libraries, checks, translations, changes of the tables
