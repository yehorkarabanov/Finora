# Split expense: paying for other people

Issue: #113 (from #108). Builds on [debts](2026-12-23-debts-design.md), #112. Size: project. The look and the open
points were agreed with the owner on 2026-12-23. Points still marked *(my call)* were not discussed; check those first.

## Intent

The owner often pays for several people and tracks each person's debt as a separate account (`Denys`). Today a 180 PLN
restaurant bill for three takes three entries: a 180 expense, then a 60 income on each debt account. That's slow, the
shares are worked out by hand, the incomes land in "Other" because an expense category can't be used, and statistics
show 180 spent and 120 earned. Nothing shows that the entries belong together.

## Goals

- Enter the bill once, choose who it was for, save once.
- The paying account always shows the **full amount paid**.
- Only the owner's share counts as spending.
- A debt account's history explains the debt: what each amount was for, and out of what total.

**Non-goals:** splitting income or transfers; splitting an expense paid from a debt (possible since [debt transfer](2026-12-29-debt-transfer-design.md)); splits in recurring schedules;
tying a repayment to a particular expense; debt reminders; automatic splitting rules; converting old hand-entered pairs;
debts between other people.

**Anti-goal:** separate records that can drift apart after an edit or a delete.

## Approaches

1. **One expense with shares inside** (chosen). One record, shown with its shares. Edits and deletes can't leave half of
   it behind, and several people are just more shares. The cost: an expense can now touch more than one account, and
   every expense total has to use the owner's share.
2. Expense reduced to the owner's share, plus linked transfers (the sketch in the issue). Rejected: the paying account
   would show 60 and two transfers, not the 180 that left it, and the records would have to be kept in sync.
3. Full expense plus linked incomes on the debt accounts. Rejected: statistics stay wrong.

This replaces the issue's "Create linked" idea. There is no second transaction to open: every row opens the same
expense.

For the screens, the owner compared mockups and chose:

