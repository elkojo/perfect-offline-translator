Perfect Offline Translator — Windows Portable Edition
=====================================================
Website: https://offlinetranslator.app
Source:  https://github.com/wilderko/perfect-offline-translator

ZERO INSTALLATION • ZERO PYTHON • ZERO ADMIN RIGHTS • USB-READY

Quick Start (English):
1. Unzip this folder anywhere (Desktop, Documents, or a USB drive).
2. Double-click `PerfectOfflineTranslator.exe`.
   - Everything (history, glossary, settings, offline voices) is stored
     directly inside `.\data\` in this folder — nothing is written to
     %LOCALAPPDATA% or the Windows Registry.
   - To uninstall, simply delete this folder.
3. Offline AI Engine (Ollama):
   - If Ollama is already installed on your PC, the app connects to it
     automatically on 127.0.0.1:11434 and pulls `translategemma:4b` once (fast on CPU; `translategemma:12b` is available anytime in the Models tab).
   - If you do NOT have Ollama installed and want a 100% portable zero-admin
     AI engine too, double-click `Setup-Portable-Ollama.bat` once. It unzips
     official portable Ollama into `.\ollama\` and keeps all AI models in
     `.\models\` right inside this folder!
4. Highlight-to-Translate everywhere:
   - Press Ctrl+C twice (`Ctrl+C+C`) in any Windows app for instant offline
     translation popup.
   - Load `browser-extension\` in Chrome / Edge / Brave / Firefox for the
     floating translate pill on webpages.

Rýchly štart (Slovenčina):
1. Rozbaľ tento priečinok kamkoľvek (Plocha, Dokumenty alebo USB kľúč).
2. Dvojklikni na `PerfectOfflineTranslator.exe` — žiadna inštalácia,
   žiadny Python, žiadne admin práva.
   - Všetky dáta (história, glosár, nastavenia, hlasy) sa ukladajú priamo do
     `.\data\` v tomto priečinku. Na odstránenie stačí priečinok zmazať.
3. Offline AI engine (Ollama):
   - Ak už máš Ollamu na PC, appka ju použije automaticky.
   - Ak Ollamu nemáš a nechceš nič inštalovať, spusti raz
     `Setup-Portable-Ollama.bat` — stiahne a rozbalí prenosnú Ollamu priamo do
     `.\ollama\` a modely uloží do `.\models\` v tomto istom priečinku.
