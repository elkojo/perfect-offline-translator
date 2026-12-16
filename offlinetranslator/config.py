"""Configuration, supported languages, tones, and recommended offline models."""

from __future__ import annotations

import os
import sys
from collections.abc import Mapping
from dataclasses import dataclass
from pathlib import Path

BASE_DIR = Path(getattr(sys, "_MEIPASS", Path(__file__).resolve().parent.parent))
STATIC_DIR = BASE_DIR / "static"


def detect_portable_root(
    executable_path: str | Path | None = None,
    *,
    frozen: bool | None = None,
    env: Mapping[str, str] | None = None,
) -> Path | None:
    """Detect self-contained Portable mode (e.g. Windows unzip-and-run ZIP or USB drive).

    Activated when:
    - OFFLINETRANSLATOR_PORTABLE_DIR is explicitly set, OR
    - running as a frozen executable with a `portable.txt` or `.portable` marker file
      in the executable's directory, OR
    - OFFLINETRANSLATOR_PORTABLE=1.
    """
    env_map = os.environ if env is None else env
    explicit_dir = (env_map.get("OFFLINETRANSLATOR_PORTABLE_DIR") or "").strip()
    if explicit_dir:
        return Path(explicit_dir).expanduser().resolve()

    is_frozen = getattr(sys, "frozen", False) if frozen is None else frozen
    exe_path = Path(sys.executable if executable_path is None else executable_path).resolve()
    exe_dir = exe_path.parent

    if is_frozen:
        if (exe_dir / "portable.txt").is_file() or (exe_dir / ".portable").is_file():
            return exe_dir

    if (env_map.get("OFFLINETRANSLATOR_PORTABLE") or "").strip() == "1":
        return exe_dir if is_frozen else Path.cwd().resolve()

    return None


def resolve_default_data_dir(
    *,
    portable_root: Path | None = None,
    frozen: bool | None = None,
    platform_name: str | None = None,
    env: Mapping[str, str] | None = None,
) -> Path:
    if portable_root is not None:
        return portable_root / "data"
    is_frozen = getattr(sys, "frozen", False) if frozen is None else frozen
    plat = sys.platform if platform_name is None else platform_name
    env_map = os.environ if env is None else env
    if is_frozen:
        if plat == "win32":
            return Path(env_map.get("LOCALAPPDATA", Path.home())) / "PerfectOfflineTranslator"
        if plat == "darwin":
            return Path.home() / "Library" / "Application Support" / "PerfectOfflineTranslator"
        return Path.home() / ".local" / "share" / "perfect-offline-translator"
    return Path(__file__).resolve().parent.parent / "data"


PORTABLE_ROOT: Path | None = detect_portable_root()
IS_PORTABLE: bool = PORTABLE_ROOT is not None


def _default_data_dir() -> Path:
    return resolve_default_data_dir(portable_root=PORTABLE_ROOT)


DATA_DIR = Path(
    os.environ.get("OFFLINETRANSLATOR_DATA_DIR")
    or os.environ.get("LINGUALOCAL_DATA_DIR")
    or _default_data_dir()
)
DB_PATH = DATA_DIR / "offlinetranslator.db"

DEFAULT_OLLAMA_HOST = (
    os.environ.get("OFFLINETRANSLATOR_OLLAMA_HOST")
    or os.environ.get("LINGUALOCAL_OLLAMA_HOST")
    or "http://127.0.0.1:11434"
)
DEFAULT_SERVER_HOST = (
    os.environ.get("OFFLINETRANSLATOR_HOST")
    or os.environ.get("LINGUALOCAL_HOST")
    or "127.0.0.1"
)
DEFAULT_SERVER_PORT = int(
    os.environ.get("OFFLINETRANSLATOR_PORT")
    or os.environ.get("LINGUALOCAL_PORT")
    or "8765"
)
ALLOW_NON_LOOPBACK = (
    os.environ.get("OFFLINETRANSLATOR_ALLOW_REMOTE_OLLAMA")
    or os.environ.get("LINGUALOCAL_ALLOW_REMOTE_OLLAMA")
    or "0"
) == "1"