| Question | Chosen | Rejected |
|---|---|---|
| Where to split | a separate sheet, opened from one row of the form | people and amounts inside the form (too long with five people) |
| Setting a share | tap the amount: fractions and the keypad below the list | buttons under each person (the list jumps, one more tap); one method for everyone (can't say "80 for Denys, the rest equally") |
| Transaction list | shares as lines inside the expense | one line per expense (used on the Dashboard instead) |
| A typed amount after the total changes | it stays, with a warning | recalculating it |
| Deleting a debt | its shares become the owner's | deleting the expenses too; forbidding it |

## What a split expense records

180 PLN from `Main card`, category Restaurants, shared by the owner, Denys and Anna:

| | Effect |
|---|---|
| `Main card` | −180 |
| `Denys` | +60 |
| `Anna` | +60 |
| Spending, Restaurants | 60 |

- Date, note, category and tags belong to the expense and are shared by everyone.
- A share goes to an active account of the type Debt. Each appears at most once.
- **The paying account is not a debt.** When someone else paid, the owner records only their own share as an ordinary
  expense from that person's account; how the others settle it is not the app's business. So the form has no "Split" row
  while a debt is chosen as the account. If an already split expense is switched to a debt, the row stays, says that
  such an expense can't be split, offers to remove the shares, and saving is blocked. *(my call for the last sentence)*
- My share = total − all other shares. It may be 0 (paid entirely for someone else), never negative.
- An expense without anyone else's share is an ordinary expense.

## Entering a split

### In the form

"Split" is the **last row** of the expense's details, under Tags. It works the same for a new and a saved expense.

```
Tags                             Add tag        Tags                             Add tag
Split                          With whom        Split                   my share 60.00 zł
                                                Denys 60 · Anna 60
```

Without an amount the row is disabled and says why. *(my call)*

### The split sheet

```
Split 180 zł
( Search or new name                    )

Me        equally          ( 60.00 zł ) [✓]
Denys     equally          ( 60.00 zł ) [✓]
Anna      equally          ( 60.00 zł ) [✓]
Vadym                                   [ ]

My share                       60.00 zł
[ Done ]
```

- "Me" comes first and is ticked. Nobody else is ticked in advance, and past shares are not remembered.
- Then come the ticked people, then the rest in the order from the debts spec, **settled ones included**. The field is
  the one from the account picker, but lists only debts: it finds "Денис" → `Denys` and adds a new person by name. The
  new debt is created together with the expense.
- Ticking a person splits the bill equally. Unticking everybody else removes the split.
- "Done" applies the split to the form. Closing the sheet another way leaves the form as it was. *(my call)*

### Changing a share

A tap on an amount opens the keypad below the list; the search field and "My share" step aside. Everyone's amounts
change live.

```
Me        equally            47.25 zł   [✓]
Denys     exact amount       85.50 zł   [✓]
Anna      equally            47.25 zł   [✓]

               Denys's share
                 85|.5 zł
( Equal ) ( ½ ) ( ⅓ ) ( ¼ )       [ zł | % ]
   7        8        9
   …
[ Done ]
```

- `Equal`, `½`, `⅓` and `¼` work with one tap. Typing sets an exact amount, or a percentage after switching to `%`.
- Use the app's existing keypad and amount field, adapted: the fractions take the place of the quick amounts. The share
  is shown large, and a **tap between its digits places the caret**, so 86.5 becomes 85.5 without retyping the ".5". The
  calculator works here too: `35+12+8`.
- A share that was set is labelled in the accent color: `½`, `25%`, `exact amount`. `Equal` returns it to automatic.

**One rule:** a share that was set stays set, and the rest is divided equally among the people left on "Equal".

| For 180 PLN | Me | Denys | Anna |
|---|---|---|---|
| Everyone ticked | 60 | 60 | 60 |
| Denys ½ | 45 | 90 | 45 |
| Denys 80 | 50 | 80 | 50 |
| Denys 80, Anna 25% | 55 | 80 | 45 |
| Denys 80, Anna 40 | 60 | 80 | 40 |

- "Me" can be unticked when the whole bill was for others.
- Whatever is assigned to nobody is mine: with Denys 80, Anna 40 and "Me" unticked, 60 is left over, so "Me" gets it and
  is ticked again.
- **Rounding:** the shares always add up to the total. Every share is rounded down, and the leftover minor units go to me
  (100 / 3 = 33.34 mine, 33.33 each). If I'm not in the split, they go to the first person in the list. When fractions
  and percentages of others add up to the whole bill, what is left is rounding, not a share of mine. *(my call for the
  last sentence)*
- If the shares exceed the total, the sheet shows by how much and "Done" is off. If this happens later because the total
  went down, the form's row shows it and saving is blocked.
- A person whose share comes out as 0 is not recorded. *(my call)*

### Another currency

The share is set in the expense's currency. If the debt uses another one, the line under the name shows what will be
recorded: `⚠ 85.40 zł will be recorded, rate 4.27 from 23 Dec`. While such a share is edited, there are two amounts:

```
  Denys's share         Recorded as debt
    20.00 €       →        86| zł
             ( At the rate: 85.40 zł )
   7        8        9
```

- A tap on either amount edits it with the same keypad. For the right one, the fractions give way to one centered pill
  that returns to the amount at the rate.
- With no rate for the pair, the right amount is empty and required.
- The other rules are in the debts spec, "A share in another currency".

## Changing and deleting

- **Total changed:** shares are recalculated by the same rule. Equal shares, fractions and percentages follow the new
  total; typed amounts don't. The app therefore has to remember how each share was set, not only its amount.
- **What the owner typed never changes by itself.** It gets a ⚠ that never blocks saving, both in the sheet
  ("not recalculated") and in the form's row, so it is seen without opening the sheet:

  ```
  Amount        210 zł   (was 180)
  Split                               my share 65.00 zł
  Denys 80 · Anna 65
  ⚠ Denys: 80 zł not recalculated
  ```
- The same goes for a recorded amount in another currency typed by hand: 86 zł for 20 € stays 86 zł when the share
  becomes 25 €, with a ⚠. An amount converted by the app is recalculated at the rate it was saved with.
- The ⚠ is only shown while editing; it is not stored. *(my call)*
- **Paying account changed to one in another currency:** as today, the typed numbers stay and now mean the new currency.
  Typed shares get the ⚠, and conversions use the latest rate of the new pair. *(my call)*
- **Person removed:** their share goes back into the rule above.
- **Expense deleted:** all shares go with it. The confirmation lists every balance change. If the debt was already
  repaid, the debt account goes negative, meaning the owner now owes that person.
- **Debt account deleted:** today this deletes every transaction touching the account. A split expense is kept instead,
  and the deleted account's share becomes mine: the 180 stays on `Main card`, my share grows from 60 to 120. Transfers
  and ordinary expenses of the account are still deleted. The confirmation says all of it and offers **Archive** as a button:

  ```
  Delete the account Denys?
  2 expenses stay. Denys's share, 85.00 zł, becomes yours, so your spending grows by as much.
  1 transfer is deleted. Main card: −50.00 zł.
  To keep the history, archive the account instead.
  [ Delete ]  [ Archive ]  Cancel
  ```
- **Paying account deleted:** the whole expense goes, shares included, as today. The confirmation says that debts of
  other people change too. *(my call for the last sentence)*
- **Type changed later:** if a debt becomes another type or the paying account becomes a debt, saved splits stay as they
  are. *(my call)*
- Existing rules still apply: no future dates, an archived account stays only where it already was, and an expense
  dated before an account's opening balance (a debt's too) asks to move that balance back.

## Repayment and the opposite case

Neither needs anything new:

- **Denys pays back** 50 of 85: a transfer `Denys → Main card`. Partial and other-currency repayments already work, and
  it isn't income. The account balance (35) is the debt; no expense is marked as "repaid".
- **Vadym paid** 90 for three people: an ordinary expense of 30, my share, from `Vadym`, with its category. The balance
  goes down, and below zero means I owe.

## Where it shows

**Transactions:** the shares are lines inside the expense's row. A tap anywhere opens the expense.

```
TODAY · 23 DEC                                −75.00
Restaurant                             −180.00 zł
Restaurants · Main card                     21:10
 │ My share                              60.00
 │ Denys                                +60.00
 │ Anna                                 +60.00
Coffee                                  −15.00 zł
Restaurants · Main card                     09:20
```

**Everywhere else** (the Dashboard, an account's page, Statistics): one line, `My share 60 · Denys, Anna` in place of
the category and account. *(my call for the account's page and Statistics)*

**Filtered by `Denys`, and on that account's page:** only that account's share. The plus is neutral, not green: it isn't
income.

```
Restaurant                +60   of 180 zł · Main card
Taxi                      +25   of 50 zł · Main card
Denys → Main card          50
```

- With the paying account among the chosen ones, the whole expense is shown with all its lines. With several debts but
  not the paying account, the expense shows a line for each of them and their sum. *(my call)*
- Type, category, tag, date and text filters keep or drop the expense together with its shares.
- An amount filter and amount sorting use the full amount (180), or the shares of the chosen debts when the paying
  account isn't chosen (60).
- **A day's total** uses my share: 60 + 15 = 75. It must not vanish because a share is in another currency, as it would
  today. A day that has only shares of debts shows no total.
- **Expense totals** (Dashboard, Statistics, the Transactions summary; by category, tag, account and over time) use my
  share, attributed to the paying account. An expense where my share is 0 is not counted, but stays in the list.
- **"Paid for others"** is a separate line in a single account's statistics and in the Transactions summary, so the
  figures still add up to the balance change: 3000 − 100 spent − 145 paid for others + 50 repaid = 2805. For a debt it
  reads "Paid for Denys +85". It is neutral in color, is hidden when zero, and never counts as income or as a transfer.

## Other features

- **Duplicate / repeat last:** copies the split with its rules; archived people are left out. *(my call for the latter)*
- **Switching a new expense to Income or Transfer** hides the row; switching back shows the split again. *(my call)*
- **Recurring:** schedules create an ordinary unsplit expense. It can be split afterwards like any other, and the
  schedule is not affected.
- **CSV:** the expense keeps its full amount and gets a "my share" column. Each share is an extra row that points to
  the expense's id and has its own type, so nobody sums it as income. New columns go at the end. There is no CSV import.
- **Backups:** a backup is a copy of the whole database, so splits are included. Older backups still restore, with no
  splits. The database gets a new version, so an older app refuses a backup made after this feature. The integrity check
  must cover splits: shares positive, on distinct accounts other than the paying one, and not above the total. It must
  not check account types, since a type can change later.
- **Old hand-entered pairs** stay as they are. To convert one, split the expense and delete the old incomes.

## What this changes in today's rules

- An expense has exactly one ledger entry today; a split one has one per account involved. Code that takes "the entry" of
  an expense (rows, duplicating, the default account) must take the paying one.
- Statistics add up all entries of an expense, which would give 180 + 60 + 60 = 300 here, and the Transactions summary
  would count the two shares as an income of 120. Both must use my share.
- `docs/requirements.md` §5.2 and §27 say an expense only decreases its own account. Update them with this feature.

## Done when

- The restaurant example gives exactly the balances and the spending in the table above.
- For any split, my share plus the others equals the total, including 100 / 3, three people at ⅓ without me, and mixed
  kinds of shares.
- Changing 180 to 210 with an exact 80 for Denys gives 65 / 80 / 65 and a warning in the form and in the sheet.
- 86.5 can be corrected to 85.5 by placing the caret.
- Editing or deleting the expense from any of its rows updates every account involved.
- Filtering by a debt account shows its share, and the rows add up to its balance (with the opening balance).
- A single account's statistics add up to its balance change with splits in the period.
- Deleting `Denys` keeps the 180 on `Main card` and raises my share to 120; the confirmation says so.
- The form offers no split when the account is a debt.
- A backup with splits restores unchanged; a backup made before this feature still restores.
- The form, the sheet with the keypad, and the list work at font scale 2.0 and on a 320x640 screen.

## Before building

The debts spec comes first: this feature needs the Debt type, quick debts, the search field and suggestions. The split
sheet will be reused by [shared events](2026-12-23-shared-events-design.md) (#114), so keep it independent of the
expense form.

## Left to the builder

How shares are stored, exact spacing and icons (within `docs/ui-design-system.md`, which must be updated with the split
sheet, the share keypad and the list lines), percentage precision, CSV column names, EN/RU strings.
