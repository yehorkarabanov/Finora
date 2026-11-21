multi currency sorting for transactions page

@docs/superpowers/specs/2026-11-11-ci-lint-hooks-design.md 

add optional password for data backup
add backup to google drive

performance issue, especially when switching screens (dashboard -> transactions). Findings:
@docs/performance/overview.md

Fix order (details: @docs/superpowers/plans/2026-11-20-performance-roadmap.md):

1. verify whether hidden Nav 3 tabs keep collecting (benchmark finding 6)
2. Accounts N+1: one grouped balance-series query in `AccountsViewModel.trends` (29 -> ~5 SQL)
3. baseline profile (cold start, first visits); release `signingConfig` done
4. decide cache lifetime + `flowOn`, then shared repository flows: @docs/performance/caching.md
5. index audit (EXPLAIN QUERY PLAN): @docs/performance/indexes.md — done 2026-11-21 (schema v4),
   follow-ups in @docs/performance/indexes-2026-11-21.md
6. (optional) remaining `flowOn(Dispatchers.Default)`, only where a trace shows main-thread mapping

try https://github.com/emilkowalski/skills

in transaction amount input I cannot change number in the middle, maybe lets use the default android
number only keyboard

in transaction creation input amount currency sing should be after the amount, as in all other parts

in nav bar when click appear black background rectangular, remove, make green shade animation or
something.

design-system cleanup (doc sync, M3 leftovers, shared dialog/divider/empty state):
@docs/design-system-audit.md
