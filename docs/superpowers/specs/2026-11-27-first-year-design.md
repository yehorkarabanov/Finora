# Range picker starts at the first transaction's year

Issue: #68. Size: small change (short design).

## Intent

The month/year range wheels currently offer `today.year - 4 … today.year` (2022–2026 in the screenshot) regardless of
data. Years before the user's first transaction are dead options; years after an old import's start are missing.
The wheel should span exactly the years that hold data.

## Today

`RangeWheelsLogic.years(today, earliest)` already supports a start date and falls back to `today - 4` when it is null.
`wheelYears` also widens the range to include the initial selection. All four callers pass `earliest = null`:

| Caller | Screen |
|---|---|
| `ui/analytics/HomeHeader.kt:132` | Dashboard |
| `ui/analytics/StatisticsHeader.kt:198` | Statistics |
| `ui/analytics/AnalyticsComponents.kt:267` (`PeriodSelector`) | Account statistics |
| `ui/operations/TransactionsFilters.kt:396` | Transactions date filter |

## Approach

There's only one sensible way to do this: give each caller the real `earliest` date. Two alternatives were ruled out.
Changing the default to a bigger fixed span still shows empty years. Reading the date inside the design-system sheet
would make a UI component query the database.

## Design

- **Global first date:** `MIN(occurred_at) FROM operation`, opening balances included. A backdated opening balance
  is where the account's history starts, and balance charts start there too. *(my call)* It's exposed as a
  `Flow<LocalDate?>` from `TransactionRepository` and served by the `(occurred_at, id)` index.
- **Account statistics** use that account's own first entry: `MIN(occurred_at) FROM ledger_entry WHERE account_id = ?`,
  served by the `(account_id, occurred_at, …)` index. *(my call)*
- Dashboard, Statistics and the Transactions filter use the global date. Each view model puts it in its UI state, and
  the screen passes it to `RangeWheelsSheet(earliest = …)`.
- **No data:** `null` becomes the current year only, so the `DEFAULT_YEARS_BACK` fallback is removed. *(my call:
  offering four empty years to a new user makes no sense)* `wheelYears` still widens the range to cover an initial
  selection that falls outside it.
- **Tests:** `RangeWheelsLogic.years` with a null start, an older year, and the current year; DAO tests for both
  `MIN` queries (empty table, opening balance only, mixed).

## Left to the builder

The DAO method names, and whether the global date is shared through `shareIn` the way `TagRepository` shares its data.
