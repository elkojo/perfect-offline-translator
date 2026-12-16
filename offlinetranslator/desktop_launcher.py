"""Cross-platform Desktop Launcher (Linux, macOS, Windows) for Perfect Offline Translator."""

from __future__ import annotations

import json
import locale
import os
import platform
import shutil
import signal
import socket
import subprocess
import sys
import threading
import time
import urllib.request
import webbrowser
from pathlib import Path
from typing import Callable

from werkzeug.serving import make_server

from offlinetranslator import __app_name__, __version__
from offlinetranslator.config import (
    DATA_DIR,
    DEFAULT_SERVER_HOST,
    DEFAULT_SERVER_PORT,
    IS_PORTABLE,
    PORTABLE_ROOT,
)
from offlinetranslator.hotkey_watcher import DoubleCopyWatcherController
from offlinetranslator.ollama_client import OllamaClient, OllamaConnectionError
from offlinetranslator.server import create_app
from offlinetranslator.stt import OfflineSttManager, recommended_stt_model_id
from offlinetranslator.tts import OfflineTtsManager, first_run_voice_ids


class DesktopLifecycle:
    """Tracks connected desktop Web UI tabs and cleanly stops the server once the window closes."""

    def __init__(
        self,
        on_shutdown: Callable[[], None],
        *,
        bye_grace_seconds: float = 2.5,
        heartbeat_timeout_seconds: float = 12.0,
    ) -> None:
        self._on_shutdown = on_shutdown
        self._bye_grace = bye_grace_seconds
        self._heartbeat_timeout = heartbeat_timeout_seconds
        self._lock = threading.Lock()
        self._clients: dict[str, float] = {}
        self._ever_connected = False
        self._shutdown_triggered = False
        self._grace_timer: threading.Timer | None = None
        self._stop_watchdog = threading.Event()
        self._watchdog_thread = threading.Thread(target=self._watchdog_loop, daemon=True)

    def start(self) -> None:
        self._watchdog_thread.start()

    def stop(self) -> None:
        self._stop_watchdog.set()
        with self._lock:
            if self._grace_timer is not None:
                self._grace_timer.cancel()
                self._grace_timer = None

    def ping(self, client_id: str) -> None:
        now = time.monotonic()
        with self._lock:
            self._ever_connected = True
            self._clients[client_id] = now
            if self._grace_timer is not None:
                self._grace_timer.cancel()
                self._grace_timer = None

    def bye(self, client_id: str) -> None:
        with self._lock:
            self._clients.pop(client_id, None)
            if self._ever_connected and not self._clients and not self._shutdown_triggered:
                if self._grace_timer is not None:
                    self._grace_timer.cancel()
                self._grace_timer = threading.Timer(self._bye_grace, self._check_and_shutdown)
                self._grace_timer.daemon = True
                self._grace_timer.start()

    def _check_and_shutdown(self) -> None:
        should_stop = False
        with self._lock:
            if self._ever_connected and not self._clients and not self._shutdown_triggered:
                self._shutdown_triggered = True
                should_stop = True
        if should_stop:
            self._stop_watchdog.set()
            self._on_shutdown()

    def _watchdog_loop(self) -> None:
        while not self._stop_watchdog.wait(2.0):
            now = time.monotonic()
            should_stop = False
            with self._lock:
                if not self._ever_connected or self._shutdown_triggered:
                    continue
                stale = [cid for cid, ts in self._clients.items() if (now - ts) > self._heartbeat_timeout]
                for cid in stale:
                    self._clients.pop(cid, None)
                if not self._clients and self._grace_timer is None:
                    self._shutdown_triggered = True
                    should_stop = True
            if should_stop:
                self._stop_watchdog.set()
                self._on_shutdown()
                return


SHARED_PORT_POOL: tuple[int, ...] = (8765, 8766, 8767, 8768, 8769, 18765, 18766)


def _port_candidates(preferred: int = DEFAULT_SERVER_PORT) -> list[int]:
    ordered: list[int] = [preferred]
    for p in SHARED_PORT_POOL:
        if p not in ordered:
            ordered.append(p)
    return ordered


