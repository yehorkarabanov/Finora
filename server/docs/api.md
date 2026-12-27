# How the phone talks to the server

For whoever builds the app's side. [`contract/openapi.json`](../contract/openapi.json) lists every address with its fields, and
[`demo/phone.py`](../demo/phone.py) does all of it in 400 lines. This page is about the order of things and what to watch out for. For keys and formats see
[encryption.md](encryption.md).

JSON over HTTPS. Bytes are base64url without padding, except whole copies, which are sent as they are. Every request but the first ones has
`Authorization: Bearer fnrs_…`.

## Errors

```json
{"error": {"code": "keyring_changed", "message": "Another device changed the keys, get them again"}}
```

Act on the `code`; the message is for a log. What every request may answer:

| Code | Status | What the app does |
|---|---|---|
| `signed_out` | 401 | Asks to sign in. Nothing on the phone is lost. |
| `waiting` | 403 | Shows that the admin hasn't approved the account yet. |
| `blocked` | 403 | Shows it. |
| `too_many` | 429 | Tries again after `retry_after` seconds. |
| `storage_away`, `stopped` | 503 | Tries again later, quietly. |
| `invalid` | 422 | A mistake of the app. The answer names the fields. |

An answer without JSON is possible too: from a proxy in front, or a 413 for something too large. Then go by the status.

**Send again whatever got no answer.** The phone chooses the ids of backups, messages, entries and events, so the same one twice counts once.

## An account

1. `GET /v1/server`: whether it takes new accounts, and what is switched on.
2. The phone makes all keys, and shows the recovery code until the user says it is saved.
3. `POST /v1/accounts`. The session works at once, but only `GET /v1/me` answers until the admin has approved: `state` is `waiting`, then `active`.

On another phone: `POST /v1/sign-in/start` gives the parameters of Argon2id. **Refuse weaker ones than 19 MB and 2 passes**, or a hostile server could ask for an
easy one. Then `POST /v1/sign-in`, `GET /v1/me`, and open the key ring.

A change of keys sends the `keyring_version` it is based on. `keyring_changed` means that another phone was faster: get the ring again and repeat.

## Copies

**A backup** is one `POST /v1/backups?id=…`. Once a day if something changed, and by hand. The server keeps 7 daily, 4 weekly, 6 monthly and the last 5 made
by hand. Nothing ever changes a backup.

**The current copy** is one `PUT /v1/sync` a little after a change. `copy_id` stays the same as long as the records keep their numbers, and is new after an import or
after everything was deleted. `version` grows. One phone sends it: another gets `other_device` and asks its user whether to take over.

## What waits for a yes

`GET /v1/inbox` when the app opens, and from time to time in the background. For each item: open it, show it, and once the user has decided and the result is
**in the phone's database**, `POST /v1/inbox/{seq}/close`. Not before, or a crash in between loses it. After saying yes to one of Claude's, send the current copy
again, or Claude keeps seeing the old state.

| `kind` | Opened with | What it is |
|---|---|---|
| `suggestion` | the sync key named by `key_id` | [What Claude wants to change](../contract/suggestion.schema.json) |
| `friend` | the secret of the invitation with this `id` | Somebody accepted my invitation. The body is their public key. |
| `message` | the key shared with `from_user` | [A debt, or the answer to one](../contract/friend-message.schema.json) |
| `event` | the key shared with `from_user` | An invitation to a shared event, with its key |

**A suggestion** has only the fields that change, and the revision of the record that Claude saw. If the record changed since, or `copy_id` is another one, show that
and leave it out of "Confirm all". Amounts are whole minor units. The server has checked that the parts add up, and the phone divides by its own rules:
[`split-examples.json`](../contract/split-examples.json) is tested on both sides.

**A debt** goes back and forth until both agree. `debt` asks "is that right?", and `answer` says yes or no to one version of it. A correction is the same `debt`
sent back with the next version, which the first phone then answers. `withdrawn` says that its sender deleted it.

## A shared event

A list of entries that only grows. Everybody in it has the event's key and sees the same list, so everybody arrives at the same result without the server
understanding anything. A change of a purchase is a new entry with the same `id`; the last one counts. `GET /v1/events/{id}/entries?after=…` brings what is new.

How a list of entries becomes people, purchases, shares and debts is `SharedEvent` in [`shared_event.py`](../src/finora_server/domains/events/shared_event.py), and the app has to
come to the same result: [`settle-examples.json`](../contract/settle-examples.json) is tested on both sides. Every member may change every purchase. A Telegram guest
may change only their own; the server makes sure of that, because it writes for them.

**Telegram guests.** The phone makes 16 random bytes and sends `POST /v1/events/{id}/guests/invites` with two things made of them: `login`, which recognizes the link, and
`sealed_key`, the event's key that only the link opens ([how](encryption.md#guests-from-telegram)). The link is `https://t.me/<bot>?start=<the bytes as text>`. **Never send the bytes
themselves to the server.** An invitation for one `person_id` works once; without it the link is for a group chat, where everybody says who they are.

From then on send `event_key` with every new entry, or the guests won't hear of it. `GET …/guests` says whether there are any; without them leave it out. Say before the first
invitation that Telegram can read what its guests can.