PROJECT_INFO: dict[str, str] = {
    "website": "https://offlinetranslator.app",
    "github": "https://github.com/wilderko/perfect-offline-translator",
    "email": "info@offlinetranslator.app",
    "lightning_address": "liberationtravel@getalby.com",
    "lightning_lnurl": "LNURL1DP68GURN8GHJ7EM9W3SKCCNE9E3K7MF09EMK2MRV944KUMMHDCHKCMN4WFK8QTMVD93X2UNPW35K7MN5WFSHVETV05X2E7",
    "xmr_address": "85jbhNcDuhhC9YXUFFbcEaN38Gv42T4xwCoMPqxbhZC1jJBtVPcsAxXb1BTk7ZzZKdefHGF18BEdGiy1Z11uTv7G77YKjK5",
    "zec_address": "u1q5xmxesfqkkfxlg7vg4hywk6zvzuqlfnmwcve45a4h6a087g83x5c6uesg2dl25gvzeexqnun6t0flvph37wpry8ywjqqm7339j029nuyyvz8tdcdhdvcy2jyzaw4uyvy75ul9l0lhg00x4s9dvhm29l0kwttd0ge0f5f2urrg63hjtf",
}


@dataclass(frozen=True)
class Language:
    code: str
    bcp47: str
    name_en: str
    name_sk: str
    native: str


# All 55 official production-tier TranslateGemma languages & locales
LANGUAGES: tuple[Language, ...] = (
    Language("sk", "sk-SK", "Slovak", "Slovenčina", "Slovenčina"),
    Language("en", "en-US", "English", "Angličtina", "English"),
    Language("cs", "cs-CZ", "Czech", "Čeština", "Čeština"),
    Language("de", "de-DE", "German", "Nemčina", "Deutsch"),
    Language("fr", "fr-FR", "French", "Francúzština", "Français"),
    Language("fr-CA", "fr-CA", "French (Canada)", "Francúzština (Kanada)", "Français (Canada)"),
    Language("es", "es-ES", "Spanish", "Španielčina", "Español"),
    Language("es-MX", "es-MX", "Spanish (Mexico)", "Španielčina (Mexiko)", "Español (México)"),
    Language("it", "it-IT", "Italian", "Taliančina", "Italiano"),
    Language("pl", "pl-PL", "Polish", "Poľština", "Polski"),
    Language("hu", "hu-HU", "Hungarian", "Maďarčina", "Magyar"),
    Language("uk", "uk-UA", "Ukrainian", "Ukrajinčina", "Українська"),
    Language("ru", "ru-RU", "Russian", "Ruština", "Русский"),
    Language("pt", "pt-PT", "Portuguese (Europe)", "Portugalčina (Európa)", "Português"),
    Language("pt-BR", "pt-BR", "Portuguese (Brazil)", "Portugalčina (Brazília)", "Português (Brasil)"),
    Language("nl", "nl-NL", "Dutch", "Holandčina", "Nederlands"),
    Language("sv", "sv-SE", "Swedish", "Švédčina", "Svenska"),
    Language("no", "no-NO", "Norwegian", "Nórčina", "Norsk"),
    Language("da", "da-DK", "Danish", "Dánčina", "Dansk"),
    Language("fi", "fi-FI", "Finnish", "Fínčina", "Suomi"),
    Language("ro", "ro-RO", "Romanian", "Rumunčina", "Română"),
    Language("bg", "bg-BG", "Bulgarian", "Bulharčina", "Български"),
    Language("hr", "hr-HR", "Croatian", "Chorvátčina", "Hrvatski"),
    Language("sr", "sr-RS", "Serbian", "Srbčina", "Srpski"),
    Language("sl", "sl-SI", "Slovenian", "Slovinčina", "Slovenščina"),
    Language("el", "el-GR", "Greek", "Gréčtina", "Ελληνικά"),
    Language("tr", "tr-TR", "Turkish", "Turečtina", "Türkçe"),
    Language("lt", "lt-LT", "Lithuanian", "Litovčina", "Lietuvių"),
    Language("lv", "lv-LV", "Latvian", "Lotyština", "Latviešu"),
    Language("et", "et-EE", "Estonian", "Estónčina", "Eesti"),
    Language("ca", "ca-ES", "Catalan", "Katalánčina", "Català"),
    Language("is", "is-IS", "Icelandic", "Islandčina", "Íslenska"),
    Language("ar", "ar-SA", "Arabic", "Arabčina", "العربية"),
    Language("ar-EG", "ar-EG", "Arabic (Egypt)", "Arabčina (Egypt)", "العربية (مصر)"),
    Language("he", "he-IL", "Hebrew", "Hebrejčina", "עברית"),
    Language("fa", "fa-IR", "Persian", "Perzština", "فارسی"),
    Language("zh", "zh-CN", "Chinese (Simplified)", "Čínština (zjednodušená)", "简体中文"),
    Language("zh-TW", "zh-TW", "Chinese (Traditional)", "Čínština (tradičná)", "繁體中文"),
    Language("ja", "ja-JP", "Japanese", "Japončina", "日本語"),
    Language("ko", "ko-KR", "Korean", "Kórejčina", "한국어"),
    Language("vi", "vi-VN", "Vietnamese", "Vietnamčina", "Tiếng Việt"),
    Language("th", "th-TH", "Thai", "Thajčina", "ไทย"),
    Language("id", "id-ID", "Indonesian", "Indonézština", "Bahasa Indonesia"),
    Language("fil", "fil-PH", "Filipino", "Filipínčina", "Filipino"),
    Language("hi", "hi-IN", "Hindi", "Hindčina", "हिन्दी"),
    Language("bn", "bn-IN", "Bengali", "Bengálčina", "বাংলা"),
    Language("ur", "ur-PK", "Urdu", "Urdčina", "اردو"),
    Language("ta", "ta-IN", "Tamil", "Tamilčina", "தமிழ்"),
    Language("te", "te-IN", "Telugu", "Telugčina", "తెలుగు"),
    Language("mr", "mr-IN", "Marathi", "Maráthčina", "मराठी"),
    Language("gu", "gu-IN", "Gujarati", "Gudžarátčina", "ગુજરાતી"),
    Language("kn", "kn-IN", "Kannada", "Kannadčina", "ಕನ್ನಡ"),
    Language("ml", "ml-IN", "Malayalam", "Malajálamčina", "മലയാളം"),
    Language("pa", "pa-IN", "Punjabi", "Pandžábčina", "ਪੰਜਾਬੀ"),
    Language("sw", "sw-KE", "Swahili", "Svahilčina", "Kiswahili"),
)

