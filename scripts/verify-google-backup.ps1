<#
.SYNOPSIS
  End-to-end check of the Google backup (#14): the data comes back after a reinstall, and nothing but the snapshot
  leaves the phone.

.DESCRIPTION
  Installs a debug build, gives it a demo database, asks Android for a backup, uninstalls, installs the same APK again
  and compares. Two canary files, next to the database and in files/, must not come back.

  By default it uses Android's local test transport, which works on an emulator without a Google account. -Google uses
  the real one: the phone needs a Google account, a screen lock, and backup switched on. That is the way to find out
  whether Google backs up an APK that is not from Play.

  It UNINSTALLS Finora. If Finora is already on the device it stops, unless -DeleteInstalledApp is given.

.EXAMPLE
  .\scripts\verify-google-backup.ps1
  .\scripts\verify-google-backup.ps1 -Serial R5CX123 -Google
#>
param(
    [string]$Serial,
    [switch]$Google,
    [switch]$DeleteInstalledApp
)

$ErrorActionPreference = 'Stop'
$pkg = 'com.yehor.finora'
$root = Split-Path -Parent $PSScriptRoot
$gms = 'com.google.android.gms/.backup.BackupTransportService'
$local = 'com.android.localtransport/.LocalTransport'

if (-not $env:JAVA_HOME) {
    $jbr = 'C:\Program Files\Android\Android Studio\jbr'
    if (Test-Path $jbr) { $env:JAVA_HOME = $jbr }
}
$sdk = $env:ANDROID_HOME
if (-not $sdk) {
    $line = Select-String -Path (Join-Path $root 'local.properties') -Pattern '^sdk.dir=' | Select-Object -First 1
    $sdk = $line.Line.Split('=', 2)[1].Replace('\\', '\').Replace('\:', ':')
}
$adbExe = Join-Path $sdk 'platform-tools/adb.exe'

function Adb { if ($Serial) { & $adbExe -s $Serial @args } else { & $adbExe @args } }
function Adb-Out { ((Adb @args 2>&1) | Out-String).Trim() }
function Test-AppFile([string]$path) { (Adb-Out shell "run-as $pkg ls $path 2>/dev/null") -ne '' }

function Get-AccountCount {
    $tmp = Join-Path $env:TEMP 'finora-verify'
    Remove-Item $tmp -Recurse -Force -ErrorAction SilentlyContinue
    New-Item -ItemType Directory $tmp | Out-Null
    $serialArg = if ($Serial) { "-s $Serial" } else { '' }
    foreach ($suffix in '', '-wal') {
        # cmd.exe redirects bytes as they are; Windows PowerShell 5.1 would re-encode them.
        cmd /c "`"$adbExe`" $serialArg exec-out run-as $pkg cat databases/finora.db$suffix > `"$tmp\finora.db$suffix`" 2>nul"
    }
    if ((Get-Item "$tmp\finora.db").Length -eq 0) { return -1 }
    $js = "const {DatabaseSync}=require('node:sqlite');console.log(new DatabaseSync(process.argv[1]).prepare('SELECT COUNT(*) n FROM account').get().n)"
    [int](& node --no-warnings -e $js "$tmp\finora.db")
}

function Start-App {
    Adb shell monkey -p $pkg -c android.intent.category.LAUNCHER 1 2>$null | Out-Null
    Start-Sleep -Seconds 5
}

if ((Adb-Out shell pm list packages $pkg) -match "package:$pkg(\s|$)" -and -not $DeleteInstalledApp) {
    throw 'Finora is installed on this device and this check would delete its data. Save a backup file first, then add -DeleteInstalledApp.'
}

Push-Location $root
try {
    & .\gradlew.bat :app:assembleDebug --console=plain -q
    if ($LASTEXITCODE -ne 0) { throw 'Build failed' }
    $seed = Join-Path $env:TEMP 'finora-verify-seed.db'
    & node --no-warnings scripts/seed-db/generate-seed-db.mjs $seed 1 | Out-Null
} finally { Pop-Location }
$apk = Join-Path $root 'app/build/outputs/apk/debug/app-debug.apk'

Adb uninstall $pkg 2>$null | Out-Null
Adb install -t $apk | Out-Null
$previous = (Adb-Out shell bmgr list transports) -split "`n" | Where-Object { $_ -match '^\s*\*\s*(\S+)' } | ForEach-Object { $Matches[1] }
try {
    Adb shell "run-as $pkg mkdir -p databases files"
    Adb push $seed /data/local/tmp/finora-seed.db | Out-Null
    Adb shell "run-as $pkg cp /data/local/tmp/finora-seed.db databases/finora.db"
    Adb shell "run-as $pkg sh -c 'echo canary > databases/canary; echo canary > files/canary'"
    Start-App
    $before = Get-AccountCount
    if ($before -le 0) { throw "The demo data is not in the app (accounts: $before)" }

    # Home, not force-stop: Android makes no backup of an app that was stopped by force.
    Adb shell input keyevent KEYCODE_HOME
    Start-Sleep -Seconds 2
    Adb shell bmgr enable true | Out-Null
    if ($Google) {
        Adb shell bmgr transport $gms | Out-Null
    } else {
        Adb shell bmgr transport $local | Out-Null
        # The rules allow only an encrypted copy; the test transport has to say that it is one.
        Adb shell settings put secure backup_local_transport_parameters 'is_encrypted=true' | Out-Null
    }
    $result = Adb-Out shell bmgr backupnow $pkg
    Write-Host $result
    if ($result -notmatch "Package $([regex]::Escape($pkg)) with result: Success") { throw 'Android did not make a backup' }

    Adb uninstall $pkg | Out-Null
    Adb install -t $apk | Out-Null
    $canary = (Test-AppFile 'databases/canary') -or (Test-AppFile 'files/canary')
    Start-App
    $after = Get-AccountCount

    Write-Host "Accounts before: $before, after the reinstall: $after"
    if ($canary) { throw 'LEAK: a file outside the snapshot was in the backup' }
    if ($after -ne $before) { throw 'FAILED: the data did not come back' }
    Write-Host 'PASS: the data came back and nothing else was in the backup.' -ForegroundColor Green
} finally {
    if ($previous) { Adb shell bmgr transport $previous | Out-Null }
    Adb shell rm -f /data/local/tmp/finora-seed.db | Out-Null
}
