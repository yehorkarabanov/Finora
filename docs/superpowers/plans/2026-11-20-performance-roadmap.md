# Performance Roadmap: tab-switch freeze

> **For agentic workers:** this is an ordering plan across several independent subsystems. Each
> stage below gets its own detailed implementation plan (superpowers:writing-plans) when it starts.
> Execute stage plans with superpowers:subagent-driven-development or superpowers:executing-plans.

**Goal:** remove the micro-freeze on bottom-nav tab switches, in an order where every step is
measurable and nothing blocks on an undecided question.

**Architecture:** measure on a release build, then ship the cheap local fixes. After that come
per-tab history (Nav2 variant A), shared repository flows, and the remaining polish. The Nav3
variant C is built last as a comparison branch against A.

**Tech Stack:** Kotlin, Jetpack Compose, Navigation Compose 2.10.2 (Navigation 3 for variant C),
Room, Paging 3, Hilt, Perfetto/gfxinfo.

**Spec:** `docs/performance/overview.md`, `caching.md`, `idle-pulse.md`, `tab-state.md`,
`nav-a-nav2.md`, `nav-c-nav3.md`, `indexes.md`, and the release-crash entry in `docs/todo.md`.

## Global Constraints

- Keep the NavHost cross-fade. The user chose it.
- Keep the WaveChart "today" pulse and all chart gestures (pager swipe, Statistics pan/zoom/slide).
- Tab behavior follows the 9-row table in `tab-state.md`. The undo snackbar is always the last step.
- Variant B (keep every tab composed) is rejected. Do not reintroduce it.
- Measure the same way every time: `gfxinfo reset` → tap tab → 1.5 s → `gfxinfo framestats`. Take
  cold and warm visits separately, plus one atrace of a warm Dashboard ↔ Transactions switch.
- Record the numbers after each stage in `docs/performance/measurements.md`, created in Stage 0.

## Review Focus

1. **Returning to a kept tab after more than 5 s.** With variant A the ViewModel survives, but
   every `stateIn(..., WhileSubscribed(5_000))` stops while the tab is hidden. So the return still
   re-runs every query and shows initial values until Stage 4 lands. Verify this in Stage 3 and fix
   it in Stage 4.
2. **Data written on another tab** (add a transaction from Dashboard, then open Transactions). The
   kept tab must show the new row without a manual refresh.
3. **Backup restore replaces the whole DB** while shared app-scope flows are live. Every screen
   must show the restored data, and nothing may crash on a closed DB.
4. **Presets into a tab that has saved state** (`Routes.transactions(filter)` and friends, with
   `restoreState = false` at `FinoraNavHost.kt:285/360/392/398/460`). The new filter must win over
   the saved one.
5. **Process death or rotation on a sub-screen of a non-start tab.** The tab history and the
   selected-tab highlight must come back.

---

## Stage 0: Unblock release builds and take a baseline

**Why first:** every comparison doc asks for release numbers, and debug Compose inflates them
several times over. Without a release baseline we can't tell whether a later fix mattered.

- ~~Fix the release launch crash (`IllegalAccessError ... kotlin.collections.i`).~~ Done
  2026-11-20: `packageScope` removed, so R8 optimizes the whole app. Release launches, and Dashboard,
  all tabs, account and expense creation were smoke-tested.
- Add a local release `signingConfig` (the debug keystore is fine for measuring).
- Re-run the overview's switch table on release and write it to `measurements.md`. Also record:
  the SQL query count per switch (Room query callback or `adb shell setprop log.tag.SQLiteStatements
  VERBOSE`), the idle frame count on Statistics, and cold start time.

**Done when:** the release build launches, and `measurements.md` has a release baseline table.

## Stage 1: Cheap local fixes (no open decisions, low risk)

These are independent and can go in any order or in parallel.

**1a. Transactions list first composition** (`ui/operations/TransactionsList.kt`):
- `remember(source) { buildSections(source) }` at line 125;
- add `contentType` to the lazy items;
- split a day into a header item plus row items, so a day's rows don't all compose at once.

**1b. Collapse duplicate collection in `TransactionsViewModel`:**
- share `normalized` once in `viewModelScope` instead of collecting it 4 times;
- stop re-subscribing accounts, categories and tags in `state`, `summary` and `pagedTransactions`.

This cuts about 20 queries to roughly 5 per visit and removes the intermediate `TransactionsUiState`
emissions. It stays inside the ViewModel, so it doesn't depend on the caching decisions.

**1c. Idle pulse: measure, then fix** (`idle-pulse.md` checks 1-4):
- Statistics `StatisticsTrendCard.kt:185` should pass a real `live` (visible and settled), the way
  `HomeChartPager.kt:117` does;
- check whether `StatisticsTags.kt:341` pulses too;
- fix only what the trace shows.

This also covers overview root cause 5: the screen that is leaving stops its pulse.

**Done when:** a warm Dashboard → Transactions switch shows no blank-then-full pop-in, and its
worst frame is lower than the Stage 0 baseline. The Statistics idle trace shows only the dot layer
drawing, with no recompose or layout per frame.

## Stage 2: Decisions (blocking Stages 3-4, no code)

Answer these with the user and write the answers into `tab-state.md` and `caching.md`:

1. Highlight the tab whose history holds the screen? (Proposed: yes.)
2. Presets: (a) open as a sub-screen of the current tab, or (b) switch to Transactions and replace
   its saved filter?
3. "More" screens open on top of the current tab? (Proposed: yes.)
4. Pause animations on a leaving or hidden tab? (Likely already answered by 1c.)
5. Caching lifetime: `WhileSubscribed(n)` with a large n, or `Lazily` on an app scope.
   Recommendation: `WhileSubscribed(60_000)` on a new `@ApplicationScope CoroutineScope`. That
   covers tab hopping without re-running the ledger SUM forever after writes.
