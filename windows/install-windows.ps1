$ErrorActionPreference = "Stop"

Write-Host "=== Installing Perfect Offline Translator for Windows ===" -ForegroundColor Cyan

$ProjectDir = Split-Path -Parent $PSScriptRoot
$DataDir = Join-Path $env:LOCALAPPDATA "PerfectOfflineTranslator"
$VenvDir = Join-Path $DataDir "venv"
New-Item -ItemType Directory -Force -Path $DataDir | Out-Null

# Ensure Python 3
if (-not (Get-Command python -ErrorAction SilentlyContinue)) {
    Write-Host "Installing Python 3.12 via winget..." -ForegroundColor Yellow
    winget install --id Python.Python.3.12 -e --source winget --accept-package-agreements --accept-source-agreements
}

# Ensure Ollama
if (-not (Get-Command ollama -ErrorAction SilentlyContinue)) {
    Write-Host "Installing Ollama via winget..." -ForegroundColor Yellow
    winget install --id Ollama.Ollama -e --source winget --accept-package-agreements --accept-source-agreements
}

# Setup virtual environment
if (-not (Test-Path (Join-Path $VenvDir "Scripts\python.exe"))) {
    Write-Host "Creating isolated Python environment..." -ForegroundColor Cyan
    python -m venv $VenvDir
}

& (Join-Path $VenvDir "Scripts\pip.exe") install --quiet --upgrade pip
& (Join-Path $VenvDir "Scripts\pip.exe") install --quiet -r (Join-Path $ProjectDir "requirements.txt")

# Create Desktop shortcut
$DesktopPath = [Environment]::GetFolderPath("Desktop")
$ShortcutPath = Join-Path $DesktopPath "Perfect Offline Translator.lnk"
$WshShell = New-Object -ComObject WScript.Shell
$Shortcut = $WshShell.CreateShortcut($ShortcutPath)
$Shortcut.TargetPath = Join-Path $PSScriptRoot "PerfectOfflineTranslator.bat"
$Shortcut.WorkingDirectory = $ProjectDir
$Shortcut.Description = "Perfect Offline Translator - 100% Offline Context-Aware AI Translator"
$Shortcut.Save()

# Pull default model if Ollama is ready
if (Get-Command ollama -ErrorAction SilentlyContinue) {
    Write-Host "Pulling recommended offline model translategemma:12b (one-time download)..." -ForegroundColor Cyan
    try {
        ollama pull translategemma:12b
    } catch {
        Write-Host "You can pull translategemma:4b or translategemma:12b later inside the Models tab." -ForegroundColor Yellow
    }
}

Write-Host ""
Write-Host "Done! Launch 'Perfect Offline Translator' from your Desktop shortcut." -ForegroundColor Green
Write-Host "Website: https://offlinetranslator.app" -ForegroundColor Gray