LANGUAGES_BY_CODE: dict[str, Language] = {lang.code: lang for lang in LANGUAGES}
LANGUAGES_BY_CODE_LOWER: dict[str, Language] = {lang.code.lower(): lang for lang in LANGUAGES}


@dataclass(frozen=True)
class ToneProfile:
    id: str
    label_sk: str
    label_en: str
    description_sk: str
    prompt_instruction: str


TONES: tuple[ToneProfile, ...] = (
    ToneProfile(
        id="neutral",
        label_sk="Neutrálny (prirodzený)",
        label_en="Neutral (Natural)",
        description_sk="Prirodzený, plynulý preklad verný tónu originálu.",
        prompt_instruction=(
            "Preserve the exact register, tone, and intent of the original text. "
            "Produce natural, idiomatic prose in the target language rather than word-for-word calques."
        ),
    ),
    ToneProfile(
        id="formal",
        label_sk="Formálny (vykanie)",
        label_en="Formal",
        description_sk="Zdvorilý, oficiálny štýl; v slovenčine/nemčine/češtine používa vykanie.",
        prompt_instruction=(
            "Use a polite, formal, and professional register. Where the target language distinguishes "
            "formality (e.g., Slovak/Czech 'Vy', German 'Sie', French 'vous', Spanish 'usted'), "
            "consistently use the formal pronoun and verb forms."
        ),
    ),
    ToneProfile(
        id="informal",
        label_sk="Neformálny (tykanie)",
        label_en="Informal",
        description_sk="Priateľský, hovorový štýl; v slovenčine/nemčine/češtine používa tykanie.",
        prompt_instruction=(
            "Use a warm, conversational, informal register. Where the target language distinguishes "
            "formality (e.g., Slovak/Czech 'ty', German 'du', French 'tu', Spanish 'tú'), "
            "consistently use the informal pronoun and natural spoken phrasing."
        ),
    ),
    ToneProfile(
        id="business",
        label_sk="Biznis / E-mail",
        label_en="Business",
        description_sk="Jasná, vecná a kultivovaná firemná komunikácia.",
        prompt_instruction=(
            "Use clear, polished, concise business communication style suitable for executive emails, "
            "proposals, and client correspondence. Use formal address where appropriate."
        ),
    ),
    ToneProfile(
        id="technical",
        label_sk="Technický / IT",
        label_en="Technical / IT",
        description_sk="Presná odborná terminológia, zachováva identifikátory a technické výrazy.",
        prompt_instruction=(
            "Use precise technical and engineering terminology. Preserve software identifiers, "
            "API names, commands, file paths, and industry-standard technical terms accurately."
        ),
    ),
    ToneProfile(
        id="legal",
        label_sk="Právny / Zmluvný",
        label_en="Legal",
        description_sk="Presné právne formulácie bez domýšľania a skracovania.",
        prompt_instruction=(
            "Use accurate, unambiguous legal phrasing and strict semantic fidelity. "
            "Do not omit qualifiers, obligations, conditions, or legal distinctions."
        ),
    ),
    ToneProfile(
        id="literary",
        label_sk="Literárny / Kreatívny",
        label_en="Literary / Creative",
        description_sk="Plynulý štylistický preklad idiómov, metafor a kultúrnych odkazov.",
        prompt_instruction=(
            "Prioritize stylistic elegance, emotional resonance, rhythm, and cultural adaptation of "
            "idioms and metaphors so the text reads like it was originally written in the target language."
        ),
    ),
)

