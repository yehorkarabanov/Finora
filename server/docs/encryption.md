# How the encryption works

The rule: **whatever can be read about somebody's money is encrypted before it leaves the phone, with a key the server doesn't have.**

## The key ring

```
password ──────┐
recovery code ─┴─ account key ─┬─ sync key ─────── the current copy, Claude's suggestions
                               ├─ backup key ───── backups
                               └─ identity key ─── messages between friends
Claude's key ───────────────────── sync key, and nothing else
an event's key ─────────────────── one shared event, given to everybody in it
a Telegram invitation or button ── that event's key, for one chat
```

The phone makes all keys from random numbers. The server keeps them only wrapped, which means encrypted with another key it doesn't have.

- **The password never leaves the phone.** Argon2id (64 MB, 3 passes) turns it into a root, and HKDF turns the root into two unrelated values.
  One proves the login; the server keeps its SHA-256. The other opens the account key and is never sent.
- **The recovery code** is 160 random bits, shown once. It does the same as the password. Without both, nobody can open the copies, and
  that includes the admin.
- **Claude's key** is 256 random bits, shown once. Half of what is derived from it recognizes it, the other half opens the sync key. The server
  can therefore open the current copy while Claude's request, which brings the key, is being answered, and at no other time.
- **Removing Claude's key** stops it at once. The phone then makes a new sync key, wraps it for Claude's other keys, and sends the copy again.
- **Friends** compute the same key from their own private and the other's public key (X25519). Nobody else can, so a message is private, and it
  also can't be forged. The public key travels in the invitation link behind `#`, a part that browsers and apps never send to a server. So the server
  can't slip in a key of its own, and the phone checks that it didn't.

## Guests from Telegram

A guest gets the event's key like everybody else in it. But a chat with a bot can't calculate anything, so the server has to encrypt and decrypt for the guest, and the
question is only what it keeps. It keeps the event's key **locked**, and what unlocks it is in the guest's chat:

1. The phone makes 16 random bytes for an invitation. They become the link `https://t.me/<bot>?start=<22 characters>`. The server gets the event's key encrypted with
   what is derived from them, and another derived value to recognize the link by.
2. The guest opens the link, and Telegram brings the 16 bytes to the server. It opens the event's key, encrypts it again with 16 new random bytes for this chat, and forgets
   both. The new bytes are in the buttons under its messages, and the first one is pinned.
3. Every press of a button brings the bytes back for one answer. The server's records, and every copy of them, open nothing.

The button **Open the event** opens a page of the server inside Telegram. The same bytes are in its address, behind the `#`, which browsers never send, so they are in no
log. The page's script sends them along with every request, together with what Telegram has signed about who opened it. Without that signature, with one older than a
day, or with the bytes of another chat nothing is shown. The page keeps nothing on the phone.

When somebody in the event adds something from the app, the phone sends the event's key along, so that the bot can tell the guests. It is used for that and forgotten.

A guest who deletes the chat opens the invitation once more, or asks for a new one. A removed guest's buttons stop working at once. An event's key doesn't change
after that, as with everybody who has seen it: what they saw, they saw.

## One format for everything

```
"FNR1" | nonce, 12 random bytes | AES-256-GCM(key, nonce, plain, context) with its tag of 16 bytes
```

This is AES-GCM the way every library offers it, and the context is its "associated data". It **names what the data is and whose**. It isn't secret, but opening with
another one fails, so the server or the storage can't pass one object off as another: an old backup as a new one, my debt as yours.

A nonce must never come twice with one key. With random ones a key is good for [about four billion objects](https://csrc.nist.gov/pubs/sp/800/38/d/final). A server that saved its
records every five seconds would need 680 years for that, and a phone uses its keys far less.

| Context | What |
|---|---|
| `keyring/password`, `keyring/recovery` | the account key |
| `keyring/keys` | the other keys, as JSON |
| `sync/<user>` | the current copy: gzipped JSON, [schema](../contract/sync-copy.schema.json) |
| `backup/<backup>` | a backup: the app's gzipped database |
| `suggestion/<user>/<suggestion>` | what Claude suggests, [schema](../contract/suggestion.schema.json) |
| `message/<from>/<to>/<message>` | between friends, [schema](../contract/friend-message.schema.json) |
| `event/<event>/<entry>` | an entry of a shared event, [schema](../contract/event-entry.schema.json) |
| `event/<event>/key` | an event's key, for its member's other phones |
| `guest/event-key/<event>` | an event's key, for a Telegram invitation or a guest's buttons |
| `friend/proof` | shows that who accepts an invitation had the link |
| `ai/sync-key/<key>` | the sync key, for one of Claude's keys |
| `server/…` | names, logins and devices in the server's own records, and the copy of all of them in the storage, with `FINORA_SERVER_KEY` |

Values derived without encrypting: `password/login`, `password/wrap`, `recovery/login`, `recovery/wrap`, `ai/login`, `ai/wrap`, `guest/login`, `guest/wrap`, and
`friends/<the two ids in order>`, each after `finora/1/`.

[`contract/crypto-vectors.json`](../contract/crypto-vectors.json) has examples to test another implementation with. The keys in it are made up. All algorithms come from
[cryptography](https://cryptography.io) (OpenSSL). Android 13, the oldest the app supports, has all of them but Argon2id.

## What the server can still see

- **What is around the contents:** logins, the names people chose, devices, times and sizes, how often Claude asks, who is friends with whom, who shares
  an event, which chats are guests of it. Names and logins are encrypted with the server's key, so whoever has only its database or its storage sees none.
- **For the length of a request:** a copy while Claude asks, and an event while a guest or a phone does something in it that guests hear of. In memory only.

## What it doesn't protect from

- **A changed server.** Somebody with full control of the machine can change the program and read a copy while Claude is asking, or an event while a Telegram guest is
  using it. Not before, and never a backup. People without a Claude key and events without guests are not affected.
- **Telegram.** A chat with a bot isn't end-to-end encrypted: Telegram has what the guest writes and reads, and the buttons with the key in them.
  The page inside Telegram loads one script from telegram.org, which could read what is on that page. The app says so before
  the first invitation. It is about that event only, never about accounts or balances.
- **A weak password.** Who steals the storage can try passwords on their own computer. Argon2id makes each try cost 64 MB and about a tenth of a second, which
  doesn't save `qwerty123456`. The app has to ask for 12 characters and suggest a password of its own.
- **An open phone.** Everything is readable there.

## Without the server

A backup, the `keyring` file next to it and the password are enough:

```bash
uv run demo/open_backup.py keyring 7f3a91c04be2d85e finora.db
```
