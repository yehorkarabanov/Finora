<#
.SYNOPSIS
  Measures Finora bottom-nav tab switches, idle rendering, SQL per switch and cold start on a
  connected device, for one or more APKs built by perf-build.ps1.

.DESCRIPTION
  What it measures (see docs/performance/benchmark.md for why each one matters):

    switch  gfxinfo reset -> tap tab -> GapMs -> gfxinfo framestats. Per switch: worst frame,
            worst UI-thread time, frames > 16.7 ms and their summed duration, janky frames.
            Each switch is tagged:
              first  the destination tab has not been shown yet in this process (cold visit)
              warm   revisit shortly after leaving it (< 5 s, WhileSubscribed still active)
              stale  revisit after StaleMs of dwell on another tab (> 5 s, flows restarted)
    idle    frames rendered on each tab during 3 s with no input (WaveChart pulse check).
    sql     statements the app sends to finora.db per switch, from the framework
            SQLiteStatements log (one separate pass, because logging adds work).
    start   `am start -W` TotalTime of a cold launch.

  Per APK the device is prepared the same way:
    1. uninstall, install <label>-debug.apk, copy the seed DB into databases/finora.db (run-as);
    2. for release, `install -r` <label>-release.apk on top (same debug signature, data kept);
    3. one warm-up launch, then for release `cmd package compile -f -m speed-profile`
       (the library baseline profiles that profileinstaller dropped get AOT-compiled, the
       state a Play install reaches after background dexopt).
  Then Runs times: ColdStarts cold launches, Cycles x 11 switches, the stale switches, idle.

.EXAMPLE
  .\scripts\perf\perf-bench.ps1                                   # every APK in <WorkDir>\apks
  .\scripts\perf\perf-bench.ps1 -Labels c0-base,c4-head -Variants release -Runs 5
#>
param(
    [string[]]$Labels,                                 # default: every label found in <WorkDir>\apks
    [ValidateSet('debug', 'release')][string[]]$Variants = @('debug', 'release'),
    [int]$Runs = 3,
    [int]$Cycles = 3,
    [int]$GapMs = 1500,
    [int]$StaleMs = 7000,
    [int]$ColdStarts = 3,
    [switch]$NoSql,
    [string]$WorkDir = (Join-Path (Split-Path (Split-Path (Split-Path $PSScriptRoot))) 'Finora-bench'),
    [string]$SeedDb = (Join-Path (Split-Path $PSScriptRoot) 'seed-db\out\Finora-backup-v3.db'),
    [string]$Serial
)
$ErrorActionPreference = 'Continue'
$pkg = 'com.yehor.finora'
$activity = "$pkg/.MainActivity"
$apkDir = Join-Path $WorkDir 'apks'
$rawDir = Join-Path $WorkDir 'raw'
New-Item -ItemType Directory -Force -Path $rawDir | Out-Null
$adbArgs = @(); if ($Serial) { $adbArgs = @('-s', $Serial) }
# adb.exe explicitly: a function named Adb would shadow it (names are case-insensitive).
function Adb { & adb.exe @adbArgs @args 2>&1 }
function Sh([string]$cmd) { (& adb.exe @adbArgs shell $cmd 2>&1) -join "`n" }

$tabNames = [ordered]@{ D = 'Dashboard'; T = 'Transactions'; A = 'Accounts'; S = 'Statistics' }
# One cycle starts and ends on Dashboard and covers every pair from the overview table.
$cycle = @('T', 'D', 'A', 'D', 'S', 'D', 'T', 'A', 'S', 'T', 'D')
# Stale: each switch waits StaleMs on the current tab first, so the destination was hidden > 5 s.
$stale = @('T', 'D', 'S', 'D', 'A', 'D')

if (-not (Test-Path $SeedDb)) { throw "Seed DB not found: $SeedDb (node scripts/seed-db/generate-seed-db.mjs --v3)" }
$seedHash = (Get-FileHash $SeedDb -Algorithm SHA1).Hash.Substring(0, 10)

