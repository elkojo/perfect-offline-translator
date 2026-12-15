"""Zero-keylogger cross-platform Ctrl+C+C / Cmd+C+C quick-translate watcher (Linux, macOS, Windows)."""

from __future__ import annotations

import os
import platform
import select
import shutil
import subprocess
import threading
import time
import urllib.parse
import webbrowser
from typing import Callable

from .config import DEFAULT_SERVER_HOST, DEFAULT_SERVER_PORT


class DoubleCopyDetector:
    """Detects DeepL-style Ctrl+C+C / Cmd+C+C while filtering single-copy multi-event bursts.

    Many desktop apps (browsers, Electron, Office) and OS clipboard managers/XWayland bridges
    emit 2+ clipboard-change notifications within 5-150 ms for a *single* Ctrl+C press.
    Requiring a minimum human inter-press gap (`min_interval_seconds`) eliminates single-Ctrl+C
    false triggers while keeping deliberate double-copy snappy.
    """

    def __init__(
        self,
        window_seconds: float = 0.70,
        cooldown_seconds: float = 1.5,
        min_interval_seconds: float = 0.16,
    ) -> None:
        self.window_seconds = window_seconds
        self.cooldown_seconds = cooldown_seconds
        self.min_interval_seconds = min_interval_seconds
        self._lock = threading.Lock()
        self._last_text: str = ""
        self._first_ts: float = 0.0
        self._last_event_ts: float = 0.0
        self._last_trigger_ts: float = 0.0
        self._last_triggered_text: str = ""
        self._suppressed_text: str = ""
        self._suppressed_until: float = 0.0

    def suppress(self, text: str, duration: float = 2.5, now: float | None = None) -> None:
        """Temporarily ignore clipboard events matching `text` (e.g. copied inside our own UI)."""
        ts = time.monotonic() if now is None else now
        cleaned = (text or "").strip()
        if not cleaned:
            return
        with self._lock:
            self._suppressed_text = cleaned
            self._suppressed_until = ts + max(0.1, duration)
            if self._last_text == cleaned:
                self._last_text = ""
                self._first_ts = 0.0
                self._last_event_ts = 0.0

    def reset(self) -> None:
        with self._lock:
            self._last_text = ""
            self._first_ts = 0.0
            self._last_event_ts = 0.0

    def observe(self, text: str, now: float | None = None) -> str | None:
        """Feed a clipboard change event; returns text when a genuine double-copy is detected."""
        ts = time.monotonic() if now is None else now
        cleaned = (text or "").strip()
        with self._lock:
            if not cleaned or len(cleaned) > 6000:
                self._last_text = ""
                self._first_ts = 0.0
                self._last_event_ts = 0.0
                return None

            # Ignore self-copies initiated by Perfect Offline Translator's own Copy buttons.
            if cleaned == self._suppressed_text and ts <= self._suppressed_until:
                self._last_text = ""
                self._first_ts = 0.0
                self._last_event_ts = 0.0
                return None

            # Ignore trailing burst echoes immediately following a trigger for the same text.
            if (
                cleaned == self._last_triggered_text
                and (ts - self._last_trigger_ts) < self.cooldown_seconds
            ):
                self._last_event_ts = ts
                return None

            if cleaned == self._last_text:
                dt_since_last = ts - self._last_event_ts
                dt_since_first = ts - self._first_ts

                # Same-copy multi-format / XWayland / clipboard-history burst: absorb without triggering.
                if dt_since_last < self.min_interval_seconds:
                    self._last_event_ts = ts
                    return None

                # Genuine second press within double-copy window and outside cooldown.
                if (
                    dt_since_first <= self.window_seconds
                    and (ts - self._last_trigger_ts) >= self.cooldown_seconds
                ):
                    self._last_trigger_ts = ts
                    self._last_triggered_text = cleaned
                    self._last_text = ""
                    self._first_ts = 0.0
                    self._last_event_ts = ts
                    return cleaned

            # Start tracking a fresh copy burst.
            self._last_text = cleaned
            self._first_ts = ts
            self._last_event_ts = ts
            return None


def open_quick_popup(text: str, base_url: str) -> None:
    """Open compact floating Perfect Offline Translator popup window with incoming text."""
    encoded = urllib.parse.urlencode({"quick": "1", "text": text[:3500]})
    url = f"{base_url.rstrip('/')}/?{encoded}"
    sys_name = platform.system()
    candidates: list[str] = []
    if sys_name == "Windows":
        for base in (
            os.environ.get("PROGRAMFILES", r"C:\Program Files"),
            os.environ.get("PROGRAMFILES(X86)", r"C:\Program Files (x86)"),
            os.environ.get("LOCALAPPDATA", ""),
        ):
            if not base:
                continue
            for rel in (
                r"Microsoft\Edge\Application\msedge.exe",
                r"Google\Chrome\Application\chrome.exe",
                r"BraveSoftware\Brave-Browser\Application\brave.exe",
            ):
                p = os.path.join(base, rel)
                if os.path.isfile(p):
                    candidates.append(p)
    elif sys_name == "Darwin":
        for p in (
            "/Applications/Google Chrome.app/Contents/MacOS/Google Chrome",
            "/Applications/Brave Browser.app/Contents/MacOS/Brave Browser",
            "/Applications/Microsoft Edge.app/Contents/MacOS/Microsoft Edge",
        ):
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
                [browser, f"--app={url}", "--window-size=560,460"],
                stdout=subprocess.DEVNULL,
                stderr=subprocess.DEVNULL,
            )
            return
        except OSError:
            continue
    webbrowser.open(url)


