# Benchmark results, 2026-11-21

Method and scripts: [benchmark.md](benchmark.md). The full generated tables are in
`..\Finora-bench\report.md`, and the raw per-switch data is in `..\Finora-bench\raw\*.jsonl`.

- **Setup:** `Medium_Phone_API_37.0` emulator (x86_64, 1080x2400, 60 Hz) with seed DB `06EE35DA4F`
  (`scripts/seed-db/out/Finora-backup-large.db`, 8 accounts, 3 years).
- **Runs:** 3 runs per APK. Each run has 3 cold starts, 2 × 11 switches, 6 stale switches (7 s
  dwell) and an idle check, plus one SQL pass. That gives 10 APKs and about 78 min of measuring.
- **Numbers:** medians unless noted. Launches were checked to be `LaunchState: COLD`.

Checkpoints: `c0-base` 79cb2a2 (before any fix, plus the R8 crash fix) · `c1-stage1` a939a90 ·
`c2-deps` 4575050 (Compose BOM and lifecycle bump) · `c3-nav3` 54619fa · `c4-head` c551cfe.

## Release

| Metric                                    | c0-base | c1-stage1 | c2-deps | c3-nav3 | c4-head |
|-------------------------------------------|--------:|----------:|--------:|--------:|--------:|
| Warm switch: worst main-thread ms         |      11 |        11 |      11 |   **5** |   **5** |
| Stale switch (>5 s): worst main-thread ms |       9 |        11 |      10 |   **4** |   **5** |
| Warm switch: worst frame ms               |      19 |        19 |      19 |      19 |      20 |
| Janky frames per warm switch              |     1.0 |       1.0 |     1.0 |     0.9 |     0.9 |
| SQL per warm switch (mean)                |      26 |        18 |      18 |   **5** |   **5** |
| SQL per stale switch (mean)               |      24 |        16 |      16 |   **9** |   **9** |
| First visit: worst main-thread ms         |      18 |        16 |      16 |      16 |      16 |
| First visit: main-thread total ms         |     162 |       175 |     292 |     193 |     238 |
| Cold start ms (`am start -W`)             |     335 |       319 |     336 |     384 |     362 |
| Statistics idle frames / 3 s              |     183 |       182 |     183 |     183 |     183 |

## Debug

| Metric                             | c0-base | c1-stage1 | c2-deps | c3-nav3 | c4-head |
|------------------------------------|--------:|----------:|--------:|--------:|--------:|
| Warm switch: worst frame ms        |      84 |        84 |      85 |  **52** |  **52** |
| Warm switch: worst main-thread ms  |      41 |        37 |      37 |  **26** |  **26** |
| Stale switch: worst frame ms       |      68 |        68 |      73 |      63 |  **52** |
| Stale switch: worst main-thread ms |      39 |        42 |      44 |  **21** |  **21** |
| Janky frames per warm switch       |     2.2 |       2.2 |     2.3 |     1.8 |     2.0 |
| First visit: worst frame ms        |     145 |       202 |     202 |     217 |     201 |
| First visit: main-thread total ms  |     295 |       356 |     535 |     458 |     404 |
| Cold start ms                      |    1702 |      1809 |    1789 |    1874 |    1827 |

Worst frame for each warm switch in debug (ms):

| Switch                     | c0-base | c3-nav3 | c4-head |
|----------------------------|--------:|--------:|--------:|
| Dashboard -> Transactions  |      68 |  **19** |  **19** |
| Transactions -> Dashboard  |      84 |  **32** |  **34** |
| Statistics -> Transactions |      84 |      61 |      49 |
| Dashboard -> Accounts      |      84 |     111 |     113 |
| Dashboard -> Statistics    |     105 |     142 |     115 |
| Statistics -> Dashboard    |     109 |      89 |      94 |

## Findings

1. **A release build barely freezes, even at baseline.** In c0-base, a warm release switch
   already has a 19 ms worst frame, 11 ms of main-thread time and about 1 janky frame. The freeze
   in the user's report (80-280 ms) is a **debug-build** effect (interpreted and JIT code) plus
   first visits. Judge future fixes on release; use debug only to amplify differences.
2. **Navigation 3 is the change that paid off.** On release it halved the worst main-thread time
   per revisit (11 -> 5 ms). It cut SQL per revisit from 18-26 to 5, and Dashboard and
   Transactions now run **0 queries** when revisited. In debug, the warm worst frame went from
   84 to 52 ms, and Dashboard <-> Transactions became smooth (68 -> 19 ms).
3. **Stage 1 halved Dashboard and Transactions queries (26 -> 14)**, but it did not measurably
   change frame times, on release or on debug.
4. **Accounts was not improved.** Every visit runs 29 statements at every checkpoint, and in
   debug D -> Accounts got worse (84 -> 113 ms). The cause is an N+1 pattern in
   `AccountsViewModel.trends`: it combines a per-account `observeBalanceSeries`, so each of the
   8 accounts gets a trend CTE, an opening-balance SUM and an `account WHERE id = ?`. That is
   24 queries, plus 5 for the list, rates and settings. They re-run whenever
   `WhileSubscribed(5_000)` has expired, which is always the case in a normal tab cycle. Fix:
   one grouped query for every account, or Stage 4 sharing.
5. **Statistics revisits still query (8 warm, 21 stale; before Nav 3 it was 14),** and its debug
   revisits are not faster. Nav 3 made the stale return more expensive (14 -> 21).
6. **Dashboard and Transactions return with 0 SQL even after 7 s hidden.** That contradicts the
   expectation in measurements.md ("a revisit after more than 5 s still re-queries"). Possibly
   their flows are not really stopped while hidden, for example because the entries stay
   `STARTED` under Nav 3. If so, the hidden tabs would keep re-running queries on every DB write.
   **Not verified.** Worth a check before Stage 4.
7. **First visits did not improve and are a bit heavier.** The release main-thread total went from
   162 to 193-292 ms, and in debug from 295 to 404-535 ms. The jump comes with `c2-deps` (the
   Compose BOM bump): from there on, the first Accounts visit costs about 2× the main-thread time.
   The rest is most likely the extra Nav 3 code on the first path. A baseline profile (Stage 8)
   targets exactly this.
8. **Cold start is about 30-50 ms slower since Nav 3** on release (335 -> 362-384 ms). On debug
   the change is noise (1.7-1.9 s).
9. **Idle pulse (idle-pulse.md, check 1): cheap, no action needed.** Statistics renders 183
   frames in 3 s idle at every checkpoint, which is the pulse and is wanted. Each frame costs
   about 1.5 ms of main thread on release (worst 4-6 ms) with 0 janky frames, so there is no
   recompose or layout per frame. The other tabs render 0 idle frames.

## Suggested next steps, by measured payoff

1. Accounts N+1: a single grouped balance-series query. It saves 24 statements per visit and is
   the biggest remaining per-switch cost.
2. Verify finding 6 (are hidden Nav 3 tabs still collecting?) before designing Stage 4.
3. Stage 4 shared flows for Statistics (8-21 statements) and the leftover 3 on Dashboard.
4. A baseline profile (Stage 8) for first visits and cold start, which regressed slightly with
   the Compose bump and Nav 3.

## Caveats

- These are emulator numbers. The gfxstream GPU path adds latency to every frame, so
  "slow-frame ms" (frames over 33 ms) is bimodal from run to run. It moves with the GPU queue,
  not with app work, so it is left out of the tables above. Main-thread times and janky counts
  are stable.
- The "warm" cycle revisits some tabs after more than 5 s (for example Accounts, about 9 s after
  leaving it), so for those switches "warm" and "stale" overlap.