# ---------------------------------------------------------------- device helpers
function Prepare-Device {
    Sh 'svc power stayon true' | Out-Null
    Sh 'input keyevent KEYCODE_WAKEUP' | Out-Null
    Sh 'wm dismiss-keyguard' | Out-Null
    foreach ($k in 'animator_duration_scale', 'transition_animation_scale', 'window_animation_scale') {
        Sh "settings put global $k 1" | Out-Null
    }
    Sh 'setprop log.tag.SQLiteStatements INFO' | Out-Null
}

function Device-Info {
    [ordered]@{
        model   = (Sh 'getprop ro.product.model').Trim()
        sdk     = (Sh 'getprop ro.build.version.sdk').Trim()
        abi     = (Sh 'getprop ro.product.cpu.abi').Trim()
        size    = ((Sh 'wm size') -replace '.*:\s*', '').Trim()
        refresh = ([regex]::Match((Sh 'dumpsys display'), 'renderFrameRate\s*([\d\.]+)').Groups[1].Value)
    }
}

function Install-Seeded([string]$label, [string]$variant) {
    $debugApk = Join-Path $apkDir "$label-debug.apk"
    if (-not (Test-Path $debugApk)) { throw "$debugApk missing; seeding needs the debug APK (run-as)" }
    Adb uninstall $pkg | Out-Null
    $r = Adb install -r -d $debugApk; if ($LASTEXITCODE) { throw "install debug failed: $r" }
    Adb push $SeedDb /data/local/tmp/finora-seed.db | Out-Null
    Sh "run-as $pkg sh -c 'mkdir -p databases && rm -f databases/finora.db*'" | Out-Null
    Sh "cat /data/local/tmp/finora-seed.db | run-as $pkg sh -c 'cat > databases/finora.db'" | Out-Null
    $size = [regex]::Match((Sh "run-as $pkg ls -l databases/finora.db"), '\s(\d{5,})\s').Groups[1].Value
    if ([int64]$size -ne (Get-Item $SeedDb).Length) { throw "seeding failed (device size '$size')" }
    if ($variant -eq 'release') {
        $r = Adb install -r -d (Join-Path $apkDir "$label-release.apk")
        if ($LASTEXITCODE) { throw "install release failed: $r" }
    }
    # Warm-up launch: opens the DB once (WAL setup) and lets profileinstaller write its profile.
    Sh "am start -W -n $activity" | Out-Null
    Start-Sleep 8
    Sh "am force-stop $pkg" | Out-Null
    if ($variant -eq 'release') {
        Sh "cmd package compile -f -m speed-profile $pkg" | Out-Null
    }
    $flags = Sh "dumpsys package $pkg"
    return @{ debuggable = ($flags -match 'flags=\[[^\]]*DEBUGGABLE') }
}

function Cold-Start {
    Sh "am force-stop $pkg" | Out-Null
    Start-Sleep -Milliseconds 800
    $o = Sh "am start -W -n $activity"
    $ms = [regex]::Match($o, 'TotalTime:\s*(\d+)').Groups[1].Value
    if ($ms) { [int]$ms } else { -1 }
}

function Resolve-Tabs {
    $h = [int]([regex]::Match((Sh 'wm size'), '(\d+)x(\d+)').Groups[2].Value)
    for ($try = 0; $try -lt 4; $try++) {
        Sh 'uiautomator dump /data/local/tmp/finora-ui.xml' | Out-Null
        $xml = Sh 'cat /data/local/tmp/finora-ui.xml'
        $res = @{}
        foreach ($k in $tabNames.Keys) {
            $n = $tabNames[$k]
            $rx = '<node[^>]*(?:text|content-desc)="' + $n + '"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"'
            foreach ($m in [regex]::Matches($xml, $rx)) {
                $x = ([int]$m.Groups[1].Value + [int]$m.Groups[3].Value) / 2
                $y = ([int]$m.Groups[2].Value + [int]$m.Groups[4].Value) / 2
                if ($y -gt 0.8 * $h) { $res[$k] = @([int]$x, [int]$y) }
            }
        }
        if ($res.Count -eq 4) { return $res }
        Start-Sleep 2
    }
    throw "could not locate the 4 bottom-nav tabs in the UI dump"
}

