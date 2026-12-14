"""Native GTK 4 Linux Desktop Application for Perfect Offline Translator (100% Offline)."""

from __future__ import annotations

import locale
import os
import shutil
import subprocess
import tempfile
import threading
import webbrowser
from pathlib import Path
from typing import Any

import gi

gi.require_version("Gtk", "4.0")
gi.require_version("Gdk", "4.0")
from gi.repository import Gdk, Gio, GLib, Gtk  # noqa: E402

from . import __version__
from .config import LANGUAGES, PROJECT_INFO, RECOMMENDED_OFFLINE_MODELS, TONES, get_language
from .documents import SUPPORTED_EXTENSIONS, translate_document
from .engine import TranslationEngine, TranslationRequest
from .lang_detect import detect_language
from .ollama_client import OllamaClient, OllamaConnectionError
from .storage import LocalStorage
from .tts import OfflineTtsManager

_CSS = """
.ll-toolbar {
    padding: 8px 12px;
    border-bottom: 1px solid alpha(@theme_fg_color, 0.12);
}
.ll-context-bar {
    padding: 6px 12px;
    background: alpha(@theme_fg_color, 0.03);
    border-bottom: 1px solid alpha(@theme_fg_color, 0.10);
}
.ll-badge-ok {
    padding: 3px 10px;
    border-radius: 999px;
    background: alpha(#16a34a, 0.16);
    color: #15803d;
    font-weight: 700;
    font-size: 12px;
}
.ll-badge-err {
    padding: 3px 10px;
    border-radius: 999px;
    background: alpha(#dc2626, 0.16);
    color: #b91c1c;
    font-weight: 700;
    font-size: 12px;
}
.ll-detected {
    padding: 2px 8px;
    border-radius: 999px;
    background: alpha(@accent_bg_color, 0.16);
    color: @accent_bg_color;
    font-weight: 600;
    font-size: 12px;
}
.ll-editor {
    font-size: 15px;
    padding: 12px;
}
.ll-pane-footer {
    padding: 6px 10px;
    border-top: 1px solid alpha(@theme_fg_color, 0.10);
    background: alpha(@theme_fg_color, 0.025);
}
.ll-card {
    padding: 10px 12px;
    border-radius: 8px;
    border: 1px solid alpha(@theme_fg_color, 0.12);
    background: alpha(@theme_fg_color, 0.03);
}
.ll-muted {
    opacity: 0.72;
    font-size: 12px;
}
"""


def _detect_gtk_ui_lang() -> str:
    env = (os.environ.get("LC_ALL") or os.environ.get("LC_MESSAGES") or os.environ.get("LANG") or "").lower()
    if env.startswith("sk"):
        return "sk"
    try:
        loc = (locale.getlocale()[0] or "").lower()
        if loc.startswith("sk"):
            return "sk"
    except Exception:
        pass
    return "en"


