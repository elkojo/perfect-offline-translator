@echo off
setlocal
cd /d "%~dp0"

echo.
echo ============================================================================
echo   Perfect Offline Translator — Portable Ollama Setup (Zero Admin / Zero Install)
echo ============================================================================
echo.
echo This downloads the official portable Ollama Windows ZIP into ".\ollama\"
echo and stores downloaded AI translation models inside ".\models\".
echo Nothing is installed into Windows or the Registry.
echo.

set "OLLAMA_DIR=%~dp0ollama"
set "MODELS_DIR=%~dp0models"
set "ZIP_FILE=%~dp0ollama-windows-amd64.zip"
set "ZIP_URL=https://github.com/ollama/ollama/releases/latest/download/ollama-windows-amd64.zip"

if exist "%OLLAMA_DIR%\ollama.exe" (
    echo [OK] Portable Ollama is already present at: "%OLLAMA_DIR%\ollama.exe"
    echo Launching PerfectOfflineTranslator.exe...
    start "" "%~dp0PerfectOfflineTranslator.exe"
    exit /b 0
)

if not exist "%OLLAMA_DIR%" mkdir "%OLLAMA_DIR%"
if not exist "%MODELS_DIR%" mkdir "%MODELS_DIR%"

echo [1/3] Downloading official portable Ollama (ollama-windows-amd64.zip)...
curl.exe -fL --progress-bar "%ZIP_URL%" -o "%ZIP_FILE%"
if errorlevel 1 (
    echo.
    echo [ERROR] Download failed. Check your internet connection or download manually from:
    echo   https://github.com/ollama/ollama/releases/latest
    echo and extract into "%OLLAMA_DIR%" so ollama.exe is inside it.
    pause
    exit /b 1
)

echo.
echo [2/3] Extracting into "%OLLAMA_DIR%"...
tar.exe -xf "%ZIP_FILE%" -C "%OLLAMA_DIR%"
if errorlevel 1 (
    echo [ERROR] Extraction failed. You can manually unzip "%ZIP_FILE%" into "%OLLAMA_DIR%".
    pause
    exit /b 1
)

del /q "%ZIP_FILE%" >nul 2>nul

if not exist "%OLLAMA_DIR%\ollama.exe" (
    echo [ERROR] ollama.exe was not found after extraction.
    pause
    exit /b 1
)

echo.
echo [3/3] Portable Ollama ready!
echo   Engine: %OLLAMA_DIR%\ollama.exe
echo   Models: %MODELS_DIR%
echo.
echo You can now run PerfectOfflineTranslator.exe (even from a USB stick).
echo Starting Perfect Offline Translator...
start "" "%~dp0PerfectOfflineTranslator.exe"
exit /b 0
