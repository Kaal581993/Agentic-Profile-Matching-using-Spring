$ErrorActionPreference = "Stop"

$ScriptDir = Split-Path -Parent $MyInvocation.MyCommand.Path
$BuildDir = Join-Path $ScriptDir "build"
$InstallDir = Join-Path $env:LOCALAPPDATA "Programs\TalentMatchAI"

Write-Host "Building TalentMatch AI Qt6/QML Windows binary..."
cmake -S $ScriptDir -B $BuildDir -DCMAKE_BUILD_TYPE=Release
cmake --build $BuildDir --config Release

$ExePath = Join-Path $BuildDir "Release\talentmatch-desktop.exe"
if (-not (Test-Path $ExePath)) {
    throw "Expected binary not found at $ExePath"
}

Write-Host "Bundling Qt6 runtime DLLs with windeployqt..."
windeployqt --qmldir (Join-Path $ScriptDir "qml") $ExePath

New-Item -ItemType Directory -Force -Path $InstallDir | Out-Null
Copy-Item -Recurse -Force (Join-Path $BuildDir "Release\*") $InstallDir

$ShortcutPath = Join-Path ([Environment]::GetFolderPath("Desktop")) "TalentMatch AI.lnk"
$WshShell = New-Object -ComObject WScript.Shell
$Shortcut = $WshShell.CreateShortcut($ShortcutPath)
$Shortcut.TargetPath = Join-Path $InstallDir "talentmatch-desktop.exe"
$Shortcut.WorkingDirectory = $InstallDir
$Shortcut.Save()

Write-Host "Installed to: $InstallDir\talentmatch-desktop.exe"
Write-Host "Desktop shortcut created: $ShortcutPath"
