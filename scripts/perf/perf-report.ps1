<#
.SYNOPSIS
  Aggregates perf-bench.ps1 output (<WorkDir>\raw\*.jsonl) into a Markdown report.

.DESCRIPTION
  Every number is a median over all runs unless stated otherwise, so one noisy run cannot move
  it. Writes <WorkDir>\report.md and prints it.
#>
param(
    [string]$WorkDir = (Join-Path (Split-Path (Split-Path (Split-Path $PSScriptRoot))) 'Finora-bench'),
    [string[]]$Order   # label order; default: alphabetical (c0-..., c1-..., ...)
)
$ErrorActionPreference = 'Stop'
$rawDir = Join-Path $WorkDir 'raw'

function Median($xs) {
    $a = @($xs | Where-Object { $_ -ne $null } | Sort-Object { [double]$_ })
    if (-not $a.Count) { return $null }
    if ($a.Count % 2) { return [double]$a[($a.Count - 1) / 2] }
    return ([double]$a[$a.Count / 2 - 1] + [double]$a[$a.Count / 2]) / 2
}
function Pct($xs, [double]$p) {
    $a = @($xs | Sort-Object { [double]$_ }); if (-not $a.Count) { return $null }
    return [double]$a[[math]::Min($a.Count - 1, [math]::Ceiling($p * $a.Count) - 1)]
}
function Mean($xs) { $a = @($xs); if (-not $a.Count) { return $null }; ($a | Measure-Object -Average).Average }
# ASCII only in this file: Windows PowerShell 5 reads a BOM-less script as ANSI.
function F($v, [int]$d = 0) {
    if ($null -eq $v) { '-' } else { [math]::Round([double]$v, $d).ToString([Globalization.CultureInfo]::InvariantCulture) }
}

$sets = @{}
foreach ($f in Get-ChildItem $rawDir -Filter '*.jsonl') {
    $recs = @(Get-Content $f.FullName | ForEach-Object { $_ | ConvertFrom-Json })
    $meta = $recs | Where-Object kind -eq 'meta' | Select-Object -First 1
    $sets["$($meta.label)|$($meta.variant)"] = @{ meta = $meta; recs = $recs }
}
if (-not $sets.Count) { throw "no results in $rawDir" }
$labels = if ($Order) { $Order } else { $sets.Values | ForEach-Object { $_.meta.label } | Sort-Object -Unique }
$variants = @('release', 'debug') | Where-Object { $v = $_; $sets.Keys | Where-Object { $_ -like "*|$v" } }

$md = New-Object System.Collections.Generic.List[string]
$any = ($sets.Values | Select-Object -First 1).meta
$md.Add("# Finora tab-switch benchmark")
$md.Add("")
$md.Add("Device: $($any.device.model), API $($any.device.sdk), $($any.device.abi), $($any.device.size). " +
    "Seed DB $($any.seed). $($any.runs) runs x $($any.cycles) cycles of 11 switches + 6 stale switches per run; " +
    "gap $($any.gapMs) ms, stale dwell $($any.staleMs) ms.")
$md.Add("")
$md.Add("- **worst**: longest frame (FrameCompleted - IntendedVsync) inside the $($any.gapMs) ms after the tap; median over switches.")
$md.Add("- **worst UI**: longest main-thread part of a frame (Vsync -> SyncQueued: recompose, layout, draw recording); median.")
$md.Add("- **UI total**: main-thread ms summed over all frames of one switch; median. The CPU cost of a switch.")
$md.Add("- **slow-frame ms**: summed duration of frames > 33.4 ms (2+ missed vsyncs) per switch, mean. The visible hitch.")
$md.Add("- **janky**: gfxinfo 'Janky frames' per switch, mean. **SQL**: finora.db statements per switch (BEGIN/COMMIT excluded), one pass.")
$md.Add("- **first** = first visit of a tab in the process, **warm** = revisit < 5 s, **stale** = revisit after > 5 s hidden.")
$md.Add("")