6. Should the shared upstream run its mapping on `Dispatchers.Default`? Recommendation: yes. It is
   a one-line `flowOn` at the share point, and it absorbs most of the optional off-main-thread
   todo.

## Stage 3: Per-tab history, variant A (Navigation 2)

**Why here:** this is the main freeze cause (tabs are rebuilt on every switch). The change is
small and low-risk, and it gives working behavior that variant C is later compared against.

Follow `nav-a-nav2.md` steps 1-4: `saveState`/`restoreState` in `onSelect`
(`FinoraNavHost.kt:134`), explicit reselect detection with a reselect event, a reset-to-default
handler in the 4 tab roots, highlight by owning history, and presets per decision 2.

Leave out the undo snackbar (Stage 5).

**Tests:** a Compose UI test with `TestNavHostController` covering `tab-state.md` rows 5-8, plus
Review Focus items 4 and 5.

**Done when:** all 9 checklist rows pass by hand. `measurements.md` has the warm and cold numbers,
and records Review Focus item 1 (expected to still re-query after more than 5 s).

## Stage 4: Shared repository flows (`caching.md`)

**Why after Stage 3:** once ViewModels survive, the remaining cost is the cold restart of their
flows after 5 s and duplicate queries across ViewModels. Both caching docs say to put the cache in
both variants, so it must land before Stage 6.

- Add `@ApplicationScope CoroutineScope` (a Hilt module with `SupervisorJob() + Dispatchers.Default`).
- Share these in the `@Singleton` repositories with the Stage 2 lifetime:
    - `AccountRepository.observeAll()` (the ledger SUM, the one that matters most);
    - `CategoryRepository.observeAll()`;
    - `TagRepository.observeAll()` and `observeAllWithUsage()`;
    - `SettingsRepository.displayCurrency`;
    - `RateRepository.observeTable()`.
- Dashboard (overview root cause 6): seed `HomeChartPager` from the cached value instead of `null`,
  and don't replay the WaveChart draw-in when the data hasn't changed.
- Check that backup restore keeps the shared flows valid (Review Focus 3). If it doesn't, restart
  the shared flows after a restore.

**Tests:** an instrumented test showing a second subscriber triggers no new query (a query counter
through `RoomDatabase.Builder.setQueryCallback`). A test that a write on one tab reaches a
collector on another (Review Focus 2).

**Done when:** a tab switch with unchanged data runs 0 SQL queries, both within 5 s and after 5 s.

## Stage 5: Reselect undo snackbar

"Filters reset · Undo" through the existing shell `SnackbarHost`. It shows only when a reselect
actually cleared filters, and Undo restores them. This completes variant A.

## Stage 6: Variant C (Navigation 3) on a separate branch, then compare

Follow `nav-c-nav3.md`:
- first, type-safe Nav2 routes (they can land on master even if C loses);
- then the `multiplestacks` recipe, `NavKey` args instead of `SavedStateHandle` strings, the Hilt
  Nav3 ViewModel factory, and results-as-events for `CREATED_CATEGORY_ID_KEY`;
- reuse the reselect and reset code from Stage 3.

Compare against A using the `tab-state.md` "How we compare A and C" checklist, on release, with the
same DB. Pick one and delete the other.

**Note:** the docs expect no speed difference. This stage is an architecture decision (adaptive
layouts, explicit stacks), so it can be postponed without hurting performance.

## Stage 7: Index audit (`indexes.md`, deferred)

Run `EXPLAIN QUERY PLAN` on the emulator DB for every `AnalyticsRepository` grouped query, plus
`observeWithBalance`, `observeAllWithUsage`, the Paging page query and `observeSummary`. Add the
missing indexes through a Room migration and record query times before and after. This is
independent of the other stages and can be pulled earlier if Statistics filter changes feel slow
after Stage 4.

## Stage 8: Startup and leftovers

- **Baseline profile.** This is overview root cause 7, and no task file covers it yet. Add a
  `:baselineprofile` module with a Macrobenchmark journey (launch, then visit all 4 tabs). It
  targets the 1.9 s cold start, the 1.1 s Davey frames and the first-visit JIT cost (for example
  4.8 MB compiled for `WaveChart`).
- **Remaining `flowOn(Dispatchers.Default)`.** Apply it to ViewModel-level heavy mapping that
  Stage 4 didn't cover (`buildChart`, `ReportBuilder`, `ValuationCardLogic`, `mapToItem`), only
  where the trace still shows it on the main thread.

---

## Order at a glance

| # | Stage                        | Blocks on | Expected win                                  | Risk   |
|---|------------------------------|-----------|-----------------------------------------------|--------|
| 0 | Release fix + baseline       | –         | trustworthy numbers                           | low    |
| 1 | List / VM dedupe / pulse     | 0         | smaller first-layout spikes, idle 0 work      | low    |
| 2 | Decisions                    | –         | unblocks 3-4                                  | –      |
| 3 | Variant A tab history        | 2         | **main freeze: no rebuild on switch**         | low    |
| 4 | Shared repo flows            | 2, 3      | 0 SQL per switch, no cold restart after 5 s   | medium |
| 5 | Undo snackbar                | 3         | UX completeness                               | low    |
| 6 | Variant C + compare          | 4, 5      | architecture, not speed                       | medium |
| 7 | Indexes                      | –         | faster filtered Statistics                    | low    |
| 8 | Baseline profile + flowOn    | 0         | cold start, first-visit JIT                   | low    |