TONES_BY_ID: dict[str, ToneProfile] = {t.id: t for t in TONES}


@dataclass(frozen=True)
class RecommendedModel:
    name: str
    family: str
    size_label: str
    speed_tier: str
    quality_tier: str
    note_sk: str
    note_en: str


RECOMMENDED_OFFLINE_MODELS: tuple[RecommendedModel, ...] = (
    RecommendedModel(
        name="translategemma:4b",
        family="translategemma",
        size_label="~3.3 GB",
        speed_tier="ultra_fast",
        quality_tier="high",
        note_sk="Predvolený rýchly špecializovaný prekladač od Google (55 jazykov vrátane slovenčiny) — svižný aj na CPU bez GPU.",
        note_en="Default fast dedicated Google translator (55 languages incl. Slovak) — responsive even on CPU-only laptops.",
    ),
    RecommendedModel(
        name="translategemma:12b",
        family="translategemma",
        size_label="~8.1 GB",
        speed_tier="balanced",
        quality_tier="flagship",
        note_sk="Väčšia verzia TranslateGemma 12B pre vyššiu presnosť na náročných textoch (odporúčané s GPU alebo 16+ GB RAM; pomalšie na čistom CPU).",
        note_en="Larger TranslateGemma 12B variant for higher accuracy on complex texts (recommended with GPU or 16+ GB RAM; slower on CPU-only).",
    ),
    RecommendedModel(
        name="hf.co/tencent/Hy-MT3-1.8B-GGUF:Q4_K_M",
        family="hymt",
        size_label="~1.35 GB",
        speed_tier="ultra_fast",
        quality_tier="high",
        note_sk="Ultra-ľahký špecializovaný prekladač Tencent Hy-MT3 1.8B (102 jazykov vrátane slovenčiny a češtiny, Apache-2.0) — minimum RAM a blesková rýchlosť.",
        note_en="Ultra-lightweight dedicated Tencent Hy-MT3 1.8B translator (102 languages incl. Slovak & Czech, Apache-2.0) — minimal RAM and blazing speed.",
    ),
    RecommendedModel(
        name="translategemma:27b",
        family="translategemma",
        size_label="~17 GB",
        speed_tier="slow",
        quality_tier="max",
        note_sk="Najväčší špecializovaný TranslateGemma pre maximálnu presnosť pri dlhých dokumentoch (vyžaduje 24+ GB RAM).",
        note_en="Largest dedicated TranslateGemma for peak fidelity on long documents (24+ GB RAM).",
    ),
    RecommendedModel(
        name="huihui_ai/Qwen4-abliterated",
        family="qwen4",
        size_label="~23 GB (MoE 35B-A3B)",
        speed_tier="fast",
        quality_tier="flagship",
        note_sk="Voliteľný necenzurovaný kontextový LLM (3B aktívnych) — výborný na glosár, zložité inštrukcie a alternatívy/nuansy (vyžaduje najnovšiu Ollamu).",
        note_en="Optional uncensored contextual LLM (3B active MoE) — excels at glossary, custom instructions, and alternatives/nuances (requires latest Ollama).",
    ),
)


def get_language(code: str) -> Language:
    """Resolve a language code (exact, case-insensitive locale, or normalized prefix)."""
    norm = (code or "").strip()
    if norm in LANGUAGES_BY_CODE:
        return LANGUAGES_BY_CODE[norm]
    lower = norm.lower()
    if lower in LANGUAGES_BY_CODE_LOWER:
        return LANGUAGES_BY_CODE_LOWER[lower]
    prefix = lower.split("-")[0].split("_")[0]
    if prefix in LANGUAGES_BY_CODE_LOWER:
        return LANGUAGES_BY_CODE_LOWER[prefix]
    raise ValueError(f"Unsupported language code: {code!r}")
