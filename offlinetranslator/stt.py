"""100% offline Speech-to-Text (ASR) manager for Desktop using Sherpa-ONNX (Parakeet-TDT-0.6B-v3 & Whisper)."""

from __future__ import annotations

import io
import math
import shutil
import struct
import tarfile
import threading
import time
import wave
from dataclasses import dataclass
from pathlib import Path
from typing import Any, Generator
from urllib.parse import urlparse

import httpx

from .config import DATA_DIR
from .lang_detect import detect_language

try:
    import sherpa_onnx  # type: ignore
except ImportError:  # pragma: no cover - optional runtime dependency
    sherpa_onnx = None  # type: ignore

ASR_RELEASE_BASE = "https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models"
MAX_AUDIO_BYTES = 25 * 1024 * 1024  # 25 MB WAV cap (~13 min @ 16kHz PCM16)

EU_PARAKEET_LANGS = frozenset({
    "sk", "cs", "de", "en", "pl", "es", "es-MX", "fr", "fr-CA", "it",
    "hu", "uk", "ru", "hr", "sl", "nl", "pt", "pt-BR", "ro", "sv",
    "da", "fi", "el", "bg", "lt", "lv", "et",
})


@dataclass(frozen=True)
class SttModelSpec:
    id: str
    title: str
    engine_badge: str
    kind: str  # "nemo_transducer" | "whisper"
    archive_name: str
    size_label: str
    size_bytes_estimate: int
    description: str
    covered_languages: tuple[str, ...] | None = None  # None = all 99 Whisper languages
    featured: bool = False

    @property
    def download_url(self) -> str:
        return f"{ASR_RELEASE_BASE}/{self.archive_name}"

    def supports(self, lang_code: str) -> bool:
        if self.covered_languages is None:
            return True
        if not lang_code or lang_code == "auto":
            return True
        base = lang_code.split("-")[0].lower()
        return any(c.lower() in (lang_code.lower(), base) for c in self.covered_languages)

    def to_dict(self, installed: bool = False) -> dict[str, Any]:
        return {
            "id": self.id,
            "title": self.title,
            "engine_badge": self.engine_badge,
            "kind": self.kind,
            "size_label": self.size_label,
            "description": self.description,
            "featured": self.featured,
            "installed": installed,
            "download_url": self.download_url,
        }


STT_MODEL_CATALOG: tuple[SttModelSpec, ...] = (
    SttModelSpec(
        id="parakeet-tdt-0.6b-v3",
        title="NVIDIA Parakeet-TDT 0.6B v3 (Best EU • SK/CZ/DE/EN • 25 langs)",
        engine_badge="Parakeet-TDT 0.6B",
        kind="nemo_transducer",
        archive_name="sherpa-onnx-nemo-parakeet-tdt-0.6b-v3-int8.tar.bz2",
        size_label="487 MB",
        size_bytes_estimate=487_200_000,
        description="Beats Whisper Large-v3 on European languages (SK, CZ, DE, EN, PL, ES, FR, IT, HU, UK, RU…) with automatic punctuation & 5-10x real-time speed.",
        covered_languages=tuple(sorted(EU_PARAKEET_LANGS)),
        featured=True,
    ),
    SttModelSpec(
        id="whisper-turbo",
        title="OpenAI Whisper Large-v3-Turbo (Global • 99 languages)",
        engine_badge="Whisper Large-v3-Turbo",
        kind="whisper",
        archive_name="sherpa-onnx-whisper-turbo.tar.bz2",
        size_label="564 MB",
        size_bytes_estimate=563_800_000,
        description="Flagship 99-language offline voice recognition covering Japanese, Chinese, Korean, Arabic, Hindi, Turkish, Thai, Vietnamese & all European languages.",
        covered_languages=None,
        featured=True,
    ),
    SttModelSpec(
        id="whisper-base",
        title="OpenAI Whisper Base (Compact • 99 languages)",
        engine_badge="Whisper Base",
        kind="whisper",
        archive_name="sherpa-onnx-whisper-base.tar.bz2",
        size_label="208 MB",
        size_bytes_estimate=207_600_000,
        description="Lightweight 208 MB 99-language voice recognition for lower-spec machines.",
        covered_languages=None,
        featured=False,
    ),
)

STT_MODELS_BY_ID: dict[str, SttModelSpec] = {m.id: m for m in STT_MODEL_CATALOG}


def recommended_stt_model_id(locale_code: str) -> str:
    """Return best offline ASR model ID for the user's environment language (Parakeet EU vs Whisper Turbo 99-lang)."""
    norm = (locale_code or "en").strip().replace("_", "-")
    parakeet = STT_MODELS_BY_ID["parakeet-tdt-0.6b-v3"]
    if not norm or norm.lower() in {"auto", "c", "posix"} or parakeet.supports(norm):
        return "parakeet-tdt-0.6b-v3"
    return "whisper-turbo"


