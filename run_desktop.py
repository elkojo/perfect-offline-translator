"""PyInstaller-safe top-level entrypoint for Perfect Offline Translator desktop binaries."""

from offlinetranslator.desktop_launcher import main

if __name__ == "__main__":
    raise SystemExit(main())
