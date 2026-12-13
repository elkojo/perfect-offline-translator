"""Cross-platform Desktop Launcher (Linux, macOS, Windows) for Perfect Offline Translator."""

from __future__ import annotations

import os
import platform
import shutil
import socket
import subprocess
import sys
import threading
import time
import webbrowser

from lingualocal import __app_name__, __version__
from lingualocal.config import DEFAULT_SERVER_HOST, DEFAULT_SERVER_PORT
from lingualocal.ollama_client import OllamaClient
from lingualocal.server import create_app


def _find_free_port(preferred: int = DEFAULT_SERVER_PORT) -> int:
    with socket.socket(socket.AF_INET, socket.SOCK_STREAM) as s:
        if s.connect_ex(("127.0.0.1", preferred)) != 0:
            return preferred
    with socket.socket(socket.AF_INET, socket.SOCK_STREAM) as s:
        s.bind(("127.0.0.1", 0))
        return int(s.getsockname()[1])


def _ensure_ollama_running() -> None:
    client = OllamaClient()
    if client.health().get("online"):
        return
    ollama_bin = shutil.which("ollama")
    if not ollama_bin:
        return
    try:
        kwargs: dict = {
            "stdout": subprocess.DEVNULL,
            "stderr": subprocess.DEVNULL,
            "stdin": subprocess.DEVNULL,
        }
        if platform.system() == "Windows":
            kwargs["creationflags"] = getattr(subprocess, "CREATE_NO_WINDOW", 0)
        else:
            kwargs["start_new_session"] = True
        subprocess.Popen([ollama_bin, "serve"], **kwargs)
        for _ in range(15):
            time.sleep(0.3)
            if client.health().get("online"):
                return
    except OSError:
        pass


def _open_app_window(url: str) -> None:
    """Open in chromeless desktop app mode when Chrome/Edge/Brave is available, else default browser."""
    sys_name = platform.system()
    candidates: list[str] = []
    if sys_name == "Windows":
        program_files = [
            os.environ.get("PROGRAMFILES", r"C:\Program Files"),
            os.environ.get("PROGRAMFILES(X86)", r"C:\Program Files (x86)"),
            os.environ.get("LOCALAPPDATA", ""),
        ]
        rel_paths = [
            r"Microsoft\Edge\Application\msedge.exe",
            r"Google\Chrome\Application\chrome.exe",
            r"BraveSoftware\Brave-Browser\Application\brave.exe",
        ]
        for base in program_files:
            if not base:
                continue
            for rel in rel_paths:
                p = os.path.join(base, rel)
                if os.path.isfile(p):
                    candidates.append(p)
    elif sys_name == "Darwin":
        for p in [
            "/Applications/Google Chrome.app/Contents/MacOS/Google Chrome",
            "/Applications/Brave Browser.app/Contents/MacOS/Brave Browser",
            "/Applications/Microsoft Edge.app/Contents/MacOS/Microsoft Edge",
        ]:
            if os.path.isfile(p):
                candidates.append(p)
    else:
        for name in ("chromium", "chromium-browser", "google-chrome", "brave-browser", "microsoft-edge"):
            found = shutil.which(name)
            if found:
                candidates.append(found)

    for browser in candidates:
        try:
            subprocess.Popen(
                [browser, f"--app={url}"],
                stdout=subprocess.DEVNULL,
                stderr=subprocess.DEVNULL,
            )
            return
        except OSError:
            continue
    webbrowser.open(url)


def main(argv: list[str] | None = None) -> int:
    args = sys.argv[1:] if argv is None else argv
    if "--smoke-test" in args:
        app = create_app()
        client = app.test_client()
        resp = client.get("/")
        assert resp.status_code == 200, f"Unexpected status {resp.status_code}"
        print(f"SMOKE_OK {__app_name__} v{__version__}")
        return 0

    _ensure_ollama_running()
    port = _find_free_port(DEFAULT_SERVER_PORT)
    url = f"http://{DEFAULT_SERVER_HOST}:{port}"
    app = create_app()

    print(f"\n  {__app_name__} v{__version__} — 100% Offline Context-Aware Translator")
    print(f"  Running locally on {url} (zero cloud traffic)")
    print("  Website: https://offlinetranslator.app")
    print("  Press Ctrl+C to quit.\n")

    threading.Timer(0.8, _open_app_window, args=(url,)).start()
    app.run(host=DEFAULT_SERVER_HOST, port=port, debug=False, threaded=True, use_reloader=False)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