class OfflineTranslatorWindow(Gtk.ApplicationWindow):
    def __init__(self, app: Gtk.Application) -> None:
        super().__init__(application=app, title="Perfect Offline Translator")
        self.set_default_size(1180, 760)
        self._ui_lang = _detect_gtk_ui_lang()

        self.ollama = OllamaClient()
        self.storage = LocalStorage()
        self.engine = TranslationEngine(ollama=self.ollama, storage=self.storage)
        self.tts = OfflineTtsManager()
        self._tts_proc: subprocess.Popen | None = None
        self._tts_playing = False

        self._usable_models: list[str] = []
        self._cancel_event = threading.Event()
        self._is_translating = False
        self._last_result: dict[str, Any] | None = None
        self._detected_code: str | None = None
        self._detect_timer_id: int | None = None

        self._lang_codes_src = ["auto"] + [l.code for l in LANGUAGES]
        self._lang_labels_src = [self._t("✦ Detect language", "✦ Rozpoznať jazyk")] + [
            self._lang_name(l) for l in LANGUAGES
        ]
        self._lang_codes_tgt = [l.code for l in LANGUAGES]
        self._lang_labels_tgt = [self._lang_name(l) for l in LANGUAGES]
        self._tone_ids = [t.id for t in TONES]
        self._tone_labels = [t.label_sk if self._ui_lang == "sk" else t.label_en for t in TONES]

        self._build_ui()
        self._install_shortcuts()
        self._refresh_ollama_async()

    def _t(self, en: str, sk: str) -> str:
        return sk if self._ui_lang == "sk" else en

    def _lang_name(self, lang) -> str:
        return lang.name_sk if self._ui_lang == "sk" else lang.name_en

    # ---- UI Construction ----

    def _build_ui(self) -> None:
        # HeaderBar
        header = Gtk.HeaderBar()
        self.set_titlebar(header)

        title_box = Gtk.Box(orientation=Gtk.Orientation.HORIZONTAL, spacing=10)
        title_lbl = Gtk.Label(label="Perfect Offline Translator")
        title_lbl.add_css_class("heading")
        title_box.append(title_lbl)

        self.status_badge = Gtk.Label(label=self._t("Checking Ollama...", "Kontrolujem Ollama..."))
        self.status_badge.add_css_class("ll-badge-ok")
        title_box.append(self.status_badge)
        header.set_title_widget(title_box)

        # Left header actions: Glossary, Document, History
        btn_glossary = Gtk.Button(label=self._t("Glossary", "Glosár"))
        btn_glossary.connect("clicked", lambda _: self._open_glossary_dialog())
        header.pack_start(btn_glossary)

        btn_doc = Gtk.Button(label=self._t("Document", "Dokument"))
        btn_doc.connect("clicked", lambda _: self._open_document_dialog())
        header.pack_start(btn_doc)

        btn_hist = Gtk.Button(label=self._t("History", "História"))
        btn_hist.connect("clicked", lambda _: self._open_history_dialog())
        header.pack_start(btn_hist)

        btn_donate = Gtk.Button(label=self._t("⚡ Donate", "⚡ Podporiť"))
        btn_donate.set_tooltip_text(
            self._t(
                "Support Perfect Offline Translator (BTC Lightning, Monero XMR, Zcash ZEC)",
                "Podporiť Perfect Offline Translator (BTC Lightning, Monero XMR, Zcash ZEC)",
            )
        )
        btn_donate.connect("clicked", lambda _: self._open_donate_dialog())
        header.pack_start(btn_donate)

        # Right header actions: Model picker + Pull model + Web link
        btn_web = Gtk.Button(label="offlinetranslator.app")
        btn_web.add_css_class("flat")
        btn_web.set_tooltip_text(PROJECT_INFO["website"])
        btn_web.connect("clicked", lambda _: webbrowser.open(PROJECT_INFO["website"]))
        header.pack_end(btn_web)

        self.model_dropdown = Gtk.DropDown.new_from_strings([self._t("Loading models...", "Načítavam modely...")])
        self.model_dropdown.set_tooltip_text(self._t("Local offline Ollama model", "Lokálny offline Ollama model"))
        header.pack_end(self.model_dropdown)

        btn_models = Gtk.Button(label=self._t("Models", "Modely"))
        btn_models.set_tooltip_text(
            self._t(
                "Manage or download offline models (e.g. translategemma:4b)",
                "Spravovať alebo stiahnuť rýchle offline modely (napr. translategemma:4b)",
            )
        )
        btn_models.connect("clicked", lambda _: self._open_models_dialog())
        header.pack_end(btn_models)

        # Root layout
        root = Gtk.Box(orientation=Gtk.Orientation.VERTICAL, spacing=0)
        self.set_child(root)

        # Language & Style Toolbar
        toolbar = Gtk.Box(orientation=Gtk.Orientation.HORIZONTAL, spacing=8)
        toolbar.add_css_class("ll-toolbar")
        root.append(toolbar)

        self.src_dropdown = Gtk.DropDown.new_from_strings(self._lang_labels_src)
        self.src_dropdown.set_selected(0)  # auto
        self.src_dropdown.connect("notify::selected", lambda *_: self._schedule_detect())
        toolbar.append(self.src_dropdown)

        self.detected_lbl = Gtk.Label(label="")
        self.detected_lbl.add_css_class("ll-detected")
        self.detected_lbl.set_visible(False)
        toolbar.append(self.detected_lbl)

        swap_btn = Gtk.Button(label="⇄")
        swap_btn.set_tooltip_text(self._t("Swap languages (Ctrl+Shift+S)", "Vymeniť jazyky (Ctrl+Shift+S)"))
        swap_btn.connect("clicked", lambda _: self._swap_languages())
        toolbar.append(swap_btn)

        self.tgt_dropdown = Gtk.DropDown.new_from_strings(self._lang_labels_tgt)
        # Default target: English (index 1)
        self.tgt_dropdown.set_selected(1 if len(self._lang_codes_tgt) > 1 else 0)
        toolbar.append(self.tgt_dropdown)

        spacer = Gtk.Box()
        spacer.set_hexpand(True)
        toolbar.append(spacer)

        tone_lbl = Gtk.Label(label=self._t("Tone:", "Tón:"))
        tone_lbl.add_css_class("ll-muted")
        toolbar.append(tone_lbl)

        self.tone_dropdown = Gtk.DropDown.new_from_strings(self._tone_labels)
        self.tone_dropdown.set_selected(0)
        toolbar.append(self.tone_dropdown)

        self.preserve_code_cb = Gtk.CheckButton(label=self._t("Protect code/URL", "Zachovať kód/URL"))
        self.preserve_code_cb.set_active(True)
        toolbar.append(self.preserve_code_cb)

        # Context Guidance Bar
        ctx_bar = Gtk.Box(orientation=Gtk.Orientation.HORIZONTAL, spacing=6)
        ctx_bar.add_css_class("ll-context-bar")
        root.append(ctx_bar)

        ctx_lbl = Gtk.Label(label=self._t("Context:", "Kontext:"))
        ctx_lbl.add_css_class("ll-muted")
        ctx_bar.append(ctx_lbl)

        self.context_entry = Gtk.Entry()
        self.context_entry.set_hexpand(True)
        self.context_entry.set_placeholder_text(
            self._t(
                "Optional context (e.g., client email, casual dialogue, legal contract, IT docs)...",
                "Voliteľný kontext (napr. e-mail klientovi, dialóg kamarátov, právna zmluva, IT dokumentácia)...",
            )
        )
        ctx_bar.append(self.context_entry)

        for preset in self.storage.list_presets()[:4]:
            chip = Gtk.Button(label=preset["name"])
            chip.add_css_class("flat")
            chip.connect("clicked", self._make_preset_handler(preset))
            ctx_bar.append(chip)

        # Dual Split Editor (Paned)
        paned = Gtk.Paned(orientation=Gtk.Orientation.HORIZONTAL)
        paned.set_vexpand(True)
        paned.set_wide_handle(True)
        paned.set_position(580)
        root.append(paned)

        # Left Pane (Source)
        left_box = Gtk.Box(orientation=Gtk.Orientation.VERTICAL, spacing=0)
        paned.set_start_child(left_box)

        src_scroll = Gtk.ScrolledWindow()
        src_scroll.set_vexpand(True)
        self.source_view = Gtk.TextView()
        self.source_view.set_wrap_mode(Gtk.WrapMode.WORD_CHAR)
        self.source_view.add_css_class("ll-editor")
        self.source_buffer = self.source_view.get_buffer()
        self.source_buffer.connect("changed", self._on_source_changed)
        src_scroll.set_child(self.source_view)
        left_box.append(src_scroll)

        left_footer = Gtk.Box(orientation=Gtk.Orientation.HORIZONTAL, spacing=6)
        left_footer.add_css_class("ll-pane-footer")
        left_box.append(left_footer)

        self.count_lbl = Gtk.Label(label=self._t("0 chars • 0 words", "0 znakov • 0 slov"))
        self.count_lbl.add_css_class("ll-muted")
        self.count_lbl.set_hexpand(True)
        self.count_lbl.set_xalign(0.0)
        left_footer.append(self.count_lbl)

        clear_btn = Gtk.Button(label=self._t("Clear", "Vymazať"))
        clear_btn.add_css_class("flat")
        clear_btn.connect("clicked", lambda _: self._clear_all())
        left_footer.append(clear_btn)

        self.stop_btn = Gtk.Button(label=self._t("Stop", "Zastaviť"))
        self.stop_btn.add_css_class("destructive-action")
        self.stop_btn.set_visible(False)
        self.stop_btn.connect("clicked", lambda _: self._cancel_translation())
        left_footer.append(self.stop_btn)

        self.translate_btn = Gtk.Button(label=self._t("Translate (Ctrl+Enter)", "Preložiť (Ctrl+Enter)"))
        self.translate_btn.add_css_class("suggested-action")
        self.translate_btn.connect("clicked", lambda _: self._start_translation())
        left_footer.append(self.translate_btn)

        # Right Pane (Target)
        right_box = Gtk.Box(orientation=Gtk.Orientation.VERTICAL, spacing=0)
        paned.set_end_child(right_box)

        tgt_scroll = Gtk.ScrolledWindow()
        tgt_scroll.set_vexpand(True)
        self.target_view = Gtk.TextView()
        self.target_view.set_editable(False)
        self.target_view.set_cursor_visible(False)
        self.target_view.set_wrap_mode(Gtk.WrapMode.WORD_CHAR)
        self.target_view.add_css_class("ll-editor")
        self.target_buffer = self.target_view.get_buffer()
        tgt_scroll.set_child(self.target_view)
        right_box.append(tgt_scroll)

        right_footer = Gtk.Box(orientation=Gtk.Orientation.HORIZONTAL, spacing=6)
        right_footer.add_css_class("ll-pane-footer")
        right_box.append(right_footer)

        self.telemetry_lbl = Gtk.Label(label=self._t("Ready (100% local)", "Pripravený (100% lokálne)"))
        self.telemetry_lbl.add_css_class("ll-muted")
        self.telemetry_lbl.set_hexpand(True)
        self.telemetry_lbl.set_xalign(0.0)
        right_footer.append(self.telemetry_lbl)

        self.alt_btn = Gtk.Button(label=self._t("Alternatives & nuances", "Alternatívy a nuansy"))
        self.alt_btn.add_css_class("flat")
        self.alt_btn.set_visible(False)
        self.alt_btn.connect("clicked", lambda _: self._load_alternatives())
        right_footer.append(self.alt_btn)

        self.speak_btn = Gtk.Button(label=self._t("🔊 Listen", "🔊 Prečítať"))
        self.speak_btn.connect("clicked", lambda _: self._toggle_speak_translation())
        right_footer.append(self.speak_btn)

        copy_btn = Gtk.Button(label=self._t("Copy", "Kopírovať"))
        copy_btn.connect("clicked", lambda _: self._copy_translation())
        right_footer.append(copy_btn)

        # Bottom Alternatives Drawer (collapsible)
        self.alt_revealer = Gtk.Revealer()
        self.alt_revealer.set_reveal_child(False)
        root.append(self.alt_revealer)

        alt_outer = Gtk.Box(orientation=Gtk.Orientation.VERTICAL, spacing=6)
        alt_outer.set_margin_start(12)
        alt_outer.set_margin_end(12)
        alt_outer.set_margin_top(8)
        alt_outer.set_margin_bottom(10)
        self.alt_revealer.set_child(alt_outer)

        alt_hdr = Gtk.Box(orientation=Gtk.Orientation.HORIZONTAL, spacing=8)
        alt_title = Gtk.Label(
            label=self._t("Alternative phrasing & contextual nuances", "Alternatívne formulácie a kontextové nuansy")
        )
        alt_title.add_css_class("heading")
        alt_title.set_hexpand(True)
        alt_title.set_xalign(0.0)
        alt_hdr.append(alt_title)
        alt_close = Gtk.Button(label="✕")
        alt_close.add_css_class("flat")
        alt_close.connect("clicked", lambda _: self.alt_revealer.set_reveal_child(False))
        alt_hdr.append(alt_close)
        alt_outer.append(alt_hdr)

        self.alt_box = Gtk.Box(orientation=Gtk.Orientation.VERTICAL, spacing=6)
        alt_outer.append(self.alt_box)

    def _install_shortcuts(self) -> None:
        ctrl = Gtk.EventControllerKey()
        ctrl.connect("key-pressed", self._on_key_pressed)
        self.add_controller(ctrl)

    def _on_key_pressed(self, _ctrl, keyval: int, _keycode: int, state: Gdk.ModifierType) -> bool:
        has_ctrl = bool(state & Gdk.ModifierType.CONTROL_MASK)
        has_shift = bool(state & Gdk.ModifierType.SHIFT_MASK)
        if has_ctrl and keyval in (Gdk.KEY_Return, Gdk.KEY_KP_Enter):
            self._start_translation()
            return True
        if has_ctrl and has_shift and keyval in (Gdk.KEY_S, Gdk.KEY_s):
            self._swap_languages()
            return True
        if has_ctrl and has_shift and keyval in (Gdk.KEY_C, Gdk.KEY_c):
            self._copy_translation()
            return True
        return False

    # ---- Helpers ----

    def _get_source_text(self) -> str:
        start, end = self.source_buffer.get_bounds()
        return self.source_buffer.get_text(start, end, False)

    def _get_target_text(self) -> str:
        start, end = self.target_buffer.get_bounds()
        return self.target_buffer.get_text(start, end, False)

    def _selected_model(self) -> str | None:
        idx = self.model_dropdown.get_selected()
        if 0 <= idx < len(self._usable_models):
            return self._usable_models[idx]
        return None

    def _make_preset_handler(self, preset: dict[str, Any]):
        def _handler(_btn):
            self.context_entry.set_text(preset["context_note"])
            if preset["tone"] in self._tone_ids:
                self.tone_dropdown.set_selected(self._tone_ids.index(preset["tone"]))
        return _handler

    def _refresh_ollama_async(self) -> None:
        def _worker():
            health = self.ollama.health()
            usable: list[str] = []
            default_model = ""
            if health.get("online"):
                try:
                    models = self.ollama.list_models()
                    usable = [m.name for m in models if m.is_usable_offline_translator]
                    default_model = self.ollama.pick_default_model() if usable else ""
                except OllamaConnectionError:
                    pass
            GLib.idle_add(self._apply_ollama_status, health, usable, default_model)

        threading.Thread(target=_worker, daemon=True).start()

    def _apply_ollama_status(self, health: dict[str, Any], usable: list[str], default_model: str) -> bool:
        self._usable_models = usable
        if health.get("online"):
            self.status_badge.set_label(f"100% Offline • Ollama {health.get('version', '')}")
            self.status_badge.remove_css_class("ll-badge-err")
            self.status_badge.add_css_class("ll-badge-ok")
        else:
            self.status_badge.set_label(self._t("Ollama offline (run: ollama serve)", "Ollama nebeží (spusti: ollama serve)"))
            self.status_badge.remove_css_class("ll-badge-ok")
            self.status_badge.add_css_class("ll-badge-err")

        if usable:
            self.model_dropdown.set_model(Gtk.StringList.new(usable))
            if default_model in usable:
                self.model_dropdown.set_selected(usable.index(default_model))
        else:
            self.model_dropdown.set_model(
                Gtk.StringList.new([self._t("(No local model)", "(Žiadny lokálny model)")])
            )
        return False

    # ---- Language Detection & Editing ----

    def _on_source_changed(self, _buf) -> None:
        txt = self._get_source_text()
        words = len(txt.split()) if txt.strip() else 0
        self.count_lbl.set_label(
            f"{len(txt)} {self._t('chars', 'znakov')} • {words} {self._t('words', 'slov')}"
        )
        self._schedule_detect()

    def _schedule_detect(self) -> None:
        if self._detect_timer_id is not None:
            GLib.source_remove(self._detect_timer_id)
            self._detect_timer_id = None
        self._detect_timer_id = GLib.timeout_add(220, self._run_detect_once)

    def _run_detect_once(self) -> bool:
        self._detect_timer_id = None
        src_code = self._lang_codes_src[self.src_dropdown.get_selected()]
        txt = self._get_source_text().strip()
        if src_code != "auto" or not txt:
            self.detected_lbl.set_visible(False)
            self._detected_code = None
            return False
        res = detect_language(txt)
        if res.confidence >= 0.35:
            lang = get_language(res.code)
            self._detected_code = lang.code
            self.detected_lbl.set_label(f"{self._lang_name(lang)} ({int(res.confidence * 100)}%)")
            self.detected_lbl.set_visible(True)
            # Smart target switch if detected == target
            tgt_code = self._lang_codes_tgt[self.tgt_dropdown.get_selected()]
            if tgt_code == lang.code:
                fallback_tgt = "sk" if self._ui_lang == "sk" else "de"
                new_tgt = "en" if lang.code != "en" else fallback_tgt
                if new_tgt in self._lang_codes_tgt:
                    self.tgt_dropdown.set_selected(self._lang_codes_tgt.index(new_tgt))
        else:
            self.detected_lbl.set_visible(False)
        return False

    def _swap_languages(self) -> None:
        src_idx = self.src_dropdown.get_selected()
        tgt_idx = self.tgt_dropdown.get_selected()
        eff_src = self._detected_code or "sk" if self._lang_codes_src[src_idx] == "auto" else self._lang_codes_src[src_idx]
        old_tgt = self._lang_codes_tgt[tgt_idx]

        if old_tgt in self._lang_codes_src:
            self.src_dropdown.set_selected(self._lang_codes_src.index(old_tgt))
        if eff_src in self._lang_codes_tgt:
            self.tgt_dropdown.set_selected(self._lang_codes_tgt.index(eff_src))

        cur_src = self._get_source_text().strip()
        last_src = (self._last_result or {}).get("source_text", "").strip()
        cur_out = self._get_target_text().strip()
        if cur_out and last_src and cur_src == last_src:
            self.source_buffer.set_text(cur_out)
            self.target_buffer.set_text("")
            self._last_result = None
        elif cur_out:
            self.target_buffer.set_text("")
            self._last_result = None

    def _clear_all(self) -> None:
        self.source_buffer.set_text("")
        self.target_buffer.set_text("")
        self.alt_revealer.set_reveal_child(False)
        self.alt_btn.set_visible(False)
        self._last_result = None

    def _copy_translation(self) -> None:
        txt = self._get_target_text()
        if not txt.strip():
            return
        clipboard = self.get_clipboard()
        clipboard.set(txt)
        self.telemetry_lbl.set_label(
            self._t("Translation copied to clipboard ✓", "Preklad skopírovaný do schránky ✓")
        )

    def _stop_tts(self) -> None:
        proc = self._tts_proc
        self._tts_proc = None
        self._tts_playing = False
        if proc is not None:
            try:
                proc.terminate()
            except Exception:
                pass
        self.speak_btn.set_label(self._t("🔊 Listen", "🔊 Prečítať"))

    def _toggle_speak_translation(self) -> None:
        if self._tts_playing:
            self._stop_tts()
            return
        txt = self._get_target_text().strip()
        if not txt:
            return
        lang = self._lang_codes_tgt[self.tgt_dropdown.get_selected()]
        self._tts_playing = True
        self.speak_btn.set_label(self._t("⏹ Stop", "⏹ Zastaviť"))
        self.telemetry_lbl.set_label(self._t("🔊 Synthesizing offline speech...", "🔊 Syntetizujem offline reč..."))

        def _worker():
            wav_path: str | None = None
            try:
                wav_bytes, engine_label = self.tts.synthesize_wav(txt, lang)
                if not self._tts_playing:
                    return
                fd, wav_path = tempfile.mkstemp(prefix="pot_tts_", suffix=".wav")
                os.write(fd, wav_bytes)
                os.close(fd)
                player = shutil.which("pw-play") or shutil.which("paplay") or shutil.which("aplay")
                if not player:
                    raise RuntimeError(
                        self._t(
                            "No system audio player found (pw-play/paplay/aplay).",
                            "Nenašiel sa systémový audio prehrávač (pw-play/paplay/aplay).",
                        )
                    )
                GLib.idle_add(
                    self.telemetry_lbl.set_label,
                    f"🔊 {self._t('Playing', 'Prehrávam')} ({engine_label})",
                )
                proc = subprocess.Popen([player, wav_path], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
                self._tts_proc = proc
                proc.wait()
            except Exception as exc:
                GLib.idle_add(self.telemetry_lbl.set_label, f"{self._t('TTS error', 'TTS chyba')}: {exc}")
            finally:
                if wav_path:
                    try:
                        os.unlink(wav_path)
                    except OSError:
                        pass
                GLib.idle_add(self._stop_tts)

        threading.Thread(target=_worker, daemon=True).start()

    # ---- Translation Streaming ----

    def _start_translation(self) -> None:
        if self._is_translating:
            return
        text = self._get_source_text()
        if not text.strip():
            return

        self._cancel_event.clear()
        self._is_translating = True
        self.translate_btn.set_sensitive(False)
        self.stop_btn.set_visible(True)
        self.alt_btn.set_visible(False)
        self.alt_revealer.set_reveal_child(False)
        self.target_buffer.set_text("")
        self.telemetry_lbl.set_label(self._t("Translating 100% locally...", "Prekladám 100% lokálne..."))

        req = TranslationRequest(
            text=text,
            source_lang=self._lang_codes_src[self.src_dropdown.get_selected()],
            target_lang=self._lang_codes_tgt[self.tgt_dropdown.get_selected()],
            model=self._selected_model(),
            tone=self._tone_ids[self.tone_dropdown.get_selected()],
            context_note=self.context_entry.get_text().strip(),
            preserve_code=self.preserve_code_cb.get_active(),
            use_saved_glossary=True,
            use_cache=True,
            save_history=True,
        )

        def _worker():
            acc: list[str] = []
            try:
                for ev in self.engine.translate_stream(req):
                    if self._cancel_event.is_set():
                        GLib.idle_add(
                            self._finish_translation,
                            None,
                            self._t("Stopped by user", "Zastavené používateľom"),
                        )
                        return
                    etype = ev.get("type")
                    if etype == "token":
                        acc.append(ev["text"])
                        GLib.idle_add(self._append_target_text, "".join(acc))
                    elif etype == "chunk_start" and ev.get("total", 1) > 1:
                        msg = (
                            f"Prekladám blok {ev['index']}/{ev['total']}..."
                            if self._ui_lang == "sk"
                            else f"Translating block {ev['index']}/{ev['total']}..."
                        )
                        GLib.idle_add(self.telemetry_lbl.set_label, msg)
                    elif etype == "done":
                        GLib.idle_add(self._finish_translation, ev["result"], "")
                        return
            except Exception as exc:
                GLib.idle_add(self._finish_translation, None, f"{self._t('Error', 'Chyba')}: {exc}")

        threading.Thread(target=_worker, daemon=True).start()

    def _cancel_translation(self) -> None:
        self._cancel_event.set()

    def _append_target_text(self, full_text: str) -> bool:
        self.target_buffer.set_text(full_text)
        return False

    def _finish_translation(self, result: dict[str, Any] | None, err: str) -> bool:
        self._is_translating = False
        self.translate_btn.set_sensitive(True)
        self.stop_btn.set_visible(False)
        if err:
            self.telemetry_lbl.set_label(err)
            return False
        if result:
            self._last_result = result
            self.target_buffer.set_text(result["translated_text"])
            sec = result["duration_ms"] / 1000.0
            if result.get("from_cache"):
                tm_lbl = self._t("Translation Memory", "Pamäť prekladov")
                info = f"⚡ {tm_lbl} ({result['duration_ms']} ms) • {result['model']}"
            else:
                info = f"{sec:.2f}s • {result.get('tokens_per_sec', 0)} tok/s • {result['model']}"
            gcount = len(result.get("applied_glossary") or {})
            if gcount:
                info += f" • {self._t('Glossary', 'Glosár')}: {gcount}"
            self.telemetry_lbl.set_label(info)
            if result["translated_text"].strip():
                self.alt_btn.set_visible(True)
        return False

    # ---- Alternatives & Nuances ----

    def _load_alternatives(self) -> None:
        if not self._last_result:
            return
        self._clear_box(self.alt_box)
        self.alt_box.append(
            Gtk.Label(
                label=self._t(
                    "Analyzing alternatives and contextual nuances locally...",
                    "Analyzujem alternatívy a kontextové nuansy lokálne...",
                ),
                xalign=0.0,
            )
        )
        self.alt_revealer.set_reveal_child(True)

        src_txt = self._get_source_text()
        res = dict(self._last_result)
        ctx_note = self.context_entry.get_text().strip()
        model = self._selected_model()

        def _worker():
            try:
                data = self.engine.analyze_alternatives(
                    source_text=src_txt,
                    primary_translation=res["translated_text"],
                    source_lang=res["source_lang"],
                    target_lang=res["target_lang"],
                    model=model,
                    context_note=ctx_note,
                    ui_lang=self._ui_lang,
                )
                GLib.idle_add(self._render_alternatives, data, "")
            except Exception as exc:
                GLib.idle_add(self._render_alternatives, None, str(exc))

        threading.Thread(target=_worker, daemon=True).start()

    def _render_alternatives(self, data: dict[str, Any] | None, err: str) -> bool:
        self._clear_box(self.alt_box)
        if err:
            self.alt_box.append(Gtk.Label(label=f"{self._t('Analysis error', 'Chyba analýzy')}: {err}", xalign=0.0))
            return False
        for item in (data or {}).get("alternatives", []):
            btn = Gtk.Button()
            btn.add_css_class("ll-card")
            box = Gtk.Box(orientation=Gtk.Orientation.VERTICAL, spacing=2)
            st = Gtk.Label(label=item.get("style", self._t("Alternative", "Alternatíva")), xalign=0.0)
            st.add_css_class("ll-muted")
            tr = Gtk.Label(label=item.get("translation", ""), xalign=0.0, wrap=True)
            box.append(st)
            box.append(tr)
            btn.set_child(box)
            text_val = item.get("translation", "")
            btn.connect("clicked", lambda _b, v=text_val: self.target_buffer.set_text(v))
            self.alt_box.append(btn)
        for n in (data or {}).get("nuances", []):
            lbl = Gtk.Label(
                label=f"• {n.get('source_phrase', '')}: {n.get('explanation', '')}",
                xalign=0.0,
                wrap=True,
            )
            lbl.add_css_class("ll-muted")
            self.alt_box.append(lbl)
        return False

    # ---- Secondary Windows (Glossary, Documents, History, Models) ----

    def _open_glossary_dialog(self) -> None:
        win = Gtk.Window(
            transient_for=self,
            modal=True,
            title=self._t("Glossary (100% Offline)", "Glosár pojmov (100% Offline)"),
        )
        win.set_default_size(640, 480)
        root = Gtk.Box(orientation=Gtk.Orientation.VERTICAL, spacing=10)
        root.set_margin_start(14)
        root.set_margin_end(14)
        root.set_margin_top(14)
        root.set_margin_bottom(14)
        win.set_child(root)

        form = Gtk.Box(orientation=Gtk.Orientation.HORIZONTAL, spacing=6)
        src_in = Gtk.Entry(
            placeholder_text=self._t("Source term (e.g. deployment)", "Zdrojový pojem (napr. deployment)")
        )
        src_in.set_hexpand(True)
        tgt_in = Gtk.Entry(
            placeholder_text=self._t("Target term", "Cieľový preklad (napr. nasadenie)")
        )
        tgt_in.set_hexpand(True)
        add_btn = Gtk.Button(label=self._t("+ Add", "+ Pridať"))
        add_btn.add_css_class("suggested-action")
        form.append(src_in)
        form.append(tgt_in)
        form.append(add_btn)
        root.append(form)

        scroll = Gtk.ScrolledWindow(vexpand=True)
        list_box = Gtk.Box(orientation=Gtk.Orientation.VERTICAL, spacing=6)
        scroll.set_child(list_box)
        root.append(scroll)

        def _reload():
            self._clear_box(list_box)
            for entry in self.storage.list_glossary():
                row = Gtk.Box(orientation=Gtk.Orientation.HORIZONTAL, spacing=8)
                row.add_css_class("ll-card")
                lbl = Gtk.Label(
                    label=f"[{entry['source_lang']}→{entry['target_lang']}]  {entry['source_term']}  →  {entry['target_term']}",
                    xalign=0.0,
                    hexpand=True,
                )
                del_btn = Gtk.Button(label="✕")
                del_btn.add_css_class("flat")
                del_btn.connect("clicked", lambda _b, eid=entry["id"]: (self.storage.delete_glossary(eid), _reload()))
                row.append(lbl)
                row.append(del_btn)
                list_box.append(row)

        def _add(_b):
            s = src_in.get_text().strip()
            t = tgt_in.get_text().strip()
            if s and t:
                self.storage.upsert_glossary("*", "*", s, t)
                src_in.set_text("")
                tgt_in.set_text("")
                _reload()

        add_btn.connect("clicked", _add)
        _reload()
        win.present()

    def _open_document_dialog(self) -> None:
        dialog = Gtk.FileDialog(title=self._t("Select document to translate offline", "Vybrať dokument na offline preklad"))
        filt = Gtk.FileFilter()
        filt.set_name(
            self._t(
                "Supported documents (.docx, .odt, .pdf, .md, .txt, .srt, .vtt, images)",
                "Podporované dokumenty (.docx, .odt, .pdf, .md, .txt, .srt, .vtt, obrázky)",
            )
        )
        for ext in sorted(SUPPORTED_EXTENSIONS):
            filt.add_pattern(f"*{ext}")
        filters = Gio.ListStore.new(Gtk.FileFilter)
        filters.append(filt)
        dialog.set_filters(filters)
        dialog.open(self, None, self._on_doc_picked)

    def _on_doc_picked(self, dialog: Gtk.FileDialog, res) -> None:
        try:
            gfile = dialog.open_finish(res)
        except Exception:
            return
        if not gfile:
            return
        src_path = Path(gfile.get_path())

        win = Gtk.Window(
            transient_for=self,
            modal=True,
            title=f"{self._t('Document translation', 'Preklad dokumentu')}: {src_path.name}",
        )
        win.set_default_size(520, 220)
        box = Gtk.Box(orientation=Gtk.Orientation.VERTICAL, spacing=12)
        box.set_margin_start(16)
        box.set_margin_end(16)
        box.set_margin_top(16)
        box.set_margin_bottom(16)
        win.set_child(box)

        lbl = Gtk.Label(
            label=self._t(f"Translating {src_path.name} locally...", f"Prekladám {src_path.name} lokálne..."),
            xalign=0.0,
            wrap=True,
        )
        bar = Gtk.ProgressBar(show_text=True)
        box.append(lbl)
        box.append(bar)
        win.present()

        src_lang = self._lang_codes_src[self.src_dropdown.get_selected()]
        tgt_lang = self._lang_codes_tgt[self.tgt_dropdown.get_selected()]
        tone = self._tone_ids[self.tone_dropdown.get_selected()]
        ctx = self.context_entry.get_text().strip()
        model = self._selected_model()
        preserve = self.preserve_code_cb.get_active()

        def _worker():
            try:
                def _cb(cur: int, tot: int, msg: str):
                    frac = cur / max(tot, 1)
                    GLib.idle_add(bar.set_fraction, frac)
                    GLib.idle_add(lbl.set_label, f"{src_path.name}: {msg}")

                doc_res = translate_document(
                    self.engine,
                    filename=src_path.name,
                    content=src_path.read_bytes(),
                    source_lang=src_lang,
                    target_lang=tgt_lang,
                    model=model,
                    tone=tone,
                    context_note=ctx,
                    preserve_code=preserve,
                    progress_cb=_cb,
                )
                out_path = src_path.with_name(doc_res.output_filename)
                out_path.write_bytes(doc_res.output_bytes)
                GLib.idle_add(bar.set_fraction, 1.0)
                GLib.idle_add(
                    lbl.set_label,
                    self._t(
                        f"Done! Saved as:\n{out_path}\n({doc_res.units_translated} blocks • model {doc_res.model})",
                        f"Hotovo! Uložené ako:\n{out_path}\n({doc_res.units_translated} blokov • model {doc_res.model})",
                    ),
                )
            except Exception as exc:
                GLib.idle_add(
                    lbl.set_label,
                    f"{self._t('Document translation error', 'Chyba prekladu dokumentu')}: {exc}",
                )

        threading.Thread(target=_worker, daemon=True).start()

    def _open_history_dialog(self) -> None:
        win = Gtk.Window(
            transient_for=self,
            modal=True,
            title=self._t("Local translation history", "Lokálna história prekladov"),
        )
        win.set_default_size(700, 500)
        scroll = Gtk.ScrolledWindow()
        box = Gtk.Box(orientation=Gtk.Orientation.VERTICAL, spacing=8)
        box.set_margin_start(14)
        box.set_margin_end(14)
        box.set_margin_top(14)
        box.set_margin_bottom(14)
        scroll.set_child(box)
        win.set_child(scroll)

        for item in self.storage.list_history(limit=40):
            btn = Gtk.Button()
            btn.add_css_class("ll-card")
            inner = Gtk.Box(orientation=Gtk.Orientation.VERTICAL, spacing=3)
            meta = Gtk.Label(
                label=f"{item['source_lang'].upper()} → {item['target_lang'].upper()} • {item['tone']} • {item['model']}",
                xalign=0.0,
            )
            meta.add_css_class("ll-muted")
            body = Gtk.Label(
                label=f"{item['source_text'][:120]}\n↳ {item['translated_text'][:120]}",
                xalign=0.0,
                wrap=True,
            )
            inner.append(meta)
            inner.append(body)
            btn.set_child(inner)
            btn.connect("clicked", lambda _b, it=item: (self._restore_history(it), win.close()))
            box.append(btn)

        win.present()

    def _restore_history(self, item: dict[str, Any]) -> None:
        self.source_buffer.set_text(item["source_text"])
        self.target_buffer.set_text(item["translated_text"])
        if item["source_lang"] in self._lang_codes_src:
            self.src_dropdown.set_selected(self._lang_codes_src.index(item["source_lang"]))
        if item["target_lang"] in self._lang_codes_tgt:
            self.tgt_dropdown.set_selected(self._lang_codes_tgt.index(item["target_lang"]))
        self.context_entry.set_text(item.get("context_note") or "")

    def _open_models_dialog(self) -> None:
        win = Gtk.Window(
            transient_for=self,
            modal=True,
            title=self._t("Local offline models (Ollama)", "Lokálne offline modely (Ollama)"),
        )
        win.set_default_size(640, 480)
        root = Gtk.Box(orientation=Gtk.Orientation.VERTICAL, spacing=10)
        root.set_margin_start(14)
        root.set_margin_end(14)
        root.set_margin_top(14)
        root.set_margin_bottom(14)
        win.set_child(root)

        tip = Gtk.Label(
            label=self._t(
                "For fast offline translation on CPU, download a dedicated model (e.g. translategemma:4b). "
                "Internet is only used once while downloading weights.",
                "Pre bleskový offline preklad na CPU odporúčame stiahnuť špecializovaný model (napr. translategemma:4b). "
                "Internet sa použije len raz pri stiahnutí váh.",
            ),
            xalign=0.0,
            wrap=True,
        )
        tip.add_css_class("ll-muted")
        root.append(tip)

        prog_lbl = Gtk.Label(label="", xalign=0.0)
        prog_bar = Gtk.ProgressBar(show_text=True)
        prog_bar.set_visible(False)

        installed = set(self._usable_models)
        for rm in RECOMMENDED_OFFLINE_MODELS:
            row = Gtk.Box(orientation=Gtk.Orientation.HORIZONTAL, spacing=10)
            row.add_css_class("ll-card")
            info = Gtk.Box(orientation=Gtk.Orientation.VERTICAL, spacing=2, hexpand=True)
            info.append(Gtk.Label(label=f"{rm.name} ({rm.size_label})", xalign=0.0))
            note = Gtk.Label(label=rm.note_sk if self._ui_lang == "sk" else rm.note_en, xalign=0.0, wrap=True)
            note.add_css_class("ll-muted")
            info.append(note)
            row.append(info)

            is_inst = rm.name in installed or f"{rm.name}:latest" in installed
            btn = Gtk.Button(
                label=self._t("Installed", "Nainštalovaný") if is_inst else self._t("Download", "Stiahnuť")
            )
            btn.set_sensitive(not is_inst)
            if not is_inst:
                btn.add_css_class("suggested-action")
                btn.connect("clicked", lambda b, name=rm.name: self._pull_model_in_dialog(name, b, prog_lbl, prog_bar))
            row.append(btn)
            root.append(row)

        root.append(prog_lbl)
        root.append(prog_bar)
        win.present()

    def _pull_model_in_dialog(self, name: str, btn: Gtk.Button, lbl: Gtk.Label, bar: Gtk.ProgressBar) -> None:
        btn.set_sensitive(False)
        bar.set_visible(True)
        lbl.set_label(self._t(f"Downloading {name}...", f"Sťahujem {name}..."))

        def _worker():
            try:
                for ev in self.ollama.pull_model_stream(name):
                    GLib.idle_add(lbl.set_label, f"{name}: {ev.get('status', '')}")
                    if ev.get("percent") is not None:
                        GLib.idle_add(bar.set_fraction, ev["percent"] / 100.0)
                GLib.idle_add(
                    lbl.set_label,
                    self._t(f"Done! {name} is ready 100% offline.", f"Hotovo! {name} je pripravený 100% offline."),
                )
                GLib.idle_add(bar.set_fraction, 1.0)
                GLib.idle_add(btn.set_label, self._t("Installed", "Nainštalovaný"))
                self._refresh_ollama_async()
            except Exception as exc:
                GLib.idle_add(lbl.set_label, f"{self._t('Download error', 'Chyba sťahovania')}: {exc}")
                GLib.idle_add(btn.set_sensitive, True)

        threading.Thread(target=_worker, daemon=True).start()

    def _open_donate_dialog(self) -> None:
        win = Gtk.Window(
            transient_for=self,
            modal=True,
            title=self._t("⚡ Donate to Perfect Offline Translator", "⚡ Podporiť Perfect Offline Translator"),
        )
        win.set_default_size(640, 440)
        root = Gtk.Box(orientation=Gtk.Orientation.VERTICAL, spacing=10)
        root.set_margin_start(16)
        root.set_margin_end(16)
        root.set_margin_top(16)
        root.set_margin_bottom(16)
        win.set_child(root)

        intro = Gtk.Label(
            label=self._t(
                "Perfect Offline Translator is 100% free, open-source, and zero-telemetry.\n"
                "Support independent development privately via Bitcoin Lightning (AlbyHub), Monero (XMR), or Zcash (ZEC shielded):",
                "Perfect Offline Translator je 100 % zadarmo, open-source a bez telemetrie.\n"
                "Podporte nezávislý vývoj súkromne cez Bitcoin Lightning (AlbyHub), Monero (XMR) alebo Zcash (ZEC shielded):",
            ),
            xalign=0.0,
            wrap=True,
        )
        root.append(intro)

        status_lbl = Gtk.Label(label="", xalign=0.0)
        status_lbl.add_css_class("ll-muted")

        def _copy(val: str, name: str) -> None:
            self.get_clipboard().set(val)
            status_lbl.set_label(f"✓ {self._t('Copied', 'Skopírované')}: {name}")

        coins = [
            ("⚡ Bitcoin Lightning (AlbyHub)", PROJECT_INFO["lightning_address"]),
            ("Monero (XMR)", PROJECT_INFO["xmr_address"]),
            ("Zcash Shielded (ZEC)", PROJECT_INFO["zec_address"]),
        ]
        for title, addr in coins:
            card = Gtk.Box(orientation=Gtk.Orientation.VERTICAL, spacing=6)
            card.add_css_class("ll-card")
            hdr = Gtk.Box(orientation=Gtk.Orientation.HORIZONTAL, spacing=8)
            lbl = Gtk.Label(label=title, xalign=0.0, hexpand=True)
            lbl.add_css_class("heading")
            copy_btn = Gtk.Button(label=self._t("Copy", "Kopírovať"))
            copy_btn.connect("clicked", lambda _b, v=addr, n=title: _copy(v, n))
            hdr.append(lbl)
            hdr.append(copy_btn)
            card.append(hdr)

            addr_lbl = Gtk.Label(label=addr, xalign=0.0, wrap=True, selectable=True)
            addr_lbl.add_css_class("ll-muted")
            card.append(addr_lbl)
            root.append(card)

        root.append(status_lbl)

        links_row = Gtk.Box(orientation=Gtk.Orientation.HORIZONTAL, spacing=10)
        web_btn = Gtk.Button(label=f"🌐 {PROJECT_INFO['website']}")
        web_btn.connect("clicked", lambda _: webbrowser.open(PROJECT_INFO["website"]))
        gh_btn = Gtk.Button(label=self._t("GitHub source code", "GitHub zdrojový kód"))
        gh_btn.connect("clicked", lambda _: webbrowser.open(PROJECT_INFO["github"]))
        links_row.append(web_btn)
        links_row.append(gh_btn)
        root.append(links_row)
        win.present()

    @staticmethod
    def _clear_box(box: Gtk.Box) -> None:
        child = box.get_first_child()
        while child is not None:
            nxt = child.get_next_sibling()
            box.remove(child)
            child = nxt


class OfflineTranslatorApp(Gtk.Application):
    def __init__(self) -> None:
        super().__init__(application_id="app.offlinetranslator.Desktop")

    def do_activate(self) -> None:
        provider = Gtk.CssProvider()
        provider.load_from_string(_CSS)
        display = Gdk.Display.get_default()
        if display is not None:
            Gtk.StyleContext.add_provider_for_display(
                display, provider, Gtk.STYLE_PROVIDER_PRIORITY_APPLICATION
            )
        win = self.props.active_window
        if not win:
            win = OfflineTranslatorWindow(self)
        win.present()


def run_linux_gui(argv: list[str] | None = None) -> int:
    app = OfflineTranslatorApp()
    return app.run(argv or [])


if __name__ == "__main__":
    raise SystemExit(run_linux_gui())
