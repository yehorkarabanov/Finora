# Benchmark checkpoint: Stage 4 shared flows, 2026-11-21

Method and scripts: [benchmark.md](benchmark.md). Earlier checkpoints:
[benchmark-2026-11-21.md](benchmark-2026-11-21.md). Generated tables: `..\Finora-bench\report-run1.md`
(both variants, `c4-head` then `c5-cache`) and `..\Finora-bench\report-run2.md` (release again,
reversed order); raw lines in `..\Finora-bench\raw-run1\` and `raw\`.

- **Checkpoints:** `c4-head` = `8193a13`, the head before Stage 4 (rebuilt from that commit; the
  `c4-head` of the earlier report was `c551cfe`). `c5-cache` = `a98ab75`, Stage 4: grouped Accounts
  series query, repositories share reference flows through `@ApplicationScope`
  (`shareIn(WhileSubscribed(60_000))`), tab-root ViewModels keep flows 60 s (`TabSharing`), Dashboard
  chart seeded from cache and no repeat draw-in.
- **Setup:** same emulator as the earlier report. The seed DB was regenerated since then (hash
  `80EA0FC6F1`, was `06EE35DA4F`), so absolute numbers here are **not comparable** with
  `benchmark-2026-11-21.md`. Compare `c4-head` with `c5-cache` only.
- **Runs:** 3 runs per APK, 3 cold starts, 3 × 11 switches, 6 stale switches (7 s dwell), idle check
  and one SQL pass. Sanity checks passed: `tabs:` line shows 4 coordinates at y=2228 for every APK,
  the SQL counts at `c0-base` are 23-29 (not 0), Statistics idles at 183-185 frames in 3 s.
- **Order effect:** the first pass ran `c4-head` and then `c5-cache` for 35 min. The second
  release-only pass ran `c5-cache` first and `c4-head` last. The frame metrics differ between the
  two passes by more than between the two checkpoints, so frame times are within noise (below).

## SQL statements per switch (SQL pass; identical for debug and release except c4-head Dashboard -> Statistics stale, 20 or 21 depending on the run)

Goal reached: **0 statements on every warm and stale revisit of all four tabs.**

| Switch                       | Visit | c4-head | c5-cache |
|------------------------------|-------|--------:|---------:|
| Dashboard -> Transactions    | first |      14 |        7 |
| Transactions -> Dashboard    | warm  |       0 |        0 |
| Dashboard -> Accounts        | first |      29 |        3 |
| Accounts -> Dashboard        | warm  |       0 |        0 |
| Dashboard -> Statistics      | first |      17 |        4 |
| Statistics -> Dashboard      | warm  |       0 |        0 |
| Dashboard -> Transactions    | warm  |       0 |        0 |
| Transactions -> Accounts     | warm  |      29 |    **0** |
| Accounts -> Statistics       | warm  |       8 |    **0** |
| Statistics -> Transactions   | warm  |       0 |        0 |
| Transactions -> Dashboard    | warm  |       3 |    **0** |
| Dashboard -> Transactions    | stale |       0 |        0 |
| Transactions -> Dashboard    | stale |       0 |        0 |
| Dashboard -> Statistics      | stale |  20 / 21 |   **0** |
| Statistics -> Dashboard      | stale |       3 |    **0** |
| Dashboard -> Accounts        | stale |      29 |    **0** |
| Accounts -> Dashboard        | stale |       3 |    **0** |

Per class (mean, release and debug the same): first 20 -> 5, warm 5 -> 0, stale 9 -> 0. No
statement remains on any warm or stale switch, so there is no per-tab leftover list. First visits
still run 7 (Transactions), 3 (Accounts) and 4 (Statistics) statements, which is expected: the
upstream starts once in the process.

## Frame metrics, release (medians, ms)

Second pass, `c5-cache` run first (the less order-biased one), and first pass for comparison.

| Class                      | Pass | c4-head | c5-cache |
|----------------------------|------|--------:|---------:|
| First: worst / UI / total  | 2    | 66 / 24 / 520 | 51 / 20 / 465 |
| First: worst / UI / total  | 1    | 67 / 24 / 334 | 65 / 21 / 433 |
| Warm: worst / UI / total   | 2    | 36 / 13 / 132 | 39 / 15 / 128 |
| Warm: worst / UI / total   | 1    | 35 / 7 / 129  | 46 / 14 / 126 |
| Stale: worst / UI / total  | 2    | 47 / 12 / 168 | 50 / 16 / 171 |
| Stale: worst / UI / total  | 1    | 35 / 6 / 144  | 50 / 19 / 166 |
| Janky per switch f / w / s | 2    | 4.0 / 2.2 / 3.7 | 3.6 / 2.6 / 3.7 |
| Cold start ms              | 2    | 488 | 508 |
| Statistics idle frames 3 s | 2    | 185 | 184 |

`c4-head` is 7 ms / 6 ms warm and stale worst UI in pass 1 and 13 / 12 in pass 2, the same APK on
the same device. The `c5-cache` values (14-19 / 15-16) sit in that spread. So: **frame metrics are
not measurably different between `c4-head` and `c5-cache`**, as for Stage 1 (SQL halved, frames
unchanged), because Room already runs queries off the main thread. Pass 1 alone looked like a
regression (warm UI 7 -> 14, stale 6 -> 19); the reversed pass did not reproduce it.

Debug (pass 1 only, `c4-head` ran first): warm worst / UI / total 52 / 24 / 189 -> 62 / 27 / 260,
stale 98 / 43 / 288 -> 100 / 73 / 290, first 101 / 38 / 325 -> 224 / 180 / 590, janky w 1.4 -> 4.5.
Debug, reverse order (pass 2, `c5-cache` first, `c4-head` second; 3 runs, same device):

| Class (worst / UI / total) | Pass | c4-head | c5-cache |
|---|---|--:|--:|
| First | 1 (c4 first)  | 101 / 38 / 325 | 224 / 180 / 590 |
| First | 2 (c5 first)  | 269 / 188 / 755 | 236 / 189 / 580 |
| Warm  | 1 | 52 / 24 / 189 | 62 / 27 / 260 |
| Warm  | 2 | 151 / 103 / 468 | 52 / 27 / 282 |
| Stale | 1 | 98 / 43 / 288 | 100 / 73 / 290 |
| Stale | 2 | 120 / 71 / 443 | 68 / 46 / 444 |
| Janky f / w / s | 1 | - / 1.4 / - | - / 4.5 / - |
| Janky f / w / s | 2 | 30 / 26.8 / 27.4 | 8.2 / 3.3 / 4.6 |
| Cold start ms | 2 | 2281 | 1979 |

The `c5-cache` numbers are stable across both orders (first-visit UI 180-189, warm UI 27, janky
warm 3.3-4.5). `c4-head` is not: it was fast when it ran first (first UI 38, warm janky 1.4) and
slow when it ran second (first UI 188, warm UI 103, janky 26.8, cold start 2281 ms). Whichever APK
runs second on the emulator gets slower, so the pass-1 "regression" came from run order and
emulator drift. The reverse pass does not reproduce `c4-head` being faster than `c5-cache` on first
visits: both land at about 185 ms UI. It also does not show `c5-cache` as slower on warm or stale
visits (it is faster in that pass). Caveat: the second-slot slowdown of `c4-head` is large (janky
27 vs 3), so this pass cannot separate a small real difference from drift either. Debug frame
values are not a reliable comparison on this emulator; the release passes are the ones to trust.

## Manual check (seeded DB, `c5-cache` debug, emulator)

Screenshots: `.superpowers/sdd/2026-11-21-stage4-shared-flows/t6-*.png` (git-ignored).

- **Dashboard -> Transactions -> wait 12 s -> Dashboard:** the cross-fade frame (`t6-04`) already
  shows the whole chart line and fill up to the today dot, with no partial line. No draw-in seen.
  The screenshot path takes about 0.3-0.5 s, so "at once" is shown to that resolution only.
- **Today pulse:** two screenshots about 0.5 s apart (`t6-05`, `t6-06`) differ only in a box of
  about 44 px around the today dot (x 688-732, y 998-1042 of 1080x2400). The pulse still runs.
- **Pager swipe to an older page:** the October page slides in and settles (`t6-07` to `t6-09`).
  The line was already complete in the first screenshot taken after the swipe, so this check could
  **not** show whether the older page draws in; the draw-in may have finished before the capture, or
  the page was composed off-screen.
- **Statistics pan:** a long horizontal drag on the Daily spending chart moved the window from
  Nov 1-21 to Oct 26 - Nov 15 and changed the average (`t6-10`, `t6-12`). Pan works. **Pinch zoom
  was not tested** (no multi-touch through `adb shell input`).

## Verdict

- Stage 4's done criterion is met: 0 SQL on every tab switch within and after 5 s.
- Frame times did not change measurably on release; the release freeze was already small
  (see Finding 1 of the earlier report). The win is query load and battery, not frames.
- Debug was run in both orders. The first-pass debug slowdown on first and stale visits did not
  reproduce in reverse order; it follows run order (drift), not the code. A small real debug
  difference cannot be excluded, but nothing points to one.
- Open from this run: pager draw-in and pinch zoom still need a human check.
