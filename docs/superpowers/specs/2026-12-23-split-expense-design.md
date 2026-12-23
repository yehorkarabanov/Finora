# Split expense: paying for other people

Issue: #113 (from #108). Builds on [debts](2026-12-23-debts-design.md), #112. Size: project. Points marked *(my call)* were not discussed with the owner; check those first.

## Intent

The owner often pays for several people and tracks each person's debt as a separate account (`Denys debt`). Today a
180 PLN restaurant bill for three takes three entries: a 180 expense, then a 60 income on each debt account. That's
slow, the shares are worked out by hand, the incomes land in "Other" because an expense category can't be used, and
statistics show 180 spent and 120 earned. Nothing shows that the entries belong together.

## Goals

- Enter the bill once, choose who it was for, save once.
- The paying account always shows the **full amount paid**.
- Only the owner's share counts as spending.
- A debt account's history explains the debt: what each amount was for, and out of what total.

**Non-goals:** splitting income or transfers; splits in recurring schedules; tying a repayment to a particular
expense; debt reminders; automatic splitting rules; converting old hand-entered pairs.

**Anti-goal:** separate records that can drift apart after an edit or a delete.

## Approaches

1. **One expense with shares inside** (chosen). One record, shown as several rows. Edits and deletes can't leave half
   of it behind, and several people are just more shares. The cost: an expense can now touch more than one account, and
   every expense total has to use the owner's share.
2. Expense reduced to the owner's share, plus linked transfers (the sketch in the issue). Rejected: the paying account
   would show 60 and two transfers, not the 180 that left it, and the records would have to be kept in sync.
3. Full expense plus linked incomes on the debt accounts. Rejected: statistics stay wrong.

This replaces the issue's "Create linked" idea. There is no second transaction to open: every row opens the same
expense.

## What a split expense records

180 PLN from `Bank account`, category Restaurants, shared by the owner, Denys and Anna:

| | Effect |
|---|---|
| `Bank account` | −180 |
| `Denys debt` | +60 |
| `Anna debt` | +60 |
| Spending, Restaurants | 60 |

- Date, note, category and tags belong to the expense and are shared by all its rows.
- A share goes to a debt: an active account of the type Debt, other than the paying one. Each appears at most once.
- My share = total − all other shares. It may be 0 (paid entirely for someone else), never negative.

## Entering a split

The expense form gets a "Split" section. It works the same for a new expense and for a saved one.

```
Amount      180 PLN
Account     Bank account
Category    Restaurants

Split
  ✓ Me               60
  ✓ Denys debt       60
  ✓ Anna debt        60
```

Ticking people splits the bill equally. Tapping a share changes it: `Equal · 1/2 · 1/3 · 1/4 · % · amount`. The amount
field uses the form's existing calculator, so `35+12+8` works.

**One rule:** a share that was set stays set, and the rest is divided equally among the people left on "Equal".

| For 180 PLN | Me | Denys | Anna |
|---|---|---|---|
| Everyone ticked | 60 | 60 | 60 |
| Denys 1/2 | 45 | 90 | 45 |
| Denys 80 | 50 | 80 | 50 |
| Denys 80, Anna 40 | 60 | 80 | 40 |

- "Me" can be unticked when the whole bill was for others.
- Whatever is assigned to nobody is mine: if every other share is set and money is left over, "Me" gets it, even if it
  was unticked or set. *(my call)*
- **Rounding:** the shares always add up to the total. Leftover minor units go to me (100 / 3 = 33.34 mine, 33.33
  each). If I'm not in the split, they go to the first person in the list. *(my call for the second case)*
- If the shares exceed the total, saving is blocked and the form shows by how much.
- A person whose share comes out as 0 is not recorded. *(my call)*
- **Who is offered:** people are suggested in the order from the debts spec, settled ones included, and a new person is
  added by typing a name. Nobody is ticked in advance and shares are not remembered. *(my call)*

### Another currency

The share is set in the expense's currency. If the debt uses another one, the amount added to it is converted at the
latest saved rate, with a warning that shows the result before saving. It can be corrected by hand. The rules are in the
debts spec, "A share in another currency".

## Changing and deleting

- **Total changed:** shares are recalculated by the same rule. Equal shares, fractions and percentages follow the new
  total; typed amounts don't. The app therefore has to remember how each share was set, not only its amount.
