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
  Navigation 3 migration ([tab-state.md](tab-state.md)), the idle-pulse gating and Stage 4 (shared
  flows, grouped Accounts query, Dashboard chart seeded from cache). Stage 4 result:
  [benchmark-2026-11-21-stage4.md](benchmark-2026-11-21-stage4.md), 0 SQL per warm or stale switch
  on every tab, frame times unchanged.

Open task files:

- [caching.md](caching.md): share frequently used data so a tab switch runs no SQL. **Done**
  (Stage 4, 2026-11-21): 0 SQL on warm and stale revisits of all four tabs.
- [indexes.md](indexes.md): check the DB indexes for the filtered Statistics queries and other hot
  queries. **Done** (Stage 7, 2026-11-21): schema v4, results in
  [indexes-2026-11-21.md](indexes-2026-11-21.md).

Fix order (revised 2026-11-21, see "Order at a glance"):
[2026-11-20-performance-roadmap.md](../superpowers/plans/2026-11-20-performance-roadmap.md).

## Left

1. **Accounts N+1 queries:** done (Stage 4, one grouped balance-series query).
2. **Hidden tabs and collecting (checked on device 2026-11-21, seed DB, SQLiteStatements log).**
   Visited D, T, A, S, back to D, waited 10 s, then saved one expense through the Dashboard form.
   Only Transactions keeps collecting while hidden: the insert re-ran the accounts-with-balance
   query 2 more times (7 vs 5 in a Dashboard-only run), `category` 3 more times and `tag` once more.
   That is `TransactionsViewModel` (`accounts`, `categories`, tags feeding `normalized` and the
   write-back collector; `pagedTransactions` is `cachedIn(viewModelScope)`). No `WITH b` grouped
   analytics query ran before the Dashboard came back (the same 4 ran in both runs, from the
   Dashboard resuming). Accounts and Statistics ran no statements at all while hidden: no per-account
   trends N+1, no grouped analytics, no balance series. `NavDisplay` composes only the top scene,
   so a hidden tab stops collecting unless its ViewModel starts its own collector. Stage 4 should
   still treat Transactions as a permanent subscriber of accounts, categories and tags. (Numbers: the
   accounts-with-balance query ran 7 times after the save with Transactions visited, against 5 in
   a Dashboard-only run, plus 3 more `category` and 1 more `tag` statements; Accounts and
   Statistics ran 0.)
3. **Shared repository flows (Stage 4):** done, through `@ApplicationScope` and
   `shareIn(WhileSubscribed(60_000))`.
4. **Measurements:** the Stage 4 benchmark is taken, see
   [benchmark-2026-11-21-stage4.md](benchmark-2026-11-21-stage4.md). Not measured: the re-tap time
   on a tab already in its default state (expected ~0), and an atrace of a warm
   Dashboard <-> Transactions switch. Release is signed with the debug key through
   `signingConfigs.debug` (local builds only).
5. **Nav 3 verification:** done 2026-11-21. Full `connectedDebugAndroidTest` green (152 tests),
   process death on an R8 release build restores screen, tab and history, manual checklist in spec
   section 10.1 passed.
6. **Index audit (Stage 7):** done 2026-11-21. No query scanned the `ledger_entry` table itself; two
   index changes (covering `operation_id` index, `occurred_at` index) in schema v4. The remaining
   slow cases are query-shape follow-ups, see [indexes-2026-11-21.md](indexes-2026-11-21.md).
7. **Startup and first visits (Stage 8):** there is no baseline profile module. First visits and
   cold start got slightly slower with the Compose bump and Nav 3.

## Open root causes (from the 2026-11-19 code review)

The numbering is kept from the original review; benchmark.md refers to it. Root causes 1, 4 and 5
are fixed and have been removed from this list.

- **Root cause 2: data is queried repeatedly.** Fixed in Stage 4, see [caching.md](caching.md):
  0 SQL per warm or stale switch on every tab.
- **Root cause 3: mapping and aggregation run on the main thread.** Open, with low measured payoff:
  warm switches on release take 5 ms of main-thread time at worst.
    - There is no `flowOn` in any ViewModel or repository. This covers row-to-domain mapping,
      `FilterScope.normalize`, `SummaryConversion`, Paging `insertSeparators`, `mapToItem`,
      `buildChart`, `ReportBuilder` and `ValuationCardLogic`.
    - Revisit this only if a trace of a first visit points at mapping.
- **Root cause 6: returning to Dashboard after 5 s or more.** Done (a98ab75): the chart is seeded
  from cache and skips a repeat draw-in. Dashboard returns with 0 SQL statements on release.
- **Root cause 7: there is no app baseline profile.** Only the libraries' own profiles ship. Open
  (Stage 8).

Ruled out:

- `allowMainThreadQueries` and `runBlocking`: neither is used.
- Lifecycle-aware collection: all screens use `collectAsStateWithLifecycle`.
- `Money.format()`: it does not create a `NumberFormat`.
- Idle rendering cost: an idle Statistics frame (the wanted pulse) costs about 1.5 ms with 0 janky
  frames, and the other tabs render 0 idle frames.
