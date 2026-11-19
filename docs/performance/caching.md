# Task: cache shared data so tab switches run no SQL

**Status:** the idea is agreed (2026-11-19). The implementation is still to be designed.
Overview: [overview.md](overview.md).

## What we want

Switching tabs, or reopening a screen, should not re-run SQL queries when nothing in the database
has changed. Frequently used data should already be in memory and handed to the screen at once.

## How it works today

- **No sharing anywhere.** Every repository `observe*()` call creates a new Room flow, and every
  collector of that flow runs its own query. `data/repo` has no `stateIn` or `shareIn`.
- **Room already re-runs only on change.** While a flow is collected, Room repeats the query only
  when a table it reads is invalidated. The waste comes from creating new collectors: new ViewModels
  on every tab visit, and the same flow collected several times inside one ViewModel.
- **The expensive query is used everywhere.** `AccountRepository.observeAll()` wraps
  `AccountDao.observeWithBalance()` (`data/db/Daos.kt`, around line 66), which is a
  `LEFT JOIN ledger_entry` with `SUM ... GROUP BY` over the whole ledger. Many flows are built on
  top of it:
    - `SettingsRepository.displayCurrency` (`SettingsRepository.kt:33`) combines it with the
      setting;
    - `TransactionRepository.observePage`, `observeRecent` and `observeTransaction` pull in accounts
      and categories again (`TransactionRepository.kt:47-60, 81, 103`);
    - `RateRepository` (line 64) combines `accountDao().observeAll()` with `displayCurrency`;
    - `AnalyticsEnvironment.observe()` (`ui/analytics/AnalyticsEnvironment.kt:68-75`) combines
      accounts, categories, rates and display currency.

### The worst case: `TransactionsViewModel`

`ui/operations/TransactionsViewModel.kt`:

- `normalized` (line 125) is a cold `combine(_filter, _sort, accounts, categories, tags)`.
- It is collected **4 times**: by the `init` write-back collector, by `state`, by `summary` and by
  `pagedTransactions`. Each collection subscribes to accounts, categories and
  `observeAllWithUsage()` again.
- `state` subscribes to accounts, categories and tags-with-usage once more.
- `summaryWithConversion` adds `rateRepository.observeTable()` and
  `settingsRepository.displayCurrency`, and the second one subscribes to accounts again.
- `observePage` subscribes to categories and accounts again.
- In total, one visit to Transactions starts **about 20 Room queries**. The balance aggregate runs
  **about 7 times**.
- The sources emit independently, so the 5-way `combine` publishes several intermediate
  `TransactionsUiState`s, and each one recomposes the screen.

### Other screens

- **Dashboard:** `DashboardViewModel` uses `WhileSubscribed(5_000)` (around lines 111 and 145).
  After 5 s away, its six-flow `env`, which uses the balance query twice, and its chart queries all
  restart.
- **Accounts:** `AccountViewModels.kt:68-87` builds one `observeBalanceSeries` per active account.
  Each one runs 3 queries (`AnalyticsRepository.kt:129-137`). `observeAll()` is subscribed twice
  more.
- **Statistics:** `StatisticsViewModel` uses `environment.observe()` (six flows) plus about 4
  grouped-aggregate queries and 1-2 trend queries. All of it is rebuilt on every visit.
- **Edit forms:** `TransactionEditViewModel`, `TransferEditViewModel`, `RecurringEditViewModel` and
  `CsvExportViewModel` also subscribe to accounts, categories and tags directly.

## The agreed idea

- **Share in the repositories.** The repositories are already `@Singleton` (Hilt), so they are the
  natural owners. Each one would expose its frequently used stream once, as a shared hot flow, and
  every ViewModel would read that single copy. No new standalone cache class.
- **Candidates:**
    - `AccountRepository.observeAll()` (accounts with balance). This one matters most.
    - `CategoryRepository.observeAll()`.
    - `TagRepository.observeAll()` and `observeAllWithUsage()`.
    - `SettingsRepository.displayCurrency`.
    - `RateRepository.observeTable()`.
- **Freshness:** Room invalidation keeps the shared copy correct. When a write touches a table, the
  one shared query re-runs and every screen gets the new value.
- **Inside a ViewModel:** collect each repeated flow once. For example, share `normalized` in
  `viewModelScope` instead of collecting it 4 times.

## Still to decide (the implementation discussion)

- **Lifetime:** should the shared flows live forever (`SharingStarted.Eagerly` or `Lazily` on an
  app-wide scope), or stop after a timeout (`WhileSubscribed(n)`)?
    - Forever means the data is always ready, but the ledger SUM keeps re-running after every write
      even when no screen shows it.
    - A timeout saves that work, but brings back a cold start after long idle periods.
- **Scope:** a new Hilt-provided `@ApplicationScope CoroutineScope`. Nothing like it exists yet.
- **Coordination:** whether the "tab state" work (keeping ViewModels alive) makes some of this less
  urgent. The two help different things, so both are likely still wanted.
- **Bonus:** whether the shared upstream should also map rows on `Dispatchers.Default` (it overlaps
  the optional `flowOn` todo).
- **Tests:** how to check that a second subscriber triggers no new query. One option is a Room
  `InvalidationTracker` or query counter in an instrumented test.
- **Data restore:** whether the restore flow (`BackupRepository`), which replaces the whole
  database, keeps the shared flows valid or needs them restarted.
