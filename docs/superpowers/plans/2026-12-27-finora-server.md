# Finora server: implementation plan

> **For agentic workers:** use superpowers:executing-plans to work through the tasks. The owner gave full freedom on 2026-12-27 and asked
> for one PR at the end, so the plan is carried out without a stop for review.

**Goal:** the whole server side of the [spec](../specs/2026-12-27-finora-server-design.md): connecting, messages between friends, shared events, the Telegram bot,
Claude's tools, pushes, the admin page, and unattended updates.

**The second design (2026-12-29).** Tasks 1 to 20 built the first one, with encrypted copies in S3 and accounts with passwords. Tasks 21 to 26 take the copies out and make the
server a postman. Where an earlier task says something else, the later one counts.

**Architecture:** one asyncio process. FastAPI serves the app's API and mounts FastMCP; the admin page listens on a second port. All records are in one SQLite file. What
people write to each other is encrypted on their phones.

**Tech stack:** Python 3.14, uv, FastAPI, FastMCP 4, `cryptography`, `http-ece` and `py-vapid`, SQLAlchemy and Alembic over SQLite, python-telegram-bot, Babel, `limits`, APScheduler, Typer,
Jinja2. Tests: pytest, a fake Telegram, a push service that lives in the test. Checks: ruff and ty with every rule on, import-linter for the structure.

**Not in this branch:** the Android app. A reference phone in Python (`server/demo/phone.py`) stands in for it in the tests and is the example to port.

## Global constraints

- Nothing outside this machine is contacted, in tests or in the demo.
- Memory of the container: at most 320 MB, usually 170. No Redis, no broker, no second service.
- Amounts are whole minor units everywhere, as in the app. Never a float.
- Readable user data is never written to disk or a log. Names of people are sealed with the server's key.
- No program prints a secret.
- Every limit and switch is a setting with a safe default.
- Nothing is written to a user's records by the server: it only passes things on.

## Review focus

1. A phone repeats a request after a lost answer: one record, not two. Also when the message was delivered and forgotten in between.
2. Two phones with the same connection after a restore: the new one takes over, the old one is told.
3. A push address that points into the server's own network: refused, never called.
4. Claude names a person who exists twice, or an amount that doesn't add up: a question or the difference, never a guess.
5. Text from receipts and friends ends up in Claude's context, Telegram and the admin page: it must stay text (escaping, one line, limits).

## Files

```
server/
  src/finora_server/   domains/  interfaces/  infrastructure/  contract/  locales/     see server/docs/development.md
  contract/            *.schema.json  openapi.json  *-examples.json  crypto-vectors.json   for the app and its tests
  demo/                run.py  phone.py  sample.py  fake_telegram.py
  scripts/             make_schemas.py  make_vectors.py  make_migration.py
  deploy/              install.sh  compose.yaml  Caddyfile  update.sh  finora-update.service  finora-update.timer  test.sh
  tests/  docs/  Dockerfile  README.md
```

## Tasks

Each ends with its tests green, the checkers clean, and a commit.

- [x] **1. Building blocks.** `crypto.seal(key, plain, context) -> bytes`, `unseal(...)` (raises `UnsealableError`), `derive(secret, context)`, `password_keys(password, kdf)`;
  `Limits.hit(rule, subject)`; `Settings`. Tests: another context, key or a flipped byte doesn't open; vectors are stable; a limit recovers with time.
- [x] **2. Storage.** `Storage.put/get/delete/objects`, `open_storage(settings)`. The same tests run against memory, a folder and moto's S3.
- [x] **3. Database and mirror.** `Database.tx()` counts every change; `Mirror` restores, takes over, uploads, keeps 7 daily versions. Tests: an empty machine
  gets everything back; an older server stops writing; a wrong key or another server's storage refuses to start; storage down and back.
- [x] **4. Accounts.** Registration, approval, sign-in, recovery, password change, devices, deletion. Tests: answers for an unknown login and a wrong password
  are the same; a growing delay that locks nobody out; one user never reaches another's data (every route).
- [x] **5. Copies and the queue.** Sync copy with one publishing phone, backups with `retention.keep(...)`, quota, inbox. Tests: 7 daily, 4 weekly, 6 monthly, 5 by
  hand; a repeated upload; a second phone.
- [x] **6. Contract and money.** `contract/*`, `split.divide(total, parts, payer)`, `settle.fewest(balances)`. `split-examples.json` is tested here **and by the app's own
  `EventAnswerReader` and `SplitCalculator`** in a Kotlin test.
- [x] **7. MCP.** The gate (key, limits, usage), eight tools, compact answers. Tests: the restaurant example gives 52.00 / 44.95 / 29.00 in one suggestion;
  the tools take at most 2,500 tokens; an ambiguous name; a removed key; a read-only key; old data after an import.