def _find_onnx(directory: Path, keyword: str) -> Path | None:
    matches = sorted(
        p for p in directory.iterdir()
        if p.is_file() and p.suffix.lower() == ".onnx" and keyword.lower() in p.name.lower()
    )
    for m in matches:
        if "int8" in m.name.lower():
            return m
    return matches[0] if matches else None


def _find_tokens(directory: Path) -> Path | None:
    files = sorted(
        p for p in directory.iterdir()
        if p.is_file() and p.name.lower().endswith("tokens.txt")
    )
    for f in files:
        if f.name.lower() == "tokens.txt":
            return f
    return files[0] if files else None


def decode_wav_to_16k_mono_floats(wav_bytes: bytes) -> tuple[list[float], int]:
    """Decode PCM WAV bytes into normalized float32 [-1, 1] mono samples at 16 kHz."""
    if len(wav_bytes) > MAX_AUDIO_BYTES:
        raise ValueError("Audio upload exceeds 25 MB safety limit.")
    with wave.open(io.BytesIO(wav_bytes), "rb") as wf:
        channels = wf.getnchannels()
        sampwidth = wf.getsampwidth()
        sr = wf.getframerate()
        nframes = wf.getnframes()
        raw = wf.readframes(nframes)

    if sr <= 0 or nframes <= 0:
        return [], 16000
    if sampwidth != 2:
        raise ValueError("Audio must be 16-bit PCM WAV.")

    total_samples = len(raw) // 2
    ints = struct.unpack(f"<{total_samples}h", raw)
    if channels == 1:
        mono = [s / 32768.0 for s in ints]
    else:
        mono = []
        for i in range(0, len(ints) - channels + 1, channels):
            mono.append(sum(ints[i : i + channels]) / (channels * 32768.0))

    if sr == 16000:
        return mono, 16000

    # Lightweight linear resampling to 16 kHz
    target_len = max(1, int(round(len(mono) * 16000.0 / sr)))
    ratio = (len(mono) - 1) / max(1, target_len - 1)
    out: list[float] = []
    for i in range(target_len):
        pos = i * ratio
        idx = int(math.floor(pos))
        frac = pos - idx
        if idx + 1 < len(mono):
            out.append(mono[idx] * (1.0 - frac) + mono[idx + 1] * frac)
        else:
            out.append(mono[-1])
    return out, 16000


