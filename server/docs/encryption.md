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

## One format for everything

```
"FNR1" | 32 random bytes | AES-256-GCM(subkey, nonce, plain, context)

subkey, nonce = HKDF-SHA256(key, salt = the random bytes, info = "finora/1/seal/" + context), 32 + 12 bytes
```

Every object gets a subkey of its own, so no nonce is ever used twice with one key. The **context** names what it is and whose. It isn't secret, but
opening with another one fails, so the server or the storage can't pass one object off as another: an old backup as a new one, my debt as yours.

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
| `friend/proof` | shows that who accepts an invitation had the link |
| `ai/sync-key/<key>` | the sync key, for one of Claude's keys |
| `server/…` | the server's own records, with `FINORA_SERVER_KEY` |

Values derived without encrypting: `password/login`, `password/wrap`, `recovery/login`, `recovery/wrap`, `ai/login`, `ai/wrap`, and
`friends/<the two ids in order>`, each after `finora/1/`.

[`contract/crypto-vectors.json`](../contract/crypto-vectors.json) has examples to test another implementation with. All algorithms come from
[cryptography](https://cryptography.io) (OpenSSL). Android 13, the oldest the app supports, has all of them but Argon2id.

## What the server can still see

- **An event with Telegram guests.** A guest has no key, so the event's owner hands the event's key to the server when inviting the first one. The app
  has to say so. The key is kept encrypted with the server's own key, and forgotten when guests are switched off.
- **What is around the contents:** logins, the names people chose, devices, times and sizes, how often Claude asks, who is friends with whom, who shares
  an event.

## What it doesn't protect from

- **A changed server.** Somebody with full control of the machine can change the program and read a copy while Claude is asking. Not before, and
  never a backup. People without a Claude key are not affected.
- **A weak password.** Who steals the storage can try passwords on their own computer. Argon2id makes each try cost 64 MB and about a tenth of a second, which
  doesn't save `qwerty123456`. The app has to ask for 12 characters and suggest a password of its own.
- **An open phone.** Everything is readable there.

## Without the server

A backup, the `keyring` file next to it and the password are enough:

```bash
uv run demo/open_backup.py keyring 7f3a91c04be2d85e finora.db
```
