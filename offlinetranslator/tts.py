"""100% Offline Neural Text-to-Speech (Sherpa-ONNX Kokoro + Piper + Coqui/MMS + OS offline fallback)."""

from __future__ import annotations

import io
import os
import shutil
import struct
import subprocess
import sys
import tarfile
import tempfile
import threading
import wave
from dataclasses import dataclass
from pathlib import Path
from typing import Any, Callable, Generator
from urllib.parse import urlparse

import httpx

from .config import DATA_DIR, get_language

TTS_VOICES_DIR = DATA_DIR / "tts_voices"
_SHERPA_TTS_BASE = "https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models"


@dataclass(frozen=True)
class TtsVoiceSpec:
    id: str
    title: str
    engine_badge: str
    kind: str  # "kokoro_multi" | "vits"
    languages: tuple[str, ...]
    archive_name: str
    size_label: str
    size_bytes_estimate: int
    featured: bool = False

    @property
    def download_url(self) -> str:
        return f"{_SHERPA_TTS_BASE}/{self.archive_name}"

    def to_dict(self, installed: bool = False) -> dict[str, Any]:
        return {
            "id": self.id,
            "title": self.title,
            "engine_badge": self.engine_badge,
            "kind": self.kind,
            "languages": list(self.languages),
            "size_label": self.size_label,
            "featured": self.featured,
            "installed": installed,
        }


KOKORO_SPEAKERS: dict[str, tuple[int, str]] = {
    "en": (3, "en-us"),
    "es": (28, "es"),
    "es-MX": (28, "es"),
    "fr": (30, "fr-fr"),
    "fr-CA": (30, "fr-fr"),
    "hi": (31, "hi"),
    "it": (35, "it"),
    "ja": (37, "ja"),
    "pt": (42, "pt-br"),
    "pt-BR": (42, "pt-br"),
    "zh": (47, "zh"),
    "zh-TW": (47, "zh"),
}

