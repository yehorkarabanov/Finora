multi currency sorting for transactions page

@docs/superpowers/specs/2026-11-11-ci-lint-hooks-design.md 

add optional password for data backup
add backup to google drive

performance issue, especially when switching screens (dashboard -> transactions). Findings:
@docs/performance/overview.md

- cache shared data in repositories so tab switches run no SQL; implementation TBD:
  @docs/performance/caching.md
- Statistics idle pulse: measure per-frame cost first, then fix only what's found:
  @docs/performance/idle-pulse.md
- tab state: per-tab history, reselect resets to default, undo snackbar last:
  @docs/performance/tab-state.md
    - variant A (Navigation 2 + saveState/restoreState): @docs/performance/nav-a-nav2.md
    - variant C (migrate to Navigation 3): @docs/performance/nav-c-nav3.md
    - build both, compare (same checklist + same measurements); variant B (keep all tabs composed)
      rejected
- check DB indexes (EXPLAIN QUERY PLAN) for Statistics filtered queries and other hot queries:
  @docs/performance/indexes.md (optional) move data mapping/aggregation off the main thread
  (`flowOn(Dispatchers.Default)` in
  ViewModels/repositories); helps smaller spikes, not the main tab-switch freeze

try https://github.com/emilkowalski/skills

in transaction amount input I cannot change number in the middle, maybe lets use the default android
number only keyboard

in transaction creation input amount currency sing should be after the amount, as in all other parts

in nav bar when click appear black background rectangular, remove, make green shade animation or
something.

design-system cleanup (doc sync, M3 leftovers, shared dialog/divider/empty state):
@docs/design-system-audit.md