class OfflineSttManager:
    """Manages on-demand offline Sherpa-ONNX neural ASR models and local transcription."""

    def __init__(self, models_dir: Path | None = None) -> None:
        self.models_dir = (models_dir or (DATA_DIR / "stt_models")).resolve()
        self.models_dir.mkdir(parents=True, exist_ok=True)
        self._lock = threading.Lock()
        self._loaded_key: str | None = None
        self._loaded_rec: Any = None

    @property
    def sherpa_available(self) -> bool:
        return sherpa_onnx is not None

    def list_installed_ids(self) -> set[str]:
        installed: set[str] = set()
        if not self.models_dir.is_dir():
            return installed
        for child in self.models_dir.iterdir():
            if (
                child.is_dir()
                and (child / ".ready").is_file()
                and _find_tokens(child) is not None
                and _find_onnx(child, "encoder") is not None
            ):
                installed.add(child.name)
        return installed

    def list_models_payload(self) -> dict[str, Any]:
        installed = self.list_installed_ids()
        return {
            "sherpa_available": self.sherpa_available,
            "installed_count": len(installed),
            "models": [m.to_dict(installed=(m.id in installed)) for m in STT_MODEL_CATALOG],
        }

    def pick_installed_model(
        self, lang_code: str = "auto", preferred_id: str | None = None
    ) -> SttModelSpec | None:
        installed = self.list_installed_ids()
        avail = [m for m in STT_MODEL_CATALOG if m.id in installed]
        if not avail:
            return None
        if preferred_id:
            for m in avail:
                if m.id == preferred_id and m.supports(lang_code):
                    return m
        if lang_code == "auto" or STT_MODELS_BY_ID["parakeet-tdt-0.6b-v3"].supports(lang_code):
            for m in avail:
                if m.id == "parakeet-tdt-0.6b-v3":
                    return m
        for target_id in ("whisper-turbo", "whisper-base"):
            for m in avail:
                if m.id == target_id:
                    return m
        return avail[0]

    def delete_model(self, model_id: str) -> bool:
        if model_id not in STT_MODELS_BY_ID:
            raise ValueError(f"Unknown ASR model id: {model_id}")
        with self._lock:
            if self._loaded_key and self._loaded_key.startswith(model_id):
                self._loaded_rec = None
                self._loaded_key = None
        target = (self.models_dir / model_id).resolve()
        if target.parent != self.models_dir.resolve():
            raise ValueError("Invalid ASR model path")
        if target.exists():
            shutil.rmtree(target)
            return True
        return False

    def download_model_stream(self, model_id: str) -> Generator[dict[str, Any], None, None]:
        spec = STT_MODELS_BY_ID.get(model_id)
        if not spec:
            raise ValueError(f"Unknown ASR model id: {model_id}")
        parsed = urlparse(spec.download_url)
        if parsed.scheme != "https":
            raise ValueError("ASR download URL must use HTTPS.")

        archive_path = self.models_dir / f"{spec.id}.tar.bz2.part"
        staging_dir = self.models_dir / f"{spec.id}.staging"
        target_dir = self.models_dir / spec.id
        if staging_dir.exists():
            shutil.rmtree(staging_dir)

        try:
            yield {"status": f"Downloading {spec.engine_badge} ({spec.size_label})...", "percent": 2}
            with httpx.Client(follow_redirects=True, timeout=120.0) as client:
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
                                    "status": f"{spec.engine_badge}: {downloaded / 1e6:.1f} / {total / 1e6:.1f} MB",
                                    "percent": pct,
                                }

            yield {"status": f"Extracting {spec.engine_badge}...", "percent": 86}
            staging_dir.mkdir(parents=True, exist_ok=True)
            self._extract_tar_bz2_safely(archive_path, staging_dir)
            archive_path.unlink(missing_ok=True)

            children = list(staging_dir.iterdir())
            content_root = children[0] if len(children) == 1 and children[0].is_dir() else staging_dir
            if _find_tokens(content_root) is None or _find_onnx(content_root, "encoder") is None:
                raise ValueError("Invalid ASR archive: missing encoder .onnx or tokens.txt")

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
        max_bytes = 1600 * 1024 * 1024
        max_entries = 5_000
        total_written = 0
        count = 0
        with tarfile.open(archive_path, "r:bz2") as tf:
            for member in tf.getmembers():
                count += 1
                if count > max_entries:
                    raise ValueError("ASR archive exceeded entry count limit.")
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
                                raise ValueError("ASR archive exceeded safety size limit.")
                            dst.write(buf)

    def transcribe_wav_bytes(
        self,
        wav_bytes: bytes,
        lang_hint: str = "auto",
        preferred_model_id: str | None = None,
    ) -> dict[str, Any]:
        if not self.sherpa_available:
            raise RuntimeError("NO_LOCAL_STT")
        pack = self.pick_installed_model(lang_hint, preferred_model_id)
        if pack is None:
            raise RuntimeError("NO_STT_MODEL_INSTALLED")

        samples, sr = decode_wav_to_16k_mono_floats(wav_bytes)
        if len(samples) < 1600:
            return {"text": "", "detected_lang": "", "engine": pack.engine_badge, "duration_ms": 0}

        t0 = time.perf_counter()
        whisper_lang = (
            lang_hint.split("-")[0].lower()
            if pack.kind == "whisper" and lang_hint and lang_hint != "auto"
            else ""
        )
        cache_key = f"{pack.id}:{whisper_lang}" if whisper_lang else pack.id

        with self._lock:
            if self._loaded_key != cache_key or self._loaded_rec is None:
                mdir = self.models_dir / pack.id
                tokens = _find_tokens(mdir)
                if tokens is None:
                    raise RuntimeError(f"Missing tokens.txt in {mdir}")
                if pack.kind == "nemo_transducer":
                    enc = _find_onnx(mdir, "encoder")
                    dec = _find_onnx(mdir, "decoder")
                    join = _find_onnx(mdir, "joiner")
                    if not (enc and dec and join):
                        raise RuntimeError(f"Missing transducer ONNX files in {mdir}")
                    self._loaded_rec = sherpa_onnx.OfflineRecognizer.from_transducer(
                        encoder=str(enc),
                        decoder=str(dec),
                        joiner=str(join),
                        tokens=str(tokens),
                        num_threads=4,
                        sample_rate=16000,
                        feature_dim=80,
                        decoding_method="greedy_search",
                        model_type="nemo_transducer",
                    )
                else:
                    enc = _find_onnx(mdir, "encoder")
                    dec = _find_onnx(mdir, "decoder")
                    if not (enc and dec):
                        raise RuntimeError(f"Missing Whisper ONNX files in {mdir}")
                    self._loaded_rec = sherpa_onnx.OfflineRecognizer.from_whisper(
                        encoder=str(enc),
                        decoder=str(dec),
                        tokens=str(tokens),
                        language=whisper_lang,
                        task="transcribe",
                        num_threads=4,
                    )
                self._loaded_key = cache_key

            stream = self._loaded_rec.create_stream()
            stream.accept_waveform(sr, samples)
            self._loaded_rec.decode_stream(stream)
            text = (stream.result.text or "").strip()
            det = (getattr(stream.result, "lang", "") or "").strip().lower()
            if not det and len(text) >= 3:
                det = detect_language(text).code

        dur_ms = int((time.perf_counter() - t0) * 1000)
        return {
            "text": text,
            "detected_lang": det,
            "engine": pack.engine_badge,
            "duration_ms": dur_ms,
        }