TTS_VOICES: tuple[TtsVoiceSpec, ...] = (
    TtsVoiceSpec(
        "kokoro-multi-v1",
        "Kokoro-82M Studio Multi-Lang (EN, ES, FR, IT, PT, JA, ZH, HI)",
        "Kokoro-82M Neural",
        "kokoro_multi",
        ("en", "es", "es-MX", "fr", "fr-CA", "hi", "it", "ja", "pt", "pt-BR", "zh", "zh-TW"),
        "kokoro-int8-multi-lang-v1_0.tar.bz2",
        "132 MB",
        132_400_000,
        featured=True,
    ),
    TtsVoiceSpec("piper-sk", "Slovenčina • Lili ♀ (Piper Neural)", "Piper Neural", "vits", ("sk",), "vits-piper-sk_SK-lili-medium-int8.tar.bz2", "21 MB", 21_300_000, featured=True),
    TtsVoiceSpec("coqui-sk", "Slovenčina • Coqui VITS (alt. hlas)", "Coqui Neural", "vits", ("sk",), "vits-coqui-sk-cv.tar.bz2", "67 MB", 67_066_628),
    TtsVoiceSpec("piper-cs", "Čeština • Jirka ♂ (Piper Neural)", "Piper Neural", "vits", ("cs",), "vits-piper-cs_CZ-jirka-medium-int8.tar.bz2", "21 MB", 21_000_000, featured=True),
    TtsVoiceSpec("piper-de", "Deutsch • Thorsten (Piper Neural)", "Piper Neural", "vits", ("de",), "vits-piper-de_DE-thorsten-medium-int8.tar.bz2", "21 MB", 20_900_000, featured=True),
    TtsVoiceSpec("piper-en", "English • Lessac (Piper Lite)", "Piper Neural", "vits", ("en",), "vits-piper-en_US-lessac-medium-int8.tar.bz2", "21 MB", 21_000_000),
    TtsVoiceSpec("piper-fr", "Français • Siwis (Piper Neural)", "Piper Neural", "vits", ("fr", "fr-CA"), "vits-piper-fr_FR-siwis-medium-int8.tar.bz2", "21 MB", 20_900_000),
    TtsVoiceSpec("piper-es", "Español • Davefx (Piper Neural)", "Piper Neural", "vits", ("es",), "vits-piper-es_ES-davefx-medium-int8.tar.bz2", "21 MB", 21_200_000),
    TtsVoiceSpec("piper-es-mx", "Español (México) • Ald (Piper Neural)", "Piper Neural", "vits", ("es-MX",), "vits-piper-es_MX-ald-medium-int8.tar.bz2", "21 MB", 21_300_000),
    TtsVoiceSpec("piper-it", "Italiano • Paola (Piper Neural)", "Piper Neural", "vits", ("it",), "vits-piper-it_IT-paola-medium-int8.tar.bz2", "21 MB", 21_100_000),
    TtsVoiceSpec("piper-pl", "Polski • Gosia (Piper Neural)", "Piper Neural", "vits", ("pl",), "vits-piper-pl_PL-gosia-medium-int8.tar.bz2", "21 MB", 21_100_000),
    TtsVoiceSpec("piper-hu", "Magyar • Anna (Piper Neural)", "Piper Neural", "vits", ("hu",), "vits-piper-hu_HU-anna-medium-int8.tar.bz2", "21 MB", 21_100_000),
    TtsVoiceSpec("piper-uk", "Українська (Piper Neural)", "Piper Neural", "vits", ("uk",), "vits-piper-uk_UA-ukrainian_tts-medium-int8.tar.bz2", "23 MB", 22_800_000),
    TtsVoiceSpec("piper-ru", "Русский • Irina (Piper Neural)", "Piper Neural", "vits", ("ru",), "vits-piper-ru_RU-irina-medium-int8.tar.bz2", "21 MB", 21_100_000),
    TtsVoiceSpec("piper-pt", "Português • Tugão (Piper Neural)", "Piper Neural", "vits", ("pt",), "vits-piper-pt_PT-tugao-medium-int8.tar.bz2", "21 MB", 21_300_000),
    TtsVoiceSpec("piper-pt-br", "Português (Brasil) • Faber (Piper Neural)", "Piper Neural", "vits", ("pt-BR",), "vits-piper-pt_BR-faber-medium-int8.tar.bz2", "21 MB", 21_300_000),
    TtsVoiceSpec("piper-nl", "Nederlands • Pim (Piper Neural)", "Piper Neural", "vits", ("nl",), "vits-piper-nl_NL-pim-medium-int8.tar.bz2", "21 MB", 21_100_000),
    TtsVoiceSpec("piper-sv", "Svenska • NST (Piper Neural)", "Piper Neural", "vits", ("sv",), "vits-piper-sv_SE-nst-medium-int8.tar.bz2", "21 MB", 21_000_000),
    TtsVoiceSpec("piper-no", "Norsk • Talesyntese (Piper Neural)", "Piper Neural", "vits", ("no",), "vits-piper-no_NO-talesyntese-medium-int8.tar.bz2", "21 MB", 21_100_000),
    TtsVoiceSpec("piper-da", "Dansk • Talesyntese (Piper Neural)", "Piper Neural", "vits", ("da",), "vits-piper-da_DK-talesyntese-medium-int8.tar.bz2", "21 MB", 21_000_000),
    TtsVoiceSpec("piper-fi", "Suomi • Harri (Piper Neural)", "Piper Neural", "vits", ("fi",), "vits-piper-fi_FI-harri-medium-int8.tar.bz2", "21 MB", 21_000_000),
    TtsVoiceSpec("piper-ro", "Română • Mihai (Piper Neural)", "Piper Neural", "vits", ("ro",), "vits-piper-ro_RO-mihai-medium-int8.tar.bz2", "21 MB", 21_100_000),
    TtsVoiceSpec("coqui-bg", "Български (Coqui VITS)", "Coqui Neural", "vits", ("bg",), "vits-coqui-bg-cv.tar.bz2", "67 MB", 67_000_000),
    TtsVoiceSpec("coqui-hr", "Hrvatski (Coqui VITS)", "Coqui Neural", "vits", ("hr",), "vits-coqui-hr-cv.tar.bz2", "67 MB", 67_100_000),
    TtsVoiceSpec("piper-sr", "Srpski (Piper Neural)", "Piper Neural", "vits", ("sr",), "vits-piper-sr_RS-serbski_institut-medium-int8.tar.bz2", "23 MB", 23_400_000),
    TtsVoiceSpec("piper-sl", "Slovenščina (Slovenian) • Artur ♂ (Piper Neural)", "Piper Neural", "vits", ("sl",), "vits-piper-sl_SI-artur-medium-int8.tar.bz2", "21 MB", 21_400_000),
    TtsVoiceSpec("piper-el", "Ελληνικά • Rapunzelina (Piper Neural)", "Piper Neural", "vits", ("el",), "vits-piper-el_GR-rapunzelina-low-int8.tar.bz2", "21 MB", 21_100_000),
    TtsVoiceSpec("piper-tr", "Türkçe • DFKI (Piper Neural)", "Piper Neural", "vits", ("tr",), "vits-piper-tr_TR-dfki-medium-int8.tar.bz2", "21 MB", 21_100_000),
    TtsVoiceSpec("piper-lt", "Lietuvių • Ingutė (Piper Neural)", "Piper Neural", "vits", ("lt",), "vits-piper-lt_LT-ingute-medium-int8.tar.bz2", "21 MB", 21_200_000),
    TtsVoiceSpec("piper-lv", "Latviešu • Aivars (Piper Neural)", "Piper Neural", "vits", ("lv",), "vits-piper-lv_LV-aivars-medium-int8.tar.bz2", "21 MB", 21_000_000),
    TtsVoiceSpec("coqui-et", "Eesti (Coqui VITS)", "Coqui Neural", "vits", ("et",), "vits-coqui-et-cv.tar.bz2", "67 MB", 67_100_000),
    TtsVoiceSpec("piper-ca", "Català • Ona (Piper Neural)", "Piper Neural", "vits", ("ca",), "vits-piper-ca_ES-upc_ona-medium-int8.tar.bz2", "21 MB", 21_000_000),
    TtsVoiceSpec("piper-is", "Íslenska • Salka (Piper Neural)", "Piper Neural", "vits", ("is",), "vits-piper-is_IS-salka-medium-int8.tar.bz2", "20 MB", 20_200_000),
    TtsVoiceSpec("piper-ar", "العربية • Kareem (Piper Neural)", "Piper Neural", "vits", ("ar", "ar-EG"), "vits-piper-ar_JO-kareem-medium-int8.tar.bz2", "21 MB", 21_000_000),
    TtsVoiceSpec("piper-fa", "فارسی • Amir (Piper Neural)", "Piper Neural", "vits", ("fa",), "vits-piper-fa_IR-amir-medium-int8.tar.bz2", "21 MB", 20_700_000),
    TtsVoiceSpec("piper-zh", "简体中文 • XiaoYa (Piper Neural)", "Piper Neural", "vits", ("zh", "zh-TW"), "vits-piper-zh_CN-xiao_ya-medium-int8.tar.bz2", "21 MB", 21_200_000),
    TtsVoiceSpec("mimic3-ko", "한국어 • KSS (Mimic3 VITS)", "Mimic3 Neural", "vits", ("ko",), "vits-mimic3-ko_KO-kss_low.tar.bz2", "67 MB", 66_800_000),
    TtsVoiceSpec("piper-vi", "Tiếng Việt • VAIS1000 (Piper Neural)", "Piper Neural", "vits", ("vi",), "vits-piper-vi_VN-vais1000-medium-int8.tar.bz2", "22 MB", 21_600_000),
    TtsVoiceSpec("mms-th", "ไทย (Meta MMS VITS)", "MMS Neural", "vits", ("th",), "vits-mms-tha.tar.bz2", "108 MB", 107_800_000),
    TtsVoiceSpec("piper-id", "Bahasa Indonesia (Piper Neural)", "Piper Neural", "vits", ("id",), "vits-piper-id_ID-news_tts-medium-int8.tar.bz2", "21 MB", 21_000_000),
    TtsVoiceSpec("piper-hi", "हिन्दी • Priyamvada (Piper Neural)", "Piper Neural", "vits", ("hi",), "vits-piper-hi_IN-priyamvada-medium-int8.tar.bz2", "21 MB", 21_100_000),
    TtsVoiceSpec("coqui-bn", "বাংলা (Coqui VITS)", "Coqui Neural", "vits", ("bn",), "vits-coqui-bn-custom_female.tar.bz2", "108 MB", 108_100_000),
    TtsVoiceSpec("piper-ur", "اردو • Fasih (Piper Neural)", "Piper Neural", "vits", ("ur",), "vits-piper-ur_PK-fasih-medium-int8.tar.bz2", "21 MB", 21_200_000),
    TtsVoiceSpec("mimic3-gu", "ગુજરાતી (Mimic3 VITS)", "Mimic3 Neural", "vits", ("gu",), "vits-mimic3-gu_IN-cmu-indic_low.tar.bz2", "80 MB", 80_000_000),
    TtsVoiceSpec("piper-ml", "മലയാളം • Meera (Piper Neural)", "Piper Neural", "vits", ("ml",), "vits-piper-ml_IN-meera-medium-int8.tar.bz2", "21 MB", 21_100_000),
    TtsVoiceSpec("piper-sw", "Kiswahili (Piper Neural)", "Piper Neural", "vits", ("sw",), "vits-piper-sw_CD-lanfrica-medium-int8.tar.bz2", "21 MB", 21_100_000),
)

