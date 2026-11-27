# Sorting by amount across currencies

Issue: #12. Size: small change (short design).

## Intent

Sorting transactions by amount should work when several currencies are in view. Amounts are compared after conversion
to the display currency at the cached rates. That's approximate, and that's acceptable: the user wants "my biggest
spends", not accounting precision.

## Today

- With mixed currencies, `TransactionQuery` sorts by raw `MAX(ABS(amount_minor))`, which is wrong across currencies
  and across decimal precisions (1,000 AMD comes above $9.99; JPY has no minor units).
- The Sort sheet offers amount sorting only when `scopeCurrency != null`.
- `RateRepository` caches a direct rate for every pair among the account currencies and the display currency.
  `RateConverter` is the single conversion rule: a direct pair only, no inverse rate, no third currency.

## Goals / non-goals

- Amount sorting (both directions) works for any scope, with paging intact.
- Not in scope: filtering by amount across currencies, showing converted amounts on rows, historical rates.
- Anti-goal: a second conversion rule (SQL doing its own math with rates).

## Approaches

1. **One multiplier per currency, worked out in Kotlin and passed to SQL** — chosen. Paging keeps working, and the
   conversion rule stays in Kotlin.
2. Join `exchange_rate` inside the SQL sort — rejected. It duplicates the direct-pair rule in SQL and casts rates
   stored as text.
3. Load everything and sort in memory — rejected. It breaks paging (#54).

## Design

- **Multipliers:** `SortFactors.build(currencies, display, table): Map<String, Double>`, a pure domain function. For
  each currency in view:
  - the display currency itself gets `1.0 × 10^(0)`;
  - any other currency gets `rate(c → display) × 10^(display.scale − c.scale)`, taken from the same direct
    `CurrencyPair` lookup `RateConverter` uses (the lookup is extracted and shared, not copied);
  - a currency with no rate is left out of the map.

  The multipliers only decide the order and are never shown, so `Double` is fine.
- **Query:** `TransactionQuery.build` gets `sortFactors: Map<String, Double>?`. When the sort is by amount, there is
  no `scopeCurrency`, and multipliers are given:

  ```sql
  ORDER BY (SELECT MAX(ABS(e.amount_minor) * CASE e.currency_code WHEN ? THEN ? … ELSE NULL END)
            FROM ledger_entry e WHERE e.operation_id = o.id) DESC NULLS LAST,
           o.occurred_at DESC, o.id DESC
  ```
  (ASC mirrors this, with `NULLS LAST` kept so unconvertible rows always go last *(my call)*. Normally every
  rate exists, because `RateRepository` requests every pair among all account currencies (archived ones included) and
  the display currency. A rate is missing only in edge cases: no network yet after a new account or a display-currency
  change; the provider not returning a pair, which the code already handles by retrying after 24 h; or a dropped bad
  row. `NULLS LAST` needs
  SQLite ≥ 3.30; minSdk 33 ships 3.32.) A transfer sorts by its larger converted side. A single-currency scope keeps
  today's exact integer sort.
- **Paging:** `TransactionRepository.observePage` also combines `RateRepository.observeTable()` and the display
  currency, **only** for amount sorts with no single currency, so a date sort never rebuilds the pager because of
  rates. When rates change (about daily), the pager rebuilds.
- **Sort sheet:** amount sorting is always enabled. With mixed currencies, its rows get the subtitle "≈ in PLN at
  current rates" (the display currency code). *(my call)* Rows keep showing their original amounts.
- **Tests:** `SortFactors` (display currency, scale difference JPY↔USD, missing rate); `TransactionQuery` SQL
  shape; a DAO test with PLN/USD/JPY entries in the expected order and a currency without a rate at the end in both
  directions.

## Left to the builder

The exact placement of the shared pair lookup; EN/RU strings for the subtitle.
