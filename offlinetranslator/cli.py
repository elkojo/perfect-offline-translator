"""Command-line interface for Perfect Offline Translator."""

from __future__ import annotations

import argparse
import sys
from pathlib import Path

from . import __version__
from .config import DEFAULT_SERVER_HOST, DEFAULT_SERVER_PORT, LANGUAGES, TONES
from .documents import translate_document
from .engine import TranslationEngine, TranslationRequest
from .ollama_client import OfflineViolationError, OllamaClient, OllamaConnectionError
from .server import run_server


def parse_glossary_args(items: list[str] | None) -> dict[str, str]:
    glossary: dict[str, str] = {}
    for item in items or []:
        if "=" not in item:
            raise ValueError(f"Glossary item must be 'source=target', got: {item!r}")
        k, v = item.split("=", 1)
        glossary[k.strip()] = v.strip()
    return glossary


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(
        prog="offlinetranslator",
        description="Perfect Offline Translator — 100% Offline Context-Aware Neural Translator",
    )
    parser.add_argument("text", nargs="*", help="Text to translate (or pipe via stdin)")
    parser.add_argument("-s", "--source", default="auto", help="Source language code (default: auto)")
    parser.add_argument("-t", "--target", default="sk", help="Target language code (default: sk)")
    parser.add_argument("-m", "--model", default=None, help="Local Ollama model name")
    parser.add_argument(
        "--tone",
        default="neutral",
        choices=[t.id for t in TONES],
        help="Tone/register profile (default: neutral)",
    )
    parser.add_argument("-c", "--context", default="", help="Contextual guidance (domain, audience, situation)")
    parser.add_argument(
        "-g",
        "--glossary",
        action="append",
        help="Inline glossary mapping 'source=target' (repeatable)",
    )
    parser.add_argument("--no-cache", action="store_true", help="Bypass local Translation Memory cache")
    parser.add_argument("--no-preserve-code", action="store_true", help="Do not protect inline code/URLs")
    parser.add_argument("--alternatives", action="store_true", help="Also generate alternative phrasings & nuances")
    parser.add_argument("-f", "--file", dest="file_path", help="Translate a document (.txt, .md, .docx, .odt, .pdf, .srt, .vtt)")
    parser.add_argument("-o", "--output", dest="output_path", help="Output path for document translation")
    parser.add_argument("--models", action="store_true", help="List available local offline Ollama models")
    parser.add_argument("--pull", metavar="MODEL", help="Download an offline model into local Ollama (e.g. translategemma:4b)")
    parser.add_argument("--languages", action="store_true", help="List supported language codes")
    parser.add_argument("--serve", action="store_true", help="Start the local web UI & REST API server")
    parser.add_argument("--gui", action="store_true", help="Launch the native GTK 4 Linux desktop app")
    parser.add_argument("--host", default=DEFAULT_SERVER_HOST, help="Server bind host (default: 127.0.0.1)")
    parser.add_argument("--port", type=int, default=DEFAULT_SERVER_PORT, help="Server port (default: 8765)")
    parser.add_argument("--version", action="version", version=f"Perfect Offline Translator {__version__}")

    args = parser.parse_args(argv)

    if args.languages:
        for lang in LANGUAGES:
            print(f"{lang.code:<6} {lang.name_en:<26} ({lang.native})")
        return 0

    if args.gui:
        from .linux_app import run_linux_gui
        return run_linux_gui()

    if args.serve:
        run_server(host=args.host, port=args.port)
        return 0

    client = OllamaClient()

    if args.models:
        try:
            models = client.list_models()
        except OllamaConnectionError as exc:
            print(f"Error: {exc}", file=sys.stderr)
            return 1
        print(f"{'MODEL':<28} {'SIZE':>8}  {'PARAMS':>7}  {'STATUS'}")
        print("-" * 74)
        for m in models:
            if m.is_cloud:
                status = f"BLOCKED (cloud: {m.remote_host or 'remote'})"
            elif m.is_embedding_only:
                status = "SKIPPED (embedding model)"
            elif m.is_translation_specialized:
                status = "OFFLINE READY (dedicated translator)"
            else:
                status = "OFFLINE READY (context LLM)"
            print(f"{m.name:<28} {m.size_gb:>6.2f}GB  {m.parameter_size:>7}  {status}")
        return 0

    if args.pull:
        print(f"Downloading offline model {args.pull!r} into local Ollama...")
        last_line = ""
        try:
            for ev in client.pull_model_stream(args.pull):
                pct = f" {ev['percent']}%" if ev.get("percent") is not None else ""
                line = f"  {ev.get('status', '')}{pct}"
                if line != last_line:
                    print(line)
                    last_line = line
            print(f"Done! {args.pull} is now available 100% offline.")
            return 0
        except (OfflineViolationError, OllamaConnectionError) as exc:
            print(f"Error: {exc}", file=sys.stderr)
            return 1

    engine = TranslationEngine(ollama=client)

    # Document mode
    if args.file_path:
        src_path = Path(args.file_path)
        if not src_path.exists():
            print(f"Error: File not found: {src_path}", file=sys.stderr)
            return 1

        def _cb(cur: int, total: int, msg: str) -> None:
            print(f"[{cur}/{total}] {msg}", file=sys.stderr)

        try:
            res = translate_document(
                engine,
                filename=src_path.name,
                content=src_path.read_bytes(),
                source_lang=args.source,
                target_lang=args.target,
                model=args.model,
                tone=args.tone,
                context_note=args.context,
                preserve_code=not args.no_preserve_code,
                progress_cb=_cb,
            )
            out_path = Path(args.output_path) if args.output_path else src_path.with_name(res.output_filename)
            out_path.write_bytes(res.output_bytes)
            print(
                f"Saved translated document: {out_path} "
                f"({res.source_lang} -> {res.target_lang}, {res.units_translated} units, model={res.model})",
                file=sys.stderr,
            )
            return 0
        except (OfflineViolationError, OllamaConnectionError, ValueError) as exc:
            print(f"Error: {exc}", file=sys.stderr)
            return 1

    # Text / stdin mode
    if args.text:
        input_text = " ".join(args.text)
    elif not sys.stdin.isatty():
        input_text = sys.stdin.read()
    else:
        parser.print_help()
        return 0

    try:
        inline_glossary = parse_glossary_args(args.glossary)
        req = TranslationRequest(
            text=input_text,
            source_lang=args.source,
            target_lang=args.target,
            model=args.model,
            tone=args.tone,
            context_note=args.context,
            glossary=inline_glossary or None,
            preserve_code=not args.no_preserve_code,
            use_cache=not args.no_cache,
        )
        final_res = None
        for ev in engine.translate_stream(req):
            if ev["type"] == "token":
                sys.stdout.write(ev["text"])
                sys.stdout.flush()
            elif ev["type"] == "done":
                final_res = ev["result"]
        print()

        if final_res:
            cache_note = " | cached" if final_res.get("from_cache") else f" | {final_res.get('tokens_per_sec', 0)} tok/s"
            print(
                f"[{final_res['source_lang']} -> {final_res['target_lang']} | {final_res['model']} | "
                f"{final_res['duration_ms']} ms{cache_note}]",
                file=sys.stderr,
            )

        if args.alternatives and final_res and final_res.get("translated_text"):
            print("\n--- Alternatives & Contextual Nuances ---", file=sys.stderr)
            alt = engine.analyze_alternatives(
                source_text=input_text,
                primary_translation=final_res["translated_text"],
                source_lang=final_res["source_lang"],
                target_lang=final_res["target_lang"],
                model=final_res["model"],
                context_note=args.context,
            )
            for item in alt.get("alternatives", []):
                print(f"• [{item.get('style', 'Alt')}] {item.get('translation', '')}")
            for n in alt.get("nuances", []):
                print(f"  ↳ {n.get('source_phrase', '')}: {n.get('explanation', '')}")
        return 0
    except (OfflineViolationError, OllamaConnectionError, ValueError) as exc:
        print(f"Error: {exc}", file=sys.stderr)
        return 1


if __name__ == "__main__":
    raise SystemExit(main())
