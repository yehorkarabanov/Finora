# Shared events: collect purchases now, split them later

Issue: #114. Builds on [debts](2026-12-23-debts-design.md) and [split expense](2026-12-23-split-expense-design.md). Size: project,
the last of the three. On 2026-12-23 the owner handed over every open point: nothing here waits for an answer. Points
marked *(my call)* were decided by the builder and are the ones to look at first; the screens are under
[Screens](#screens).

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
  split gives them one. *(my call)* Someone who paid for a purchase or has a share in a split one can't be removed until
  that purchase is changed. *(my call)*
- An expense paid from a debt can't be put into an event as mine: someone else paid for it, so it is a draft. *(my call)*
- **State:** not split → partly split → split, worked out from its purchases. (Not called "settled": in the debts spec
  that means the money was paid back.)
- Unfinished events are shown on Home, under the quick actions, until everything in them is split, and as a count on the
  Events tile of the More sheet. *(my call)*

## Splitting

Each purchase is split on its own, so one day can be finished while the next is still open. A person who wasn't there
on the second day simply isn't in that day's purchases.

**By hand:** the same split sheet as in an expense. **With AI:** see below. Both fill the same page, and that page is the
preview: nothing is hidden behind a second step. It starts with every purchase split equally among everybody, so the
simplest event is one tap. *(my call: in an expense nobody is ticked in advance, but here the people were chosen)*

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

Deleting that expense anywhere else does the same. A split draft can also be split again: its shares are replaced,
and the expense keeps the category, note, date and tags it was given meanwhile.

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

**Opening an AI app with the prompt.** Checked on 2026-12-23: Claude documents links with ready text only for its Code
tab, ChatGPT's `?q=` is undocumented, and nothing was found for Gemini. A link would also send the purchases to a server
inside a URL. So the app uses Android's own way to pass text: "Share" (`ACTION_SEND`, plain text). A button is shown for
each of the three apps that is installed **and** says it takes shared text; "Other app" opens the system list. The prompt
is copied to the clipboard at the same time, so an app that drops the text only needs a paste. *(my call)*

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

## Screens

All of it was decided by the builder.

- **Events** (More → Events, or "See all" on Home): "Not split" and "Split" groups; a row has the name, "3 purchases · 5
  people", what was spent and how many purchases are left.
- **An event:** what was spent together, the people, how much of it is split; "Split" and "With AI"; the purchases,
  unsplit ones first; "Who owes whom" with a tap to the person's debt and "Share" for the group chat. The add button
  offers "I paid", "Someone else paid" and "From my expenses".
- **"Who owes whom" is about this event only.** A repayment is an ordinary transfer and doesn't change it, so every line
  also shows the person's debt as it is now.
- **Someone else's purchase:** the schedule form's layout. The pill under the amount is who paid. Its currency can be any;
  a new purchase starts with the event's latest one. While it is split the form is locked and offers to return it to "not
  split".
- **Split:** one card per purchase with a check box (off means "not now"), who shares it, the category when it needs one,
  and anything that stops it; then the result. The button says what is missing.
- **With AI:** the text to copy, an optional note ("Anna and Max didn't drink") that goes into it, the apps, and "Paste
  the answer".
- **In an expense's form** a row "Event" appears once there is an event. "Save and add another" keeps the event.
- **A new debt's currency** is the one of the first purchase that needs it; later ones are converted to it.

## Later

The first of these is done, see [events, from the first receipt to the last repayment](2026-12-26-events-to-the-end-design.md).

- **Fewest transfers.** Fold small debts into larger ones: if I owe Max 2 and Denys already owes Max 50, Denys pays Max
  52 and owes me 2 less, with a note saying why. Every person's total must stay the same. The app should calculate
  this, not the AI. No new accounting is needed: moving a debt from one person to another is a transfer between two
  debts.
- **MCP** instead of copy and paste, with the same answer format.

## Order of work

1. Debts. 2. Split expense. 3. Events, split by hand. 4. The AI exchange. Each step is useful on its own.

## Left to the builder

Layout, icons, wording (within `docs/ui-design-system.md`), the prompt text, and how events and drafts are stored: see
the [plan](../plans/2026-12-23-shared-events.md).
