# How the encryption works

The rule: **whatever can be read about somebody's money is encrypted before it leaves the phone, with a key the server doesn't have.**

## The keys

```
a phone's identity key ─────────── messages between two friends: each pair has a key of its own
Claude's key ───────────────────── the extract Claude reads, and Claude's suggestions
an event's key ─────────────────── one shared event, given to everybody in it
a Telegram invitation or button ── that event's key, for one chat
the server's key ───────────────── names among the server's records. Never anything about money
```

The phone makes all but the last one from random numbers, and there are no passwords to guess.

- **Friends** compute the same key from their own private and the other's public key (X25519). Nobody else can, so a message is private, and it
  also can't be forged. The public key travels in the invitation link behind `#`, a part that browsers and apps never send to a server. So the server
  can't slip in a key of its own, and the phone checks that it didn't.
- **Claude's key** is 256 random bits, shown once. HKDF makes two unrelated values of it. One recognizes the key; the server keeps its SHA-256. The other encrypts the
  extract and the suggestions, and is never sent. The server can therefore open the extract while Claude's request, which brings the key, is being answered, and at no other time.
- **A new key for Claude** stops the old one at once and deletes its extract. The phone encrypts the next extract with the new one.
- **The phone's token** is 256 random bits as well, and the server keeps only its SHA-256. It says who is calling and opens nothing.

## Guests from Telegram

A guest gets the event's key like everybody else in it. But a chat with a bot can't calculate anything, so the server has to encrypt and decrypt for the guest, and the
question is only what it keeps. It keeps the event's key **locked**, and what unlocks it is in the guest's chat:

1. The phone makes 16 random bytes for an invitation. They become the link `https://t.me/<bot>?start=<22 characters>`. The server gets the event's key encrypted with
   what is derived from them, and another derived value to recognize the link by.
2. The guest opens the link, and Telegram brings the 16 bytes to the server. It opens the event's key, encrypts it again with 16 new random bytes for this chat, and forgets
   both. The new bytes are in the buttons under its messages, and the first one is pinned.
3. Every press of a button brings the bytes back for one answer. The server's records alone open nothing.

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
another one fails, so the server can't pass one object off as another: my debt as yours, or an old message as a new one.

A nonce must never come twice with one key. With random ones a key is good for [about four billion objects](https://csrc.nist.gov/pubs/sp/800/38/d/final), far more
than anybody will ever send.

| Context | What |
|---|---|
| `extract/<user>` | what Claude can read: gzipped JSON, [schema](../contract/extract.schema.json) |
| `suggestion/<user>/<suggestion>` | what Claude suggests, [schema](../contract/suggestion.schema.json) |
| `message/<from>/<to>/<message>` | between friends, [schema](../contract/friend-message.schema.json) |
| `event/<event>/<entry>` | an entry of a shared event, [schema](../contract/event-entry.schema.json) |
| `guest/event-key/<event>` | an event's key, for a Telegram invitation or a guest's buttons |
| `friend/proof` | shows that who accepts an invitation had the link |
| `server/…` | names, push addresses and chats among the server's own records, with `FINORA_SERVER_KEY` |

Values derived without encrypting: `ai/login` and `ai/data` from Claude's key, `guest/login` and `guest/wrap` from an invitation, and
`friends/<the two ids in order>` from what two friends share, each after `finora/1/`.

[`contract/crypto-vectors.json`](../contract/crypto-vectors.json) has examples to test another implementation with. The keys in it are made up. All algorithms come from
[cryptography](https://cryptography.io) (OpenSSL), and Android 13, the oldest the app supports, has all of them.

**A push** is encrypted for the phone by the rules of browsers, [RFC 8291](https://www.rfc-editor.org/rfc/rfc8291). Google passes it on, and learns that this server has something for this phone.
It says only "look".

## What the server can still see

- **What is around the contents:** the names people chose, times and sizes, how often Claude asks, who is friends with whom, who shares
  an event, which chats are guests of it. Names are encrypted with the server's key, so whoever has only its file sees none.
- **For the length of a request:** the extract while Claude asks, and an event while a guest or a phone does something in it that guests hear of. In memory only.

## What it doesn't protect from

- **A changed server.** Somebody with full control of the machine can change the program and read the extract while Claude is asking, or an event while a Telegram guest is
  using it. Not before. People without a Claude key and events without guests are not affected.
- **Telegram.** A chat with a bot isn't end-to-end encrypted: Telegram has what the guest writes and reads, and the buttons with the key in them.
  The page inside Telegram loads one script from telegram.org, which could read what is on that page. The app says so before
  the first invitation. It is about that event only, never about accounts or balances.
- **An open phone.** Everything is readable there.
