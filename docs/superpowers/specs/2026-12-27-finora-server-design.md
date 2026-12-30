# Finora server

Epic: #136. Discussed with the owner on 2026-12-27 and **redesigned with the owner on 2026-12-29**: the server passes things on and keeps nothing it
doesn't need. This document describes the second design; the first one, with encrypted copies of everything, S3 and PostgreSQL, is in the history of this
file. Points marked *(my call)* were not discussed; check those first.

The server's side is in `server/`, the formats both sides share are in `server/contract`, and how to install it is in
[`server/README.md`](../../../server/README.md). The app's side is [still to do](#in-the-app).

## Intent

Three things can't be done on one phone: dictating a purchase to an AI assistant, telling a friend about a debt, and filling an event together. A small
optional server makes them possible.

**It is a postman.** Every phone has its own records and stays their only owner. What one phone says to another is a message: the server holds it until
it is delivered, then forgets it. Copies of the data are the job of Android's Google backup (#14), not of this server.

Finora stays offline first. The server is off by default, no existing feature depends on it, and losing it loses nothing that is on a phone.

## Goals

- One connection for everything: friends, events, Claude.
- **Nothing is written into anybody's records without their yes.** The one exception is a purchase in a shared event, which changes no balance.
- What is said between phones is encrypted on the phone. The admin can't read it.
- Light on both ends: one SQLite file and one process on the server; on the phone no connection that has to be kept open.
- Runs anywhere Docker runs. Measured: 170 MB of memory, 290 while several people ask Claude about 25,000 transactions each; the container gets 320 at most.
  Security updates install themselves.