- A typed amount that was not recalculated gets a ⚠ and "fixed, not recalculated". It never blocks saving.

  ```
  Amount        210 PLN   (was 180)
  ✓ Me           65
  ✓ Denys debt   80   ⚠ fixed, not recalculated
  ✓ Anna debt    65
  ```
- The same ⚠ appears when a share changed but its hand-typed amount in another currency did not. A converted amount is
  recalculated at the rate it was saved with. *(my call)*
- The ⚠ is only shown while editing; it is not stored. *(my call)*
- **Person removed:** their share goes back into the rule above.
- **Expense deleted:** all shares go with it. The confirmation lists every balance change. If the debt was already
  repaid, the debt account goes negative, meaning the owner now owes that person.
- **Debt account deleted:** today this deletes every transaction touching the account. A split expense is kept instead,
  and the deleted account's share becomes mine, so spending goes up. The confirmation says how many expenses are
  affected and still suggests archiving. *(my call: otherwise deleting `Denys debt` would erase the 180 from the bank)*
- **Paying account deleted:** the whole expense goes, shares included, as today.
- Existing rules still apply: no future dates, an archived account stays only where it already was, and an expense
  dated before an account's opening balance asks to move that balance back.

## Repayment and the opposite case

Neither needs anything new:

- **Denys pays back** 50 of 85: a transfer `Denys debt → Bank account`. Partial and other-currency repayments already
  work, and it isn't income. The account balance (35) is the debt; no expense is marked as "repaid".
- **Denys paid for me:** an ordinary expense of my share from `Denys debt`. His balance goes down, and below zero means
  I owe him.

## Where it shows

**All transactions:** the expense, with its shares directly under it.

```
Restaurant             −180   Restaurants · Bank account
                              my share 60
  ↳ Denys debt          +60   for "Restaurant"
  ↳ Anna debt           +60   for "Restaurant"
```

**Filtered by `Denys debt`:** only that account's row.

```
Restaurant              +60   of 180
Taxi                    +25   of 50
Denys debt → Bank       −50
```

- An account filter shows only the rows of the chosen accounts. Type, category, tag, date and text filters keep or drop
  the expense together with its shares. An amount filter and amount sorting look only at the rows of the chosen
  accounts. *(my call)*
- Recent transactions on the Dashboard show one line per expense, with "my share 60". *(my call)*
- **Expense totals** (Dashboard, Statistics, the Transactions summary; by category, tag, account and over time) use my
  share, attributed to the paying account. An expense where my share is 0 is not counted. *(my call for the 0 case)*
- **A single account's statistics** get a line "Paid for others": −120 for `Bank account`, +60 for `Denys debt`, so the
  figures still add up to the balance change. It is hidden when zero. Shares are not counted as income or as transfers.
  *(my call)*

## Other features

- **Duplicate / repeat last:** copies the split with its rules. *(my call)*
- **Recurring:** schedules create an ordinary unsplit expense. It can be split afterwards like any other, and the
  schedule is not affected. *(my call)*
- **CSV:** the expense keeps its full amount and gets a "my share" column. Each share is an extra row that points to
  the expense's id and has its own type, so nobody sums it as income. New columns go at the end. *(my call)* There is
  no CSV import.
- **Backups:** a backup is a copy of the whole database, so splits are included. Older backups still restore, with no
  splits. The integrity check must cover splits: shares positive, on distinct accounts other than the paying one, and
  not above the total.
- **Old hand-entered pairs** stay as they are. To convert one, split the expense and delete the old incomes.

## What this changes in today's rules

- An expense has exactly one ledger entry today; a split one has one per account involved.
- Statistics add up whole ledger amounts of expenses; they must use my share.
- `docs/requirements.md` §5.2 and §27 say an expense only decreases its own account. Update them with this feature.

## Done when

- The restaurant example gives exactly the balances and the spending in the table above.
- For any split, my share plus the others equals the total, including 100 / 3 and mixed kinds of shares.
- Editing or deleting the expense from any of its rows updates every account involved.
- Filtering by a debt account shows its share, and the rows add up to its balance (with the opening balance).
- A backup with splits restores unchanged; a backup made before this feature still restores.

## Before building

The debts spec comes first: this feature needs the Debt type, quick debts and suggestions. The UI follows the
unified UI from PR #109.

## Left to the builder

How shares are stored, the exact layout and icons (within `docs/ui-design-system.md`), percentage precision, CSV column
names, EN/RU strings.
