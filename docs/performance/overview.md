# Performance: tab-switch freeze, overview

The user's report: every bottom-nav tab switch (Dashboard -> Transactions, or any other) feels like
a micro-freeze or a slow load. The investigation ran on 2026-11-19 (emulator measurements plus a
code review).

**Measured state, 2026-11-21:** [benchmark-2026-11-21.md](benchmark-2026-11-21.md). The method and
scripts are in [benchmark.md](benchmark.md). In short:

- A release build is close to smooth on warm switches: about a 19 ms worst frame, 5 ms of
  main-thread time and about 1 janky frame.
- The freeze from the report is mostly a debug-build and first-visit effect.
- Already done, and no longer tracked here: the release crash fix, the Stage 1 local fixes, the
  Navigation 3 migration ([tab-state.md](tab-state.md)) and the idle-pulse gating.

Open task files:

- [caching.md](caching.md): share frequently used data so a tab switch runs no SQL. **Not
  started.** The design is settled in section 9 of the
  [Nav 3 spec](../superpowers/specs/2026-11-20-nav3-migration-design.md). Measured payoff is now
  mostly Accounts (29 statements per visit) and Statistics (8-21).
- [indexes.md](indexes.md): check the DB indexes for the filtered Statistics queries and other hot
  queries. **Not started.**

Fix order (revised 2026-11-21, see "Order at a glance"):
[2026-11-20-performance-roadmap.md](../superpowers/plans/2026-11-20-performance-roadmap.md).

## Left

1. **Accounts N+1 queries.** `AccountsViewModel.trends` runs 3 queries per account on every visit
   (24 of the 29).
2. **Hidden tabs and collecting (checked on device 2026-11-21, seed DB, SQLiteStatements log).**
   Visited D, T, A, S, back to D, waited 10 s, then saved one expense through the Dashboard form.
   Only Transactions keeps collecting while hidden: the insert re-ran the accounts-with-balance
   query 2 more times (7 vs 5 in a Dashboard-only run), `category` 3 more times and `tag` once more.
   That is `TransactionsViewModel` (`accounts`, `categories`, tags feeding `normalized` and the
   write-back collector; `pagedTransactions` is `cachedIn(viewModelScope)`). No `WITH b` grouped
   analytics query ran before the Dashboard came back (the same 4 ran in both runs, from the
   Dashboard resuming). Accounts and Statistics ran no statements at all while hidden: no per-account
   trends N+1, no grouped analytics, no balance series. `NavDisplay` composes only the top scene,
   so a hidden tab stops collecting unless its ViewModel starts its own collector. Raw logs:
   `.superpowers/sdd/2026-11-21-stage4-shared-flows/task-1-sql*.log`. Stage 4 should still treat
   Transactions as a permanent subscriber of accounts, categories and tags.
3. **Shared repository flows (Stage 4).** Nothing in `data/` is shared, and there is no
   `@ApplicationScope`.
4. **Measurements not taken yet:** the re-tap time on a tab already in its default state (expected
   ~0), and an atrace of a warm Dashboard <-> Transactions switch. Release is signed with the debug
   key
   through `signingConfigs.debug` (local builds only).
5. **Nav 3 verification:** done 2026-11-21. Full `connectedDebugAndroidTest` green (152 tests),
   process death on an R8 release build restores screen, tab and history, manual checklist in spec
   section 10.1 passed.
6. **Index audit (Stage 7):** no `EXPLAIN QUERY PLAN` has been run yet.
7. **Startup and first visits (Stage 8):** there is no baseline profile module. First visits and
   cold start got slightly slower with the Compose bump and Nav 3.

## Open root causes (from the 2026-11-19 code review)

The numbering is kept from the original review; benchmark.md refers to it. Root causes 1, 4 and 5
are fixed and have been removed from this list.

- **Root cause 2: data is queried repeatedly.** See [caching.md](caching.md). Partly fixed:
  duplicate collection inside `TransactionsViewModel` is gone. Cross-ViewModel sharing is still
  open (Stage 4), as are Accounts and Statistics re-querying on revisits.
- **Root cause 3: mapping and aggregation run on the main thread.** Open, with low measured payoff:
  warm switches on release take 5 ms of main-thread time at worst.
    - There is no `flowOn` in any ViewModel or repository. This covers row-to-domain mapping,
      `FilterScope.normalize`, `SummaryConversion`, Paging `insertSeparators`, `mapToItem`,
      `buildChart`, `ReportBuilder` and `ValuationCardLogic`.
    - Revisit this only if a trace of a first visit points at mapping.
- **Root cause 6: returning to Dashboard after 5 s or more.** Open, with low measured payoff:
  Dashboard returns with 0-3 SQL statements and a 19 ms worst frame on release.
    - `HomeChartPager.kt:133` still starts from `initialValue = null`.
    - The WaveChart draw-in animation may replay.
- **Root cause 7: there is no app baseline profile.** Only the libraries' own profiles ship. Open
  (Stage 8).

Ruled out:

- `allowMainThreadQueries` and `runBlocking`: neither is used.
- Lifecycle-aware collection: all screens use `collectAsStateWithLifecycle`.
- `Money.format()`: it does not create a `NumberFormat`.
- Idle rendering cost: an idle Statistics frame (the wanted pulse) costs about 1.5 ms with 0 janky
  frames, and the other tabs render 0 idle frames.