def _get_clipboard_seq_windows() -> int:
    import ctypes

    user32 = ctypes.windll.user32  # type: ignore[attr-defined]
    return int(user32.GetClipboardSequenceNumber())


def _read_clipboard_windows() -> tuple[int, str, bool]:
    import ctypes

    user32 = ctypes.windll.user32  # type: ignore[attr-defined]
    kernel32 = ctypes.windll.kernel32  # type: ignore[attr-defined]
    seq = int(user32.GetClipboardSequenceNumber())
    CF_UNICODETEXT = 13

    for attempt in range(3):
        if user32.OpenClipboard(0):
            text = ""
            try:
                handle = user32.GetClipboardData(CF_UNICODETEXT)
                if handle:
                    ptr = kernel32.GlobalLock(handle)
                    if ptr:
                        try:
                            text = ctypes.wstring_at(ptr)
                        finally:
                            kernel32.GlobalUnlock(handle)
            finally:
                user32.CloseClipboard()
            return seq, text, True
        if attempt < 2:
            time.sleep(0.015)
    return seq, "", False


def _read_clipboard_macos() -> tuple[int | None, str]:
    try:
        out = subprocess.check_output(["pbpaste"], timeout=1.0)
        return None, out.decode("utf-8", errors="replace")
    except Exception:
        return None, ""


def _read_clipboard_linux() -> str:
    if os.environ.get("WAYLAND_DISPLAY") and shutil.which("wl-paste"):
        try:
            return subprocess.check_output(
                ["wl-paste", "--no-newline"], stderr=subprocess.DEVNULL, timeout=1.0
            ).decode("utf-8", errors="replace")
        except Exception:
            pass
    for cmd in (["xclip", "-o", "-selection", "clipboard"], ["xsel", "-ob"]):
        if shutil.which(cmd[0]):
            try:
                return subprocess.check_output(cmd, stderr=subprocess.DEVNULL, timeout=1.0).decode(
                    "utf-8", errors="replace"
                )
            except Exception:
                pass
    return ""


def _watch_linux_wayland(
    detector: DoubleCopyDetector,
    on_trigger: Callable[[str], None],
    stop_event: threading.Event,
) -> bool:
    if not (os.environ.get("WAYLAND_DISPLAY") and shutil.which("wl-paste")):
        return False
    proc = subprocess.Popen(
        ["wl-paste", "--type", "text/plain", "--watch", "printf", "CLIP_EVENT\\n"],
        stdout=subprocess.PIPE,
        stderr=subprocess.DEVNULL,
        text=True,
    )
    first_startup_event = True
    try:
        assert proc.stdout is not None
        while not stop_event.is_set():
            try:
                ready, _, _ = select.select([proc.stdout], [], [], 0.25)
            except (OSError, ValueError):
                break
            if not ready:
                if proc.poll() is not None:
                    break
                continue
            line = proc.stdout.readline()
            if not line:
                break
            # wl-paste --watch fires once immediately with existing clipboard contents on startup.
            if first_startup_event:
                first_startup_event = False
                continue
            txt = _read_clipboard_linux()
            hit = detector.observe(txt)
            if hit:
                on_trigger(hit)
    finally:
        try:
            proc.terminate()
            proc.wait(timeout=1.5)
        except Exception:
            try:
                proc.kill()
            except Exception:
                pass
    return True


def _watch_linux_x11_or_fallback(
    detector: DoubleCopyDetector,
    on_trigger: Callable[[str], None],
    stop_event: threading.Event,
) -> None:
    """Listen to Linux clipboard changes via GTK4, Wayland wl-paste, or xclip fallback."""
    try:
        import gi  # type: ignore

        gi.require_version("Gdk", "4.0")
        from gi.repository import Gdk, GLib  # type: ignore

        display = Gdk.Display.get_default()
        if display is not None:
            cb = display.get_clipboard()
            loop = GLib.MainLoop()

            def _on_changed(_cb: object) -> None:
                if stop_event.is_set():
                    return

                def _got_text(_source: object, res: object) -> None:
                    if stop_event.is_set():
                        return
                    try:
                        txt = cb.read_text_finish(res) or ""
                    except Exception:
                        txt = ""
                    hit = detector.observe(txt)
                    if hit:
                        on_trigger(hit)

                cb.read_text_async(None, _got_text)

            handler_id = cb.connect("changed", _on_changed)

            def _check_stop() -> bool:
                if stop_event.is_set():
                    loop.quit()
                    return False
                return True

            GLib.timeout_add(250, _check_stop)
            try:
                loop.run()
            finally:
                try:
                    cb.disconnect(handler_id)
                except Exception:
                    pass
            return
    except Exception:
        pass

    if _watch_linux_wayland(detector, on_trigger, stop_event):
        return

    # Minimal xclip/xsel polling fallback when neither GTK4 nor wl-paste is present.
    last_raw = _read_clipboard_linux()
    while not stop_event.wait(0.25):
        cur = _read_clipboard_linux()
        if cur != last_raw:
            last_raw = cur
            detector.observe(cur)


