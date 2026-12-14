@echo off
setlocal
cd /d "%~dp0\.."

set "DATA_DIR=%LOCALAPPDATA%\PerfectOfflineTranslator"
set "VENV_DIR=%DATA_DIR%\venv"
set "OFFLINETRANSLATOR_DATA_DIR=%DATA_DIR%"

if not exist "%DATA_DIR%" mkdir "%DATA_DIR%"

where python >nul 2>nul
if errorlevel 1 (
    echo [ERROR] Python 3.10+ is required. Install it from https://www.python.org/downloads/windows/
    pause
    exit /b 1
)

if not exist "%VENV_DIR%\Scripts\python.exe" (
    echo Setting up local Python environment (one-time)...
    python -m venv "%VENV_DIR%"
    "%VENV_DIR%\Scripts\pip.exe" install --quiet --upgrade pip
    "%VENV_DIR%\Scripts\pip.exe" install --quiet -r requirements.txt
)

"%VENV_DIR%\Scripts\python.exe" -m offlinetranslator.desktop_launcher
