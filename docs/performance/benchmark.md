# Tab-switch benchmark

A repeatable before/after measurement of the work in [overview.md](overview.md). Three scripts in
`scripts/perf/`:

| Script            | Does                                                                                                    |
|-------------------|---------------------------------------------------------------------------------------------------------|
| `perf-build.ps1`  | one git worktree per checkpoint, `assembleDebug` + `assembleRelease`, release signed with the debug key |
| `perf-bench.ps1`  | installs each APK with the seed DB, runs the measurements N times, writes JSON lines                    |
| `perf-report.ps1` | medians across runs into `report.md`                                                                    |

Everything is written outside the repo, to `..\Finora-bench\` (`wt\`, `apks\`, `raw\`, `logs\`,
`report.md`). The main working copy is never checked out or modified.

## What each metric checks

| What                          | Metric in the report                          | Expected now                         |
|-------------------------------|-----------------------------------------------|--------------------------------------|
| Tabs kept across switches     | `warm` worst frame, worst UI, UI total        | warm << first                        |
| Shared flows                  | SQL per switch, `warm` and `stale`            | 0 on every warm and stale switch     |
| Return after 5 s              | `stale` switches (StaleMs dwell, default 7 s) | stale ≈ warm                         |
| Idle pulse                    | idle frames in 3 s per tab                    | ~180 on Statistics only, 0 elsewhere |
| Startup (baseline profile)    | cold start (`am start -W` TotalTime)          | lower than `c5-cache` (508 ms)       |

Switch classes:

- **first**: the destination tab has not been shown yet in this process (cold visit, JIT in debug).
- **warm**: a revisit within about 1.5-10 s. `WhileSubscribed(5_000)` may or may not have expired,
  depending on how long the tab was hidden; the cycle mixes both.
- **stale**: before the tap, the script waits `StaleMs` (7 s) on the current tab, so the
  destination has been hidden for more than 5 s and its flows have stopped.

Frame metrics come from `dumpsys gfxinfo <pkg> framestats` over the `GapMs` (1.5 s) after the tap:

- **worst**: the longest frame, `FrameCompleted - IntendedVsync`.
- **worst UI**: the longest main-thread part, `SyncQueued - Vsync` (input, animation, recompose,
  measure/layout, draw recording). This is what app code controls. On the emulator, GPU latency
  inflates total frame time, so prefer this one.
- **UI total**: the main-thread ms summed over the switch.
- **slow-frame ms**: the summed time of frames over 33.4 ms.
- **janky**: gfxinfo's own count.

SQL is counted from the framework `SQLiteStatements` log, with
`setprop log.tag.SQLiteStatements VERBOSE` set before the process starts. Statements on
`finora.db` are counted, without BEGIN/COMMIT/PRAGMA. It runs as a separate pass because logging
costs time.

## Device preparation (automatic)

For each APK:

1. Uninstall. Install `<label>-debug.apk`. Copy the seed DB to `databases/finora.db` with `run-as`.
2. For release, `adb install -r` the release APK on top. It is signed with the same debug key, so
   the app data stays. This is how a non-debuggable build gets the seed data without root; the
   Play Store emulator image has no `adb root`.
3. One warm-up launch (8 s), so profileinstaller writes the library baseline profiles. For release,
   `cmd package compile -f -m speed-profile` follows, the state a Play install reaches after
   background dexopt. Debug builds stay JIT-only, as they would in practice.
4. Stay awake, dismiss the keyguard, set all animation scales to 1.

Each run then does `ColdStarts` cold launches, `Cycles` × 11 switches (`D→T→D→A→D→S→D→T→A→S→T→D`),
the 6 stale switches (`→T→D→S→D→A→D`, 7 s dwell each) and the
idle check (tap a tab, wait 2.5 s, count frames for 3 s). Tab coordinates come from a uiautomator
dump: the bottom-most node whose text or content-desc is the tab label.

## Running it (human)

```powershell
# Once. The seed DB lives in scripts/seed-db/out (git-ignored).
node scripts/seed-db/generate-seed-db.mjs --v3