**Non-goals:** backups; the same records on two phones (#147); statistics in the browser (#146), which would need a copy here; PostgreSQL, S3, Redis or a
message broker; several servers at once; accounting on the server; ChatGPT, which needs another kind of sign-in.

**Anti-goals:** a feature that stops working without the server; a promise of privacy that isn't true; a second implementation of Finora's money rules.

## What is kept, and for how long

| | How long | Who can read it |
|---|---|---|
| Name, public key, the connection of each phone, who is friends with whom | until the person disconnects or the admin deletes them | the admin |
| A message to a friend | until it is delivered, 30 days at most | the two phones |
| A suggestion of Claude | until it is answered, 30 days at most | the phone, and the server **only while Claude is asking** |
| The extract for Claude | as long as there is a key; replaced by every new one | the same |
| A shared event | 180 days after the last change *(my call)* | the phones in it, and the server **only while a Telegram guest is doing something in it** |
| The journal: what kind of message, when, whether it arrived; numbers per day; errors | 30 days, numbers 90 days | the admin. No amounts, no words, no who-to-whom |

Two honest limits, which the app has to state where the user switches these things on:

- **Claude** can't decrypt anything itself, so the server opens the extract in memory for the length of a request. Someone with full control of the machine
  could change the program and catch the key. Without a key for Claude this never happens. What Claude reads, Anthropic gets as well.
- **Telegram.** A guest's chat has the event's key and sends it with every button. The server uses it for one answer and forgets it. Telegram itself sees
  what a guest reads and writes. Only that event, never accounts or balances.

**If the machine dies**, what is lost is messages that weren't delivered yet, friends' links and what Telegram guests see. Every phone keeps its records, and
people connect again. That is why there is no copy of the server's file *(my call)*; whoever wants one copies the file.

## Approaches

**What the server is**
1. **A postman with a small SQLite file** (the owner's choice on 2026-12-29).
2. Encrypted copies of everybody's records in S3 storage, with accounts, passwords and recovery codes. Built first, then dropped: Google already backs the
   app up, and all the rest was machinery around the copies.
3. Phone to phone without a server. Both would have to be online at the same moment.

**Where Claude reads from**
1. **A small encrypted extract in the server's database** (the owner's choice): balances and the last year, about 100 KB. Works while the phone is off.
2. Asking the phone every time. Nothing on the server at all, but no answer without a connection to the phone, and Android
   [holds back](https://firebase.google.com/docs/cloud-messaging/android-message-priority) an app that is woken often without showing anything.

**How the phone hears that something is new**
1. **Web Push through the channel that Google Play services keep open anyway**, with [UnifiedPush](https://unifiedpush.org/kdoc/embedded_fcm_distributor/) on the
   phone (chosen, *my call*). One connection for all apps, so it costs next to nothing. The server makes its own keys, so nobody needs a Firebase project, and every
   server of every owner works with the same app. What is in the push is encrypted for the phone, and it only says "look".
2. Server-sent events or a WebSocket. The app would have to keep its own connection open: it drains the battery, and Android closes it in the background anyway.
3. Looking every 15 minutes. Slow and still wakes the phone 96 times a day for nothing. Stays as the fallback, a few times a day and when the app is opened.

**How a phone proves who it is**
1. **A random token it makes itself when it connects** (chosen, *my call*). There is nothing to restore from the server, so there is nothing a password would protect.
   It travels to a new phone inside the Google backup.
2. Login, password and recovery code. They guarded the copies.

## Connecting

1. The admin or a friend gives a link or a QR code with the server's address.
2. The app asks for the name friends will see, makes its keys and connects. It shows a short code.
3. The admin sees the name and the same code, and approves. At most 20 wait at once, for 14 days.

- One phone per person. After a restore from the Google backup the app takes the connection over: it makes a new token, and the old phone's stops working.
- A phone lost without a backup: connect again as a new person, and the admin deletes the old one.
- Disconnecting deletes everything about the person from the server at once.

## Friends' debts

**Friends.** One sends a link or shows a QR code with their public key in it, so the server can't put its own in between. Both phones work out one key that nobody
else can: a message can be neither read nor forged by the server.

**A message is a fact about money between the two:**

| I write down | My friend is asked | After "Save" they have |
|---|---|---|
| a bill I split with them | "Restaurant, your part 44.95" | an expense of 44.95 from the debt to me |
| something they paid for me | "You paid 25 for me" | the matching entry on their side |
| money lent or paid back | "Anna paid back 40" | a transfer between my debt and the account they choose |

- My own record is there at once, whatever they answer. Under it: "waiting for Denys", "accepted" or "declined".
- They can save it, decline, or open the form and answer with a correction, which I get as a question of the same kind.
- When I change or delete a record that was accepted, they are asked about that change as well.
- Linking two people sends nothing from the past.

## Shared events

App users get an invitation and accept it in the app. The event has its own key, given to each of them. Everybody's purchases show up for all without a question:
they are drafts, as others' purchases are today, so no balance changes until the user splits.

**Telegram guests** (#149) take part through a bot, by chat or on a page inside Telegram that looks like the app's screen of an event. An invitation adds a person to an
event for good. What they add is in the event at once. The server keeps the event's entries because a guest has no other place to get them from.

## Claude

**One key, and it can do everything** *(owner, 2026-12-29)*: reading and suggesting. A new key replaces the old one, which stops working at once. The same key goes
into every assistant.

The owner's typical request: *"I was at a restaurant, we ate for 125.95. Here is the receipt. I had the chicken with potatoes and a cola, Denys had chips and wine, Vadym a
burger. Split it and write it down."* Claude reads the photo itself; the server never gets it. Then two calls:

```
context()
→ accounts: Main card PLN, Cash PLN … | people: Denys, Vadym … | categories: Restaurants, Taxi …

save_transaction(kind="expense", amount="125.95", account="Main card", category="Restaurants",
  split=[{what:"chicken, potatoes, cola", amount:"52.00", for:{Me:1}},
         {what:"chips, wine",             amount:"44.95", for:{Denys:1}},
         {what:"burger",                  amount:"rest",  for:{Vadym:1}}])
→ Suggested, waits in the app. Restaurant 125.95 zł: Me 52.00, Denys 44.95, Vadym 29.00
```

| Tool | What it does |
|---|---|
| `context` | names of accounts, people, categories, tags and open events, currencies, today's date, since when there are records |
| `find` | transactions and suggestions by text, dates, account, person, category, event, state; details by id |
| `summary` | totals by category, month, account, person or tag; balances |
| `save_transaction` | suggests an expense or income, new or changed: split, paid from several accounts, paid by somebody else, a debt transfer, in an event |
| `save_transfer` | between accounts; lent and paid back, also within an event |
| `save_event` | people, what others paid, who had what, splitting into debts and taking that back |
| `save_setup` | accounts, people, categories, tags, recurring expenses and incomes |
| `delete` | suggests deleting a record, or withdraws a suggestion that still waits |

- **Few tokens:** eight tools, together under 8,000 characters, which a test checks. Answers are short lines, not JSON.
- **Whole app:** what the app can do with records works here too, or is [listed as left out](../../../server/docs/mcp.md) *(owner, 2026-12-29)*. A new feature
  brings its part along, as a parameter of an existing tool where possible.
- **Right amounts:** Claude says who had what, Finora calculates. Parts have to add up, or the call fails with the difference. The server's amounts are a preview; the
  phone's calculation is what gets written. One file of examples tests both.
- **The extract** is a documented JSON format, gzipped and encrypted with a value that is derived from Claude's key. The phone sends it after changes, together with other
  traffic. *(my call: at most once in 15 minutes in the background)*
- Text on a receipt may try to give Claude orders. The tools can't send data anywhere, and every change needs a yes, so the worst case is a strange suggestion.
- 120 requests a minute, 200 suggestions a day.

## In the app

*Not built yet. Sketched for the owner on 2026-12-29; to be designed in full before building, by `docs/ui-design-system.md`.*

**One list, "Suggestions".** Today's list of Google Pay payments gets the friends' questions and Claude's suggestions. Who asks is in the row:

```
SUGGESTIONS
Restaurant                                 −44.95 zł
Restaurants · Denys · yesterday
Your part of 125.95 zł
[ Save ]  [ Decline ]
Denys → Cash                               200.00 zł
Transfer · today
Denys gave it back
[ Save ]  [ Decline ]
Taxi                                       −35.00 zł
Transport · Main card · today
Claude suggests
[ Save ]  [ Decline ]

ANSWERS FROM FRIENDS
Denys accepted · Cinema, 25.00 zł              14:20
```

- **One tap saves.** *(the owner's wish, 2026-12-29)* The row shows all that will be recorded: name, amount, category, account, day. If that looks right, **Save** records it at
  once, without the form, and Denys gets the yes. The form is only for those who want to change something or look closer: a tap on the row opens it.
- The same **Save** is in the popup inside the app and in the notification. This goes for payments from Google Pay as well, which today always open the form
  (`docs/ui-design-system.md` changes with it: "nothing is saved without a tap on Save").
- The category is a guess: the one used for such a purchase before, or the one with the name the friend used. Without a guess, or with something else missing, the button says
  what it needs, **Choose a category**, and opens just that. It never saves a gap silently.
- After saving, a line at the bottom says "Saved" with **Undo**. The friend hears the answer only after that line is gone. *(my call)*
- On a locked phone the notification shows no names or amounts, and its button asks to unlock first.
- **Notify Denys** is a switch in the form, on by default, when somebody in the split or the transfer is connected. People who aren't connected are named beside it.
- Several at once make one notification. It opens the list.
- If Google Pay suggested, or the user recorded, the same amount around that time, the row says so, as it does today.

**A Server screen** in Settings, off until connected: connect, the code to be approved, friends, the key for Claude, what is sent in plain words with the two limits from above,
disconnect. `docs/requirements.md` (NFR-01, NFR-03), `README.md` and `SECURITY.md` change together with it.

**Battery.** A push wakes the app for one short request. Sending waits for a connection and goes in one go. Nothing runs while nothing happens.

## Admin page

Dry numbers and errors, on its own port and with its own password: people and who waits for approval; per day how many messages, entries of events, requests of Claude and pushes; what
waits for delivery now and since when; the latest messages by kind, time and state; errors with the place and how often; version, updates, Telegram. **Never contents, amounts,
or who writes to whom.**

## Limits

Counted in the server's memory. All can be changed in the settings. *(my call for the numbers)*

| What | Limit |
|---|---|
| New people from one address | 10 per day, 20 waiting |
| App per phone | 120 requests per minute |
| Messages of one person | 300 per day |
| Entries of events by one person | 1,000 per day |
| Claude | 120 requests per minute, 200 suggestions per day |
| Size | 1 MB for anything, 2 MB for the extract |

The caller's address is taken from a proxy's header only if the settings name that proxy. Pushes go only to push services on a list, so nobody can make the server
call an address of their choice.

## Where it runs

One container with one process: FastAPI with FastMCP mounted in it, the bot, the pushes. A SQLite file in one folder.

| Machine | What stands in front for HTTPS |
|---|---|
| Any with a public IP address, such as a rented server | Caddy, included. Nobody else is in between |
| One that already has a web server | that one; the container listens on the local port |
| One behind a router, such as a Raspberry Pi at home | Cloudflare Tunnel (needs a domain), included, or Tailscale Funnel |

`install.sh` asks which one. If there is a choice, the public address is more private: Cloudflare Tunnel decrypts the traffic on the way.

**Moving to another machine:** stop, copy the folder with the settings and the file, start there, point the address to it.

**Secrets:** the server's key (encrypts names in the file, and the push and session keys come from it), the admin's password, the bot's token, the tunnel's token. Each is an environment variable or
a file, written by `install.sh` to a `.env` that only root can read. No program prints or logs a secret. None of them opens anybody's finances.

## Security updates

1. Dependabot watches the Python packages, the Docker image and the actions. Security fixes come at once, other updates a week after release.
2. Patch and minor updates merge themselves once the server's tests pass; major ones wait for the owner. Publishing images is off until the owner switches it on.
3. The image is built every night and scanned. A known serious hole with a fix available fails the build.
4. The machine checks for a new image every hour, starts it, and **returns to the previous one** if it doesn't become healthy.

The container runs as an ordinary user with a read-only system, no extra rights and a memory limit. Tests check for every address that one user can't get at another's data and
that nothing works without a connection.

## Order of work

| Part | Issues | Done when |
|---|---|---|
| 1. The server | #137, #138, #139, #140 | done in #150 |
| 2. The app: connection, push, friends' debts, the list of suggestions | #141, #135, #143 | A bill split on one phone is a question on the other within seconds, one tap records it, and the first phone says "accepted". |
| 3. The app: Claude | #142 | The restaurant example becomes one suggestion with 52.00 / 44.95 / 29.00, and one tap records it. |
| 4. The app: shared events, Telegram | #144, #149 | A purchase added in Telegram is in the event on the phone by itself. |

#145 (backups on the server) is no longer needed. #146 and #147 are off the table with this design.

**Not tried for real yet:** Web Push to a phone without a Firebase project. The documentation implies it; part 2 starts with checking it. If it doesn't work, the owner's own Firebase project does
the same with one more setting.
