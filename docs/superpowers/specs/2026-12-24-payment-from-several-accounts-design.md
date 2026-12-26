# One expense paid from several accounts

Extends [split expense](2026-12-23-split-expense-design.md) (#113). Size: project. The model and the look were agreed
with the owner on 2026-12-24. Points still marked *(my call)* were not discussed; check those first.

## Intent

The rent is 4000: the parents' account pays 3000 and the owner's card pays 1000. Both accounts are in the app. Today
that takes two expenses, typed one after the other, and nothing shows that they are one bill.

## Goals

- Enter the bill once, choose the accounts, save once.
- Spending is the whole bill. Unlike a debt, an account gives money and gets nothing back.
- Paying from accounts and sharing with people are never confused with each other.
- An expense from one account looks and works exactly as it does today.

**Non-goals:** incomes and transfers; recurring schedules (they can't be shared with debts either); joining two expenses
that were already entered; an account that isn't in the app (then the expense is just the owner's own amount).

**Anti-goal:** asking the owner anything about how debts are divided between accounts.

## The model

**A bill paid from several accounts is several ordinary expenses that the app shows and edits as one.** Each part has one
account and one amount, like any expense, and knows which payment it belongs to. "Payment" below means the whole group.

The parts always have the same date, category, note and tags. They are written together or not at all, and nothing in the
app edits a single part, so they can't drift apart.

**Debts are taken from the whole bill.** The owner sets them once, on 4000. The app puts them on the parts by itself: on
the first account, and only what doesn't fit there on the next one. The one reason for this rule is that statistics by
account must add up to the total. It is never shown as a choice.

| 4000: Parents 3000, My card 1000, Denys owes 1000 | Balance | Spending |
|---|---|---|
| Parents | −3000 | 2000 |
| My card | −1000 | 1000 |
| Denys | +1000 | |
| **Total** | | **3000** |

If Denys owes 3500 of it, 3000 is taken from Parents and 500 from My card: spending is 0 and 500.

## Approaches

1. **Linked ordinary expenses** (chosen, the owner's idea). Balances, statistics and the filter by account are right as
   they are, because every part is an ordinary expense. The cost: lists have to join the parts.
2. One expense with several debits. Rejected: everything that reads an expense expects one paying account, so editing,
   filters, deletion, the export and the integrity check would all change, for the same look.
3. The full amount from the main account and a part returned to it, as with debts. Rejected: statistics would say that
   the parents spent 4000 and the owner nothing.

| Question | Chosen | Rejected |
|---|---|---|
| Where to choose accounts | the form's account field, in a sheet of its own | one sheet with accounts and debts: the same tick would take money in one group and return it in the other; "Split" asking first what to split |
| Debts together with several accounts | allowed, from the whole bill | forbidding it; dividing every debt between the accounts in proportion (amounts nobody typed, for no visible gain) |
| Filtered by one account | that account's part, as an ordinary row | "of 4000 · Parents" in the row |

## Entering

### Choosing the accounts

The account picker of an expense gets an action beside the title of the Accounts group, "Several" with the link mark. It
opens the payment sheet. *(At first it was the last row of the group; the owner found that it looked like one more
account.)* Once there are several accounts, the form's account row and the pill under the amount open that sheet directly.
Without an amount a tap says why it doesn't open. *(my call)*

```
Pay 4000 zł
( Search                                )

Parents    the rest        ( 3000.00 zł ) [✓]
My card    ¼               ( 1000.00 zł ) [✓]
Cash                                      [ ]

Taken from accounts          4000.00 zł
[ Done ]
```

- Ticks, amounts, fractions, percentages, the calculator and the caret work as in the split sheet, by the same rule: a
  part that was set stays set, the rest is divided equally. A single part left on "Equal" is labelled "the rest".
- The account chosen in the form comes first and is ticked. It sets the currency of the bill and gets the leftover minor
  units. If it is unticked, the next ticked account with the same currency takes its place and gets what the others leave.
  A single account in another currency pays the whole bill in its own, as the sheet showed it. Otherwise the main account
  stays: the bill never changes its currency by itself. *(my call)*
- Only active accounts that are not debts are listed; an archived one stays where it already was.
- With one account left ticked it is an ordinary expense again. An account whose part comes out as 0 is not recorded.
  *(my call)*
- An account in another currency works as a debt in another currency does: converted at the rate, which can be corrected
  by hand, with the same warnings.
- The words "share", "me" and "split" don't appear in this sheet.

### In the form

```
Accounts                       2 accounts
Parents 3000 · My card 1000
…
Split                 my share 3000.00 zł
Denys 1000
```

- The two rows are independent. Changing one never changes what was set in the other.
- Accounts that take part in the payment are no debts, so "Split" is available as usual.
- **Amount changed:** the parts follow the same rule as shares. A typed amount stays, with a ⚠. Parts above the total
  block saving, and the row says by how much.
- **Debts that don't fit:** what the accounts in the bill's currency can't hold goes on one in another currency. The part
  written there is converted to that account's currency, and the debt still gets exactly what the split showed. *(changed
  on 2026-12-26: this used to block saving, though the bill was paid and the debts were smaller than it)*
- **Switching a new expense to Income or Transfer** keeps the first account; switching back shows the parts again.
  *(my call)*

## Where it shows

**Transactions, all accounts:** one row. The accounts come first, with a minus; then my share and the debts, as today.
Without debts there are only the accounts.

```
Apartment 🔗                          −4000.00 zł
Rent                                        09:07
 │ Parents                           −3000.00
 │ My card                           −1000.00
 │ My share                           3000.00
 │ Denys                             +1000.00
```

The accounts and the shares are two groups with a gap between them, and every line has its account's icon and color, so a
bank card is never taken for a person. Shared expenses without a payment get the icons too.

**Everywhere else** (the Dashboard, Statistics): one line, with "Parents, My card" in place of the account.

**Filtered by one account, and on its page:** only its part, as an ordinary row with the link mark. A part that carries
debts looks like any shared expense today.

```
Apartment 🔗                          −1000.00 zł
Rent · My card                              09:07
```

**Filtered by several accounts:** the parts of the chosen ones, joined, with their sum. When a chosen debt is written on
an account that isn't chosen (everything but Parents), the lines are My card −1000 and Denys +1000, without "My share":
the card paid nothing for him. **Filtered by Denys:** `+1000 of
4000 zł · Parents, My card`.

- **The link mark** is a small icon after the title, where a recurring transaction has its own. It says why a tap on
  −1000 opens a form with 4000.
- A tap on any part, anywhere, opens the whole payment.
- **Counted once:** a payment is one operation in the list, in its summary and in every count of Statistics. It takes
  one place among the recent transactions.
- The amount filter and the amount sorting use the amount the row shows.
- Totals of a day, a category, a tag and a period need no change: they add up the parts.

## Changing and deleting

- **Deleting the expense** deletes every part. The confirmation lists every balance change, as for a shared expense.
- **Deleting an account** deletes its part. The rest stays, and a single part left becomes an ordinary expense. Debts on
  the deleted part go with it, as they do today when a paying account is deleted, and the confirmation says so.
- **Deleting a debt** makes its share the owner's, on every part. In the confirmation the payment counts as one expense.
- **Duplicate / repeat last** copies the accounts and how their parts were set; archived ones are left out.
- **The account a new expense starts with** is the first one of the latest payment, not its last part. *(my call)*
- Existing rules apply to every part: no future dates, and an expense before an account's opening balance asks to move
  that balance back.

## Other features

- **Shared events** (#114): a payment is one purchase of 4000. It is added to an event and split there as a whole. Not
  part of this change: #120 isn't merged, so whichever comes second joins the two.
- **CSV:** every part is a row of its own, so the columns still add up. A new last column has the same value for the parts
  of one payment and is empty otherwise.
- **Backups:** payments are included, older backups still restore. The database gets a new version. The integrity check
  covers payments: at least two parts, all of them expenses on distinct accounts with the same date and category.

## Within the app's UI rules

- Amounts come from `SplitCalculator`, the only place where parts of a bill are worked out.
- The payment sheet and `SplitSheet` share their rows, keypad, calculator and state. What they have in common moves out of
  `SplitSheet` into shared components; nothing is copied.
- The link mark and the recurring mark are one component.
- Sizes, colors and text come from the tokens, strings from `strings.xml` (EN and RU), and `DesignSystemBoundaryTest`
  stays green. A new shared component gets a catalog entry.
- `docs/ui-design-system.md` gets the payment sheet, the link mark and the account lines of a row;
  `docs/requirements.md` §5.2 gets the payment.

## Done when

- Both examples above give exactly those balances and that spending, by account and in total.
- For any payment the parts add up to the bill, and so do my share and the debts, including 100 / 3 from three accounts.
- The rent is one row and one operation with all accounts, and an ordinary −1000 when filtered by My card.
- Changing 4000 to 4400 with My card on ¼ gives 3300 / 1100; with an exact 1000 it gives 3400 / 1000 and a warning.
- Editing or deleting it from any of its rows updates every account and debt involved.
- A payment is never split by the end of a page while scrolling, in every sorting.
- Deleting My card leaves an ordinary expense of 3000 from Parents, with Denys's 1000 unchanged.
- A backup with payments restores unchanged; a backup made before this feature still restores.
- The sheet, the form and the row work at font scale 2.0 and on a 320x640 screen.

## Before building

The owner decided on 2026-12-24 to build this on master, without waiting for shared events (#120). Both change the split
sheet, the database version and the same form, so the second one to be merged has to reconcile them.

## Left to the builder

How the link and the parts' rules are stored, which part keeps the original record when an ordinary expense becomes a
payment (its schedule and its event must stay attached), the icon of the link mark, exact spacing, the CSV column's name,
EN/RU strings.
