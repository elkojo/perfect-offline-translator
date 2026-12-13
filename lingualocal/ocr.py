"""100% offline OCR for scanned image-only PDFs and image files using local Tesseract."""

from __future__ import annotations

import shutil
import subprocess
import tempfile
from pathlib import Path
from typing import Any

LANG_TO_TESS: dict[str, str] = {
    "en": "eng",
    "sk": "slk",
    "cs": "ces",
    "de": "deu",
    "fr": "fra",
    "fr-CA": "fra",
    "es": "spa",
    "es-MX": "spa",
    "it": "ita",
    "pl": "pol",
    "hu": "hun",
    "uk": "ukr",
    "ru": "rus",
    "pt": "por",
    "pt-BR": "por",
    "nl": "nld",
    "sv": "swe",
    "no": "nor",
    "da": "dan",
    "fi": "fin",
    "ro": "ron",
    "bg": "bul",
    "hr": "hrv",
    "sr": "srp_latn",
    "sl": "slv",
    "el": "ell",
    "tr": "tur",
    "lt": "lit",
    "lv": "lav",
    "et": "est",
    "ca": "cat",
    "is": "isl",
    "ar": "ara",
    "ar-EG": "ara",
    "he": "heb",
    "fa": "fas",
    "zh": "chi_sim",
    "zh-TW": "chi_tra",
    "ja": "jpn",
    "ko": "kor",
    "vi": "vie",
    "th": "tha",
    "id": "ind",
    "fil": "tgl",
    "hi": "hin",
    "bn": "ben",
    "ur": "urd",
    "ta": "tam",
    "te": "tel",
    "mr": "mar",
    "gu": "guj",
    "kn": "kan",
    "ml": "mal",
    "pa": "pan",
    "sw": "swa",
}

IMAGE_EXTENSIONS = {".png", ".jpg", ".jpeg", ".webp", ".bmp", ".tif", ".tiff"}


def to_tess_code(lang_code: str) -> str:
    clean = (lang_code or "").strip()
    if not clean or clean.lower() == "auto":
        return "eng"
    if clean in LANG_TO_TESS:
        return LANG_TO_TESS[clean]
    base = clean.split("-")[0].split("_")[0].lower()
    return LANG_TO_TESS.get(base, "eng")


def find_tesseract() -> str | None:
    return shutil.which("tesseract")


def list_tesseract_langs() -> list[str]:
    tb = find_tesseract()
    if not tb:
        return []
    try:
        proc = subprocess.run([tb, "--list-langs"], capture_output=True, text=True, timeout=5)
        lines = [ln.strip() for ln in proc.stdout.splitlines() if ln.strip()]
        return [ln for ln in lines if not ln.lower().startswith("list of available")]
    except Exception:
        return []


def ocr_status() -> dict[str, Any]:
    tb = find_tesseract()
    langs = list_tesseract_langs() if tb else []
    return {
        "available": tb is not None,
        "engine": "Tesseract OCR (100% offline)" if tb else None,
        "pdftoppm_available": shutil.which("pdftoppm") is not None,
        "languages": langs,
    }


def _resolve_installed_tess_langs(lang_hint: str) -> str:
    installed = set(list_tesseract_langs())
    wanted: list[str] = []
    if lang_hint and lang_hint != "auto":
        code = to_tess_code(lang_hint)
        if code in installed:
            wanted.append(code)
    if "eng" in installed and "eng" not in wanted:
        wanted.append("eng")
    if not wanted and installed:
        wanted.append(sorted(installed)[0])
    return "+".join(wanted) if wanted else "eng"


def ocr_image_bytes(image_bytes: bytes, lang_hint: str = "auto") -> str:
    """Run 100% offline Tesseract OCR on raw image bytes (PNG, JPEG, TIFF, WebP, BMP)."""
    tb = find_tesseract()
    if not tb:
        raise RuntimeError(
            "Scanned PDF/image requires local offline Tesseract OCR. "
            "Install it once: Linux `sudo apt install tesseract-ocr tesseract-ocr-slk`, "
            "macOS `brew install tesseract`, Windows `winget install UB-Mannheim.TesseractOCR`."
        )
    langs = _resolve_installed_tess_langs(lang_hint)
    with tempfile.NamedTemporaryFile(suffix=".img", delete=False) as tf:
        tf.write(image_bytes)
        tmp_path = Path(tf.name)
    try:
        proc = subprocess.run(
            [tb, str(tmp_path), "stdout", "-l", langs, "--psm", "3"],
            capture_output=True,
            timeout=90,
        )
        if proc.returncode != 0:
            err = proc.stderr.decode("utf-8", errors="replace").strip()
            raise RuntimeError(f"Offline Tesseract OCR failed: {err or proc.returncode}")
        return proc.stdout.decode("utf-8", errors="replace").strip()
    finally:
        tmp_path.unlink(missing_ok=True)


def ocr_pdf_page(pdf_bytes: bytes, page_num_1based: int, pypdf_page: Any, lang_hint: str = "auto") -> str:
    """Extract text from a scanned/image-only PDF page 100% offline via pdftoppm or embedded pypdf images + Tesseract."""
    pdftoppm = shutil.which("pdftoppm")
    if pdftoppm and find_tesseract():
        with tempfile.TemporaryDirectory() as tmpdir:
            pdf_path = Path(tmpdir) / "in.pdf"
            out_prefix = Path(tmpdir) / "page"
            pdf_path.write_bytes(pdf_bytes)
            proc = subprocess.run(
                [pdftoppm, "-png", "-r", "200", "-f", str(page_num_1based), "-l", str(page_num_1based), str(pdf_path), str(out_prefix)],
                capture_output=True,
                timeout=45,
            )
            if proc.returncode == 0:
                imgs = sorted(Path(tmpdir).glob("page*.png"))
                if imgs:
                    return ocr_image_bytes(imgs[0].read_bytes(), lang_hint=lang_hint)

    # Pure-Python fallback (zero poppler dependency): OCR embedded page images extracted directly by pypdf!
    texts: list[str] = []
    try:
        for img in getattr(pypdf_page, "images", []):
            raw = getattr(img, "data", b"")
            if raw and len(raw) > 256:
                txt = ocr_image_bytes(raw, lang_hint=lang_hint)
                if txt:
                    texts.append(txt)
    except RuntimeError:
        raise
    except Exception:
        pass
    return "\n\n".join(texts).strip()
