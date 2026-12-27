<#
Takes a picture of every @Preview on the test emulator (see device-tests.ps1) and saves them to .superpowers/shots/<Out>.
Shows whether a change of the code changed the look:

    pwsh scripts/preview-shots.ps1 -Out before      # before the change
    pwsh scripts/preview-shots.ps1 -Out after       # after it: names every picture that is not the same as before
    pwsh scripts/preview-shots.ps1 -Out other -Style NOTHING -FontScale 2    # to look at; compared with nothing
    pwsh scripts/preview-shots.ps1 -Out some -Only '^Events|Owed'            # only names with a match; the same

The test sets the clock of the test emulator to a fixed moment, so pictures taken on different days can be compared.
Names in .superpowers/shots/unstable.txt, one per line, are not compared: look at those yourself.
Exits with 1 if a picture differs, is missing or is new.
#>
[CmdletBinding()]
param(
    [Parameter(Mandatory)] [string] $Out,
    # The style of every preview that names none (StyleId).
    [string] $Style = 'FINORA',
    [double] $FontScale = 1,
    # A regular expression for the names of the previews (File.function).
    [string] $Only = '',
    # Leaves the emulator on for the next run.
    [switch] $Keep,
    [switch] $SkipBuild
)

$ErrorActionPreference = 'Stop'
$sdk = $env:ANDROID_HOME ?? $env:ANDROID_SDK_ROOT ?? "$env:LOCALAPPDATA\Android\Sdk"
$adb = "$sdk\platform-tools\adb.exe"
$serial = 'emulator-5580'
$shots = "$(Split-Path $PSScriptRoot)\.superpowers\shots"

$arguments = @{ previewShots = 'true'; previewStyle = $Style; previewFontScale = $FontScale.ToString([cultureinfo]::InvariantCulture) }
if ($Only) { $arguments.previewOnly = "'$Only'" }

try {
    # The test empties its folder on the device before the first picture.
    & "$PSScriptRoot\device-tests.ps1" PreviewShotsTest -RunnerArgs $arguments -Keep -SkipBuild:$SkipBuild
    if ($LASTEXITCODE) { throw 'The pictures were not taken' }
    if (Test-Path "$shots\$Out") { Remove-Item "$shots\$Out" -Recurse }
    New-Item -ItemType Directory -Force $shots | Out-Null
    & $adb -s $serial pull /sdcard/Android/data/com.yehor.finora/files/previews "$shots\$Out" | Select-Object -Last 1 | Write-Host
    if ($LASTEXITCODE) { throw 'The pictures could not be copied from the emulator' }
} finally {
    if (-not $Keep) {
        & $adb -s $serial emu kill 2>$null | Out-Null
        # It is still in the list for a few seconds; a run started then would take it for another one.
        for ($i = 0; $i -lt 20 -and ((& $adb devices) -match "^$serial\s"); $i++) { Start-Sleep 1 }
    }
}

if ($Out -eq 'before' -or $Style -ne 'FINORA' -or $FontScale -ne 1 -or $Only -or -not (Test-Path "$shots\before")) { exit 0 }

function Get-Pictures([string] $folder) {
    $pictures = @{}
    Get-ChildItem $folder -Filter *.png | ForEach-Object { $pictures[$_.BaseName] = (Get-FileHash $_.FullName).Hash }
    $pictures
}

$before = Get-Pictures "$shots\before"
$after = Get-Pictures "$shots\$Out"
$unstable = (Test-Path "$shots\unstable.txt") ? @(Get-Content "$shots\unstable.txt") : @()
$changes = @($before.Keys) + @($after.Keys) | Sort-Object -Unique | Where-Object { $_ -notin $unstable } | ForEach-Object {
    if (-not $after.ContainsKey($_)) { "missing  $_" }
    elseif (-not $before.ContainsKey($_)) { "new      $_" }
    elseif ($before[$_] -ne $after[$_]) { "differs  $_" }
}
$changes
Write-Host "$($after.Count) pictures, $(@($changes).Count) not as before"
exit ($changes ? 1 : 0)