TTS_VOICES_BY_ID: dict[str, TtsVoiceSpec] = {v.id: v for v in TTS_VOICES}


def first_run_voice_ids(locale_code: str) -> list[str]:
    """Return optimal TTS voice IDs to auto-download on first launch: user's environment language + English."""
    out: list[str] = []
    norm = (locale_code or "").strip().replace("_", "-")
    base = norm.split("-")[0].lower() if norm else ""
    kokoro = TTS_VOICES_BY_ID.get("kokoro-multi-v1")

    if base and base not in {"en", "auto", "c", "posix"}:
        kokoro_covers = (
            kokoro is not None
            and "-" not in norm
            and any(l.lower() in (norm.lower(), base) for l in kokoro.languages)
        )
        if not kokoro_covers:
            match = next(
                (v for v in TTS_VOICES if v.kind == "vits" and any(l.lower() == norm.lower() for l in v.languages)),
                None,
            ) or next(
                (v for v in TTS_VOICES if v.kind == "vits" and any(l.split("-")[0].lower() == base for l in v.languages)),
                None,
            )
            if match:
                out.append(match.id)

    if kokoro and kokoro.id not in out:
        out.append(kokoro.id)
    return out


def _find_onnx(voice_dir: Path) -> Path | None:
    onnx_files = sorted(voice_dir.glob("*.onnx"))
    for f in onnx_files:
        if "int8" in f.name.lower():
            return f
    return onnx_files[0] if onnx_files else None


