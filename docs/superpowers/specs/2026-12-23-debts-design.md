# Debts: their own kind of account

Issue: #112. Followed by [split expense](2026-12-23-split-expense-design.md) (#113) and
[shared events](2026-12-23-shared-events-design.md) (#114). Size: project. Points marked *(my call)* were not discussed
with the owner; check those first.

## Intent

The owner tracks what friends owe as ordinary accounts (`Denys debt`). The accounting works and should stay. What
doesn't: debts are mixed in with real money, a new person means filling in the whole account form, and settled debts
keep cluttering the lists.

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

## A debt

- An account with the type **Debt**, next to Bank, Cash, Savings, Investment and Other. It has one currency.
- Balance above zero: they owe me. Below zero: I owe them. The app says this in words, not only with a sign.
- Any account can be switched to or from Debt in its edit form; history and balance don't change. Existing accounts are
  not converted automatically, so the owner switches `Denys debt` and the others once. *(my call: guessing from names
  is unreliable)*

| What happened | How it is recorded | Denys |
|---|---|---|
| I paid 60 of a bill for Denys | a share of my expense (split spec) | +60 |
| Denys paid 50 for me | an expense of 50 from `Denys debt` | −50 |
| I lent him 100 | a transfer `Bank account → Denys debt` | +100 |
| He paid back 40 | a transfer `Denys debt → Bank account` | −40 |
| He won't pay back 20 | an expense of 20 from `Denys debt` | −20 |

Only the first row is new.

## Quick debt

- Wherever a debt can be chosen, typing a name offers "Add ‹name›". The name is the only thing required.
- This works in a split, in both sides of a transfer, and as the account of an expense (someone new paid for me).
  *(my call: discussed for splits only)*
- The new debt uses the transaction's currency, which can be changed before saving. It gets a default icon and color
  and no opening balance. In a transfer, that is the currency of the other side. *(my call)*
- It is created together with the transaction. Leaving the form without saving creates nothing.

## Settled debts

- A debt with a balance of exactly 0 is **settled** and hidden from the Accounts list, account filters and account
  pickers. It returns as soon as its balance is not 0.
- A debt with no transactions yet stays visible, so one created by hand doesn't vanish at once. *(my call)*
- **Accounts tab:** settled debts sit in a collapsed "Settled (3)" section, like archived accounts. *(my call)*
- **Filters:** a "Show settled debts" option. A settled debt that is already selected stays visible.
- **Hiding never changes a number.** Its past transactions stay in the history and count in totals as before.
- In a split and in search, settled debts are always offered, since the same friends come up again.
- Archiving still works for debts and hides them everywhere, suggestions included. *(my call)*

## Finding a person

**Order.** By number of transactions in the last 30 days, then by number of all transactions, then by the latest one.
Everything counts: shares, expenses they paid for me, loans and repayments. The same order is used for the debts in
every account picker.

**Search** ignores letter case and accents and works across alphabets: "Денис" finds `Denys debt`, and `Sasha` finds
"Саша". Typing the start of any word in the name is enough.

- Use the ICU transliterator built into Android (`android.icu.text.Transliterator`, API 29+; minSdk is 33). No
  hand-made letter table.
- One rule isn't enough. Checked with desktop ICU 77.1:

  | | General (`Any-Latin`) | `Russian-Latin/BGN` | `Ukrainian-Latin/BGN` |
  |---|---|---|---|
  | Денис | denis | denis | denys |
  | Саша | sasa | sasha | sasha |
  | Юлия | ulia | yuliya | yulyya |
  | Єгор | egor | (not converted) | yehor |

  So both the typed text and the names are converted by all three, then stripped of accents (`Latin-ASCII`). A name
  matches if any version matches.
- Not verified on Android yet. **Check first** that the two BGN rules exist on the minimum API level. Without them,
  search falls back to the general rule and won't match `Denys`.
- Known limits: Japanese names are unreliable, and spellings that really differ (`Yulia` / "Юлия") may not match.
  "Add ‹name›" therefore always stays below the suggestions, which also allows two people with the same name.

## A share in another currency

Denys's debt is in PLN and I paid 20 EUR for him:

```
✓ Denys debt      20 EUR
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

- The total counts only the chosen account types. Default: **Bank, Cash, Savings, Other**. Not counted: **Investment,
  Debt**. *(my call for Savings and Other: Savings is still available money, and Other is what an account with an
  unknown type becomes)*
- The choice is made on the Accounts tab, from the total itself. It is a setting, so backups include it.
- Whatever has a balance and isn't counted is listed under the total, so money doesn't seem to vanish after the update:

  ```
  Total                     4 500 PLN
  Not included: Investments 12 000 · Debts +35
  ```
- The share bar under the total covers the same accounts as the total.
- Nothing else depends on this setting. The Dashboard still shows no total balance.
- `docs/requirements.md` §11.5 defines the valuation as all active accounts; update it.

## Where debts show

- **Accounts tab:** money accounts, then a "Debts" group, then the settled and archived sections. Custom grouping and
  order between groups are a UI question for later; reordering inside a group works as today.
- **Account pickers and filters:** the same grouping, money accounts first.

## Done when

- Typing a new name in a split and saving creates the debt with the right balance; leaving without saving doesn't.
- Repaying a debt in full hides it, a new share brings it back, and no total changes when it is hidden.
- "Денис" finds `Denys debt` on a device.
- A 20 EUR share on a PLN debt saves the amount shown in the warning, and a later rate update doesn't change it.
- With default settings, debts and investments are not in the total, and are listed as not included.

## Order of work

Debts first (type, groups, settled, total, quick debt in transfers and expenses, search), then the split expense, which
uses quick debts, suggestions and conversion. The UI follows the unified UI from PR #109.

## Left to the builder

Layout, icons, wording and the EN/RU strings (within `docs/ui-design-system.md`), how the rate of a share is stored,
and how suggestions stay fast.
