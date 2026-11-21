# Performance: tab-switch freeze, overview

The user's report: every bottom-nav tab switch (Dashboard -> Transactions, or any other) feels like
a micro-freeze or a slow load.

The investigation ran on 2026-11-19 in two parts, measured in parallel:

- **On the emulator:** gfxinfo, logcat and a Perfetto/atrace capture.
- **In the code:** a review of the navigation, ViewModel, repository and composable layers.

Task files in this folder:

- [tab-state.md](tab-state.md): the agreed tab behavior (each tab keeps its own history; tapping the
  active tab again resets it). **Done 2026-11-20** with Navigation 3, including the "Filters reset ·
  Undo" snackbar.
    - [nav-c-nav3.md](nav-c-nav3.md): variant C, the migration to Navigation 3. Chosen and built.
    - [nav-a-nav2.md](nav-a-nav2.md): variant A, Navigation 2 with saveState/restoreState. Rejected
      2026-11-20, so the A-vs-C comparison was dropped.
    - Variant B (keep every tab composed) was rejected.
- [caching.md](caching.md): share frequently used data so a tab switch runs no SQL. **Not started.**
  The design is settled in section 9 of the
  [Nav 3 spec](../superpowers/specs/2026-11-20-nav3-migration-design.md).
- [idle-pulse.md](idle-pulse.md): Statistics renders 60 fps while idle. The pulse is now gated on a
  live screen (`f29520c`), but the per-frame trace (checks 1-4) has not been taken.
- [indexes.md](indexes.md): check the DB indexes for the filtered Statistics queries and other hot
  queries. **Not started.**
- [measurements.md](measurements.md): before/after numbers. The release "after" columns are still
  pending.
- Optional: move mapping and aggregation off the main thread. **Not started**; no `flowOn` exists
  yet.

Fix order across all of these:
[2026-11-20-performance-roadmap.md](../superpowers/plans/2026-11-20-performance-roadmap.md).

## Status (2026-11-21)

Done:

- **Release crash** fixed (`79cb2a2`). Release launches.
- **Stage 1 local fixes:**
    - Transactions list: remembered sections, `contentType`, each day split into a header plus rows
      (`4d386d4`).
    - `TransactionsViewModel` collects `normalized` and the lookup flows once each (`827fb49`).
    - The WaveChart pulse runs only while the Statistics screen is live, in the trend card and the
      tags chart (`f29520c`).
- **Stage 3, Navigation 3:** per-tab histories, re-tap reset, undo snackbar, type-safe keys and
  assisted ViewModels (`a256637` to `54619fa`).

Left:

1. **Shared repository flows (Stage 4).** Nothing in `data/` is shared, and there is no
   `@ApplicationScope`. All ViewModel flows still use `WhileSubscribed(5_000)`, so returning to a
   kept tab after more than 5 s re-runs every query, including the ledger SUM. The Dashboard items
   from root cause 6 are part of this.
2. **Measurements.** There is no release `signingConfig` and no release baseline. Every "after"
   cell in [measurements.md](measurements.md) is pending. Still missing: the SQL count per switch,
   the idle-pulse trace and an atrace of a warm Dashboard <-> Transactions switch.
3. **Nav 3 verification:** a full `connectedDebugAndroidTest` run, a process-death check on an R8
   release build, and the manual checklist in spec section 10.1.
4. **Index audit (Stage 7):** no `EXPLAIN QUERY PLAN` has been run yet.
5. **Startup and leftovers (Stage 8):** no baseline profile module, no `flowOn`.

## Measurements

Device: the `Medium_Phone_API_37.0` emulator (Android 17, x86_64, 1080x2400, 60 Hz). **Debug build
only.**

At the time of these measurements the release build crashed on launch, so it could not be measured.
Debug Compose is much slower than release, so the absolute numbers are inflated. The shape of the
problem should still hold.

**Update 2026-11-20:** the release crash is fixed. The cause was the R8 `packageScope` setting,
which was removed, so R8 now optimizes the whole app. Release launches (cold start about 1.9 s on
the emulator), so the next measurements should be taken on release (roadmap Stage 0).

| Switch                     | Worst frame, first visit               | Worst frame, later visits |
|----------------------------|----------------------------------------|---------------------------|
| Dashboard -> Transactions  | 280 ms (240 ms UI thread), 17.5% janky | 84, 19, 72 ms             |
| Dashboard -> Statistics    | 239 ms                                 | 117, 19 ms                |
| Accounts -> Statistics     | 118 ms                                 | ~117 ms every time        |
| Transactions -> Dashboard  | 138 ms                                 | 68, 53 ms                 |
| Accounts -> Dashboard      | 134 ms                                 | 69, 51 ms                 |
| Statistics -> Transactions | 102 ms                                 | 85, 51 ms                 |
| Transactions -> Accounts   | 101 ms                                 | 50, 35 ms                 |
| Dashboard -> Accounts      | 85 ms                                  | 34, 52 ms                 |

