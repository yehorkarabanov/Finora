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
- Stage 4: shared repository flows, grouped Accounts query, tab-root VMs keep flows 60 s, Dashboard
  chart seeded from cache. Done 2026-11-21: 0 SQL per warm or stale switch on every tab, frame
  times unchanged on release.

Measured results: `docs/performance/benchmark-2026-11-21.md` and
`docs/performance/benchmark-2026-11-21-stage4.md`.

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
   stops while the tab is hidden. Fixed in Stage 4: 0 SQL on return, within and after 5 s
   (`benchmark-2026-11-21-stage4.md`).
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

Done 2026-11-21. The answers are in `caching.md`, section "Decided":

1. Lifetime: `shareIn(appScope, WhileSubscribed(60_000), replay = 1)` after
   `distinctUntilChanged()`.
2. Off the main thread: yes, through the `Dispatchers.Default` of the injected `@ApplicationScope`.
   No separate `flowOn`, because `shareIn` already collects upstream in the scope's context.

## Stage 3 leftover: Nav 3 verification (done)

Done 2026-11-21: a full `connectedDebugAndroidTest` run (152 green), an R8 release process-death
check and the manual checklist (spec 10.1).

## Stage 7: Index audit (`indexes.md`, done 2026-11-21)

Run `EXPLAIN QUERY PLAN` on the emulator DB for every `AnalyticsRepository` grouped query, plus
`observeWithBalance`, `observeAllWithUsage`, the Paging page query and `observeSummary`. Add the
missing indexes through a Room migration and record query times before and after. This is
independent of the other stages.

Done: schema v4 (`MIGRATION_3_4`, index changes only), harness `perf/IndexAuditTest`, results in
`docs/performance/indexes-2026-11-21.md`. Query-shape follow-ups (correlated `EXISTS` for account
and
tag filters) are listed there.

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

Rows 1, 2 and 4 are done (Stage 4, 2026-11-21).

| Order | Step                                            | From stage | Blocks on | Expected win                                        | Risk   |
|-------|-------------------------------------------------|------------|-----------|-----------------------------------------------------|--------|
| 1     | Verify hidden Nav 3 tabs keep collecting        | 4          | –         | possible bug fix; input for the lifetime decision   | low    |
| 2     | Accounts N+1 (one grouped balance-series query) | 4          | –         | Accounts 29 -> ~5 SQL per visit; worst debug switch | low    |
| 3     | Release signingConfig + baseline profile        | 0, 8       | –         | cold start, first visits                            | low    |
| 4     | Decisions (lifetime, flowOn), then shared flows | 2, 4       | 1         | 0 SQL per switch on every tab                       | medium |
| 5     | Index audit                                     | 7          | –         | faster filtered Statistics                          | low    |
| 6     | Remaining flowOn, only where a trace shows it   | 8          | 4         | small main-thread spikes                            | low    |
| –     | Nav 3 verification (run early, in parallel)     | 3          | –         | confidence in the migration before 3-4 build on it  | low    |