function Parse-Frames([string]$txt) {
    $tot = New-Object System.Collections.Generic.List[double]
    $ui = New-Object System.Collections.Generic.List[double]
    $hdr = $null
    foreach ($l in ($txt -split "`r?`n")) {
        if ($l -like 'Flags,*') { $hdr = $l.TrimEnd(',').Split(','); continue }
        if ($l -like '---PROFILEDATA---*') { continue }
        if ($hdr -and $l -match '^\d+,') {
            $c = $l.Split(',')
            if ([int64]$c[0] -ne 0) { continue }   # skip invalid / first-draw-after-reset flags
            $iv = [int64]$c[[array]::IndexOf($hdr, 'IntendedVsync')]
            $vs = [int64]$c[[array]::IndexOf($hdr, 'Vsync')]
            $sq = [int64]$c[[array]::IndexOf($hdr, 'SyncQueued')]
            $fc = [int64]$c[[array]::IndexOf($hdr, 'FrameCompleted')]
            if ($fc -le 0 -or $iv -le 0) { continue }
            $tot.Add(($fc - $iv) / 1e6); $ui.Add(($sq - $vs) / 1e6)
        }
    }
    # Total frame time on the emulator includes ~15-25 ms of GPU/pipeline latency even for an
    # idle-cheap frame, so "> 16.7 ms total" counts nearly every frame. The hitch signal is:
    #   slow  = frames > 33.4 ms total (missed at least two vsyncs), and their summed time;
    #   ui*   = main-thread time per frame (Vsync -> SyncQueued: input, animation, recompose,
    #           measure/layout, draw recording). That is the part app code controls.
    $slow = @($tot | Where-Object { $_ -gt 33.4 })
    $uiSlow = @($ui | Where-Object { $_ -gt 16.7 })
    $janky = [regex]::Match($txt, 'Janky frames:\s*(\d+)').Groups[1].Value
    $rendered = [regex]::Match($txt, 'Total frames rendered:\s*(\d+)').Groups[1].Value
    [ordered]@{
        rendered   = if ($rendered) { [int]$rendered } else { $tot.Count }   # framestats keeps only 120
        frames     = $tot.Count
        maxMs      = if ($tot.Count) { [math]::Round(($tot | Measure-Object -Maximum).Maximum, 1) } else { 0 }
        maxUiMs    = if ($ui.Count) { [math]::Round(($ui | Measure-Object -Maximum).Maximum, 1) } else { 0 }
        uiSumMs    = [math]::Round((($ui | Measure-Object -Sum).Sum), 0)
        uiOver16   = $uiSlow.Count
        slow       = $slow.Count
        slowSumMs  = [math]::Round((($slow | Measure-Object -Sum).Sum), 0)
        janky      = if ($janky) { [int]$janky } else { 0 }
    }
}

function Count-Sql {
    $lines = Adb logcat -d -s SQLiteStatements:V
    $n = 0
    foreach ($l in $lines) {
        if ("$l" -match 'databases/finora\.db: "(?!BEGIN|COMMIT|ROLLBACK|END|PRAGMA)') { $n++ }
    }
    $n
}

function Do-Switch($tabs, [string]$to, [bool]$sql) {
    if ($sql) { Adb logcat -c | Out-Null }
    Sh "dumpsys gfxinfo $pkg reset" | Out-Null
    $xy = $tabs[$to]
    Sh "input tap $($xy[0]) $($xy[1])" | Out-Null
    Start-Sleep -Milliseconds $GapMs
    $f = Parse-Frames (Sh "dumpsys gfxinfo $pkg framestats")
    if ($sql) { $f['sql'] = Count-Sql }
    $f
}

