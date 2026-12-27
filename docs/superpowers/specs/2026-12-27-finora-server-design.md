# Finora server

Epic: #136. Size: several projects, built one after another (see [Order of work](#order-of-work)). This document fixes what
they share, and describes parts 1 to 3 in full. Friends' debts, shared events and the Telegram bot are outlined here and get
their own specs. Discussed with the owner on 2026-12-27. Points marked *(my call)* were not discussed; check those first.

**State on 2026-12-27:** the whole server side is built, also parts 4 and 5, whose formats are in `server/contract`. The app's side of every part is still
to do. What turned out differently is corrected below and marked *(changed while building)*. What the owner asked for after seeing it is marked *(owner's review)*: a server with
a public address is as good a place as a Raspberry Pi, the records can be in a database that somebody provides, and events with Telegram guests are encrypted too. How to install and run it: [`server/README.md`](../../../server/README.md).

## Intent

Three things can't be done on one phone: dictating a purchase to an AI assistant, keeping a debt the same for two people,
and filling an event together. A small optional server makes them possible.

Finora stays offline first. The server is off by default, no existing feature depends on it, and losing it loses nothing
that is on the phone.

## Goals

- One account for everything: copies of the data, Claude, friends.
- Data is encrypted before it leaves the phone. Neither the storage provider nor the admin can read it. What a changed program could do is in
  [Who can see what](#who-can-see-what).
- Claude can read and change everything the user can, and **nothing is written without the user's yes in the app**.
- The machine is disposable: nothing on it is the only copy.
- It runs anywhere Docker runs, within 384 MB of memory.
- Security updates install themselves.

**Non-goals:** Redis, a message broker, P2P; many servers at once; the same account edited on two phones (#147); accounting on
the server; instant push (#143); ChatGPT, which needs another kind of sign-in (see [Later](#later)).

**Anti-goals:** a feature that stops working without the server; a promise of privacy that isn't true; a second
implementation of Finora's money rules.

## Who can see what

| | Storage provider | Admin, with the machine's files and secrets | Someone who changes the running program |
|---|---|---|---|
| Password, recovery code | no | no | no |
| Backups | no | no | no |
| Sync copy, Claude's suggestions | no | no | **only while Claude is making a request** |
| Debts and events shared between app users | no | no | no |
| Events shared with Telegram guests *(owner's review)* | no | no | **only while a guest, or a phone in that event, is doing something in it** |
| Login, devices, times, number of Claude's requests, who is linked with whom | sizes and times only | yes | yes |

Two honest limits, which the app has to state where the user switches these things on:

- **Claude.** Claude can't decrypt anything itself, so the server opens the sync copy in memory for the length of a request.
  Nothing readable is written anywhere. But someone with full control of the machine, which includes the owner of a borrowed
  virtual machine, could change the program and catch the key. Without a Claude key this never happens. What Claude reads,
  Anthropic gets as well.
- **Telegram.** A guest's chat has the event's key: it comes with the invitation, and then with every button they press. The server uses it for one answer
  and forgets it, so its records open nothing. But a changed program could catch it, as with Claude, and Telegram itself sees what a guest reads and writes. Only
  that event: its purchases and names, never accounts or balances. *(owner's review; at first the server kept the key)*

## Approaches

**Encryption with access for Claude**
1. **A key ring, where each key opens only what it must** (chosen). The password opens everything on the phone. Claude's
   key opens the sync copy and nothing else.
2. The server holds the key and decrypts when needed. Simpler, but the admin could read friends' finances. Rejected.
3. Full end-to-end encryption with the MCP server on the user's own computer. The strongest, but useless from a phone.

**Where the server's own records live** (logins, wrapped keys, the queue)
1. **A small SQLite file, copied encrypted to the storage after every change** (chosen as the default). Real transactions, and the machine can
   be thrown away.
2. Every record as an object in the storage. No file at all, but debts need several records changed together, which this
   storage can't do.
3. A PostgreSQL that somebody provides. One more company, account and limit, but no file to look after. **Possible with one setting** *(owner's review)*: the records
   move there and back by themselves, and names in them are encrypted, because the provider can read its database.
4. Litestream instead of our own copying. The usual tool, but since version 0.5 it [no longer encrypts](https://litestream.io/docs/migration/), and it would be
   a second program in the container. Ours is well under a few megabytes, and one encrypted upload per change is simpler.

**How Claude signs in**
1. **A key made in the app** (chosen). Claude [accepts a key in a request header](https://claude.com/docs/connectors/custom/add-unlisted.md)
   on every plan, and coding agents take one too. On Team and Enterprise plans the whole organization would share the key, so
   the app warns about it.
2. Our own OAuth server. FastMCP [advises most projects against it](https://gofastmcp.com/docs/servers/auth/full-oauth-server.md).
   Postponed until ChatGPT is wanted.

**How Claude's changes arrive**
1. **As suggestions confirmed in the app** (the owner's choice).
2. Written at once, with an undo. Rejected by the owner.

## The key ring

```
password ──────┐
recovery code ─┴─ account key ─┬─ sync key ─────── sync copy, Claude's suggestions
                               ├─ backup key ───── backups
                               └─ identity key ─── messages between friends
Claude's key ───────────────────── sync key only
```

- The phone makes every key. The server stores only wrapped (encrypted) ones.
- **The password never leaves the phone.** From it the phone derives two unrelated values: one proves the login, the other opens the
  account key. The server gets only the first and stores a hash of it.
- **Claude's key** is 256 random bits, shown once. The server stores a hash to recognize it, and the sync key wrapped with it.
- Because each kind of data has its own key, Claude's key can't open a backup even if it leaks.
- **Removing a Claude key** also replaces the sync key: the phone makes a new one and uploads the copy again. Suggestions
  that still wait are picked up first, and Claude's other keys keep working.
- **Password changed:** the account key is wrapped again and the other devices are signed out. If the user says that the
  password was stolen, the keys are replaced too. *(my call)*
- **Password forgotten:** a phone that is still signed in can set a new one, after the app lock. Otherwise the recovery code,
  shown once at registration, does it. **Without both, the copies on the server can't be opened by anybody.** Registration
  says so before it finishes, and asks to save the code.
- The password has at least 12 characters, and the app suggests a generated one. *(my call)* Someone who steals the storage can
  try passwords offline; this and a slow derivation are the only defense.

**Algorithms** *(my call)*: Argon2id (64 MB, 3 passes) for passwords, HKDF-SHA256 to derive, AES-256-GCM to encrypt with a
random nonce per object, X25519 between friends. Android 13, Finora's minimum, has the parts for all but Argon2id. On the server they come from
Python's `cryptography`, which FastMCP brings anyway. Nothing is written by hand, and the format is what AES-GCM gives. It starts with a version byte. The
phone refuses derivation settings weaker than its own minimum, so a hostile server can't ask for easy ones.

On the phone, the account key and the session are kept behind the Android Keystore and left out of Android's own backup.

## Two copies

| | Backup | Sync copy |
|---|---|---|
| Purpose | get everything back | what Claude and later other devices work with |
| Contents | the whole database, as in today's backup file | current accounts, categories, tags, transactions with shares, events, schedules |
| Opened by | password or recovery code | the same, and Claude's key |
| Changed | never; only added and expired | replaced after every change |

**Backups**
- One a day when something changed, and by hand at any time.
- Kept: 7 daily, 4 weekly, 6 monthly, and the last 5 made by hand. *(my call)* The server expires them by date without opening them.
- The wrapped account and backup keys lie next to the backups, so **a backup and the password are enough even if the server is
  gone**.
- Restoring uses today's import with its checks. On a new phone: address, login, password, choose a copy.
- The setup guide tells to turn on versioning in the bucket, so a deleted copy can be recovered for 30 days. *(my call)*

**Sync copy**
- A documented JSON format with its own version, not Finora's database, so a change of the database doesn't break the server.
- The phone sends it whole. Measured with 10,000 made-up transactions: 0.5 MB encrypted, 25 ms to open on a PC. A Raspberry Pi 3
  will be several times slower, which is still fine.
- Sent within a minute after a change while the app is open, and in the background otherwise.
- **One phone publishes it.** Another phone that signs in and restores becomes the publishing one, and the old one says so.
- It has an id that changes when the phone's data is replaced (import, "delete all data"). A suggestion made for older data can
  add, but not edit or delete, because record numbers may mean something else now.

Space per user is limited to 100 MB, so 10 GB is enough for about a hundred people.

## Suggestions

Everything that wants to change a user's records waits in one queue on the server: Claude's changes now, friends' debts and
invitations later. This is the message broker of the original idea, as a table.

1. Claude calls a tool. The server checks the request against the sync copy, encrypts the suggestion and puts it in the queue.
2. The phone picks it up when the app opens, and every 15 minutes in the background, the shortest period Android allows.
3. The phone shows it. **The user confirms, edits or declines.**
4. The phone writes it through the same code as a hand-made entry, uploads the new sync copy and closes the suggestion.

If the server is unreachable, the phone tries again later and says nothing until the user looks at the Server screen.

**On the phone** it works like today's payment suggestions from Google Wallet, in the same list:

```
Claude suggests                        SUGGESTIONS                           Confirm all
Taxi · 35.00 zł                        Restaurant           125.95 zł        from Claude
[ Add ]  [ Open ]                        My share 52.00 · Denys 44.95 · Vadym 29.00
                                       Taxi                  35.00 zł        from Claude
                                       Coffee   15.00 → 18.00 zł             from Claude, change
                                       Cinema                40.00 zł        from Google Wallet
```

- Several at once make one notification: "Claude suggests 4 changes". On a locked phone it shows no names or amounts.
- A tap opens the ordinary form, filled in. Saving it is the confirmation.
- A change shows old and new values. A deletion lists what will change, as deleting does today.
- If the record was changed after Claude saw it, the suggestion says so and "Confirm all" skips it.
- **One purchase, two sources:** if Google Wallet already suggested or the user already recorded the same amount around that time,
  the suggestion says so and is left out of "Confirm all". *(my call)*
- An unanswered suggestion disappears after 30 days, as payments do.

## MCP

The owner's typical request: *"I was at a restaurant, we ate for 125.95. Here is the receipt. I had the chicken with potatoes and a
cola, Denys had chips and wine, Vadym a burger. Split it and write it down."*

Claude reads the photo itself; the server never gets it. Then two calls:

```
context()
→ accounts: Main card PLN, Cash PLN … | people: Denys, Vadym … | categories: Restaurants, Taxi …

save_transaction(kind="expense", amount="125.95", account="Main card", category="Restaurants",
  split=[{what:"chicken, potatoes, cola", amount:"52.00", for:{Me:1}},
         {what:"chips, wine",             amount:"44.95", for:{Denys:1}},
         {what:"burger",                  amount:"rest",  for:{Vadym:1}}])
→ Suggested, waits in the app. Restaurant 125.95 zł: Me 52.00, Denys 44.95, Vadym 29.00
```

In Finora this is **one expense with shares inside**, so half of it can't be created or left behind.

| Tool | What it does |
|---|---|
| `context` | names of accounts, people, categories, tags and open events, currencies, today's date |
| `find` | transactions and suggestions by text, dates, account, person, category, event, state; details by id |
| `summary` | totals by category, month, account, person or tag; balances |
| `save_transaction` | adds or changes an expense or income: split, several paying accounts, "Vadym paid" |
| `save_transfer` | adds or changes a transfer, including paying back a debt |
| `save_event` | adds or changes an event, its people, others' purchases, and who had what |
| `save_setup` | adds or changes an account, debt, category, tag or recurring payment |
| `delete` | deletes a record, or withdraws a suggestion that still waits |

**Few tokens**
- Eight tools with short descriptions, together about 7,300 characters, which is roughly 2,000 tokens. A test keeps them below 8,000 characters.
- Answers are short lines, not JSON. `find` gives 20 rows, then asks to narrow the search. Totals come from `summary`, not from
  reading a hundred rows.
- Names are accepted as well as ids. An ambiguous name returns the candidates. An unknown person becomes a new debt, marked
  "new", as in the app's form.

**Right amounts**
- **Claude says who had what, Finora calculates,** as in the AI answer for events. Parts have to add up to the total, or the call
  fails with the difference.
- The amounts in the answer are a preview made by the server. The phone's calculation is what gets written. One file of examples
  tests both, so they can't drift apart.
- A similar existing record is mentioned in the answer, so Claude can ask before adding it twice.

**Safety**
- Read and write are marked in the tools, so Claude asks as its user configured. A key can be made read-only. *(my call)*
- Text on a receipt or in a friend's note may try to give Claude orders. The tools can't send data anywhere, and every change needs
  a yes, so the worst case is a strange suggestion.
- Each key has a name ("Claude", "Codex"), the time of its last use and a button to remove it.

## Accounts

- Registration only in the app: server address, login, password, a name that friends will see. No email.
- It waits for the admin's approval. At most 20 wait at once, and they expire in 14 days. *(my call)*
- Each device has its own session, a random token of which the server stores a hash. It can be ended from another device and
  ends by itself after 90 days without use.
- Wrong login and wrong password get the same answer, in the same time.

**Admin page:** approve, block and delete users; devices, last sign-in, space, number of Claude's requests per day, state of the
storage and of the last update. It never shows contents, because it can't. It has its own password, unrelated to any Finora account,
and listens only on the machine itself (opened through SSH). A setting can put it on the internet. *(my call)*

## Limits

Counted in the server's memory, since there is one process. All of them can be changed in the settings. *(my call for the numbers)*

| What | Limit |
|---|---|
| Sign-in per login and address | 5 wrong passwords in 15 minutes; the right one makes them forgotten |
| Sign-in per login from everywhere | after 300 wrong passwords in an hour none is taken for that login until it stops, or guessing from many addresses would have no limit. Signed-in phones go on, and the recovery code still works *(changed while building)* |
| Sign-in per address | 20 per hour |
| Registration per address | 3 per day |
| App per device | 120 requests per minute |
| Claude | 60 requests per minute with one key, 200 suggestions per day to one person |
| Upload | 25 MB for a copy, 1 MB for anything else |

The caller's address is taken from a proxy's header only if the settings name that proxy.

## Where it runs

One container with one process: FastAPI with FastMCP mounted in it. It takes 160 to 180 MB when idle. Eight requests of Claude over
20,000 transactions each and eight uploads of 24 MB at the same time take up to 245 MB, because a copy is opened for one request at a time, and uploads
go through files, two of them at a time. A command like `finora-server approve` beside all that adds 60 to 80 MB for a moment. The limit is
384 MB. A copy with more than about 50,000 transactions is too large for Claude; backups are not affected. *(changed while building)*

**HTTPS** is an optional part of the Compose file. Nginx isn't needed: Caddy does the same with automatic certificates.

| Machine | What stands in front |
|---|---|
| Any with a public IP address, such as a rented server | Caddy, included. Nobody else is in between |
| One that already has a web server | that one; the container listens on the local port |
| One behind a router, such as a Raspberry Pi at home | Cloudflare Tunnel (needs a domain), included, or Tailscale Funnel (free, beta) |

None of them is the main one: `install.sh` asks, and the rest is the same *(owner's review)*. If there is a choice, the public address is more private: Cloudflare
Tunnel decrypts the traffic on the way, so Cloudflare could see Claude's requests.

Docker's own network has IPv6 switched on. Without it every caller from IPv6 looks like one address, and one stranger could use up the sign-ins of all.

**Storage.** One interface with two versions: any S3-compatible service, or a folder. The guide uses Backblaze B2 (10 GB free, EU,
no card); Cloudflare R2 and others work by changing the settings.

```
state/            a copy of the server's own records, encrypted with the server's key
users/<id>/       sync copy, backups, wrapped keys
```

**The server's own records** are a SQLite file on the machine, or a PostgreSQL somewhere else. SQLAlchemy and Alembic hide the difference: one description of the tables, real
transactions, and migrations, all tested on both. The file is encrypted and uploaded a few seconds after a change, and what is in a PostgreSQL four times a day; daily
versions are kept for a week. *(owner's review)*
- Starting on an empty machine downloads the latest one. So moving from the Raspberry Pi to a virtual machine is: stop, start there
  with the same secrets, point the address to it.
- A crash of the whole machine can lose the last few seconds. A phone that gets no answer sends again, and repeated messages are
  recognized by their id.
- **Two servers on one storage** would overwrite each other. The one started last takes over, and the older one notices before its next
  upload, stops writing and says so on the admin page.
- The latest sync copies are also kept on the machine, still encrypted, so Claude's requests rarely need the storage.
- If the storage is down, the server goes on and uploads later. The phone keeps its copy until it is accepted.

**Settings** are environment variables with safe defaults: storage, MCP on or off, Telegram on or off, registration open or closed,
limits.

## Secrets

| Secret | What a thief gets |
|---|---|
| Storage key, limited to one bucket | encrypted copies; could delete them, hence versioning |
| Server key | together with the storage or the database: logins and connections |
| The database's address with its password | ids, dates and connections without names; could change or delete them |
| Admin password | the admin page |
| Telegram bot token | the bot |
| Tunnel token | the address |

**None of them opens anybody's finances.** That is the main protection; how they are stored comes second.

- The server reads each one from an environment variable or a file. It never writes them to its log, nor anybody's requests.
- **Default:** a `.env` file that only root can read, made by `install.sh`. No program prints a secret, because what is printed stays in terminals and logs. Files in `/run/secrets` work too. *(changed while building: one file is easier
  to get right)*
- **Optional, for the owner's server:** [Infisical](https://infisical.com/pricing), free for up to 5 identities. Its program starts Compose and hands the
  secrets over, so the server itself doesn't know about it, and any other manager that works this way fits as well. Not tried out yet. The machine still holds one key
  to Infisical, so it doesn't stop somebody who took over the machine. It makes replacing everything quick, and nothing lies in a `.env`. *(my call: optional)*
- The guide has a page "What to do if a secret leaked", with a step for each one. The server key can be replaced without
  losing anything.

## Security updates

The repository already has Dependabot, which merges patch updates once the tests pass. For the server:

1. Dependabot also watches the server's Python packages, the Docker image and the actions. Security fixes come at once, other updates a week after
   release, so that a hijacked package has time to be found.
2. Patch and minor updates merge themselves once the server's tests pass. Major ones wait for the owner. Publishing images is off until the owner
   switches it on with a repository variable.
3. The image is built every night, which also brings fixes of the system inside it, and scanned. A known serious hole with
   a fix available fails the build and notifies the owner. (Nightly, because a merge made by a workflow doesn't start another.)
4. The machine checks for a new image every hour, starts it, and **returns to the previous one** if it doesn't become healthy in a minute and a half.
   For that the version before has to be able to read the newer one's records, so a change of the database only adds.
   A small timer does it: Watchtower, the usual tool, was archived in December 2025.
5. The machine's own system updates itself (`unattended-upgrades`).

So a published fix reaches the server within about a day, without anybody doing anything.

The container runs as an ordinary user with a read-only system, no extra rights and a memory limit. The API's documentation pages are
off. Tests check for every address that one user can't get at another's data and that nothing works without a sign-in.

## In the app

A **Server** screen in Settings, off until an address is entered:

- connect, register, wait for approval, sign in, recovery code;
- what is sent, in plain words, with the two limits from [Who can see what](#who-can-see-what);
- copies: the last one, "Back up now", restore;
- AI assistants: a new key with the address and steps for Claude, the list of keys;
- devices; the state of the connection; disconnect, which asks whether to delete everything on the server.

Only HTTPS addresses are accepted. The server and the app tell each other their versions, and say which one to update when they don't fit.

`docs/requirements.md` (NFR-01, NFR-03), `README.md` ("no servers") and `SECURITY.md` have to be updated with this screen.

## Friends, events and Telegram: the outline

The server's side is built; the formats are in `server/contract`. The app's screens still need a design of their own.

**Friends.** Both have an account on the same server. One sends a link or shows a QR code. It contains the public key, so the server
can't put its own in between. Both phones work out one key that nobody else can, so a message can be neither read nor forged by the server.

**Debts.** I add a debt: it is in my records at once, marked "waiting for Denys". Denys gets "New debt: 50 zł. Is that right?" and answers:
- **yes**: both records are linked, and I see "confirmed";
- **no, with a correction**: I get his version and answer it the same way;
- **no**: I see "declined", and my record stays until I change it.

**Events.** App users get an invitation and accept it in the app. The event has its own key, given to each of them. Everybody's purchases show up
for all; they are drafts, as others' purchases are today, so no balance changes until the user splits.

**Telegram** (#149). An invitation is not a one-time login: it **adds a person to an event for good**.
- The link opens the bot and carries what unlocks the event's key. The bot asks who they are ("I'm Vadym") from the event's people or a new name.
- One person can be in several events and switches between them.
- They see the summary, their balance and the history, also after the event is settled, and add purchases.
- The event's owner can remove a guest.
- The bot asks Telegram for messages itself, so it needs no public address of its own.
- Its buttons carry the guest's key. An old chat without a usable button needs the invitation link once more.
- *(owner's third review)* **A page inside Telegram** (a Mini App), opened by a button of the bot, that looks like the app's screen of an event: totals and my share, who owes
  whom, purchases, exact shares, money paid back. A guest changes only what they have added, as with the bot. Telegram's signature says who has opened it, and the
  guest's key is behind the `#` of the address. It needs the server's `https://` address; without one there is only the chat.

## Order of work

| Part | Issues | Done when |
|---|---|---|
| 1. Server, accounts, limits, storage, updates | #137, #138, #139, #140 | An empty machine runs with one command and the guide. The machine is wiped, started again, and every user is still there. A bad image rolls back by itself. |
| 2. The app: connection and the two copies | #141, #145 | A new phone gets everything back with a login and password. The bucket and the server's file contain no readable name or amount. |
| 3. Claude | #142 | The restaurant example becomes one suggestion with 52.00 / 44.95 / 29.00, and one tap records it. A removed key stops working at once. |
| 4. Debts between friends | #135, #143 | the server passes them on; the app needs a spec |
| 5. Shared events, Telegram | #144, #149 | the server, the bot and its page are done; the app needs a spec |

Part 1 is useful to nobody alone, so parts 1 and 2 are released together. Nothing public opens before part 1 is complete.

The code lives in `server/` in this repository, and its changes don't start the app's tests, nor the other way round, except for `server/contract`, which both are tested against. *(my call)*

## Later

- **ChatGPT** needs OAuth. The key ring already fits: a sign-in would add one more key that opens the sync copy.
- **Push** instead of checking every 15 minutes (#143). It would carry only "something is new".
- **Statistics in the browser** (#146) has to decrypt in the browser, since the server can't.
- **The same account on two phones** (#147).

## What this changes in the issues

After approval: #136 says that the person who runs the server can open its database and that encryption would rule out MCP. Both are no longer
true. #138's open question about a forgotten password is answered, #139 gets the virtual machine, #146 the note above.

## Left to the builder

Addresses and formats of the API, tables, the S3 library, the Argon2id library for Android, the scanner, texts and screens (within
`docs/ui-design-system.md`). To check while building: how Claude's phone app adds a connector with a key, and what Backblaze's free account
allows per day, since its pages promise free requests only to paying customers.
