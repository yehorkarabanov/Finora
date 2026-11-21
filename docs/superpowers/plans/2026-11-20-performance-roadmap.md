# Performance Roadmap: tab-switch freeze

> **For agentic workers:** this is an ordering plan across several independent subsystems. Each
> stage below gets its own detailed implementation plan (superpowers:writing-plans) when it starts.
> Execute stage plans with superpowers:subagent-driven-development or superpowers:executing-plans.

**Goal:** remove the micro-freeze on bottom-nav tab switches, in an order where every step is
measurable and nothing blocks on an undecided question.

**Done and removed from this plan:**

- Stage 0: the release crash fix and the release baseline.
- Stage 1: the list, VM dedupe and pulse fixes.
- Stage 3: Navigation 3, built 2026-11-20, which also covered Stage 5 (the undo snackbar) and the
  old Stage 6.
- Stage 2 decisions 1-4, answered in the Nav 3 spec, section 3.

Measured results: `docs/performance/benchmark-2026-11-21.md`.

**Tech Stack:** Kotlin, Jetpack Compose, Navigation 3, Room, Paging 3, Hilt, Perfetto/gfxinfo.

**Spec:** `docs/performance/overview.md`, `caching.md`, `tab-state.md`, `indexes.md`.

## Global Constraints

- Keep the cross-fade. The user chose it.
- Keep the WaveChart "today" pulse and all chart gestures (pager swipe, Statistics pan/zoom/slide).
- Tab behavior follows the 9-row table in `tab-state.md`.
- Variant B (keep every tab composed) is rejected. Do not reintroduce it.
- Measure with `scripts/perf/` (`docs/performance/benchmark.md`). Add a checkpoint per stage and
  record the results next to `benchmark-2026-11-21.md`.

## Review Focus

1. **Returning to a kept tab after more than 5 s.** Every `stateIn(..., WhileSubscribed(5_000))`
   stops while the tab is hidden. Measured: Accounts and Statistics re-query on return; Dashboard
   and Transactions do not (unexplained, see overview "Left" 2). Fix in Stage 4.
2. **Data written on another tab** (add a transaction from Dashboard, then open Transactions). The
   kept tab must show the new row without a manual refresh.
3. **Presets into a tab that has saved state.** The new filter must win over the saved one.
4. **Process death or rotation on a sub-screen of a non-start tab.** The tab history and the
   selected-tab highlight must come back.

---

## Stage 0 leftover (done)

- Done 2026-11-21: release uses `signingConfigs.debug` (local only). `perf-build.ps1` still signs
  the unsigned release APKs of older checkpoints itself.

## Stage 2 leftover: decisions (blocking Stage 4, no code)

Answer these with the user and write the answers into `caching.md`:

1. Caching lifetime: `WhileSubscribed(n)` with a large n, or `Lazily` on an app scope.
   Recommendation: `WhileSubscribed(60_000)` on a new `@ApplicationScope CoroutineScope`. That
   covers tab hopping without re-running the ledger SUM forever after writes.
2. Should the shared upstream run its mapping on `Dispatchers.Default`? Recommendation: yes. It is
   a one-line `flowOn` at the share point, and it absorbs most of the optional off-main-thread
   todo.

## Stage 3 leftover: Nav 3 verification (done)

Done 2026-11-21: a full `connectedDebugAndroidTest` run (152 green), an R8 release process-death
check and the manual checklist (spec 10.1).

## Stage 4: Shared repository flows (`caching.md`)

- First fix the Accounts N+1: `AccountsViewModel.trends` runs 3 queries per account on every visit.
  One grouped query removes 24 of its 29 statements.
- Check whether hidden Nav 3 tabs keep collecting (overview "Left" 2) before choosing the lifetime.
- Add `@ApplicationScope CoroutineScope` (a Hilt module with `SupervisorJob() + Dispatchers.Default`).
- Share these in the `@Singleton` repositories with the Stage 2 lifetime:
    - `AccountRepository.observeAll()` (the ledger SUM, the one that matters most);
    - `CategoryRepository.observeAll()`;
    - `TagRepository.observeAll()` and `observeAllWithUsage()`;
    - `SettingsRepository.displayCurrency`;
    - `RateRepository.observeTable()`.
- Dashboard (overview root cause 6): seed `HomeChartPager` from the cached value instead of `null`,
  and don't replay the WaveChart draw-in when the data hasn't changed.

**Tests:** an instrumented test showing a second subscriber triggers no new query (a query counter
through `RoomDatabase.Builder.setQueryCallback`). A test that a write on one tab reaches a
collector on another (Review Focus 2).

**Done when:** a tab switch with unchanged data runs 0 SQL queries on every tab (today:
Accounts 29, Statistics 8-21), both within 5 s and after 5 s.

## Stage 7: Index audit (`indexes.md`, deferred)

Run `EXPLAIN QUERY PLAN` on the emulator DB for every `AnalyticsRepository` grouped query, plus
`observeWithBalance`, `observeAllWithUsage`, the Paging page query and `observeSummary`. Add the
missing indexes through a Room migration and record query times before and after. This is
independent of the other stages.

## Stage 8: Startup and leftovers

- **Baseline profile.** Overview root cause 7. Add a `:baselineprofile` module with a
  Macrobenchmark journey (launch, then visit all 4 tabs). It targets cold start and first visits,
  which got slightly slower with the Compose bump and Nav 3 (benchmark findings 7-8).
- **Remaining `flowOn(Dispatchers.Default)`.** Apply it to ViewModel-level heavy mapping that
  Stage 4 didn't cover (`buildChart`, `ReportBuilder`, `ValuationCardLogic`, `mapToItem`), only
  where a trace shows it on the main thread.

---

## Order at a glance

Revised 2026-11-21 from `benchmark-2026-11-21.md`. Two changes against the original stage order:

- **The hidden-tab check goes first.** It is cheap, it may be a real bug (hidden tabs re-querying on
  every write), and its answer feeds the Stage 2 lifetime decision.
- **The baseline profile moves ahead of shared flows.** On release, Room runs queries off the main
  thread, so cutting SQL barely moves frame times (Stage 1 halved SQL with no frame change). First
  visits and cold start are the only metrics that regressed, and the profile targets them.

| Order | Step                                            | From stage | Blocks on | Expected win                                        | Risk   |
|-------|-------------------------------------------------|------------|-----------|-----------------------------------------------------|--------|
| 1     | Verify hidden Nav 3 tabs keep collecting        | 4          | –         | possible bug fix; input for the lifetime decision   | low    |
| 2     | Accounts N+1 (one grouped balance-series query) | 4          | –         | Accounts 29 -> ~5 SQL per visit; worst debug switch | low    |
| 3     | Release signingConfig + baseline profile        | 0, 8       | –         | cold start, first visits                            | low    |
| 4     | Decisions (lifetime, flowOn), then shared flows | 2, 4       | 1         | 0 SQL per switch on every tab                       | medium |
| 5     | Index audit                                     | 7          | –         | faster filtered Statistics                          | low    |
| 6     | Remaining flowOn, only where a trace shows it   | 8          | 4         | small main-thread spikes                            | low    |
| –     | Nav 3 verification (run early, in parallel)     | 3          | –         | confidence in the migration before 3-4 build on it  | low    |
