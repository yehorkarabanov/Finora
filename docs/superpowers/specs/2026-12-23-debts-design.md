# Debts: their own kind of account

Issue: #112. Followed by [split expense](2026-12-23-split-expense-design.md) (#113) and
[shared events](2026-12-23-shared-events-design.md) (#114). Size: project. The look and the open
points were agreed with the owner on 2026-12-23. Points still marked *(my call)* were not discussed; check those
first.

## Intent

The owner tracks what friends owe as ordinary accounts (`Denys debt`, from now on just `Denys`). The accounting works
and should stay. What doesn't: debts are mixed in with real money, a new person means filling in the whole account form,
and settled debts keep cluttering the lists.

## Goals

- Debts are shown apart from money accounts.
- A debt for a new person is created by typing a name, without leaving the transaction.
- A settled debt disappears by itself and comes back by itself.
- The Accounts total shows money that's actually available, and the owner chooses which account types count.

**Non-goals:** one person with balances in several currencies; reminders; due dates or interest; contacts import;
marking which expense a repayment covers.

**Anti-goal:** changing how other accounts work.

## Approaches

1. **"Debt" as a new account type** (chosen). Balances, transfers, expenses, history, filters, export and backups work
   as they do today.
2. A separate "person" with a balance per currency. Rejected by the owner: it changes the logic of every other account.
3. Keep plain accounts and only group them by hand. Rejected: hiding and quick creation need to know what is a debt.

For the screens, the owner compared mockups and chose:

| Question | Chosen | Rejected |
|---|---|---|
| Accounts tab | one "Debts" group | separate "they owe me" / "I owe" groups (a person jumps between them when the sign changes); groups named by the owner (a feature of its own, may come later) |
| Settled debts | the last row inside the Debts card, opens in place | a separate section next to Archived; a "Show settled debts" switch in filters (it hides why a number is what it is) |
| Order of groups | the owner drags whole groups | fixed order |
| Total | tap the amount, choose types, apply once or as the default | separate buttons beside the amount |
| New person | one field that searches and adds | a second window with name and currency (makes duplicates easy) |

## A debt

- An account with the type **Debt**, next to Bank, Cash, Savings, Investment and Other. It has one currency.
- Balance above zero: they owe me. Below zero: I owe them. **The sign is enough**, no words: the row reads
  `Denys / Debt · PLN / 35`, and a negative balance is red with a minus, as on any account.
- It is named after the person: `Denys`, not `Denys debt`. The app adds nothing to the name.
- Any account can be switched to or from Debt in its edit form; history and balance don't change. Existing accounts are
  not converted or renamed automatically: guessing from names is unreliable, so the owner switches them once by hand.

| What happened | How it is recorded | Denys |
|---|---|---|
| I paid 60 of a bill for Denys | a share of my expense (split spec) | +60 |
| Denys paid 50 for me | an expense of 50 from `Denys` | −50 |
| I lent him 100 | a transfer `Bank account → Denys` | +100 |
| He paid back 40 | a transfer `Denys → Bank account` | −40 |
| He won't pay back 20 | an expense of 20 from `Denys` | −20 |

Only the first row is new.

## Quick debt

The account picker of a transaction gets the search field the category picker already has:

```
( Search or new name            )      ( Денис                       × )
ACCOUNTS                               Denys                Debt · PLN
  Main card                 PLN        + Add "Денис"           [PLN ▾]
  Cash wallet               PLN          New debt
DEBTS
  Anna                      PLN
  Denys                     PLN
  + New debt
```

- Typing filters **all** accounts. "Add ‹name›" is always the last row, under any matches. The name is the only thing
  required; the usual limits for an account name apply.
- "New debt", the last row of the Debts group, only puts the cursor in the field. It is there even when there are no
  debts yet.
- It works for the account of an expense and of an income ("a client owes me 500") *(my call for income)*, and for both
  sides of a transfer. Not in recurring schedules: they can use only accounts that exist. The split spec reuses the
  same field.
- The currency is the one the form shows at that moment; in a transfer, the currency of the other side. The pill in the
  "Add" row changes it.
- Until the transaction is saved, the form shows the person with a "new" badge instead of a balance, and nothing exists
  yet. Saving creates the debt and the transaction together or not at all. Leaving without saving creates nothing.
  Choosing a new person counts as an unsaved change, and they are kept when switching between Expense, Income and
  Transfer. *(my call for the last sentence)*
- The new debt gets no opening balance, a color from the palette and a **person** icon. The account icons have none
  today; add one.
- **Transfer** buttons need two accounts today. One is enough now, since the other side can be someone new.

**Default account.** A new expense or income starts with the account of the latest one. Debts are skipped here:
otherwise, after "Vadym paid 40 for me", the next coffee would be written to Vadym's debt. Duplicate and "repeat last"
still copy a debt, and opening the form from a debt's page still preselects it.

## Settled debts

- A debt with a balance of exactly 0 is **settled**. It leaves the list of debts and returns as soon as its balance is
  not 0, to its old place among its neighbors.
- A debt with no transactions stays visible, so one created by hand doesn't vanish at once. The other side of this: if
  a quick debt's only transaction is deleted, the empty debt stays until the owner deletes it.
- **Accounts tab and Statistics → Accounts:** the last row of the Debts card, "Settled · 3 accounts", closed by
  default. It opens in place like a category with subcategories: indented, smaller icons, grey text. A tap on a person
  opens the usual account page. If every debt is settled, the card holds only this row.
- **Account pickers:** settled debts aren't listed, but search finds them. The account already chosen in the form is
  always listed.
- **Filters:** see below.
- **Hiding never changes a number.** Past transactions stay in the history and count in totals as before.
- **Recurring schedules** on a settled debt keep running, and the debt returns by itself. Only archiving stops a
  schedule, as today.
- **Archiving** still works for debts and hides them everywhere, search and suggestions included.

## Filters

The accounts list of a filter (Dashboard, Transactions, Statistics, CSV export) shows the groups in the order chosen on
the Accounts tab. Settled debts are one row at the end of Debts with its own checkbox:

```
All accounts            [–]
ACCOUNTS
  Main card             [✓]
  Cash wallet           [ ]
DEBTS
  Denys                 [✓]
  Settled · 3        ⌄  [✓]
```

- The checkbox switches all settled debts; opening the row lets the owner choose one. It opens by itself when only some
  of them are chosen, so the choice is never hidden.
- Settled debts are part of "all accounts". Trap: when one account is unchecked, the app stores the list of the
  *remaining* ones, so leaving settled debts out of that list would silently change the totals.
- A chosen debt that becomes settled stays chosen, and the filter pill still shows its name.
- Known and unchanged: one debt in another currency makes "all accounts" mixed, so the amount filter is off. Unchecking
  that debt brings it back.

## Finding a person

**Order.** By number of transactions in the last 30 days, then by number of all transactions, then by the latest one.
Everything counts: shares, expenses they paid for me, loans and repayments. This order is used in account pickers and
search; the Accounts tab, Statistics and filters keep the owner's manual order. *(my call for filters)*

**Search** ignores letter case and accents and works across alphabets: "Денис" finds `Denys`, and `Sasha` finds
"Саша". Typing the start of any word in the name is enough.

- Use the ICU transliterator built into Android (`android.icu.text.Transliterator`, API 29+; minSdk is 33). No
  hand-made letter table.
- One rule isn't enough. Checked on an emulator with API 37 (ICU 78.3):

  | | General (`Any-Latin`) | `Russian-Latin/BGN` | `Ukrainian-Latin/BGN` |
  |---|---|---|---|
  | Денис | denis | denis | denys |
  | Саша | sasa | sasha | sasha |
  | Юлия | ulia | yuliya | yulyya |
  | Єгор | egor | (not converted) | yehor |

  So both the typed text and the names are converted by all three, then stripped of accents (`Latin-ASCII`) and of
  apostrophes: "Ольга" becomes `ol'ga`, which would not match `Olga`. A name matches if any version matches.
- The BGN rules exist on the minimum API level: both are in the ICU data file of Android 13 (API 33). They were *run*
  only on API 37, so cover "Денис" → `Denys` with a device test. If a rule fails to load, search uses the others.
- Creating the three converters took about 0.3 s on the emulator, so create them once and off the main thread. Converting
  a name takes a fraction of a millisecond.
- Known limits: Japanese names are unreliable, and spellings that really differ (`Yulia` / "Юлия") may not match.
  "Add ‹name›" therefore always stays below the suggestions, which also allows two people with the same name.

## A share in another currency

Denys's debt is in PLN and I paid 20 EUR for him:

```
✓ Denys           20 EUR
  ⚠ Will be recorded as 85.40 PLN at 4.27 from 23 Dec
```

- The amount is filled in from the latest saved rate, and the rate's date is shown. It can be changed before saving.
- Once saved, it never changes because of rates.
- Offline, the last saved rate is used. With no rate for the pair, the amount is typed in by hand and is required.
- If the share changes later, a converted amount is recalculated at the rate it was **saved** with, not today's. An
  amount typed by hand stays and gets the ⚠ from the split spec. *(my call)*
- This applies to shares only. Transfers still take both amounts by hand.

This is an exception to the rule that rates never write a stored amount. Record it in `docs/requirements.md` (§8.4,
§10.4, §28, §32).

## The Accounts total

The total counts only the chosen account types. Default: **Bank, Cash, Savings, Other**. Not counted: **Investment,
Debt**. A tap on the amount opens the choice:

```
TOTAL · PLN
4500.00 zł ▾                      3 of 7 accounts
Not included: Investments 12000 · Debts +115
━━━━━━━━━━━━━━━━━━━━━━━━  ━━  ━━━━━━

What counts in the total
  All types                       [–]
  Bank                3200.00     [✓]
  Cash                 300.00     [✓]
  Savings             1000.00     [✓]
  Investments        12000.00     [ ]
  Debts               +115.00     [ ]
( By default )  (( Show now ))
```

- **Show now** (the filled button) changes the total until the owner leaves the tab. The line under the amount then
  reads "Shown temporarily · Restore".
- **By default** (the outlined button) saves the choice. It is a setting, so backups include it.
- Closing the sheet changes nothing. With no type checked, both buttons are off. *(my call)*
- Only types that have an active account are listed, with their sum in the display currency (`≈` when converted).
  Debts are one net number: 155 − 40 = +115. *(my call for listing only used types)*
- Types that aren't counted but have a balance are listed under the total, so money doesn't seem to vanish after the
  update. This line is separate from today's "Not included: JPY (no rate)".
- The share bar and "3 of 7 accounts" cover what is counted. Settled and archived accounts are not among the 7. When
  everything is counted, it reads "7 accounts", as today.
- Archived accounts never count. Nothing else depends on this setting, and the Dashboard still shows no total balance.
- An automatic display currency (the one of the oldest active account) ignores debts, unless there is nothing else.
- `docs/requirements.md` §11.5 defines the valuation as all active accounts; update it.

## Groups on the Accounts tab

```
ACCOUNTS
  Main card      Bank · PLN         ~~~   3200.00
  Cash wallet    Cash · PLN         ~~~    300.00
DEBTS                                  +155 · −40
  Denys          Debt · PLN                 35.00
  Anna           Debt · PLN                120.00
  Vadym          Debt · PLN                −40.00
  Settled        3 accounts                     ⌄

  Archived       1 account · hidden from totals ⌄
```

- Two groups, by type: Accounts and Debts. With no debts there are no group titles, and the tab looks as it does today.
  *(my call)*
- The Debts title shows what is owed to me and what I owe as two signed numbers; a zero one is left out. In different
  currencies they are converted and marked `≈`. If a debt has no rate, the title shows no numbers. *(my call for the
  last sentence)*
- Debt rows have no sparkline and no "this month" change: lending money isn't income. For the same reason a debt's
  change is not green or red in Statistics → Accounts.
- **Order:** in reorder mode the group titles get a handle too, so the owner can put Debts first. The order of groups is
  a setting, used in pickers, filters and Statistics as well. Accounts can't be dragged between groups: the type decides.
  Settled debts aren't shown in this mode and keep their place.

## Backups and export

- The account type is stored as text, so no new database version is needed for it. A backup with debts restored in an
  older app shows them as "Other"; balances don't change, but they count in that app's total.
- CSV doesn't change. Settled debts are exported like any other account unless they are unchecked.

## Done when

- Typing a new name in a transfer or an expense and saving creates the debt with the right balance; leaving without
  saving doesn't.
- Repaying a debt in full moves it to Settled, a new expense from it brings it back, and hiding it
  changes no total.
- With one account unchecked in a filter, the sums are the same whether a debt is settled or not.
- "Денис" finds `Denys` on a device, and "Ольга" finds `Olga`.
- With default settings, debts and investments are not in the total and are listed as not included. "Show now" is gone
  after leaving the tab; "By default" stays.
- After an expense from a debt, a new expense starts with the last account that isn't a debt.
- Debts put first on the Accounts tab come first in pickers and filters.
- A backup keeps the types, the order of groups and the total's setting.
- With the split expense: a 20 EUR share on a PLN debt saves the amount shown in the warning, and a later rate update
  doesn't change it.

## Order of work

Debts first (type, groups, settled, total, quick debt in transfers and expenses, search), then the split expense, which
uses quick debts, suggestions and conversion. The UI follows the unified UI from PR #109.

## Left to the builder

Exact spacing, the person icon, wording and the EN/RU strings (within `docs/ui-design-system.md`, which must be updated
with the new pieces: account groups, the search field in the account picker, the settled row, the total's sheet), how
the rate of a share is stored, and how suggestions stay fast.