def compress_speech_pauses(
    samples: list[float],
    sample_rate: int,
    speed: float = 1.0,
    threshold: float = 0.008,
) -> list[float]:
    """Trim dead leading/trailing air and compress overly long Piper/VITS internal pauses."""
    n = len(samples)
    if n == 0 or sample_rate <= 0:
        return list(samples)

    spd = max(0.6, min(2.0, float(speed)))
    lead_keep = int(sample_rate * 0.015)
    trail_keep = int(sample_rate * 0.035)
    max_internal_pause = int(sample_rate * max(0.08, min(0.22, 0.18 / spd)))

    first_voice = -1
    for i, s in enumerate(samples):
        if abs(s) >= threshold:
            first_voice = i
            break
    if first_voice == -1:
        return list(samples[: min(n, int(sample_rate * 0.05))])

    last_voice = first_voice
    for i in range(n - 1, first_voice - 1, -1):
        if abs(samples[i]) >= threshold:
            last_voice = i
            break

    start = max(0, first_voice - lead_keep)
    end = min(n, last_voice + trail_keep + 1)

    out: list[float] = []
    silent_run = 0
    for i in range(start, end):
        s = samples[i]
        if abs(s) < threshold:
            silent_run += 1
            if silent_run <= max_internal_pause:
                out.append(s)
        else:
            silent_run = 0
            out.append(s)
    return out


