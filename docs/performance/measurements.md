# Performance measurements

**2026-11-21: measured.** Release and debug numbers for every checkpoint (baseline, Stage 1,
deps bump, Nav 3, HEAD) are in [benchmark-2026-11-21.md](benchmark-2026-11-21.md). The repeatable
scripts are described in [benchmark.md](benchmark.md). The "pending" table below is kept for
history.

Method: `gfxinfo reset` -> tap tab -> 1.5 s -> `gfxinfo framestats`, cold first visit and warm
repeat visits separately (see [tab-state.md](tab-state.md), "How we compare"). Device: the
`Medium_Phone_API_37.0` emulator.

## Nav 3 migration (2026-11-20)

Spec: [2026-11-20-nav3-migration-design.md](../superpowers/specs/2026-11-20-nav3-migration-design.md).

**Before** is copied from the debug-build table in [overview.md](overview.md). The release build
had not been measured yet. **After** has not been measured: it needs a release build on a device
with the measurement database, and none was available when the migration landed. Status: pending a
device run.

| Switch                     | Before, first visit (debug)            | Before, later visits (debug) | After, cold (release) | After, warm (release) |
|----------------------------|----------------------------------------|------------------------------|-----------------------|-----------------------|
| Dashboard -> Transactions  | 280 ms (240 ms UI thread), 17.5% janky | 84, 19, 72 ms                | pending               | pending               |
| Dashboard -> Statistics    | 239 ms                                 | 117, 19 ms                   | pending               | pending               |
| Accounts -> Statistics     | 118 ms                                 | ~117 ms every time           | pending               | pending               |
| Transactions -> Dashboard  | 138 ms                                 | 68, 53 ms                    | pending               | pending               |
| Accounts -> Dashboard      | 134 ms                                 | 69, 51 ms                    | pending               | pending               |
| Statistics -> Transactions | 102 ms                                 | 85, 51 ms                    | pending               | pending               |
| Transactions -> Accounts   | 101 ms                                 | 50, 35 ms                    | pending               | pending               |
| Dashboard -> Accounts      | 85 ms                                  | 34, 52 ms                    | pending               | pending               |

Also to record: janky-frame share, SQL queries per switch, re-tap time on a tab in its default
state (expected ~0), and one atrace of a warm Dashboard <-> Transactions switch.

**Expected without Stage 4:** a tab's ViewModel now survives while its key is in the back stack, but
its `stateIn(WhileSubscribed(5_000))` flows unsubscribe after 5 s of being hidden. A revisit after
more than 5 s still re-queries the database and shows initial values (roadmap Review Focus 1). Zero
SQL per switch is a Stage 4 result (shared repository flows), not a result of this migration.

**Transitions:** predictive back uses the same 700 ms cross-fade as forward and pop navigation. It
does not use the spring and scale default of NavHost 2.10.2.