# Start the emulator: Medium_Phone_API_37.0, 1080x2400, 60 Hz. Close Gradle, other emulators and
# heavy apps. Builds running in parallel distort the numbers.
.\scripts\perf\perf-build.ps1                       # about 4 min per checkpoint
.\scripts\perf\perf-bench.ps1                       # about 4-5 min per APK with the defaults
.\scripts\perf\perf-report.ps1                      # -> ..\Finora-bench\report.md
```

Common variations:

```powershell
# Measure the current working state against the baseline only
.\scripts\perf\perf-build.ps1 -Checkpoints 'c0-base=79cb2a2','now=HEAD' -Force
.\scripts\perf\perf-bench.ps1 -Labels c0-base,now -Variants release -Runs 5
# A new stage landed: add a checkpoint label; existing APKs and raw results are reused
.\scripts\perf\perf-build.ps1 -Checkpoints 'c5-cache=<sha>'
.\scripts\perf\perf-bench.ps1 -Labels c5-cache
```

The default checkpoints, which are the logical steps of the perf work on this branch:

| Label       | Commit    | Contains                                                                               |
|-------------|-----------|----------------------------------------------------------------------------------------|
| `c0-base`   | `79cb2a2` | the roadmap state plus only the R8 release-crash fix (release can't launch without it) |
| `c1-stage1` | `a939a90` | Stage 1: list sections, contentType, header+rows; VM dedupe; pulse gated on live       |
| `c2-deps`   | `4575050` | Compose BOM / lifecycle / KSP / serialization / paging bump                            |
| `c3-nav3`   | `54619fa` | Stage 3: Navigation 3 per-tab histories, re-tap reset, undo snackbar                   |
| `c4-head`   | `HEAD`    | the branch head (editor overlay work, no perf-specific change)                         |

## Running it (agent)

Use the Android Studio MCP tools. **Do not** run benchmarks while a Gradle build is running.

1. Device: `run_shell_command` with `adb devices`. If none is listed, start one with
   `runInBackground = true`:
   `& "$env:LOCALAPPDATA\Android\Sdk\emulator\emulator.exe" -avd Medium_Phone_API_37.0 -no-snapshot-save -no-boot-anim`.
   Then wait for `adb wait-for-device; adb shell getprop sys.boot_completed` to print `1`.
2. Seed DB: if `scripts/seed-db/out/Finora-backup-v3.db` is missing, run
   `node scripts/seed-db/generate-seed-db.mjs --v3`.
3. Build: `run_shell_command` with
   `powershell -ExecutionPolicy Bypass -File scripts\perf\perf-build.ps1` and
   `runInBackground = true`. Poll with `interact_shell` (`action = "status"`,
   `filter = "^\["`). It prints `[label] -> ...apk` per APK and exits 0. On a failure, read
   `..\Finora-bench\logs\build-<label>.log`.
4. Bench: the same with `scripts\perf\perf-bench.ps1` (add `-Labels`, `-Variants`, `-Runs` as
   needed). Use `runInBackground = true`; a full default run takes about 45 min for 10 APKs. Poll
   with `interact_shell` `action = "wait"`, `waitMs = 280000`. Progress lines are `==== <label>
   <variant>`, `pass run N done`, `pass sql done`. If the output stays empty, check the newest
   file in `..\Finora-bench\raw\`; it grows with every switch.
5. Report: `powershell -ExecutionPolicy Bypass -File scripts\perf\perf-report.ps1`, then read
   `..\Finora-bench\report.md`.
6. Sanity checks before trusting the numbers:
    - the `tabs:` line shows 4 coordinates near y≈2228;
    - `meta.debuggable` in the jsonl is `false` for release;
    - the idle frame count on Statistics is about 180 at c0-base (the known 60 fps pulse);
    - the SQL counts are not 0 at c0-base.

## Caveats

- The emulator is not a phone. The x86_64 gfxstream GPU path adds latency to every frame, so read
  the relative differences between checkpoints, not the absolute ms. Prefer `worst UI` and
  `UI total`.
- The seed DB has relative dates from its generation day. Use the same file for every
  checkpoint; the report prints its hash.
- Across the default checkpoints, the database schema is v3 everywhere, so one seed file fits all.
  Without `--v3` the generator writes the newest version, which these builds can't open.
  A future checkpoint with a migration still works, because Room migrates the seeded v3 file on
  the warm-up launch.
- Measured: whole switch windows. Not measured: per-function traces. For a "where does the time
  go" question, wrap the call in `android.os.Trace.beginSection`, record with
  `adb shell atrace -a com.yehor.finora -t 72 -o /data/local/tmp/atrace.txt view gfx sched` while
  driving the switches, and pair the `tracing_mark_write` B/E lines per tid (main tid = pid).
