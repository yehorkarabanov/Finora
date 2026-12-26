<#
Runs instrumented tests on an emulator of their own: 320x640 at 160 dpi, the screen of the emulator on GitHub, without a
window. It is created the first time, started for the run and stopped after it. The emulator you work with, with its
data, is never touched.

    pwsh scripts/device-tests.ps1 PaymentSheetTest, SplitSheetTest

Name the classes of the screens you changed. The whole suite runs on GitHub in four parts; here it would take long and
the memory of the PC. Arguments for the runner: -RunnerArgs @{ guideShots = 'true' }.
#>
[CmdletBinding()]
param(
    [Parameter(Mandatory, Position = 0)] [string[]] $Classes,
    [hashtable] $RunnerArgs = @{},
    # Take the next even one when another thread uses this.
    [int] $Port = 5580,
    # It takes about 2.8 GB. With less than this the PC swaps, and Android in the emulators crashes.
    [int] $NeedMB = 2500,
    # Leaves the emulator on for the next run; one without this turns it off.
    [switch] $Keep,
    [switch] $SkipBuild
)

$ErrorActionPreference = 'Stop'
$avd = 'Finora_Tests'
$package = 'com.yehor.finora'
$serial = "emulator-$Port"
$root = Split-Path $PSScriptRoot
$sdk = $env:ANDROID_HOME ?? $env:ANDROID_SDK_ROOT ?? "$env:LOCALAPPDATA\Android\Sdk"
$adb = "$sdk\platform-tools\adb.exe"

function Invoke-Adb { & $adb -s $serial @args }

function Get-FreeMB { [int]((Get-CimInstance Win32_OperatingSystem).FreePhysicalMemory / 1KB) }

function Resolve-TestClass([string] $name) {
    if ($name.Contains('.')) { return $name }
    $tests = "$root\app\src\androidTest\java"
    $file = @(Get-ChildItem $tests -Recurse -Filter "$name.kt")
    if ($file.Count -ne 1) { throw "$($file.Count) test classes are called $name" }
    [IO.Path]::GetRelativePath($tests, $file[0].FullName) -replace '\.kt$' -replace '[\\/]', '.'
}

function New-TestAvd {
    $home_ = $env:ANDROID_AVD_HOME ?? "$env:USERPROFILE\.android\avd"
    if (Test-Path "$home_\$avd.ini") { return }
    $image = Get-ChildItem "$sdk\system-images\*\*\x86_64" -Directory | Sort-Object FullName | Select-Object -Last 1
    if (-not $image) { throw 'No x86_64 system image is installed. Add one in Android Studio: Device Manager.' }
    $platform = $image.Parent.Parent.Name
    $tag = $image.Parent.Name
    New-Item -ItemType Directory -Force "$home_\$avd.avd" | Out-Null
    @"
avd.ini.encoding=UTF-8
path=$home_\$avd.avd
path.rel=avd\$avd.avd
target=$platform
"@ | Set-Content "$home_\$avd.ini"
    @"
AvdId=$avd
avd.ini.displayname=Finora tests (320x640)
avd.ini.encoding=UTF-8
abi.type=x86_64
hw.cpu.arch=x86_64
hw.cpu.ncore=4
hw.ramSize=2048
hw.lcd.width=320
hw.lcd.height=640
hw.lcd.density=160
hw.keyboard=yes
hw.mainKeys=no
hw.audioInput=no
hw.audioOutput=no
hw.camera.back=none
hw.camera.front=none
hw.gps=no
hw.sdCard=no
disk.dataPartition.size=6G
fastboot.forceColdBoot=yes
image.sysdir.1=system-images\$platform\$tag\x86_64\
tag.id=$tag
PlayStore.enabled=$(($tag -like '*playstore').ToString().ToLower())
"@ | Set-Content "$home_\$avd.avd\config.ini"
    Write-Host "Created the emulator $avd on $platform ($tag)"
}

function Start-TestEmulator {
    if ((& $adb devices) -match "^$serial\s") {
        $running = (Invoke-Adb emu avd name | Select-Object -First 1)
        if ($running -ne $avd) { throw "$serial is another emulator, $running. Use another -Port." }
        return
    }
    $free = Get-FreeMB
    if ($free -lt $NeedMB) {
        throw "Only $free MB of memory are free, a second emulator needs $NeedMB. Close something, or leave these tests to GitHub."
    }
    Write-Host "Starting $avd on $serial ($free MB free)"
    Start-Process "$sdk\emulator\emulator.exe" -WindowStyle Hidden -ArgumentList @(
        '-avd', $avd, '-port', $Port, '-no-window', '-no-audio', '-no-boot-anim', '-no-snapshot',
        '-camera-back', 'none', '-camera-front', 'none', '-gpu', 'swiftshader_indirect')
    $deadline = (Get-Date).AddMinutes(5)
    while ("$(Invoke-Adb shell getprop sys.boot_completed 2>$null)".Trim() -ne '1') {
        if ((Get-Date) -gt $deadline) { throw "$avd did not start in five minutes" }
        Start-Sleep 3
    }
    # The tests need none of these, and right after a start they take the processor for minutes.
    'com.android.vending', 'com.google.android.gms', 'com.google.android.googlequicksearchbox', 'com.google.android.apps.wellbeing' |
        ForEach-Object { Invoke-Adb shell pm disable-user --user 0 $_ 2>$null | Out-Null }
    Invoke-Adb shell svc power stayon true | Out-Null
    Invoke-Adb shell wm dismiss-keyguard | Out-Null
}

$names = $Classes -split ',' | ForEach-Object { $_.Trim() } | Where-Object { $_ } | ForEach-Object { Resolve-TestClass $_ }

if (-not $SkipBuild) {
    if (-not $env:JAVA_HOME -and -not (Get-Command java -ErrorAction SilentlyContinue)) {
        $env:JAVA_HOME = "$env:ProgramFiles\Android\Android Studio\jbr"
    }
    # Without the daemons, which would keep the memory that the emulator needs next.
    & "$root\gradlew.bat" -p $root --no-daemon -q '-Pkotlin.compiler.execution.strategy=in-process' :app:assembleDebug :app:assembleDebugAndroidTest
    if ($LASTEXITCODE) { throw 'The build failed' }
}

$passed = $false
try {
    New-TestAvd
    Start-TestEmulator
    "debug\app-debug.apk", "androidTest\debug\app-debug-androidTest.apk" | ForEach-Object {
        Invoke-Adb install -r -t "$root\app\build\outputs\apk\$_" | Out-Null
        if ($LASTEXITCODE) { throw "Could not install $_" }
    }
    $extra = $RunnerArgs.GetEnumerator() | ForEach-Object { '-e', $_.Key, $_.Value }
    $output = Invoke-Adb shell am instrument -w -e class ($names -join ',') @extra "$package.test/androidx.test.runner.AndroidJUnitRunner" |
        Tee-Object -Variable lines | ForEach-Object { Write-Host $_; $_ }
    # am instrument exits with 0 whatever happens.
    $passed = [bool]($output -match '^OK \(')
} finally {
    if (-not $Keep) { Invoke-Adb emu kill 2>$null | Out-Null }
}
exit ($passed ? 0 : 1)
