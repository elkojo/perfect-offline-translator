"""PyInstaller-safe top-level entrypoint for Perfect Offline Translator desktop binaries."""

from lingualocal.desktop_launcher import main

if __name__ == "__main__":
    raise SystemExit(main())
