<#
Names every picture of <Shots>/<Out> that is not the same as in <Shots>/before. Names in <Shots>/unstable.txt are not
compared.
Names in shots-by-the-clock.txt next to this script show the time of day: when they differ they are only listed, to be
looked at. Exits with 1 if a picture differs, is missing or is new.
#>
[CmdletBinding()]
param(
    [Parameter(Mandatory, Position = 0)] [string] $Shots,
    [Parameter(Mandatory, Position = 1)] [string] $Out
)

$ErrorActionPreference = 'Stop'

function Get-Pictures([string] $folder) {
    $pictures = @{}
    Get-ChildItem $folder -Filter *.png | ForEach-Object { $pictures[$_.BaseName] = (Get-FileHash $_.FullName).Hash }
    $pictures
}

$before = Get-Pictures "$Shots\before"
$after = Get-Pictures "$Shots\$Out"
$unstable = (Test-Path "$Shots\unstable.txt") ? @(Get-Content "$Shots\unstable.txt") : @()
$byClock = @(Get-Content "$PSScriptRoot\shots-by-the-clock.txt")
$changes = @($before.Keys) + @($after.Keys) | Sort-Object -Unique | Where-Object { $_ -notin $unstable } | ForEach-Object {
    if (-not $after.ContainsKey($_)) { "missing  $_" }
    elseif (-not $before.ContainsKey($_)) { "new      $_" }
    elseif ($before[$_] -ne $after[$_]) { "differs  $_" }
}
$clock = @($changes | Where-Object { $_ -like 'differs *' -and ($_ -split '\s+')[1] -in $byClock })
$changes = @($changes | Where-Object { $_ -notin $clock })
$clock | ForEach-Object { "clock?   $(($_ -split '\s+')[1])" }
$changes
Write-Host "$($after.Count) pictures, $(@($changes).Count) not as before"
exit ($changes.Count ? 1 : 0)
