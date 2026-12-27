# Events, from the first receipt to the last repayment

Builds on [shared events](2026-12-23-shared-events-design.md) (#114, PR #120). On 2026-12-26 the owner asked to think over how
events can be better and left every decision to the builder.

## What is missing today

Walked through as a user, with a party of five and a dozen receipts:

1. **What I know now can't be written down now.** "The taxi was only Vadym and me" is known in the taxi, but there is
   nowhere to put it before the split. The split page forgets it too: leave it, and every choice is gone.
2. **Changing who shares a purchase takes four taps and a sheet**, for the most common correction there is.
3. **It ends too early.** After the split the event is "done", although nobody has paid yet. Whether they did has to be
   looked up in each person's debt, mixed with everything else they owe.
4. **Seven transfers where four would do.** The first spec calls the fewest transfers the owner's ideal and postpones them.
5. **"Why do I owe 36?"** has no answer in the app.

## Goals

- Say who had a purchase the moment it is added, and change it with one tap anywhere.
- See what an event still owes me, take the money in, and see it finished.
- Settle an event with the fewest transfers, with my accounts following.
- Explain every line of the result.

**Non-goals:** new kinds of accounting; tracking whether others paid each other; several phones; MCP.

**Anti-goals:** a balance that changes before the owner says so; a result that disagrees with the debts in the accounts.

## Who had what

- Every purchase has **"For whom"**: a pill per person, me included. A tap adds or removes one. It is in the form of someone
  else's purchase, on the sheet of any purchase that isn't split, and on the split page.
- It is saved at once as the purchase's **plan**, which changes no balance. The split page starts from the plans, so it can
  be left and opened again; it no longer asks about unsaved changes.
- Nobody chosen by hand means everybody, also those who join the event later. A chosen plan stays as it is.
- Exact shares, percents and weights stay in the split sheet, one tap further. With unequal shares the pills show them.
- Undoing a split keeps who had what as the plan.
- An AI's answer fills in the plans. The prompt tells the AI what is planned already.

## Getting the money back

- A tap on "Vadym → me 36" explains it: his share of each of my purchases, mine of his, what was moved and paid back.
- The same tap works on the split page, before anything is written. Each share says how it was worked out ("300 zł ÷ 5"), and
  one that goes on a debt in another currency says the amount before and the rate.
- **"Money came back"** there opens the transfer form, filled in: from Vadym's debt to my account, 36. The transfer belongs to the
  event, so the line shrinks by it. Part of the sum, another account or another currency work as in any transfer.
- **"Remind"** shares a text with this breakdown for that person alone.
- A repayment made outside of the event counts as well, once the whole debt is smaller than the line: nobody can owe me more
  for a party than they owe me at all.
- When everything is split and nothing is left between me and anybody, the event is **settled**. The list has three groups:
  to split, waiting for money, settled.

## The fewest transfers

A switch under "Who owes whom", offered when it makes the list shorter:

```
off  Vadym → me 36, Anna → me 60, Denys → me 60, Max → me 60, Anna → Vadym 24, Denys → Vadym 24, Max → Vadym 24
on   Anna → me 84, Denys → me 84, Max → me 48, Max → Vadym 36
```

- Everybody pays and gets the same in total. My own total never changes.
- My accounts follow: a debt moves from one person to another by a transfer between their two debts, written by the app and
  tied to the event. Switching it off deletes those transfers.
- While it is on, a later split or undo works the moves out anew. Repayments stay.
- Only debts in one currency are folded together, and only those the app can write to.

## My part

The event's page says what the event cost **me**, next to what everybody spent. "Who paid and who had what" opens from the
row of people: for each person what they paid, what they had, and the difference.

## Small things

- A new event offers the people of the last one.
- "Add another after saving" in the form of someone else's purchase keeps who paid, the currency and the date.
- The split page no longer warns about unsaved changes when nothing was changed.
- One purchase can be split alone, from its sheet.
- The text for the AI says who shares a purchase so far, and tells it to read photos of receipts.
- The guide's chapter about events is drawn from the app's own screens, and shows who had what and settling up.

## Storage

Database version 12, an auto-migration:

| Where | What |
|---|---|
| `event.fewest_transfers` | the switch |
| `event_purchase.plan` | who shares a purchase that isn't split, as text; empty for "only the payer", null for "everybody" |
| `event_transfer` | a transfer that belongs to an event: `operation_id`, `event_id`, `is_move` |

"Who owes whom" stays worked out, never stored: the shares of the split purchases, minus the transfers of the event. So a
transfer that is edited or deleted anywhere else is followed.

## Done when

- The New Year example gives exactly the two lists above, and the debts in the accounts agree with either of them.
- Anna pays 84 in two parts, and the event says what is left after each.
- Everything an event wrote can be taken back, and the balances are what they were.