foreach ($v in $variants) {
    $md.Add("## $v")
    $md.Add("")
    $md.Add("| checkpoint | sha | cold start ms | first: worst / worst UI / UI total | warm: worst / worst UI / UI total | stale: worst / worst UI / UI total | slow-frame ms per switch f / w / s | janky per switch f / w / s | SQL per switch f / w / s | idle frames 3 s (Dash/Tx/Acc/Stats) |")
    $md.Add("|---|---|---|---|---|---|---|---|---|---|")
    foreach ($l in $labels) {
        $s = $sets["$l|$v"]; if (-not $s) { continue }
        $r = $s.recs
        $start = Median ($r | Where-Object kind -eq 'start' | Where-Object ms -gt 0 | ForEach-Object ms)
        $cell = {
            param($visit)
            $x = @($r | Where-Object { $_.kind -eq 'switch' -and $_.visit -eq $visit })
            "{0} / {1} / {2}" -f (F (Median ($x | % maxMs))), (F (Median ($x | % maxUiMs))), (F (Median ($x | % uiSumMs)))
        }
        $per = {
            param($field, [int]$d)
            (('first', 'warm', 'stale') | ForEach-Object { $vis = $_
                    F (Mean ($r | Where-Object { $_.kind -eq 'switch' -and $_.visit -eq $vis } | % $field)) $d }) -join ' / '
        }
        $sqlc = { param($visit) F (Mean ($r | Where-Object { $_.kind -eq 'sql' -and $_.visit -eq $visit } | % sql)) 0 }
        $idle = ('Dashboard', 'Transactions', 'Accounts', 'Statistics' | ForEach-Object {
                $t = $_; F (Median ($r | Where-Object { $_.kind -eq 'idle' -and $_.tab -eq $t } | % rendered)) }) -join ' / '
        $md.Add("| $l | $($s.meta.sha) | $(F $start) | $(& $cell 'first') | $(& $cell 'warm') | $(& $cell 'stale') | $(& $per 'slowSumMs' 0) | $(& $per 'janky' 1) | $(& $sqlc 'first') / $(& $sqlc 'warm') / $(& $sqlc 'stale') | $idle |")
    }
    $md.Add("")

    # Per switch pair: worst frame median, first visit and warm.
    $pairs = $sets.Values | Where-Object { $_.meta.variant -eq $v } | ForEach-Object { $_.recs } |
        Where-Object kind -eq 'switch' | ForEach-Object { "$($_.from) -> $($_.to)" } | Sort-Object -Unique
    $md.Add("### $v, worst frame per switch (ms): first visit | warm | stale")
    $md.Add("")
    $md.Add("| switch | " + (($labels | Where-Object { $sets["$_|$v"] }) -join ' | ') + " |")
    $md.Add("|---|" + (($labels | Where-Object { $sets["$_|$v"] } | ForEach-Object { '---' }) -join '|') + "|")
    foreach ($p in $pairs) {
        $cells = foreach ($l in $labels) {
            $s = $sets["$l|$v"]; if (-not $s) { continue }
            $x = @($s.recs | Where-Object { $_.kind -eq 'switch' -and "$($_.from) -> $($_.to)" -eq $p })
            $parts = foreach ($vis in 'first', 'warm', 'stale') {
                F (Median ($x | Where-Object visit -eq $vis | % maxMs))
            }
            $parts -join ' \| '
        }
        $md.Add("| $p | " + ($cells -join ' | ') + " |")
    }
    $md.Add("")

    # SQL pass: one row per switch in execution order (the sequence is the same for every label).
    $have = @($labels | Where-Object { $sets["$_|$v"] })
    $sqlRows = @{}
    foreach ($l in $have) {
        $sqlRows[$l] = @($sets["$l|$v"].recs | Where-Object kind -eq 'sql')
    }
    $n = ($sqlRows.Values | ForEach-Object { $_.Count } | Measure-Object -Maximum).Maximum
    if ($n) {
        $md.Add("### $v, finora.db statements per switch (SQL pass, in order)")
        $md.Add("")
        $md.Add("| # | switch | visit | " + ($have -join ' | ') + " |")
        $md.Add("|---|---|---|" + (($have | ForEach-Object { '---' }) -join '|') + "|")
        $ref = $sqlRows[($have | Where-Object { $sqlRows[$_].Count -eq $n } | Select-Object -First 1)]
        for ($i = 0; $i -lt $n; $i++) {
            $cells = foreach ($l in $have) { $x = $sqlRows[$l]; if ($i -lt $x.Count) { $x[$i].sql } else { '-' } }
            $md.Add("| $($i + 1) | $($ref[$i].from) -> $($ref[$i].to) | $($ref[$i].visit) | " + ($cells -join ' | ') + " |")
        }
        $md.Add("")
    }
}

$text = $md -join "`n"
$outFile = Join-Path $WorkDir 'report.md'
Set-Content -Path $outFile -Value $text -Encoding UTF8
$text
Write-Host "`n-> $outFile"
