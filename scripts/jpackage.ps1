# Item 9 — jpackage installer script (documented, honestly marked).
#
# Packages the built app into a native Windows installer/app-image using
# the JDK's jpackage tool (JDK 14+; we build with 17).
#
# NOT VERIFIED in this development environment — no installer has been
# built or run here. Treat the output as untested until you run it.
#
# Prerequisites:
#   1. mvn -B clean package          (produces target/classes + deps)
#   2. JavaFX jmods for your platform, unpacked somewhere on disk
#      (jpackage needs JavaFX as jmods, not as jars)
#
# Usage:
#   powershell -ExecutionPolicy Bypass -File scripts\jpackage.ps1 `
#       -JavaFxJmods "C:\tools\javafx-jmods-21"
param(
    [Parameter(Mandatory=$true)][string]$JavaFxJmods,
    [string]$AppName = "AURA",
    [string]$AppVersion = "1.0.0",
    [string]$Vendor = "AURA Project"
)

$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $PSScriptRoot
Set-Location $root

if (-not (Test-Path "target\classes")) {
    Write-Error "target\classes not found — run 'mvn -B clean package' first."
}
if (-not (Test-Path $JavaFxJmods)) {
    Write-Error "JavaFX jmods folder not found: $JavaFxJmods (download javafx-*-jmods.zip and unpack it)."
}

# Classpath for the app: compiled classes + runtime dependency jars.
$deps = & mvn -B -q dependency:build-classpath "-Dmdep.outputFile=target\cp.txt" | Out-Null
$classPath = "target\classes;" + (Get-Content "target\cp.txt" -Raw).Trim()

$jpackage = Join-Path (Split-Path -Parent (Get-Command java).Source) "jpackage.exe"
if (-not (Test-Path $jpackage)) { $jpackage = "jpackage" }

& $jpackage `
    --type msi `
    --name $AppName `
    --app-version $AppVersion `
    --vendor $Vendor `
    --input target `
    --main-jar aura-player-1.0.0.jar `
    --class-path $classPath `
    --module-path $JavaFxJmods `
    --add-modules javafx.controls,javafx.media,javafx.graphics,javafx.base `
    --dest target\installer

Write-Output "Installer (if the toolchain was complete) is under target\installer\"
Write-Output "NOTE: this script has NOT been run in this environment — verify before shipping."