def _float_samples_to_wav_bytes(samples: list[float], sample_rate: int) -> bytes:
    buf = io.BytesIO()
    with wave.open(buf, "wb") as wf:
        wf.setnchannels(1)
        wf.setsampwidth(2)
        wf.setframerate(int(sample_rate))
        pcm = bytearray()
        for s in samples:
            clamped = max(-1.0, min(1.0, float(s)))
            pcm.extend(struct.pack("<h", int(clamped * 32767.0)))
        wf.writeframes(bytes(pcm))
    return buf.getvalue()


class OfflineTtsManager:
    """Manages on-device offline TTS synthesis (Sherpa-ONNX neural voices + local OS fallback)."""

    def __init__(self, voices_dir: Path | None = None) -> None:
        self.voices_dir = Path(voices_dir or TTS_VOICES_DIR)
        self.voices_dir.mkdir(parents=True, exist_ok=True)
        self._lock = threading.Lock()
        self._loaded_voice_id: str | None = None
        self._loaded_tts: Any = None

    def sherpa_available(self) -> bool:
        try:
            import sherpa_onnx  # noqa: F401
            return True
        except Exception:
            return False

    def os_fallback_name(self) -> str | None:
        if shutil.which("espeak-ng"):
            return "espeak-ng"
        if shutil.which("espeak"):
            return "espeak"
        if sys.platform == "darwin" and shutil.which("say"):
            return "macOS say"
        if sys.platform == "win32" and shutil.which("powershell"):
            return "Windows SAPI"
        return None

    def list_installed_ids(self) -> set[str]:
        found: set[str] = set()
        if not self.voices_dir.exists():
            return found
        for p in self.voices_dir.iterdir():
            if p.is_dir() and (p / ".ready").exists() and _find_onnx(p) is not None:
                found.add(p.name)
        return found

    def pick_installed_voice(self, lang_code: str) -> TtsVoiceSpec | None:
        installed = self.list_installed_ids()
        if not installed:
            return None
        avail = [v for v in TTS_VOICES if v.id in installed]
        if "-" in lang_code:
            for v in avail:
                if v.kind == "vits" and lang_code in v.languages:
                    return v
        for v in avail:
            if v.kind == "kokoro_multi" and lang_code in v.languages:
                return v
        for v in avail:
            if v.kind == "vits" and lang_code in v.languages:
                return v
        base = lang_code.split("-")[0].lower()
        for v in avail:
            if any(l.lower() == base for l in v.languages):
                return v
        return None

    def list_voices_payload(self) -> dict[str, Any]:
        installed = self.list_installed_ids()
        return {
            "sherpa_available": self.sherpa_available(),
            "os_fallback": self.os_fallback_name(),
            "installed_ids": sorted(installed),
            "voices": [v.to_dict(installed=(v.id in installed)) for v in TTS_VOICES],
        }

    def delete_voice(self, voice_id: str) -> bool:
        if voice_id not in TTS_VOICES_BY_ID:
            raise ValueError(f"Unknown voice id: {voice_id}")
        with self._lock:
            if self._loaded_voice_id and self._loaded_voice_id.startswith(voice_id):
                self._loaded_tts = None
                self._loaded_voice_id = None
        target = (self.voices_dir / voice_id).resolve()
        if target.parent != self.voices_dir.resolve():
            raise ValueError("Invalid voice path")
        if target.exists():
            shutil.rmtree(target)
            return True
        return False

    def download_voice_stream(self, voice_id: str) -> Generator[dict[str, Any], None, None]:
        spec = TTS_VOICES_BY_ID.get(voice_id)
        if not spec:
            raise ValueError(f"Unknown voice id: {voice_id}")
        parsed = urlparse(spec.download_url)
        if parsed.scheme != "https":
            raise ValueError("Voice download URL must use HTTPS.")

        archive_path = self.voices_dir / f"{spec.id}.tar.bz2.part"
        staging_dir = self.voices_dir / f"{spec.id}.staging"
        target_dir = self.voices_dir / spec.id
        if staging_dir.exists():
            shutil.rmtree(staging_dir)

        try:
            yield {"status": f"Downloading {spec.title}...", "percent": 2}
            with httpx.Client(follow_redirects=True, timeout=60.0) as client:
                with client.stream("GET", spec.download_url) as resp:
                    resp.raise_for_status()
                    total = int(resp.headers.get("content-length") or spec.size_bytes_estimate)
                    downloaded = 0
                    last_pct = 2
                    with archive_path.open("wb") as f:
                        for chunk in resp.iter_bytes(chunk_size=65536):
                            f.write(chunk)
                            downloaded += len(chunk)
                            pct = min(82, int((downloaded / max(total, 1)) * 80) + 2)
                            if pct >= last_pct + 2:
                                last_pct = pct
                                yield {
                                    "status": f"{spec.id}: {downloaded / 1e6:.1f} / {total / 1e6:.1f} MB",
                                    "percent": pct,
                                }

            yield {"status": f"Extracting {spec.id}...", "percent": 86}
            staging_dir.mkdir(parents=True, exist_ok=True)
            self._extract_tar_bz2_safely(archive_path, staging_dir)
            archive_path.unlink(missing_ok=True)

            children = list(staging_dir.iterdir())
            content_root = children[0] if len(children) == 1 and children[0].is_dir() else staging_dir
            if _find_onnx(content_root) is None or not (content_root / "tokens.txt").is_file():
                raise ValueError("Invalid voice archive: missing .onnx or tokens.txt")

            if target_dir.exists():
                shutil.rmtree(target_dir)
            shutil.move(str(content_root), str(target_dir))
            if staging_dir.exists():
                shutil.rmtree(staging_dir)
            (target_dir / ".ready").write_text("ok\n", encoding="utf-8")
            yield {"status": "completed", "percent": 100, "done": True}
        except Exception:
            archive_path.unlink(missing_ok=True)
            if staging_dir.exists():
                shutil.rmtree(staging_dir, ignore_errors=True)
            raise

    @staticmethod
    def _extract_tar_bz2_safely(archive_path: Path, dest_root: Path) -> None:
        canonical_root = dest_root.resolve()
        max_bytes = 600 * 1024 * 1024
        max_entries = 10_000
        total_written = 0
        count = 0
        with tarfile.open(archive_path, "r:bz2") as tf:
            for member in tf.getmembers():
                count += 1
                if count > max_entries:
                    raise ValueError("Voice archive exceeded entry count limit.")
                if member.issym() or member.islnk():
                    continue
                if ".." in member.name or member.name.startswith(("/", "\\")):
                    raise ValueError(f"Unsafe archive entry path: {member.name}")
                out_path = (dest_root / member.name).resolve()
                if canonical_root not in out_path.parents and out_path != canonical_root:
                    raise ValueError(f"Zip-Slip blocked path: {member.name}")
                if member.isdir():
                    out_path.mkdir(parents=True, exist_ok=True)
                elif member.isfile():
                    out_path.parent.mkdir(parents=True, exist_ok=True)
                    src = tf.extractfile(member)
                    if src is None:
                        continue
                    with src, out_path.open("wb") as dst:
                        while True:
                            buf = src.read(65536)
                            if not buf:
                                break
                            total_written += len(buf)
                            if total_written > max_bytes:
                                raise ValueError("Voice archive exceeded size safety limit.")
                            dst.write(buf)

    def synthesize_wav(
        self, text: str, lang_code: str, speed: float = 1.0, voice_id: str | None = None
    ) -> tuple[bytes, str]:
        cleaned = (text or "").strip()
        if not cleaned:
            raise ValueError("Text to speak cannot be empty.")
        if len(cleaned) > 5000:
            cleaned = cleaned[:5000]
        speed = max(0.5, min(2.0, float(speed)))

        # 1) Try explicit installed Sherpa voice if requested, otherwise best match for lang_code
        pack: TtsVoiceSpec | None = None
        if voice_id and voice_id in self.list_installed_ids():
            pack = TTS_VOICES_BY_ID.get(voice_id)
        if pack is None:
            pack = self.pick_installed_voice(lang_code)
        if pack is not None and self.sherpa_available():
            wav_bytes = self._synth_sherpa(pack, cleaned, lang_code, speed)
            return wav_bytes, pack.engine_badge

        # 2) Try local offline OS speech synthesis (espeak-ng / say / Windows SAPI)
        wav_os = self._synth_os_offline(cleaned, lang_code, speed)
        if wav_os is not None:
            return wav_os

        raise RuntimeError("NO_LOCAL_TTS")

    def _synth_sherpa(self, pack: TtsVoiceSpec, text: str, lang_code: str, speed: float) -> bytes:
        import sherpa_onnx

        if pack.kind == "kokoro_multi":
            sid, espeak_lang = KOKORO_SPEAKERS.get(
                lang_code, KOKORO_SPEAKERS.get(lang_code.split("-")[0], (3, "en-us"))
            )
            kokoro_lang = "" if espeak_lang in ("en-us", "zh") else espeak_lang
        else:
            sid = 0
            kokoro_lang = ""
        cache_key = f"{pack.id}:{kokoro_lang}" if kokoro_lang else pack.id

        with self._lock:
            if self._loaded_voice_id != cache_key or self._loaded_tts is None:
                vdir = self.voices_dir / pack.id
                onnx_file = _find_onnx(vdir)
                if onnx_file is None:
                    raise RuntimeError(f"Missing .onnx in {vdir}")
                tokens = vdir / "tokens.txt"
                espeak_dir = vdir / "espeak-ng-data"
                data_dir = str(espeak_dir) if espeak_dir.is_dir() else ""

                if pack.kind == "kokoro_multi":
                    lexicons = ",".join(
                        str(vdir / n)
                        for n in ("lexicon-us-en.txt", "lexicon-zh.txt")
                        if (vdir / n).is_file()
                    )
                    dict_dir = vdir / "dict"
                    model_cfg = sherpa_onnx.OfflineTtsModelConfig(
                        kokoro=sherpa_onnx.OfflineTtsKokoroModelConfig(
                            model=str(onnx_file),
                            voices=str(vdir / "voices.bin"),
                            tokens=str(tokens),
                            data_dir=data_dir,
                            lexicon=lexicons,
                            lang=kokoro_lang,
                            dict_dir=str(dict_dir) if dict_dir.is_dir() else "",
                        ),
                        num_threads=2,
                        provider="cpu",
                    )
                else:
                    lex_file = vdir / "lexicon.txt"
                    model_cfg = sherpa_onnx.OfflineTtsModelConfig(
                        vits=sherpa_onnx.OfflineTtsVitsModelConfig(
                            model=str(onnx_file),
                            lexicon=str(lex_file) if lex_file.is_file() else "",
                            tokens=str(tokens),
                            data_dir=data_dir,
                        ),
                        num_threads=2,
                        provider="cpu",
                    )

                rule_fsts = ",".join(
                    str(vdir / n)
                    for n in ("phone-zh.fst", "date-zh.fst", "number-zh.fst")
                    if (vdir / n).is_file()
                )
                cfg = sherpa_onnx.OfflineTtsConfig(
                    model=model_cfg,
                    rule_fsts=rule_fsts,
                    max_num_sentences=1,
                )
                self._loaded_tts = sherpa_onnx.OfflineTts(cfg)
                self._loaded_voice_id = cache_key

            tts = self._loaded_tts
            audio = tts.generate(text, sid=sid, speed=speed)

        tight = compress_speech_pauses(list(audio.samples), int(audio.sample_rate), speed=speed)
        return _float_samples_to_wav_bytes(tight, audio.sample_rate)

    def _synth_os_offline(
        self, text: str, lang_code: str, speed: float
    ) -> tuple[bytes, str] | None:
        lang = get_language(lang_code)
        base = lang.code.split("-")[0].lower()

        espeak_bin = shutil.which("espeak-ng") or shutil.which("espeak")
        if espeak_bin:
            wpm = str(int(165 * speed))
            fd, tmp_wav = tempfile.mkstemp(suffix=".wav", prefix="pot_tts_")
            os.close(fd)
            try:
                proc = subprocess.run(
                    [espeak_bin, "-v", base, "-s", wpm, "-w", tmp_wav, "--stdin"],
                    input=text.encode("utf-8"),
                    stdout=subprocess.DEVNULL,
                    stderr=subprocess.DEVNULL,
                    timeout=30,
                    check=False,
                )
                if proc.returncode == 0 and Path(tmp_wav).stat().st_size > 44:
                    return Path(tmp_wav).read_bytes(), f"{Path(espeak_bin).name} (Offline)"
            finally:
                Path(tmp_wav).unlink(missing_ok=True)

        if sys.platform == "darwin" and shutil.which("say"):
            fd, tmp_wav = tempfile.mkstemp(suffix=".wav", prefix="pot_tts_")
            os.close(fd)
            try:
                rate = str(int(180 * speed))
                proc = subprocess.run(
                    ["say", "-r", rate, "-o", tmp_wav, "--data-format=LEI16@22050"],
                    input=text.encode("utf-8"),
                    stdout=subprocess.DEVNULL,
                    stderr=subprocess.DEVNULL,
                    timeout=30,
                    check=False,
                )
                if proc.returncode == 0 and Path(tmp_wav).stat().st_size > 44:
                    return Path(tmp_wav).read_bytes(), "macOS Offline Speech"
            finally:
                Path(tmp_wav).unlink(missing_ok=True)

        if sys.platform == "win32" and shutil.which("powershell"):
            fd, tmp_wav = tempfile.mkstemp(suffix=".wav", prefix="pot_tts_")
            os.close(fd)
            fd_txt, tmp_txt = tempfile.mkstemp(suffix=".txt", prefix="pot_tts_")
            os.close(fd_txt)
            try:
                Path(tmp_txt).write_text(text, encoding="utf-8")
                ps_rate = max(-10, min(10, int((speed - 1.0) * 8)))
                script = (
                    "Add-Type -AssemblyName System.Speech; "
                    "$s = New-Object System.Speech.Synthesis.SpeechSynthesizer; "
                    f"$s.Rate = {ps_rate}; "
                    "$s.SetOutputToWaveFile($env:POT_TTS_OUT); "
                    "$txt = Get-Content -Raw -Encoding UTF8 $env:POT_TTS_IN; "
                    "$s.Speak($txt); $s.Dispose()"
                )
                env = os.environ.copy()
                env["POT_TTS_IN"] = tmp_txt
                env["POT_TTS_OUT"] = tmp_wav
                proc = subprocess.run(
                    ["powershell", "-NoProfile", "-NonInteractive", "-Command", script],
                    env=env,
                    stdout=subprocess.DEVNULL,
                    stderr=subprocess.DEVNULL,
                    timeout=30,
                    check=False,
                )
                if proc.returncode == 0 and Path(tmp_wav).stat().st_size > 44:
                    return Path(tmp_wav).read_bytes(), "Windows Offline Speech"
            finally:
                Path(tmp_wav).unlink(missing_ok=True)
                Path(tmp_txt).unlink(missing_ok=True)

        return None