- **Frame budget:** about 16 ms per frame is smooth. The freeze is one or two long frames at the
  start of a switch. The frame rate stays smooth for the rest of the switch.
- **Fade:** every switch renders about 50-55 frames. That is the default NavHost cross-fade of about
  700 ms, during which both screens are composed and drawn.
- **Cold visits:** the first visit to a tab is worse, partly because of JIT compilation in the debug
  build. For example, about 4.8 MB was compiled for `WaveChart` on the first Statistics visit.
- **Warm visits:** later visits still hitch by 50-120 ms. They never become smooth, because the tab
  is rebuilt every time.
- **Atrace, warm Dashboard -> Transactions:**
    - two 20 ms frames, mostly `Recomposer:recompose`;
    - then an 80 ms frame, of which 69 ms was `AndroidOwner:measureAndLayout`, the first layout of
      the new screen.
- **Atrace, Transactions -> Dashboard:**
    - a 75 ms frame: recompose 32 ms, then measureAndLayout 30 ms;
    - then a 48 ms frame: 37 ms of layout, most likely data arriving or list items composing.
- **Logcat:**
    - During tab switches: no "Skipped frames", no StrictMode warnings, no database work on the main
      thread.
    - At startup: two Davey reports of about 1.1 s and "Skipped 60 frames"; cold start took about
      1.9 s.
- **Raw files:**
    - `%TEMP%\finora-perf\debug.txt`
    - `%TEMP%\finora-trace\debug-tabswitch.perfetto-trace` (open it in ui.perfetto.dev)
    - `%TEMP%\finora-trace\debug-atrace.txt`

## Root causes (from the code)

These describe the code as it was on 2026-11-19. Each one has a status line.

1. **Tabs are rebuilt on every switch.** *Fixed by the Nav 3 migration: a tab's ViewModel and
   saved state survive while its key is in the history. The UI is still recomposed on return, by
   design.*
    - `ui/navigation/FinoraNavHost.kt` (the `onSelect` handler) uses `popUpTo(startDestination)` and
      `launchSingleTop`, without `saveState`/`restoreState`.
    - So Transactions, Accounts and Statistics get a new ViewModel, Pager and composition on every
      visit.
    - Transactions shows an empty box until its first page arrives, so there is a blank-then-full
      pop-in.
    - Dashboard keeps its ViewModel, because it is the start destination, but its composition is
      rebuilt too.
2. **Data is queried repeatedly.** See [caching.md](caching.md). *Partly fixed: duplicate
   collection inside `TransactionsViewModel` is gone. Cross-ViewModel sharing and the 5 s restart
   are still open (Stage 4).*
3. **Mapping and aggregation run on the main thread.** *Open.*
    - There is no `flowOn` in any ViewModel or repository. This covers row-to-domain mapping,
      `FilterScope.normalize`, `SummaryConversion`, Paging `insertSeparators`, `mapToItem` (which
      sorts tags and entries for every item), `buildChart`, `ReportBuilder` and
      `ValuationCardLogic`.
    - This work lands in the same frames as the new screen's first composition. It is the optional
      item in `docs/todo.md`.
4. **The first composition is expensive.** *Fixed for `TransactionsList.kt` (`4d386d4`); not yet
   measured on release.*
    - `TransactionsList.kt`: `buildSections(source)` is not remembered and runs on every
      recomposition.
    - Each day is one `LazyColumn` item, so all of that day's rows compose at once.
    - The lazy items have no `contentType`.
5. **The cross-fade.** We keep the animation, by the user's choice. Possible improvement: stop the
   screen that is leaving from doing any work (pause its animations, such as the chart pulse).
   *Partly fixed: the Statistics pulse is gated on a live screen. Not verified with a trace.*
6. **Returning to Dashboard after 5 s or more.** *Open (Stage 4). `HomeChartPager.kt:133` still
   starts from `initialValue = null`.*
    - `WhileSubscribed(5_000)` restarts its six environment flows.
    - `HomeChartPager` first renders with `initialValue = null`.
    - The WaveChart draw-in animation replays.
7. **There is no app baseline profile.** Only the libraries' own profiles ship. *Open (Stage 8).*

Ruled out:

- `allowMainThreadQueries` and `runBlocking`: neither is used.
- Indices: the code review found they cover the main query shapes. This has not been checked with
  `EXPLAIN QUERY PLAN` yet ([indexes.md](indexes.md)).
- Lifecycle-aware collection: all screens use `collectAsStateWithLifecycle`.
- `Money.format()`: it does not create a `NumberFormat`.
