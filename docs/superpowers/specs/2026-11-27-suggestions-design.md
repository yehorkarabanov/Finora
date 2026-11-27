# Suggestions: recent currencies, region currency, ranked tags

Issues: #70 (most used currencies), #26 (currency by location), plus a new request: tag suggestions per account/category.
Size: small change (short design).

## Intent

Choosing a currency or a tag should start from what the user actually uses, not from a 160-item list or an
alphabetical tag cloud. The thing you picked last time, or picked for this kind of transaction, should be one tap away.

## Goals

- Both currency pickers (`CurrencyPickerSheet`: account form, display currency in Settings) show a **Recent** section.
- A new account's currency is never empty: it starts from a sensible currency.
- The transaction form's `TagPicker` still shows 10 suggestion chips, ranked by how relevant each tag is to the
  account and category chosen in the form.

## Non-goals / anti-goals

- No location permission, no network lookups for the region currency.
- No new table, trigger or migration for usage stats.
- Ranking by count ("most used") — the user explicitly prefers recency.
- Re-querying the database every time the account or category changes in the form.

## 1. Recent currencies (#70)

**"Used" means** (one timestamp per currency, the latest wins):
- the latest `ledger_entry.occurred_at` of any account in that currency;
- an account with no entries counts from its `created_at`;
- the current display currency counts as used "now" in the Settings picker only. *(my call)*

Query (one row per account, uses the `(account_id, occurred_at, …)` index):

```sql
SELECT a.currency_code, MAX(COALESCE(le.occurred_at, a.created_at)) AS last_used
FROM account a LEFT JOIN ledger_entry le ON le.account_id = a.id
GROUP BY a.currency_code
ORDER BY last_used DESC
```

**Sheet layout** (no search query):

```
[ selected currency ]          ← existing group, unchanged
RECENT                         ← SectionHeader
[ up to 5 recent, newest first, selected one excluded ]
ALL
[ full list, selected and recent ones not repeated ]
```

While a search query is typed, only results are shown (as today). `CurrencyPickerSheet` gets a new
`recent: List<Currency> = emptyList()` parameter, so the sheet stays data-free and the catalog keeps working; callers
pass it from their view models. Limit 5 is *my call*.

## 2. Region currency (#26)

- Region currency = `java.util.Currency.getInstance(Locale.getDefault())`, mapped through `CurrencyRegistry`;
  null if the region has no currency or it's not in the registry.
- If there is no history, the Recent section shows only the region currency.
- **New account form prefill** *(my call)*: the most recently used currency; if there are no accounts, the region
  currency; otherwise empty as today. The user can still change it.

## 3. Ranked tag suggestions

**Ranking** for the form's account `A` and category `C` (a transfer has no category: use the source account; no
account chosen: skip account tiers):

1. tags used on operations with category `C` **and** account `A`
2. tags used with category `C`
3. tags used with account `A`
4. the rest, alphabetical (locale collator, as today)

Inside tiers 1–3: most recently used first. *(my call, matching currencies)* Ties: alphabetical. Already selected
tags are excluded; the picker shows the first 10, as today. A typed query filters first and keeps the same order.

**Approach (chosen: 1 of 3).** Considered:
1. **One grouped query, rank in Kotlin** — chosen. Small result, re-ranks instantly as the form changes, pure and
   unit-testable.
2. Tiered `ORDER BY CASE … LIMIT 10` per change — less data, but re-runs on each account/category change and the
   tier SQL is harder to test.
3. Trigger-maintained stats table — fastest reads, but a migration, extra writes and drift risk; overkill.

Query (observed as a Flow; Room re-runs it only when these tables change):

```sql
SELECT ot.tag_id, o.category_id, le.account_id, MAX(o.occurred_at) AS last_used
FROM operation_tag ot
JOIN operation o     ON o.id = ot.operation_id
JOIN ledger_entry le ON le.operation_id = o.id
GROUP BY ot.tag_id, o.category_id, le.account_id
```

`operation_tag`'s PK `(operation_id, tag_id)`, `operation`'s PK and `ledger_entry (operation_id, account_id, …)`
cover the joins, so no table rows outside the indexes are read. A transfer yields two rows (both accounts), which is
correct: the tag was used with each. The builder should confirm the plan with `EXPLAIN QUERY PLAN` in the existing
index audit test.

**Code shape:**
- DAO: `observeTagUsage(): Flow<List<TagUsageRow>>` with the query above.
- Domain: pure `TagSuggestions.rank(tags, usage, accountId, categoryId, selected): List<Tag>` — tested with unit tests
  for each tier, recency inside tiers, transfer, no account, and alphabetical fallback.
- The transaction form view model combines usage with the form's account/category and passes the ranked list to
  `TagPicker` as `allTags` (the picker keeps its `take(10)`; no new UI).

## Left to the builder

Names of new types and where the region-currency helper lives; whether the currency recency query sits in
`AccountDao` or a new DAO; string resources for "Recent" / "All" in every supported language; updating
`docs/ui-design-system.md` for the new `CurrencyPickerSheet` parameter.