def start_double_copy_watcher(
    base_url: str,
    stop_event: threading.Event,
    on_trigger: Callable[[str], None] | None = None,
    detector: DoubleCopyDetector | None = None,
) -> threading.Thread:
    """Start background daemon thread watching for Ctrl+C+C / Cmd+C+C."""
    det = detector or DoubleCopyDetector()
    trigger_cb = on_trigger or (lambda txt: open_quick_popup(txt, base_url))

    def _run() -> None:
        sys_name = platform.system()
        if sys_name == "Windows":
            try:
                last_seq = _get_clipboard_seq_windows()
            except Exception:
                return
            while not stop_event.wait(0.08):
                try:
                    cur_seq = _get_clipboard_seq_windows()
                except Exception:
                    continue
                if cur_seq != last_seq:
                    seq, txt, ok = _read_clipboard_windows()
                    last_seq = seq
                    if not ok:
                        continue
                    hit = det.observe(txt)
                    if hit:
                        trigger_cb(hit)
        elif sys_name == "Darwin":
            try:
                from AppKit import NSPasteboard  # type: ignore

                pb = NSPasteboard.generalPasteboard()
                last_count = int(pb.changeCount())
                while not stop_event.wait(0.1):
                    cnt = int(pb.changeCount())
                    if cnt != last_count:
                        last_count = cnt
                        _, txt = _read_clipboard_macos()
                        hit = det.observe(txt)
                        if hit:
                            trigger_cb(hit)
                return
            except Exception:
                last_txt = ""
                while not stop_event.wait(0.25):
                    _, txt = _read_clipboard_macos()
                    if txt != last_txt:
                        last_txt = txt
                        det.observe(txt)
        else:
            _watch_linux_x11_or_fallback(det, trigger_cb, stop_event)

    t = threading.Thread(target=_run, name="pot-ctrl-c-c-watcher", daemon=True)
    t.start()
    return t


class DoubleCopyWatcherController:
    """Runtime-toggleable controller for the desktop Ctrl+C+C quick-translate watcher."""

    def __init__(
        self,
        base_url: str,
        *,
        enabled: bool = False,
        on_trigger: Callable[[str], None] | None = None,
        starter: Callable[..., threading.Thread] = start_double_copy_watcher,
    ) -> None:
        self._base_url = base_url
        self._on_trigger = on_trigger
        self._starter = starter
        self._lock = threading.Lock()
        self._detector = DoubleCopyDetector()
        self._stop_event: threading.Event | None = None
        self._thread: threading.Thread | None = None
        self._enabled = False
        if enabled:
            self.set_enabled(True)

    @property
    def enabled(self) -> bool:
        with self._lock:
            return self._enabled

    def suppress_text(self, text: str, duration: float = 2.5) -> None:
        self._detector.suppress(text, duration=duration)

    def set_enabled(self, enabled: bool) -> bool:
        want = bool(enabled)
        with self._lock:
            if want == self._enabled:
                return self._enabled
            if want:
                self._detector.reset()
                ev = threading.Event()
                self._stop_event = ev
                self._thread = self._starter(
                    self._base_url,
                    ev,
                    on_trigger=self._on_trigger,
                    detector=self._detector,
                )
                self._enabled = True
            else:
                if self._stop_event is not None:
                    self._stop_event.set()
                    self._stop_event = None
                self._thread = None
                self._detector.reset()
                self._enabled = False
            return self._enabled

    def stop(self) -> None:
        self.set_enabled(False)


def main() -> int:
    url = f"http://{DEFAULT_SERVER_HOST}:{DEFAULT_SERVER_PORT}"
    print("Perfect Offline Translator — Ctrl+C+C / Cmd+C+C Quick Translate Watcher")
    print(f"Highlight text anywhere and press Ctrl+C twice quickly -> pops up offline translation ({url})")
    print("Press Ctrl+C in terminal to stop.")
    stop_ev = threading.Event()
    t = start_double_copy_watcher(url, stop_ev)
    try:
        while t.is_alive():
            time.sleep(0.5)
    except KeyboardInterrupt:
        stop_ev.set()
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
