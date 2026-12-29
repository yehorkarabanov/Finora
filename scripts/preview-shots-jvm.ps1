<#
Takes a picture of every @Preview on this computer, without an emulator (Robolectric and Roborazzi), and saves them to
.superpowers/shots-jvm/<Out>. Each worktree has its own, so several can run at once. Shows whether a change of the code
changed the look:

    pwsh scripts/preview-shots-jvm.ps1 -Out before      # before the change
    pwsh scripts/preview-shots-jvm.ps1 -Out after       # after it: names every picture that is not the same as before
    pwsh scripts/preview-shots-jvm.ps1 -Out other -Style NOTHING -FontScale 2    # to look at; compared with nothing
    pwsh scripts/preview-shots-jvm.ps1 -Out some -Only '^Events|Owed'            # only names with a match; the same

A picture is called File.function.png and shows the whole height of the preview. Previews that show today's date differ
from day to day, so take "before" and "after" on the same day. Those in scripts/shots-by-the-clock.txt differ by the
minute: look at them when they are listed. Run one at a time in one worktree.
Names in .superpowers/shots-jvm/unstable.txt, one per line, are not compared: look at those yourself.
Exits with 1 if a picture differs, is missing or is new.
#>
[CmdletBinding()]
param(
    [Parameter(Mandatory)] [string] $Out,
    # The style of every preview that names none (StyleId).
    [string] $Style = 'FINORA',
    [double] $FontScale = 1,
    # A regular expression for the names of the previews (File.function).
    [string] $Only = ''
)

$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot
$shots = "$root\.superpowers\shots-jvm"
$folder = "$shots\$Out"

# Android Studio's Java before the one on the PATH, which may be a leftover that does not start.
$jbr = "$env:ProgramFiles\Android\Android Studio\jbr"
if (-not $env:JAVA_HOME -and (Test-Path $jbr)) { $env:JAVA_HOME = $jbr }
if (Test-Path $folder) { Remove-Item $folder -Recurse }
New-Item -ItemType Directory -Force $folder | Out-Null

$variables = @{
    PREVIEW_DIR = $folder
    PREVIEW_STYLE = $Style
    PREVIEW_FONT_SCALE = $FontScale.ToString([cultureinfo]::InvariantCulture)
    PREVIEW_ONLY = $Only ? $Only : $null
}
try {
    $variables.GetEnumerator() | ForEach-Object { [Environment]::SetEnvironmentVariable($_.Key, $_.Value) }
    # Without the daemons, which would keep memory that other worktrees need.
    & "$root\gradlew.bat" -p $root --no-daemon -q :app:testDebugUnitTest --rerun --tests '*PreviewShotsJvmTest'
    if ($LASTEXITCODE) { throw 'The pictures were not taken' }
} finally {
    $variables.Keys | ForEach-Object { [Environment]::SetEnvironmentVariable($_, $null) }
}

$count = @(Get-ChildItem $folder -Filter *.png).Count
if (-not $count) { throw "No picture was saved to $folder" }
Write-Host "$count pictures in $folder"

if ($Out -eq 'before' -or $Style -ne 'FINORA' -or $FontScale -ne 1 -or $Only -or -not (Test-Path "$shots\before")) { exit 0 }
& "$PSScriptRoot\compare-shots.ps1" $shots $Out -ByClock "$PSScriptRoot\shots-by-the-clock.txt"
exit $LASTEXITCODE
