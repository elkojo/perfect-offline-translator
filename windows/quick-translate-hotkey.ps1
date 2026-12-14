# Windows System-Wide Ctrl+C+C Quick Translate Watcher for Perfect Offline Translator
# Highlight text in ANY Windows app and press Ctrl+C twice quickly -> floating 100% offline translation popup!
$ErrorActionPreference = "Stop"
$ScriptDir = Split-Path -Parent $MyInvocation.MyCommand.Path
$RootDir = Split-Path -Parent $ScriptDir
Set-Location $RootDir
python -m offlinetranslator.hotkey_watcher
