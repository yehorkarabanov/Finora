# Performance: tab-switch freeze, overview

The user's report: every bottom-nav tab switch (Dashboard -> Transactions, or any other) feels like
a micro-freeze or a slow load.

The investigation ran on 2026-11-19 in two parts, measured in parallel:

- **On the emulator:** gfxinfo, logcat and a Perfetto/atrace capture.
- **In the code:** a review of the navigation, ViewModel, repository and composable layers.

Task files in this folder:

- [caching.md](caching.md): share frequently used data so a tab switch runs no SQL. The idea is
  agreed; the implementation is still to be designed.
- [idle-pulse.md](idle-pulse.md): Statistics renders 60 fps while idle. Measure first, then fix.
- [tab-state.md](tab-state.md): the agreed tab behavior (each tab keeps its own history; tapping the
  active tab again resets it). It will be built two ways and compared:
    - [nav-a-nav2.md](nav-a-nav2.md): variant A, Navigation 2 with saveState/restoreState.
    - [nav-c-nav3.md](nav-c-nav3.md): variant C, a migration to Navigation 3.
    - Variant B (keep every tab composed) was rejected.
- [indexes.md](indexes.md): check the DB indexes for the filtered Statistics queries and other hot
  queries.
- Optional: move mapping and aggregation off the main thread. This is tracked in `docs/todo.md`.

Fix order across all of these:
[2026-11-20-performance-roadmap.md](../superpowers/plans/2026-11-20-performance-roadmap.md).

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

1. **Tabs are rebuilt on every switch.**
    - `ui/navigation/FinoraNavHost.kt` (the `onSelect` handler) uses `popUpTo(startDestination)` and
      `launchSingleTop`, without `saveState`/`restoreState`.
    - So Transactions, Accounts and Statistics get a new ViewModel, Pager and composition on every
      visit.
    - Transactions shows an empty box until its first page arrives, so there is a blank-then-full
      pop-in.
    - Dashboard keeps its ViewModel, because it is the start destination, but its composition is
      rebuilt too.
2. **Data is queried repeatedly.** See [caching.md](caching.md).
3. **Mapping and aggregation run on the main thread.**
    - There is no `flowOn` in any ViewModel or repository. This covers row-to-domain mapping,
      `FilterScope.normalize`, `SummaryConversion`, Paging `insertSeparators`, `mapToItem` (which
      sorts tags and entries for every item), `buildChart`, `ReportBuilder` and
      `ValuationCardLogic`.
    - This work lands in the same frames as the new screen's first composition. It is the optional
      item in `docs/todo.md`.
4. **The first composition is expensive.**
    - `TransactionsList.kt`: `buildSections(source)` is not remembered and runs on every
      recomposition.
    - Each day is one `LazyColumn` item, so all of that day's rows compose at once.
    - The lazy items have no `contentType`.
5. **The cross-fade.** We keep the animation, by the user's choice. Possible improvement: stop the
   screen that is leaving from doing any work (pause its animations, such as the chart pulse).
6. **Returning to Dashboard after 5 s or more.**
    - `WhileSubscribed(5_000)` restarts its six environment flows.
    - `HomeChartPager` first renders with `initialValue = null`.
    - The WaveChart draw-in animation replays.
7. **There is no app baseline profile.** Only the libraries' own profiles ship.

Ruled out:

- `allowMainThreadQueries` and `runBlocking`: neither is used.
- Indices: they cover the main query shapes.
- Lifecycle-aware collection: all screens use `collectAsStateWithLifecycle`.
- `Money.format()`: it does not create a `NumberFormat`.