- [x] **8. Friends.** Invitations with a proof the server can't forge, messages with an id of their own.
- [x] **9. Shared events and Telegram.** Entries under the event's key; guests; the bot in English and Russian. Tests with a fake Telegram: join, add, see balances, two events, removed.
- [x] **10. Admin page.** Own port, own password, users, usage, health; light, dark, phone width, English and Russian.
- [x] **11. Running it.** Image, Compose, Caddy, tunnel, update with rollback, a `check` command, guide. Tested with a real container: memory, wiped machine, a bad
  image that rolls back.
- [x] **12. CI.** Tests, image for two processors, nightly rebuild and scan, Dependabot with a cooldown, auto-merge only after the server's tests; the app's tests stay out of it.
- [x] **13. Demo, screenshots, PR.**

After the owner's review:

- [x] **14. A real database layer.** SQLAlchemy and Alembic instead of SQL by hand; `FINORA_DATABASE_URL` for a PostgreSQL. The whole suite runs on both. Tests: moving there and back;
  two different servers' records are never mixed; a PostgreSQL that goes away; names unreadable in its tables; a password never in an error.
- [x] **15. Guests' events encrypted.** The server has the event's key locked, and what unlocks it is in the guest's chat. Tests: nothing readable in the records with an event with guests, nor with the server's key.
- [x] **16. A machine with a public address.** `install.sh` with three equal ways in; Caddy tested in the container test; IPv6 callers keep their addresses.
- [x] **17. No secret is printed, stricter checks.** `init` is gone; ruff and ty with every rule on, in CI.

After the owner's second review:

- [x] **18. Libraries instead of our own code.** Telegram through python-telegram-bot, translations through gettext and Babel, limits through `limits`, timed work through APScheduler, commands
  through Typer, and what FastAPI, Starlette, FastMCP and uvicorn already have. What stays our own, and why, is in `server/docs/development.md`.
- [x] **19. A structure by domain.** Domains, interfaces and infrastructure, tests in the same folders, and import-linter in CI to keep it so.

After the owner's third review:

- [x] **20. The event as a page inside Telegram.** What a guest may do moves from the bot into `domains/guests/taking_part.py`, and the bot and the page both use it. The page is HTML from the
  server with htmx; colours and fonts are shared with the admin page. Tests: forged, old and foreign signatures and tickets, every address without them, exact shares to the cent, a form sent twice,
  others' entries, a settled event, nothing private in the log, and the page in a real browser with its script.

After the redesign of 2026-12-29:

- [x] **21. No copies, no storage.** `domains/copies`, `infrastructure/{storage,mirror}.py`, PostgreSQL, their settings, tests and packages go. `Database.open(path)`; the tables are described
  anew in migration `0001`, because nobody has run the old ones. Test: nothing readable in the file; a newer file is refused.
- [x] **22. Connecting without a password.** The phone makes its token, so asking again after a lost answer makes no second person: `connect(ctx, NewPerson(name, identity_key, token), address)
  -> Connection(id, code)`, `take_over(ctx, who, token)`, `delete_user(ctx, user_id)`. One phone per person, `code` is what the admin compares. Tests: waiting, approved, blocked; the old token stops
  after `take_over`; every address without a token.
- [x] **23. One key for Claude, and the extract.** `PUT /v1/ai-key` replaces the key and deletes the extract; `PUT /v1/extract` takes at most 2 MB, encrypted with
  `derive(secret, "ai/data")`. Tests: the restaurant example; the old key stops at once; an extract of the old key is refused; `context` says since when there are records.
- [x] **24. Delivered is forgotten.** `close(ctx, user_id, [Closed(seq, "delivered" | "accepted" | "declined")])` takes several at once, empties the messages and leaves id, kind and times for 30 days.
  Events go 180 days after their last entry. Messages say what kind of record they are (`expense` or `transfer`). Tests: sent again after delivery, an event that is used stays.
- [x] **25. Push.** `PUT /v1/me/push {endpoint, p256dh, auth}`, `GET /v1/server` has `push_key`. `domains/push` hears about new messages and entries and says "look" through `http-ece`, `py-vapid` and
  `httpx`: `pywebpush` is made of the first two and would bring two more HTTP clients. Tests, with a push service in the test: it can be decrypted with the phone's key and says nothing private; 410
  forgets the address; an address off the list is refused; 503 is tried again.
- [x] **26. A dry admin page, guide, PR.** Counts per day, what waits, the latest messages by kind and state, errors by place. Tests: no name of a friend and no amount on the page; an error in a
  tool shows up. README, docs, `install.sh`, the container test and the pictures of the PR follow.
