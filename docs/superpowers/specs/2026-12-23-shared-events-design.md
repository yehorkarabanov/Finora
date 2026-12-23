# Shared events: collect purchases now, split them later

Issue: #114. Builds on [debts](2026-12-23-debts-design.md) and [split expense](2026-12-23-split-expense-design.md). Size: project,
the last of the three. This is a first outline. Points marked *(my call)* were not discussed with the owner; check
those first.

## Intent

Before a party the owner buys food and drinks without knowing who will come. Someone else orders pizza. Who owes what
is worked out at the end, sometimes over several days, and depends on who ate and drank what. Until then the purchases
have to stay together and visibly unfinished, like uncommitted changes in git.

## Goals

- Put several purchases, mine and other people's, into one event.
- Keep the event visible until everything in it is split.
- Split all purchases or only some of them, and see what will change before confirming.
- Let an AI chat turn "who ate what" into shares, through copy and paste.

**Non-goals for now:** the fewest possible transfers (see "Later"); MCP or an AI built into the app; sharing an event
between several people's phones; tracking debts between other people.

**Anti-goals:** a draft that changes a balance; an AI answer applied without the owner seeing the result.

## Approaches

**Recording:**
1. **Reuse split expenses and debts** (chosen). An event only groups purchases and holds drafts. Splitting writes
   ordinary shares and expenses, so there's no second kind of accounting.
2. A tag on ordinary expenses. Rejected: a tag can't hold other people's purchases or know what is still unsplit.
3. A separate group ledger with every person's balance. Rejected: most of it isn't the owner's money.

**Who owes whom:**
1. **Everyone owes whoever paid** (chosen for now).
2. Fewest transfers. The owner's ideal, postponed.
3. Everything goes through the owner. Rejected: they would carry other people's unpaid debts.

## What an event holds

```
New Year                            not split
  Auchan: food, drinks     300   I paid
  Pizza                    120   Vadym paid    draft
```

- A name, participants, and any number of purchases on any dates.
- **My purchase** is an ordinary expense. It leaves my account at once and counts in full as my spending until it is
  split, with a "not split" mark. A saved expense can be added to an event later. An expense belongs to one event at
  most. *(my call for the last point)*
- **Someone else's purchase** is a draft: who paid, amount, date, note, and optionally a category. It is seen only in
  the event and affects no balance and no statistics.
- **Participants** can be added or removed at any time. A new person is just a name; their debt is created only when a
  split gives them one. *(my call)*
- **State:** not split → partly split → split, worked out from its purchases. (Not called "settled": in the debts spec
  that means the money was paid back.)
- Unfinished events are shown with a count, like unread mail. Where exactly is a UI question for later.

## Splitting

Each purchase is split on its own, so one day can be finished while the next is still open. A person who wasn't there
on the second day simply isn't in that day's purchases.

**By hand:** the same split section as in an expense. **With AI:** see below. Both lead to a preview:

```
Will be recorded
  Auchan 300      my share 60 · Vadym 60 · Anna 60 · Denys 60 · Max 60
  Pizza 120       my share 24, expense from Vadym debt

Result
  Vadym → me      36
  Anna → me       60
  Denys → me      60
  Max → me        60
  Between others (not in your accounts)
  Anna → Vadym 24 · Denys → Vadym 24 · Max → Vadym 24
```

After confirming, everything is written together or not at all:

- **My purchase** becomes a split expense: debts go up, my spending falls to my share.
- **Someone else's purchase** becomes an expense of my share from the payer's debt, dated as the purchase. It needs a
  category at this point. If my share is 0, nothing is written to accounts. *(my call)*
- **What I owe and am owed by one person is netted**, because both land on the same debt: Vadym's 60 − my 24 = 36.
- **Debts between others** are shown in the result and in a text that can be sent to the group. They are never written
  to accounts.
- A share in another currency follows the debts spec. Amounts in different currencies are not added together.

**Taking it back:** a split purchase can be returned to "not split". That removes its shares, or deletes the expense
created from a draft and restores the draft. *(my call)*

**Deleting an event** deletes its drafts, after a warning. My expenses and everything already split stay. *(my call)*

## AI by copy and paste

1. **Copy the prompt.** It lists the unsplit purchases (number, payer, amount, currency, date, note), the participants,
   and the answer format. It contains no accounts, balances or other transactions. The owner sees it before copying.
2. **Talk to the AI** about who ate and drank what. The prompt tells it to ask about anything unclear before answering.
3. **Paste the answer.** The app checks it and opens the preview above.

**The AI assigns, the app calculates.** The answer never contains anybody's final amount, only what each part of a
purchase cost and who shared it, so its arithmetic can't cause a wrong debt:

```json
{
  "event": "a1b2",
  "purchases": [
    { "id": 1, "parts": [
      { "what": "drinks", "amount": "120.00", "for": { "Me": 1, "Vadym": 2 } },
      { "what": "food",   "amount": "rest",   "for": { "Me": 1, "Vadym": 1, "Anna": 1, "Denys": 1, "Max": 1 } }
    ] }
  ]
}
```

- The numbers in `for` are weights: Vadym drank twice as much, so 40 and 80.
- `rest` is whatever is left of the purchase, so the AI doesn't have to subtract.
- Leftover minor units go to whoever paid, as in the split spec.
- A purchase missing from the answer stays unsplit.

**Checks before the preview:** the answer belongs to this event; every purchase is in it and still unsplit; the parts
add up to the purchase; every name is known. A failed check names the purchase and the reason, and the others can still
be used. An unknown name asks whether to add a person or pick an existing one. Text around the answer is ignored. The
answer can only affect this event's purchases.

**"Open in Claude / ChatGPT / Gemini"** buttons are wanted. Whether each app can receive ready text is **not verified**;
check it before designing the buttons. Copying always works.

Everything here can also be done by hand; the AI only fills in the split.

## Other features

- **Lists and statistics:** my unsplit purchase shows a mark with the event's name. When it is split, spending for its
  date goes down.
- **Changing a split purchase** later works as in the split spec, and the event's result follows.
- **Backups** include events and drafts. **CSV** gets the event's name as a last column; drafts are not exported.
  *(my call)*
- **Privacy:** `docs/requirements.md` NFR-03 forbids sending financial data out. Here the owner copies one event's text
  themselves, and the app sends nothing. Record this in the document.

## Done when

- The New Year example gives exactly the result above.
- Adding, changing or deleting a draft changes no balance and no statistic.
- Splitting the first day leaves the event partly split, with the second day untouched.
- A wrong, incomplete or foreign AI answer never changes anything without a confirmed preview.

## Later

- **Fewest transfers.** Fold small debts into larger ones: if I owe Max 2 and Denys already owes Max 50, Denys pays Max
  52 and owes me 2 less, with a note saying why. Every person's total must stay the same. The app should calculate
  this, not the AI. No new accounting is needed: moving a debt from one person to another is a transfer between two
  debts.
- **MCP** instead of copy and paste, with the same answer format.

## Order of work

1. Debts. 2. Split expense. 3. Events, split by hand. 4. The AI exchange. Each step is useful on its own.

## Left to the builder

Layout, icons, wording (within `docs/ui-design-system.md`), the prompt text, and how events and drafts are stored.