def _find_running_instance_url(preferred: int = DEFAULT_SERVER_PORT) -> str | None:
    """Return URL of an already-running Perfect Offline Translator instance in the shared port pool."""
    for candidate in _port_candidates(preferred):
        with socket.socket(socket.AF_INET, socket.SOCK_STREAM) as s:
            s.settimeout(0.15)
            if s.connect_ex((DEFAULT_SERVER_HOST, candidate)) != 0:
                continue
        url = f"http://{DEFAULT_SERVER_HOST}:{candidate}"
        try:
            with urllib.request.urlopen(f"{url}/api/bootstrap", timeout=0.45) as resp:
                if resp.status == 200:
                    payload = json.loads(resp.read().decode("utf-8", errors="ignore"))
                    if isinstance(payload, dict) and payload.get("app") == __app_name__:
                        return url
        except Exception:
            continue
    return None


def _find_free_port(preferred: int = DEFAULT_SERVER_PORT) -> int:
    """Pick the fixed primary port (8765) or the first free deterministic slot shared with browser extensions."""
    for candidate in _port_candidates(preferred):
        with socket.socket(socket.AF_INET, socket.SOCK_STREAM) as probe:
            probe.settimeout(0.15)
            if probe.connect_ex((DEFAULT_SERVER_HOST, candidate)) == 0:
                continue
        try:
            with socket.socket(socket.AF_INET, socket.SOCK_STREAM) as binder:
                binder.bind((DEFAULT_SERVER_HOST, candidate))
                return candidate
        except OSError:
            continue
    with socket.socket(socket.AF_INET, socket.SOCK_STREAM) as s:
        s.bind((DEFAULT_SERVER_HOST, 0))
        return int(s.getsockname()[1])


def _detect_env_language() -> str:
    """Detect user's desktop environment language code (e.g. 'sk', 'cs', 'de', 'es-MX', default 'en')."""
    raw = os.environ.get("LC_ALL") or os.environ.get("LC_MESSAGES") or os.environ.get("LANG") or ""
    if not raw:
        try:
            raw = (locale.getlocale()[0] or "")
        except Exception:
            raw = ""
    cleaned = raw.split(".")[0].split("@")[0].replace("_", "-").strip()
    if not cleaned or cleaned.lower() in {"c", "posix"}:
        return "en"
    parts = cleaned.split("-")
    base = parts[0].lower()
    region = parts[1].upper() if len(parts) > 1 else ""
    if base == "es" and region == "MX":
        return "es-MX"
    if base == "fr" and region == "CA":
        return "fr-CA"
    if base == "pt" and region == "BR":
        return "pt-BR"
    if base == "ar" and region == "EG":
        return "ar-EG"
    if base == "zh" and region in {"TW", "HK", "MO"}:
        return "zh-TW"
    return base or "en"


def _start_first_run_bootstrap(stop_event: threading.Event) -> None:
    """On first launch, auto-download optimal local LLM, TTS voices (env lang + English), and ASR model."""
    marker = DATA_DIR / ".first_run_bootstrap_done"
    if marker.is_file():
        return

    def _worker() -> None:
        env_lang = _detect_env_language()
        all_ok = True

        # 1) Ensure local Ollama has at least one usable translation model
        try:
            ollama = OllamaClient()
            if ollama.health().get("online"):
                usable = [m for m in ollama.list_models() if m.is_usable_offline_translator]
                if not usable and not stop_event.is_set():
                    print("  [First-run setup] Pulling default offline model: translategemma:4b ...")
                    for _ev in ollama.pull_model_stream("translategemma:4b"):
                        if stop_event.is_set():
                            return
                    print("  [First-run setup] Translation model ready.")
        except (OllamaConnectionError, Exception):
            all_ok = False

        # 2) If optional sherpa-onnx is installed, auto-download best TTS (env lang + EN) + best ASR
        try:
            tts_mgr = OfflineTtsManager()
            if tts_mgr.sherpa_available:
                installed_voices = tts_mgr.list_installed_ids()
                for vid in first_run_voice_ids(env_lang):
                    if stop_event.is_set():
                        return
                    if vid not in installed_voices:
                        print(f"  [First-run setup] Downloading offline neural voice: {vid} ...")
                        for _ev in tts_mgr.download_voice_stream(vid):
                            if stop_event.is_set():
                                return
                        print(f"  [First-run setup] Voice {vid} ready offline.")
        except Exception:
            all_ok = False

        try:
            stt_mgr = OfflineSttManager()
            if stt_mgr.sherpa_available and not stt_mgr.list_installed_ids() and not stop_event.is_set():
                rec_id = recommended_stt_model_id(env_lang)
                print(f"  [First-run setup] Downloading offline speech recognition: {rec_id} ...")
                for _ev in stt_mgr.download_model_stream(rec_id):
                    if stop_event.is_set():
                        return
                print(f"  [First-run setup] ASR {rec_id} ready offline.")
        except Exception:
            all_ok = False

        if all_ok and not stop_event.is_set():
            try:
                DATA_DIR.mkdir(parents=True, exist_ok=True)
                marker.write_text(f"lang={env_lang}\n", encoding="utf-8")
            except OSError:
                pass

    threading.Thread(target=_worker, daemon=True).start()


