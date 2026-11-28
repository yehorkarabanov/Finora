# Performance: what is left

The tab-switch freeze work is done. Release warm switches run 0 SQL on every tab and are close to
smooth. The completed task docs were removed; their history is in git (last state at `cf5defb`).
Measurement method and scripts: [benchmark.md](benchmark.md); compare new checkpoints against
`c5-cache` (`a98ab75`). The sections below are in priority order.

## Open

### 1. Baseline profile (Stage 8)

Only the libraries' own profiles ship. Cold start and first tab visits got slightly slower with the
Compose bump and Nav 3, and they are the only metrics that regressed. Add a `:baselineprofile`
module with a Macrobenchmark journey (launch, then visit all 4 tabs).

Baseline to beat (`c5-cache` = `a98ab75`, release, seed DB hash `80EA0FC6F1`, medians of 3 runs):

| Metric                              | Value         |
|-------------------------------------|---------------|
| Cold start (`am start -W` TotalTime) | 508 ms        |
| First visit: worst / UI / total     | 51 / 20 / 465 |
| Warm switch: worst / UI / total     | 39 / 15 / 128 |
| Janky per switch, first / warm      | 3.6 / 2.6     |

Run the old and new APK in both orders: on this emulator, whichever APK runs second gets slower.

### 2. Query shape: account and tag filters

`TransactionQuery.buildWhereClauses` writes the account and tag filters as correlated subqueries,
so SQLite walks every operation by date and probes per row. On a 10-year seed (v4): page count
with an account filter 5.9 ms, summary 8.3 ms, 2-tag ALL 7.2 ms. Rewrite as:

```sql
o.id IN (SELECT operation_id FROM ledger_entry WHERE account_id IN (...))
o.id IN (SELECT operation_id FROM operation_tag WHERE tag_id IN (...))
o.id IN (SELECT operation_id FROM operation_tag WHERE tag_id IN (...)
         GROUP BY operation_id HAVING COUNT(DISTINCT tag_id) = ?)   -- ALL
```

Risk: a broad filter with the default date sort may get an extra sort and a slower page 1 (the app
has no `ANALYZE` stats). Measure before and after with `perf/IndexAuditTest` on both seeds:

```powershell
.\gradlew.bat :app:installDebug :app:installDebugAndroidTest
adb push scripts/seed-db/out/Finora-backup-large.db /data/local/tmp/a-3y.db
adb shell "run-as com.yehor.finora sh -c 'mkdir -p files/audit && cp /data/local/tmp/a-3y.db files/audit/'"
adb shell am instrument -w -e indexAudit 1 -e label now -e class com.yehor.finora.perf.IndexAuditTest com.yehor.finora.test/androidx.test.runner.AndroidJUnitRunner
adb exec-out run-as com.yehor.finora cat files/audit/report-now.txt
```

10-year seed: `node scripts/seed-db/generate-seed-db.mjs scripts/seed-db/out/Finora-backup-10y.db 10`.

### 3. Not measured or not checked yet

- Re-tap time on a tab already in its default state (expected ~0).
- An atrace of a warm Dashboard <-> Transactions switch.
- By hand: does an older Dashboard pager page draw in? Pinch zoom on Statistics charts (no
  multi-touch through `adb shell input`).

## Not planned (revisit only if it starts to hurt)

Measured on the 10-year seed. All of these run off the main thread on Room's executor.

- **Amount sort (6-10 ms):** a correlated `MAX(ABS(amount_minor))` per row. The fix is a stored,
  indexed max-amount column on `operation` (migration plus write-path upkeep, per-currency
  variant). It can only serve single-currency scopes: the mixed-currency sort is done with bound
  per-currency factors in the ORDER BY subquery (see
  `docs/superpowers/specs/2026-11-27-multi-currency-sort-design.md`), and factors change with rates.
- **Text search (4 ms):** `LIKE '%x%'` can't use an index. FTS would change matching from
  substring to word/prefix.
- **Paging `COUNT(*)` (2.5 ms, no filter):** Room's `LimitOffsetPagingSource` counts on every load.
  Removing it means a custom keyset `PagingSource` without placeholders.
- **All-time `byTag` / `byCategory` (15 / 11 ms):** temp B-trees for `GROUP BY` and
  `COUNT(DISTINCT)`. All time isn't the default period.
- **ViewModel mapping on Main** (`buildChart`, `ReportBuilder`, `ValuationCardLogic`, `mapToItem`):
  traced at 0.7 ms or less per call. Revisit if a trace on a bigger DB shows one above ~4 ms.

## Keep (rules from the finished work)

- Keep the tab cross-fade, the WaveChart "today" pulse and all chart gestures.
- Do not keep every tab composed (rejected "variant B"). `NavDisplay` composes only the top scene.
- Repository reference flows use `distinctUntilChanged().shareIn(@ApplicationScope,
  WhileSubscribed(60_000), replay = 1)`. The scope runs on `Dispatchers.Default`; don't add `flowOn`
  (it breaks virtual time in tests).
- Do not move `RateRepository.start()` onto the shared balance flow: its collector lives as long as
  the app and would pin the ledger SUM forever. It stays on the cheap `AccountDao.observeAll()`.
- One-shot reads that must be fresh (edit-form account preselection) use a direct DAO read such as
  `AccountRepository.getAccounts()`, not `.first()` on a shared flow, which may return the replay
  cache.
- `TransactionsViewModel`'s write-back collector keeps accounts, categories and tags subscribed for
  the ViewModel's life once Transactions has been visited.
- `ledger_entry` indexes (v4) are written by hand in `MIGRATION_3_4`: Room's auto-migration would
  copy the whole table for an index change.
