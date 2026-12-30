# How the phone talks to the server

For whoever builds the app's side. [`contract/openapi.json`](../contract/openapi.json) lists every address with its fields, and
[`demo/phone.py`](../demo/phone.py) does all of it in 300 lines. This page is about the order of things and what to watch out for. For keys and formats see
[encryption.md](encryption.md).

JSON over HTTPS. Bytes are base64url without padding, except the extract, which is sent as it is. Every request but `GET /v1/server` and
`POST /v1/people` has `Authorization: Bearer fnrs_<the token>`.

## Errors

```json
{"error": {"code": "key_changed", "message": "This is not the key any more"}}
```

Act on the `code`; the message is for a log. What every request may answer:

| Code | Status | What the app does |
|---|---|---|
| `signed_out` | 401 | Another phone took over, or the admin deleted this person. Offers to connect again. Nothing on the phone is lost. |
| `waiting` | 403 | Shows that the admin hasn't approved the phone yet, and the code. |
| `blocked` | 403 | Shows it. |
| `too_many` | 429 | Tries again after `retry_after` seconds. |
| `database_away` | 503 | Tries again later, quietly. |
| `invalid` | 422 | A mistake of the app. The answer names the fields. |

An answer without JSON is possible too: from a proxy in front, or a 413 for something too large. Then go by the status.

**Send again whatever got no answer.** The phone chooses the ids of messages, entries, events and keys, and its own token, so the same thing twice counts once.

## Connecting

1. `GET /v1/server`: whether it takes new people, what is switched on, and the `push_key`.
2. The phone makes its token and its identity key, 32 random bytes each, and **writes them down before it sends anything**.
3. `POST /v1/people` with the name, the public key and the token. The answer has a `code` such as `3F9-A1C`: show it until the admin has approved. The admin sees the
   same one, and knows by it who is asking.
4. `GET /v1/me` says `waiting`, then `active`. A phone that has told where it can be woken hears of the approval by a push.

There is no password, because there is nothing to come back for: everybody's records are on their phone. **The token, the identity key, friends' public keys and the keys of
events have to be in the phone's own backup.**

**A new phone** finds the old one's token in the backup it was restored from, and changes it at once: `PUT /v1/me/token` with a new one. From then on the old phone gets
`signed_out`. If the answer was lost, one of the two tokens works.

`DELETE /v1/me` takes everything about the person off the server.

## Hearing that something is new

The phone asks Android's push service for an address, with the server's `push_key`, and gives it to the server: `PUT /v1/me/push`. A push says only where to look:

| Push | What the phone does |
|---|---|
| `{"look": "inbox"}` | `GET /v1/inbox`. When nothing is there any more, takes its notification away: Claude has withdrawn its suggestion. |
| `{"look": "events"}` | `GET /v1/events` has the number of each event's `latest` entry; gets what it doesn't have yet. |

A push can get lost, so the phone looks by itself as well: when the app is opened, and a few times a day together with other work. `GET /v1/me` says whether the server
still knows an address (`push`). If not, the phone tells it again.

## What waits

`GET /v1/inbox` gives everything that waits, the oldest first. Then `POST /v1/inbox/close` with several at once:

| `kind` | Opened with | What it is | Closed as |
|---|---|---|---|
| `message` | the key shared with `from_user` | [A debt, or the answer to one](../contract/friend-message.schema.json) | `delivered` |
| `friend` | the secret of the invitation with this `id` | Somebody accepted my invitation. The body is their public key. | `delivered` |
| `event` | the key shared with `from_user` | An invitation to a shared event, with its key | `delivered` |
| `suggestion` | what is derived from the key for Claude named by `key_id` | [What Claude wants to change](../contract/suggestion.schema.json) | `accepted` or `declined` |

**What a friend has sent is closed as soon as it is in the phone's own database,** not before, or a crash in between loses it. From then on it waits there for the user's yes, and
the server has forgotten it. **A suggestion stays on the server until the user has answered,** because so long Claude can find it and take it back. After a yes, send
the extract again, or Claude keeps seeing the old state.

## A debt between friends

The phones write to each other; the server carries it and can't read it.

1. Anna splits a bill. Her own record is there at once, whatever Denys says. Her phone sends a `debt`: what kind, who owes, how much, and for what.
2. Denys's phone asks: accept, decline, or correct. After a yes his phone writes his side down, and sends an `answer` for that `version`.
3. A correction is the same `debt` with the next version, which Anna then answers. So is a later change of the record.
4. When Anna deletes hers, `withdrawn` asks Denys what to do with his.

An answer to an older version than the latest one counts for nothing. Two phones may correct at the same moment: the version of the one with the smaller id counts, and the other
shows it as a question.

## Claude

**The key.** The phone makes 32 random bytes and an id, shows `fnra_<id>_<bytes>` once, and sends `PUT /v1/ai-key` with the id and a value that recognizes the key. There is one
key per person, and it can do everything: a new one stops the old one at once and deletes its extract. Keep what the old one encrypts with until its suggestions are answered.

**The extract** is what Claude can read: balances, names, and the transactions of the last year. [The format](../contract/extract.schema.json) is its own, not the app's database.
`PUT /v1/extract?key_id=…` with the gzipped and encrypted JSON as the body, at most 2 MB, after a change and not more than once in 15 minutes in the background. `since` says from
which day transactions are there: Claude is told that older ones are only on the phone. `records_id` stays the same as long as records keep their numbers, and is new after an import or
after everything was deleted. `key_changed` means that there is another key by now.

**A suggestion** has only the fields that change, and the revision of the record that Claude saw. If the record changed since, or `records_id` is another one, show that
and leave it out of "Confirm all". Amounts are whole minor units. The server has checked that the parts add up, and the phone divides by its own rules:
[`split-examples.json`](../contract/split-examples.json) is tested on both sides.

## A shared event

A list of entries that only grows. Everybody in it has the event's key and sees the same list, so everybody arrives at the same result without the server
understanding anything. A change of a purchase is a new entry with the same `id`; the last one counts. `GET /v1/events/{id}/entries?after=…` brings what is new.

A friend is invited with `POST /v1/events/{id}/invite`, which carries the event's key in a message only they can open, and is in it after `POST /v1/events/{id}/join`. The server
forgets an event half a year after the last entry. Phones keep theirs.

How a list of entries becomes people, purchases, shares and debts is `SharedEvent` in [`shared_event.py`](../src/finora_server/domains/events/shared_event.py), and the app has to
come to the same result: [`settle-examples.json`](../contract/settle-examples.json) is tested on both sides. Every member may change every purchase. A Telegram guest
may change only their own; the server makes sure of that, because it writes for them.

**Telegram guests.** The phone makes 16 random bytes and sends `POST /v1/events/{id}/guests/invites` with two things made of them: `login`, which recognizes the link, and
`sealed_key`, the event's key that only the link opens ([how](encryption.md#guests-from-telegram)). The link is `https://t.me/<bot>?start=<the bytes as text>`. **Never send the bytes
themselves to the server.** An invitation for one `person_id` works once; without it the link is for a group chat, where everybody says who they are.

From then on send `event_key` with every new entry, or the guests won't hear of it. `GET /v1/events` says with `guests` whether there are any; without them leave it out. Say before the
first invitation that Telegram can read what its guests can.