# ---------------------------------------------------------------- one APK
function Bench([string]$label, [string]$variant) {
    $out = Join-Path $rawDir "$label-$variant.jsonl"
    if (Test-Path $out) { Remove-Item $out }
    $emit = { param($h) ($h | ConvertTo-Json -Compress -Depth 4) | Add-Content -Path $out -Encoding UTF8 }
    $sha = ''
    $shaFile = Join-Path $apkDir "$label-$variant.apk.sha"
    if (Test-Path $shaFile) { $sha = (Get-Content $shaFile).Trim() }

    Write-Host "==== $label ($sha) $variant"
    Prepare-Device
    $inst = Install-Seeded $label $variant
    & $emit ([ordered]@{ kind = 'meta'; label = $label; variant = $variant; sha = $sha; seed = $seedHash
            debuggable = $inst.debuggable; device = (Device-Info); runs = $Runs; cycles = $Cycles
            gapMs = $GapMs; staleMs = $StaleMs; at = (Get-Date).ToString('s') })
    $tabs = $null

    $passes = @(1..$Runs | ForEach-Object { @{ run = $_; sql = $false } })
    if (-not $NoSql) { $passes += @{ run = 0; sql = $true } }   # run 0 = SQL counting pass

    foreach ($p in $passes) {
        $run = $p.run; $sql = $p.sql
        Sh ("setprop log.tag.SQLiteStatements " + $(if ($sql) { 'VERBOSE' } else { 'INFO' })) | Out-Null
        $starts = 1; if (-not $sql) { $starts = [math]::Max(1, $ColdStarts) }
        for ($i = 1; $i -le $starts; $i++) {
            $ms = Cold-Start
            if (-not $sql) { & $emit ([ordered]@{ kind = 'start'; run = $run; i = $i; ms = $ms }) }
            Start-Sleep -Milliseconds 2500
        }
        if (-not $tabs) { $tabs = Resolve-Tabs; Write-Host "  tabs: $(($tabs.GetEnumerator() | % { "$($_.Key)=$($_.Value -join ',')" }) -join ' ')" }
        Start-Sleep 1

        $cur = 'D'; $seen = @{ D = $true }
        $nCycles = $Cycles; if ($sql) { $nCycles = 1 }
        for ($c = 1; $c -le $nCycles; $c++) {
            foreach ($to in $cycle) {
                $visit = if ($seen[$to]) { 'warm' } else { 'first' }
                $f = Do-Switch $tabs $to $sql
                $rec = [ordered]@{ kind = $(if ($sql) { 'sql' } else { 'switch' }); run = $run; cycle = $c
                    from = $tabNames[$cur]; to = $tabNames[$to]; visit = $visit }
                foreach ($k in $f.Keys) { $rec[$k] = $f[$k] }
                & $emit $rec
                $seen[$to] = $true; $cur = $to
            }
        }
        foreach ($to in $stale) {
            Start-Sleep -Milliseconds $StaleMs
            $f = Do-Switch $tabs $to $sql
            $rec = [ordered]@{ kind = $(if ($sql) { 'sql' } else { 'switch' }); run = $run; cycle = 0
                from = $tabNames[$cur]; to = $tabNames[$to]; visit = 'stale' }
            foreach ($k in $f.Keys) { $rec[$k] = $f[$k] }
            & $emit $rec
            $cur = $to
        }
        if (-not $sql) {
            foreach ($to in @('T', 'A', 'S', 'D')) {
                $xy = $tabs[$to]
                Sh "input tap $($xy[0]) $($xy[1])" | Out-Null
                Start-Sleep -Milliseconds 2500
                Sh "dumpsys gfxinfo $pkg reset" | Out-Null
                Start-Sleep 3
                $f = Parse-Frames (Sh "dumpsys gfxinfo $pkg framestats")
                $rec = [ordered]@{ kind = 'idle'; run = $run; tab = $tabNames[$to] }
                foreach ($k in $f.Keys) { $rec[$k] = $f[$k] }
                & $emit $rec
            }
        }
        Write-Host ("  pass {0} done" -f $(if ($sql) { 'sql' } else { "run $run" }))
    }
    Sh 'setprop log.tag.SQLiteStatements INFO' | Out-Null
    Sh "am force-stop $pkg" | Out-Null
    Write-Host "  -> $out"
}

# ---------------------------------------------------------------- main
if (-not $Labels) {
    $Labels = Get-ChildItem $apkDir -Filter '*-debug.apk' | ForEach-Object { $_.Name -replace '-debug\.apk$', '' } | Sort-Object
}
if (-not ((Adb get-state) -match 'device')) { throw 'no device connected' }
$t0 = Get-Date
foreach ($label in $Labels) {
    foreach ($v in $Variants) {
        if (-not (Test-Path (Join-Path $apkDir "$label-$v.apk"))) { Write-Warning "skip $label-$v (no APK)"; continue }
        Bench $label $v
    }
}
Write-Host ("done in {0:n1} min. Report: .\scripts\perf\perf-report.ps1" -f ((Get-Date) - $t0).TotalMinutes)
