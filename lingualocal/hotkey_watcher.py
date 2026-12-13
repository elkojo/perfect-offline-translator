"""Zero-keylogger cross-platform Ctrl+C+C / Cmd+C+C quick-translate watcher (Linux, macOS, Windows)."""

from __future__ import annotations

import os
import platform
import shutil
import subprocess
import sys
import threading
import time
import urllib.parse
import webbrowser
from typing import Callable

from .config import DEFAULT_SERVER_HOST, DEFAULT_SERVER_PORT


class DoubleCopyDetector:
    """Detects DeepL-style Ctrl+C+C / Cmd+C+C (two clipboard writes of identical text within window)."""

    def __init__(self, window_seconds: float = 0.75, cooldown_seconds: float = 1.2) -> None:
        self.window_seconds = window_seconds
        self.cooldown_seconds = cooldown_seconds
        self._last_text: str = ""
        self._last_ts: float = 0.0
        self._last_trigger_ts: float = 0.0

    def observe(self, text: str, now: float | None = None) -> str | None:
        """Feed a clipboard change event; returns text when a double-copy (Ctrl+C+C) is detected."""
        ts = time.monotonic() if now is None else now
        cleaned = (text or "").strip()
        if not cleaned or len(cleaned) > 6000:
            self._last_text = ""
            self._last_ts = 0.0
            return None

        if (
            cleaned == self._last_text
            and (ts - self._last_ts) <= self.window_seconds
            and (ts - self._last_trigger_ts) >= self.cooldown_seconds
        ):
            self._last_trigger_ts = ts
            self._last_text = ""
            self._last_ts = 0.0
            return cleaned

        self._last_text = cleaned
        self._last_ts = ts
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


def _read_clipboard_windows() -> tuple[int, str]:
    import ctypes

    user32 = ctypes.windll.user32  # type: ignore[attr-defined]
    kernel32 = ctypes.windll.kernel32  # type: ignore[attr-defined]
    seq = int(user32.GetClipboardSequenceNumber())
    CF_UNICODETEXT = 13
    text = ""
    if user32.OpenClipboard(0):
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
    return seq, text


def _read_clipboard_macos() -> tuple[int | None, str]:
    try:
        out = subprocess.check_output(["pbpaste"], timeout=1.0)
        return None, out.decode("utf-8", errors="replace")
    except Exception:
        return None, ""


def _read_clipboard_linux() -> str:
    if os.environ.get("WAYLAND_DISPLAY") and shutil.which("wl-paste"):
        try:
            return subprocess.check_output(["wl-paste", "--no-newline"], stderr=subprocess.DEVNULL, timeout=1.0).decode(
                "utf-8", errors="replace"
            )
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


def _watch_linux_wayland(detector: DoubleCopyDetector, on_trigger: Callable[[str], None], stop_event: threading.Event) -> bool:
    if not (os.environ.get("WAYLAND_DISPLAY") and shutil.which("wl-paste")):
        return False
    proc = subprocess.Popen(
        ["wl-paste", "--type", "text/plain", "--watch", "printf", "CLIP_EVENT\\n"],
        stdout=subprocess.PIPE,
        stderr=subprocess.DEVNULL,
        text=True,
    )
    try:
        assert proc.stdout is not None
        while not stop_event.is_set():
            line = proc.stdout.readline()
            if not line:
                break
            txt = _read_clipboard_linux()
            hit = detector.observe(txt)
            if hit:
                on_trigger(hit)
    finally:
        try:
            proc.terminate()
        except Exception:
            pass
    return True


def _watch_linux_x11_or_fallback(detector: DoubleCopyDetector, on_trigger: Callable[[str], None], stop_event: threading.Event) -> None:
    """Listen to X11 clipboard ownership changes via xclip/xsel or GTK/Tk fallback."""
    # Prefer pure event-driven GDK/GTK if available (works cleanly on X11 & Wayland)
    try:
        import gi  # type: ignore

        gi.require_version("Gdk", "4.0")
        from gi.repository import Gdk, GLib  # type: ignore

        display = Gdk.Display.get_default()
        if display is not None:
            cb = display.get_clipboard()
            loop = GLib.MainLoop()

            def _on_changed(_cb: object) -> None:
                def _got_text(_source: object, res: object) -> None:
                    try:
                        txt = cb.read_text_finish(res) or ""
                    except Exception:
                        txt = ""
                    hit = detector.observe(txt)
                    if hit:
                        on_trigger(hit)

                cb.read_text_async(None, _got_text)

            cb.connect("changed", _on_changed)

            def _check_stop() -> bool:
                if stop_event.is_set():
                    loop.quit()
                    return False
                return True

            GLib.timeout_add(300, _check_stop)
            loop.run()
            return
    except Exception:
        pass

    # Fallback: Wayland wl-paste --watch
    if _watch_linux_wayland(detector, on_trigger, stop_event):
        return

    # Minimal xclip polling fallback when neither GTK4 nor wl-paste is present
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
) -> threading.Thread:
    """Start background daemon thread watching for Ctrl+C+C / Cmd+C+C."""
    detector = DoubleCopyDetector()
    trigger_cb = on_trigger or (lambda txt: open_quick_popup(txt, base_url))

    def _run() -> None:
        sys_name = platform.system()
        if sys_name == "Windows":
            try:
                last_seq, _ = _read_clipboard_windows()
            except Exception:
                return
            while not stop_event.wait(0.08):
                try:
                    seq, txt = _read_clipboard_windows()
                except Exception:
                    continue
                if seq != last_seq:
                    last_seq = seq
                    hit = detector.observe(txt)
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
                        hit = detector.observe(txt)
                        if hit:
                            trigger_cb(hit)
                return
            except Exception:
                # Fallback via osascript clipboard monitoring
                last_txt = ""
                while not stop_event.wait(0.25):
                    _, txt = _read_clipboard_macos()
                    if txt != last_txt:
                        last_txt = txt
                        detector.observe(txt)
        else:
            _watch_linux_x11_or_fallback(detector, trigger_cb, stop_event)

    t = threading.Thread(target=_run, name="pot-ctrl-c-c-watcher", daemon=True)
    t.start()
    return t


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
