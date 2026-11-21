<#
.SYNOPSIS
  Builds debug and release APKs of Finora for one or more git checkpoints, for perf-bench.ps1.

.DESCRIPTION
  Each checkpoint is checked out into its own git worktree under <WorkDir>\wt\<label>, so the
  main working copy (and its unsaved IDE buffers) is never touched. In every worktree it runs
  :app:assembleDebug and :app:assembleRelease. The release APK is signed with the local debug
  keystore (by Gradle's release signingConfig, or by apksigner here for older checkpoints), so a release install can replace a debug install without losing app data
  (perf-bench.ps1 relies on this to seed the database). APKs land in <WorkDir>\apks:

    <label>-debug.apk
    <label>-release.apk

.PARAMETER Checkpoints
  "label=commitish" strings. Default: the logical steps of the tab-switch performance work.

.EXAMPLE
  .\scripts\perf\perf-build.ps1
  .\scripts\perf\perf-build.ps1 -Checkpoints 'head=HEAD' -Variants release
#>
param(
    [string[]]$Checkpoints = @(
        'c0-base=79cb2a2',    # roadmap written, only the R8 release-crash fix (needed for release to launch)
        'c1-stage1=a939a90',  # Stage 1: list sections/contentType, VM dedupe, pulse gated on live
        'c2-deps=4575050',    # Compose BOM / lifecycle / KSP / serialization / paging bump
        'c3-nav3=54619fa',    # Stage 3: Navigation 3 per-tab histories, re-tap reset, undo
        'c4-head=HEAD'        # current branch head (editor overlay work, no perf-specific changes)
    ),
    [ValidateSet('debug', 'release')][string[]]$Variants = @('debug', 'release'),
    [string]$WorkDir = (Join-Path (Split-Path (Split-Path (Split-Path $PSScriptRoot))) 'Finora-bench'),
    [switch]$Force   # rebuild even if the APK already exists
)
# Not 'Stop': Windows PowerShell turns any native stderr line (git, gradle) into a terminating
# error. Failures are detected through $LASTEXITCODE instead.
$ErrorActionPreference = 'Continue'
$repo = (git -C $PSScriptRoot rev-parse --show-toplevel).Trim()
$sdk = if ($env:ANDROID_HOME) { $env:ANDROID_HOME } else { "$env:LOCALAPPDATA\Android\Sdk" }
if (-not $env:JAVA_HOME) {
    foreach ($j in @('C:\Program Files\Android\Android Studio\jbr', "$env:LOCALAPPDATA\Programs\Android Studio\jbr")) {
        if (Test-Path "$j\bin\java.exe") { $env:JAVA_HOME = $j; break }
    }
}
if (-not $env:JAVA_HOME) { throw 'JAVA_HOME is not set and Android Studio jbr was not found.' }
$buildTools = Get-ChildItem "$sdk\build-tools" | Sort-Object { [version]($_.Name -replace '[^\d\.].*$', '') } | Select-Object -Last 1
$apksigner = Join-Path $buildTools.FullName 'apksigner.bat'
$keystore = "$env:USERPROFILE\.android\debug.keystore"

$apkDir = Join-Path $WorkDir 'apks'
New-Item -ItemType Directory -Force -Path $apkDir, (Join-Path $WorkDir 'wt'), (Join-Path $WorkDir 'logs') | Out-Null

foreach ($cp in $Checkpoints) {
    $label, $rev = $cp.Split('=', 2)
    $sha = (git -C $repo rev-parse --short $rev).Trim()
    $wt = Join-Path $WorkDir "wt\$label"
    $need = $Variants | Where-Object { $Force -or -not (Test-Path (Join-Path $apkDir "$label-$_.apk")) }
    if (-not $need) { Write-Host "[$label] up to date ($sha)"; continue }

    if (Test-Path $wt) {
        git -C $wt checkout --detach --force $sha 2>&1 | Out-Null
    } else {
        git -C $repo worktree add --detach $wt $sha 2>&1 | Out-Null
    }
    if ($LASTEXITCODE) { throw "[$label] worktree for $sha failed" }
    Copy-Item (Join-Path $repo 'local.properties') $wt -Force

    $tasks = $need | ForEach-Object { ":app:assemble$((Get-Culture).TextInfo.ToTitleCase($_))" }
    $log = Join-Path $WorkDir "logs\build-$label.log"
    Write-Host "[$label] $sha building $($tasks -join ' ') (log: $log)"
    Push-Location $wt
    try {
        & .\gradlew.bat @tasks --console=plain *> $log
        if ($LASTEXITCODE) { throw "[$label] gradle failed, see $log" }
    } finally { Pop-Location }

    foreach ($v in $need) {
        $outDir = Join-Path $wt "app\build\outputs\apk\$v"
        $src = Get-ChildItem $outDir -Filter '*.apk' | Sort-Object { $_.Name -notlike '*unsigned*' } | Select-Object -First 1
        $dst = Join-Path $apkDir "$label-$v.apk"
        # Checkpoints from before the release signingConfig produce app-release-unsigned.apk;
        # sign those here. Newer ones are already signed with the debug key by Gradle.
        if ($src.Name -like '*unsigned*') {
            & $apksigner sign --ks $keystore --ks-pass pass:android --ks-key-alias androiddebugkey `
                --key-pass pass:android --out $dst $src.FullName
            if ($LASTEXITCODE) { throw "[$label] apksigner failed" }
        } else {
            Copy-Item $src.FullName $dst -Force
        }
        Set-Content -Path "$dst.sha" -Value $sha
        Write-Host "[$label] -> $dst"
    }
}
