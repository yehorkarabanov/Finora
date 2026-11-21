# Task: cache shared data so tab switches run no SQL

**Status:** done (2026-11-21, Stage 4). The repositories share their reference flows through
`@ApplicationScope`, and the tab-root ViewModels keep their flows for 60 s. Measured result: see
"Result" at the end and [benchmark-2026-11-21-stage4.md](benchmark-2026-11-21-stage4.md). The text
between is the original analysis, kept for the reasoning.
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
    - `SettingsRepository.displayCurrency` (`SettingsRepository.kt:33`) is **not** built on it. It
      combines the setting with the cheap `AccountDao.observeAll()` (`SELECT * FROM account`, no
      SUM);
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

## Decided (2026-11-21)

- **Lifetime: `SharingStarted.WhileSubscribed(60_000)`.** The shared copy is dropped one minute
  after the last screen stops reading it.
    - Almost every screen reads accounts, so in the foreground the shared flow always has a
      subscriber and the timeout changes nothing there. It only matters when the app is in the
      background: ViewModels let go after 5 s, then the repository stops 60 s later, and background
      writes (for example, recurring generation at midnight) no longer re-run the ledger SUM.
    - `Eagerly` was rejected because it runs the SUM at process start even when nothing shows it.
      `Lazily` was rejected because it keeps the query and its Room observer alive in the
      background forever. The cost difference is small either way.
    - Keep the default `replayExpirationMillis`. On return, a screen gets the last value at once and
      Room sends a fresh one right after. The value can only be stale if something was written while
      the app was in the background.
- **Operator: `shareIn(appScope, WhileSubscribed(60_000), replay = 1)`, preceded by
  `distinctUntilChanged()`.**
    - Not `stateIn`: it needs a fake initial value (`emptyList()`), and then callers such as
      `RateRepository.refreshIfNeeded()` that use `.first()` would get the empty list instead of
      real data.
    - `distinctUntilChanged()` is needed because Room re-emits on every table invalidation, even
      when the result is the same, and `shareIn` (unlike `StateFlow`) does not filter duplicates.
- **Scope:** turn the existing `appScope` in `FinoraApp.kt:24`
  (`CoroutineScope(SupervisorJob() + Dispatchers.Default)`) into a Hilt-provided
  `@ApplicationScope CoroutineScope`, the way Now in Android does it. Inject the dispatcher too, so
  tests can pass `runTest`'s `backgroundScope`. `RateRepository.start()` and
  `RecurringRepository.start()` should receive the same injected scope.
- **Off the main thread: yes, through the scope, with no `flowOn`.** `shareIn` collects upstream in
  the scope's context. Because the app scope runs on `Dispatchers.Default`, the row mapping in the
  repositories already runs off the main thread. A hard-coded `flowOn(Dispatchers.Default)` would
  add nothing and would break virtual time in tests. This does not cover the `combine`s inside
  ViewModels, which still run on Main in `viewModelScope`, so that part of the optional `flowOn`
  todo stays open.
- **Pitfall:** do not move `RateRepository.start()` onto the shared balance flow. Its collector
  lives as long as the app, so it would keep a subscriber forever and turn `WhileSubscribed` into
  `Lazily` in practice. It should stay on the cheap `AccountDao.observeAll()`.
- **Data restore:** no action needed. `BackupImporter.commit()` ends with
  `ProcessRestarter.restart()`, so the shared flows are rebuilt in a fresh process.

## Still to decide: answered

- **Coordination:** both done. Stage 4 Task 3 shares the repository flows, and Task 4 keeps the
  tab-root ViewModels' flows for 60 s (`TabSharing`). They help different things, and both were
  needed to reach 0 SQL on every revisit.
- **Tests:** a `QueryCounter` built on Room's `setQueryCallback`, used in `SharedFlowsTest` and
  `AnalyticsRepositoryTest`.

## Result

Measured on the seed DB (emulator, 3 runs per APK, see
[benchmark-2026-11-21-stage4.md](benchmark-2026-11-21-stage4.md)): SQL per switch went
from 5 (warm) and 9 (stale) at the Stage 3 head to **0 on every tab**, in both classes. First visits
went from 20 to 5 (Transactions 7, Accounts 3, Statistics 4). Frame times did not change measurably
on release.

### Staleness semantics

The shared flows use the default `replayExpirationMillis`. After the shared upstream stops (60 s
with no subscriber), the replay cache keeps its last value until the next subscriber restarts the
upstream. Two consequences:

- A new subscriber gets that last value at once, then Room's fresh value right after. It can only
  differ if something was written while no screen had subscribed for 60 s. That includes the
  foreground: the upstream also stops after 60 s on a sub-screen with no subscriber (account
  detail, Settings), and a write there leaves the replay value stale until the next subscriber.
- In practice some flows never stop. Once Transactions has been visited, its `init` write-back
  collector on `normalized` (`TransactionsViewModel.kt` ~191) is a permanent subscriber of
  accounts-with-balance, categories and tags-with-usage for the ViewModel's life.
  `RateRepository.start` permanently subscribes `displayCurrency` (cheap, allowed).
- A one-shot `.first()` on a shared flow taken while the upstream is stopped returns the cached
  value without querying. The edit forms therefore do not use it: their account preselection reads
  through `AccountRepository.getAccounts()`, a direct DAO read. Saving re-validates against the DB
  anyway.
