# Working on the server

```bash
cd server
uv run demo/run.py     # a server full of made-up people, see the README; with --guest it opens the page inside Telegram
uv run pytest          # everything
```

## Where is what

The code is split by what it is about (domain-driven design). To change what the server **does**, open a domain. To change how it is **reached**, open an interface.

```
src/finora_server/
  domains/            what the server does. Knows nothing of HTTP, Telegram or MCP
    accounts/           people: connecting a phone, the admin's yes, a new phone in place of the old one
    inbox/              what waits for a phone, and what became of it
    friends/            invitations, messages about debts
    events/             shared events: who paid, who had what, who gives whom how much
    guests/             people from Telegram in an event
    assistants/         Claude's key, reading the extract (records/) and suggesting changes (suggestions/)
    push/               wakes the phones for which something is new
    journal/            numbers per day and errors, for the admin
    common/             money, text, errors, what they all use
    maintenance.py      the nightly cleaning, replacing the server key
  interfaces/         how it is reached
    api/                the app, by HTTPS: one file per domain
    mcp/                Claude and other assistants
    telegram/           the bot: chat, coming in, looking, adding
    miniapp/            the page that opens inside Telegram: an event, for guests
    admin/              the admin's page
    web/                what all addresses share: errors, headers, limits, and the colours and fonts of both pages
    app.py  cli.py      the public address put together; the commands
  infrastructure/     what it stands on: settings, encryption, database, Web Push, limits, translations, log
  contract/           formats shared with the phone
  locales/            Russian and Ukrainian
  context.py          what everybody works with: settings, database, limits, and who hears what is new
  run.py              starts all of it
```

Every domain looks the same: `models.py` has its tables, `schemas.py` what comes in and goes out, `service.py` what can be done.

**Dependencies go one way,** from the outside in: `interfaces` → `domains` → `infrastructure`. A domain knows only the domains listed below it in `pyproject.toml`, under
`[tool.importlinter]`, and none of them may import FastAPI, FastMCP or the Telegram library. `lint-imports` checks this, so the structure can't fall apart unnoticed.

Tests are in the same folders: `tests/domains`, `tests/interfaces`, `tests/infrastructure`. Beside them: `demo/` has a phone in Python and a Telegram in memory, which the tests use too;
`scripts/` writes files that are generated; `contract/` is what the app and the server have to agree on, with examples that the tests of both are run against.

## What does the work

Before writing something yourself, look whether one of these already does it.

| For | Library |
|---|---|
| HTTP, its checks and limits of size | [FastAPI](https://fastapi.tiangolo.com), [uvicorn](https://uvicorn.dev) |
| Claude and other assistants | [FastMCP](https://gofastmcp.com), also its keys and limits |
| Telegram | [python-telegram-bot](https://docs.python-telegram-bot.org), also its pauses and new tries |
| Who has opened the page inside Telegram | [init-data-py](https://github.com/nimaxin/init-data-py) checks Telegram's signature |
| Translations, dates, sizes | [Babel](https://babel.pocoo.org) and gettext |
| Tables and their changes | [SQLAlchemy](https://www.sqlalchemy.org), [Alembic](https://alembic.sqlalchemy.org) |
| Encryption | [cryptography](https://cryptography.io) |
| Waking phones (Web Push) | [http-ece](https://github.com/web-push-libs/encrypted-content-encoding) and [py-vapid](https://github.com/web-push-libs/vapid), the two that [pywebpush](https://github.com/web-push-libs/pywebpush) is made of. It would bring two more HTTP clients. [httpx](https://www.python-httpx.org) is here anyway |
| Settings | [pydantic-settings](https://docs.pydantic.dev/latest/concepts/pydantic_settings/) |
| Limits | [limits](https://limits.readthedocs.io) |
| What happens by itself | [APScheduler](https://apscheduler.readthedocs.io) |
| Commands | [Typer](https://typer.tiangolo.com) |
| Pages | [Jinja](https://jinja.palletsprojects.com), sessions from [Starlette](https://starlette.dev/middleware/); [htmx](https://htmx.org) in the page inside Telegram |

Written here, because nothing fits:

- **How a bill is split and settled** (`domains/events`). The app has the same rules, and both are tested with the same examples.
- **Who a phone is.** A random token that the phone makes itself. Libraries for accounts are about passwords, and here is none.
- **The log of requests.** uvicorn's has addresses and paths in it.

## Checks

GitHub runs all of these for every pull request:

```bash
uv run ruff check && uv run ruff format --check      # every rule there is; exceptions say why
uv run ty check                                      # types
uv run lint-imports                                  # the structure above
docker build -t finora-server:dev . && deploy/test.sh finora-server:dev   # installs, updates and rolls back for real
```

Some tests open the page inside Telegram in a real browser. They take the Chrome or Edge that is installed, and are skipped where there is none.

## The page inside Telegram

The server makes the HTML, and htmx puts it in its place. So the rules about money are in one place, `domains/events`, and the page's own script, `static/page.js`, only talks to
Telegram, opens and closes things and says who is asking. Its look follows the app's screens of an event: see [the design system](../../docs/ui-design-system.md). The colours are in
`interfaces/web/static/finora.css` and `light.css`.

htmx is a copy in this repository, so that the page needs nobody else and the image needs no Node.js. `package.json` says which version. After an update of it
`npm run vendor` puts the new file in its place; GitHub's checks compare the two.

## A text for people

Write it in English inside `_("…")`, in Python as well as in templates, with places like `%(name)s`. Then:

```bash
uv run pybabel -q extract -F pyproject.toml --sort-by-file --add-location=file --project=finora-server --version=1 -w 130 -o messages.pot .
uv run pybabel update --ignore-obsolete --ignore-pot-creation-date -N -w 130 -i messages.pot -d src/finora_server/locales
```

This adds it to `locales/ru/LC_MESSAGES/messages.po` and the Ukrainian one, where it waits for a translation. Any editor for `.po` files works, such as [Poedit](https://poedit.net).
They are compiled when the server starts. A test fails while something isn't translated.

A new language: `uv run pybabel init -i messages.pot -d src/finora_server/locales -l pl`, and its code in `LANGUAGES` in `infrastructure/i18n.py`.

## Something new for Claude

Whatever the app can do with records, Claude can suggest. [The list, and how to add to it](mcp.md) without making every conversation longer.

## A change of the tables

A change in a `models.py` needs a migration, and a test fails when the two differ. This writes one to read and correct:

```bash
uv run scripts/make_migration.py "guests have a colour"
```

The version before has to work with the new tables, in case an update is taken back. The rule for that is in
[`migrations/__init__.py`](../src/finora_server/infrastructure/database/migrations/__init__.py).

## A change of what is sent

`uv run scripts/make_schemas.py` writes `contract/openapi.json` and the schemas anew. `scripts/make_vectors.py` writes the examples of encryption, and changes only what is new there.