def _find_portable_ollama_binary(portable_root: Path | None = None) -> Path | None:
    root = PORTABLE_ROOT if portable_root is None else portable_root
    if root is None:
        return None
    for candidate in (
        root / "ollama" / "ollama.exe",
        root / "ollama.exe",
        root / "ollama" / "ollama",
        root / "ollama",
    ):
        if candidate.is_file():
            return candidate
    return None


def _find_system_ollama_binary() -> str | None:
    found = shutil.which("ollama")
    if found:
        return found
    sys_name = platform.system()
    if sys_name == "Windows":
        for base in (
            os.environ.get("LOCALAPPDATA", ""),
            os.environ.get("PROGRAMFILES", r"C:\Program Files"),
        ):
            if not base:
                continue
            cand = Path(base) / "Programs" / "Ollama" / "ollama.exe"
            if cand.is_file():
                return str(cand)
            cand2 = Path(base) / "Ollama" / "ollama.exe"
            if cand2.is_file():
                return str(cand2)
    elif sys_name == "Darwin":
        for cand in (
            Path("/opt/homebrew/bin/ollama"),
            Path("/usr/local/bin/ollama"),
            Path("/Applications/Ollama.app/Contents/Resources/ollama"),
            Path.home() / "Applications" / "Ollama.app" / "Contents" / "Resources" / "ollama",
        ):
            if cand.is_file() and os.access(cand, os.X_OK):
                return str(cand)
    return None


def _ensure_ollama_running(portable_root: Path | None = None) -> subprocess.Popen | None:
    """Ensure local Ollama is running; returns Popen handle only when launching portable Ollama."""
    client = OllamaClient()
    if client.health().get("online"):
        return None

    root = PORTABLE_ROOT if portable_root is None else portable_root
    portable_bin = _find_portable_ollama_binary(root)
    ollama_bin = str(portable_bin) if portable_bin is not None else _find_system_ollama_binary()
    if not ollama_bin:
        return None

    try:
        env = os.environ.copy()
        if portable_bin is not None and root is not None:
            models_dir = root / "models"
            models_dir.mkdir(parents=True, exist_ok=True)
            env.setdefault("OLLAMA_HOST", "127.0.0.1:11434")
            env.setdefault("OLLAMA_MODELS", str(models_dir))

        kwargs: dict = {
            "stdout": subprocess.DEVNULL,
            "stderr": subprocess.DEVNULL,
            "stdin": subprocess.DEVNULL,
            "env": env,
        }
        if platform.system() == "Windows":
            kwargs["creationflags"] = getattr(subprocess, "CREATE_NO_WINDOW", 0)
        else:
            kwargs["start_new_session"] = True
        proc = subprocess.Popen([ollama_bin, "serve"], **kwargs)
        for _ in range(15):
            time.sleep(0.3)
            if client.health().get("online"):
                return proc if portable_bin is not None else None
        return proc if portable_bin is not None else None
    except OSError:
        return None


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
            "/Applications/Chromium.app/Contents/MacOS/Chromium",
        ]:
            if os.path.isfile(p) and os.access(p, os.X_OK):
                candidates.append(p)
    else:
        for name in ("chromium", "chromium-browser", "google-chrome", "brave-browser", "microsoft-edge"):
            found = shutil.which(name)
            if found:
                candidates.append(found)

    for browser in candidates:
        try:
            popen_kwargs: dict = {
                "stdout": subprocess.DEVNULL,
                "stderr": subprocess.DEVNULL,
                "stdin": subprocess.DEVNULL,
            }
            if sys_name != "Windows":
                popen_kwargs["start_new_session"] = True
            proc = subprocess.Popen([browser, f"--app={url}"], **popen_kwargs)
            if sys_name == "Darwin":
                time.sleep(0.25)
                if proc.poll() not in (None, 0):
                    continue
            return
        except OSError:
            continue
    if sys_name == "Darwin":
        try:
            subprocess.Popen(
                ["/usr/bin/open", url],
                stdout=subprocess.DEVNULL,
                stderr=subprocess.DEVNULL,
                stdin=subprocess.DEVNULL,
                start_new_session=True,
            )
            return
        except OSError:
            pass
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

    auto_exit = "--no-auto-exit" not in args
    auto_bootstrap = "--no-auto-bootstrap" not in args
    allow_hotkey = "--no-hotkey" not in args
    force_enable_hotkey = "--enable-hotkey" in args
    allow_single_instance = "--new-instance" not in args

    if allow_single_instance:
        existing_url = _find_running_instance_url(DEFAULT_SERVER_PORT)
        if existing_url:
            print(f"\n  {__app_name__} v{__version__} is already running at {existing_url} — opening window.\n")
            _open_app_window(existing_url)
            return 0

    managed_ollama = _ensure_ollama_running()
    port = _find_free_port(DEFAULT_SERVER_PORT)
    url = f"http://{DEFAULT_SERVER_HOST}:{port}"
    server_url_file = DATA_DIR / "server.url"
    try:
        DATA_DIR.mkdir(parents=True, exist_ok=True)
        server_url_file.write_text(f"{url}\n", encoding="utf-8")
    except OSError:
        pass

    hotkey_pref_file = DATA_DIR / ".double_copy_hotkey"
    try:
        saved_hotkey_enabled = (
            hotkey_pref_file.is_file() and hotkey_pref_file.read_text(encoding="utf-8").strip() == "1"
        )
    except OSError:
        saved_hotkey_enabled = False
    initial_hotkey_enabled = allow_hotkey and (force_enable_hotkey or saved_hotkey_enabled)
    hotkey_controller = (
        DoubleCopyWatcherController(url, enabled=initial_hotkey_enabled) if allow_hotkey else None
    )

    server_ref: list = []
    stop_bootstrap = threading.Event()

    def _trigger_shutdown() -> None:
        stop_bootstrap.set()
        if hotkey_controller is not None:
            hotkey_controller.stop()
        srv = server_ref[0] if server_ref else None
        if srv is not None:
            threading.Thread(target=srv.shutdown, daemon=True).start()

    lifecycle = DesktopLifecycle(_trigger_shutdown) if auto_exit else None
    app = create_app(desktop_lifecycle=lifecycle, hotkey_controller=hotkey_controller)
    server = make_server(DEFAULT_SERVER_HOST, port, app, threaded=True)
    server_ref.append(server)

    def _handle_signal(_signum: int, _frame: object) -> None:
        _trigger_shutdown()

    try:
        signal.signal(signal.SIGINT, _handle_signal)
        signal.signal(signal.SIGTERM, _handle_signal)
    except ValueError:
        pass

    print(f"\n  {__app_name__} v{__version__} — 100% Offline Context-Aware Translator")
    print(f"  Running locally on {url} (zero cloud traffic)")
    if IS_PORTABLE:
        print(f"  Portable mode: data stored in {DATA_DIR}")
    print("  Website: https://offlinetranslator.app")
    if auto_exit:
        print("  Closes automatically when you close the app window (or press Ctrl+C).\n")
        lifecycle.start()
    else:
        print("  Press Ctrl+C to quit.\n")

    if auto_bootstrap:
        _start_first_run_bootstrap(stop_bootstrap)

    if hotkey_controller is not None and hotkey_controller.enabled:
        print("  Hotkey: Highlight text anywhere + press Ctrl+C twice (Ctrl+C+C) for instant offline popup.")
    elif hotkey_controller is not None:
        print("  Hotkey: Ctrl+C+C quick-translate popup is OFF by default (enable anytime in Settings).")

    threading.Timer(0.6, _open_app_window, args=(url,)).start()
    try:
        server.serve_forever()
    finally:
        stop_bootstrap.set()
        if hotkey_controller is not None:
            hotkey_controller.stop()
        if lifecycle is not None:
            lifecycle.stop()
        server.server_close()
        try:
            if server_url_file.is_file() and server_url_file.read_text(encoding="utf-8").strip() == url:
                server_url_file.unlink(missing_ok=True)
        except OSError:
            pass
        if managed_ollama is not None and managed_ollama.poll() is None:
            try:
                managed_ollama.terminate()
                managed_ollama.wait(timeout=3.0)
            except Exception:
                try:
                    managed_ollama.kill()
                except Exception:
                    pass
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
