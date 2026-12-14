"""SQLite local storage for Translation Memory, History, Glossaries, and Context Presets."""

from __future__ import annotations

import csv
import hashlib
import io
import json
import os
import sqlite3
from contextlib import contextmanager
from datetime import datetime, timezone
from pathlib import Path
from typing import Any, Iterator

from .config import DB_PATH


class LocalStorage:
    """Thread-safe local SQLite store (100% on-disk, zero network)."""

    def __init__(self, db_path: Path | str = DB_PATH) -> None:
        self.db_path = Path(db_path)
        self.db_path.parent.mkdir(parents=True, exist_ok=True)
        self._migrate_legacy_db_if_needed()
        self._init_schema()
        if os.name == "posix" and self.db_path.exists():
            try:
                os.chmod(self.db_path, 0o600)
            except OSError:
                pass

    def _migrate_legacy_db_if_needed(self) -> None:
        """Seamlessly migrate legacy pre-1.4.1 database file without losing history/glossary."""
        if self.db_path.name != "offlinetranslator.db" or self.db_path.exists():
            return
        legacy = self.db_path.parent / "lingualocal.db"
        if not legacy.exists():
            return
        try:
            legacy.rename(self.db_path)
            for suffix in ("-wal", "-shm", "-journal"):
                legacy_side = Path(f"{legacy}{suffix}")
                if legacy_side.exists():
                    legacy_side.rename(Path(f"{self.db_path}{suffix}"))
        except OSError:
            pass

    @contextmanager
    def _connect(self) -> Iterator[sqlite3.Connection]:
        conn = sqlite3.connect(str(self.db_path), timeout=15.0)
        conn.row_factory = sqlite3.Row
        conn.execute("PRAGMA journal_mode=WAL")
        conn.execute("PRAGMA foreign_keys=ON")
        try:
            with conn:
                yield conn
        finally:
            conn.close()

    def _init_schema(self) -> None:
        with self._connect() as conn:
            conn.executescript(
                """
                CREATE TABLE IF NOT EXISTS translation_memory (
                    cache_key TEXT PRIMARY KEY,
                    source_lang TEXT NOT NULL,
                    target_lang TEXT NOT NULL,
                    tone TEXT NOT NULL,
                    model TEXT NOT NULL,
                    source_text TEXT NOT NULL,
                    translated_text TEXT NOT NULL,
                    hits INTEGER NOT NULL DEFAULT 1,
                    updated_at TEXT NOT NULL
                );

                CREATE TABLE IF NOT EXISTS history (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    source_lang TEXT NOT NULL,
                    target_lang TEXT NOT NULL,
                    detected_lang TEXT,
                    tone TEXT NOT NULL DEFAULT 'neutral',
                    context_note TEXT NOT NULL DEFAULT '',
                    model TEXT NOT NULL,
                    source_text TEXT NOT NULL,
                    translated_text TEXT NOT NULL,
                    duration_ms INTEGER DEFAULT 0,
                    tokens_per_sec REAL DEFAULT 0.0,
                    favorite INTEGER NOT NULL DEFAULT 0,
                    created_at TEXT NOT NULL
                );

                CREATE INDEX IF NOT EXISTS idx_history_created ON history(created_at DESC);

                CREATE TABLE IF NOT EXISTS glossary_entries (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    source_lang TEXT NOT NULL,
                    target_lang TEXT NOT NULL,
                    source_term TEXT NOT NULL,
                    target_term TEXT NOT NULL,
                    note TEXT NOT NULL DEFAULT '',
                    enabled INTEGER NOT NULL DEFAULT 1,
                    created_at TEXT NOT NULL,
                    UNIQUE(source_lang, target_lang, source_term)
                );

                CREATE TABLE IF NOT EXISTS context_presets (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    name TEXT NOT NULL UNIQUE,
                    tone TEXT NOT NULL DEFAULT 'neutral',
                    context_note TEXT NOT NULL,
                    created_at TEXT NOT NULL
                );
                """
            )
            # Seed useful built-in context presets in English if empty (and migrate untouched legacy Slovak seeds)
            builtin_defaults = [
                (
                    "IT / Docs",
                    "technical",
                    "Technical software documentation. Keep function names, API endpoints, and standard IT terminology accurate and natural.",
                    "IT / Dokumentácia",
                ),
                (
                    "Business Email (Formal)",
                    "business",
                    "Official business communication with a client. Polite, concise, and professional formal register.",
                    "Biznis e-mail (vykanie)",
                ),
                (
                    "Legal Contract",
                    "legal",
                    "Contractual or legal document. Maintain strict precision of obligations, clauses, and terminology without simplifying.",
                    "Právna zmluva",
                ),
                (
                    "Games / Dialogue (Informal)",
                    "informal",
                    "Natural conversational dialogue between characters in a game or film. Preserve emotion, slang, and pacing.",
                    "Hry / Dialóg (tykanie)",
                ),
            ]
            count = conn.execute("SELECT COUNT(*) FROM context_presets").fetchone()[0]
            if count == 0:
                now = _utc_now()
                conn.executemany(
                    "INSERT OR IGNORE INTO context_presets (name, tone, context_note, created_at) VALUES (?, ?, ?, ?)",
                    [(n, t, c, now) for n, t, c, _legacy in builtin_defaults],
                )
            else:
                for en_name, tone, en_note, legacy_sk_name in builtin_defaults:
                    conn.execute(
                        "UPDATE context_presets SET name = ?, context_note = ? WHERE name = ?",
                        (en_name, en_note, legacy_sk_name),
                    )

    # ---- Translation Memory ----

    @staticmethod
    def compute_tm_key(
        source_text: str,
        source_lang: str,
        target_lang: str,
        tone: str,
        context_note: str,
        glossary: dict[str, str] | None,
        model: str,
        preserve_code: bool,
    ) -> str:
        payload = json.dumps(
            {
                "t": source_text,
                "s": source_lang,
                "d": target_lang,
                "tone": tone,
                "ctx": context_note.strip(),
                "g": sorted((glossary or {}).items()),
                "m": model,
                "pc": preserve_code,
            },
            ensure_ascii=False,
            sort_keys=True,
        )
        return hashlib.sha256(payload.encode("utf-8")).hexdigest()

    def tm_lookup(self, cache_key: str) -> str | None:
        with self._connect() as conn:
            row = conn.execute(
                "SELECT translated_text FROM translation_memory WHERE cache_key = ?",
                (cache_key,),
            ).fetchone()
            if not row:
                return None
            conn.execute(
                "UPDATE translation_memory SET hits = hits + 1, updated_at = ? WHERE cache_key = ?",
                (_utc_now(), cache_key),
            )
            return str(row["translated_text"])

    def tm_save(
        self,
        cache_key: str,
        source_lang: str,
        target_lang: str,
        tone: str,
        model: str,
        source_text: str,
        translated_text: str,
    ) -> None:
        with self._connect() as conn:
            conn.execute(
                """
                INSERT INTO translation_memory
                    (cache_key, source_lang, target_lang, tone, model, source_text, translated_text, hits, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, 1, ?)
                ON CONFLICT(cache_key) DO UPDATE SET
                    translated_text = excluded.translated_text,
                    hits = translation_memory.hits + 1,
                    updated_at = excluded.updated_at
                """,
                (
                    cache_key,
                    source_lang,
                    target_lang,
                    tone,
                    model,
                    source_text,
                    translated_text,
                    _utc_now(),
                ),
            )

    def tm_clear(self) -> int:
        with self._connect() as conn:
            cur = conn.execute("DELETE FROM translation_memory")
            return cur.rowcount

    # ---- History ----

    def add_history(
        self,
        *,
        source_lang: str,
        target_lang: str,
        detected_lang: str | None,
        tone: str,
        context_note: str,
        model: str,
        source_text: str,
        translated_text: str,
        duration_ms: int = 0,
        tokens_per_sec: float = 0.0,
    ) -> int:
        with self._connect() as conn:
            cur = conn.execute(
                """
                INSERT INTO history
                    (source_lang, target_lang, detected_lang, tone, context_note, model,
                     source_text, translated_text, duration_ms, tokens_per_sec, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                (
                    source_lang,
                    target_lang,
                    detected_lang,
                    tone,
                    context_note,
                    model,
                    source_text,
                    translated_text,
                    duration_ms,
                    tokens_per_sec,
                    _utc_now(),
                ),
            )
            return int(cur.lastrowid)

    def list_history(
        self,
        *,
        query: str = "",
        favorites_only: bool = False,
        limit: int = 50,
    ) -> list[dict[str, Any]]:
        sql = "SELECT * FROM history WHERE 1=1"
        params: list[Any] = []
        if favorites_only:
            sql += " AND favorite = 1"
        if query.strip():
            like = f"%{query.strip()}%"
            sql += " AND (source_text LIKE ? OR translated_text LIKE ?)"
            params.extend([like, like])
        sql += " ORDER BY id DESC LIMIT ?"
        params.append(limit)
        with self._connect() as conn:
            rows = conn.execute(sql, params).fetchall()
            return [dict(r) for r in rows]

    def toggle_favorite(self, entry_id: int) -> bool:
        with self._connect() as conn:
            row = conn.execute("SELECT favorite FROM history WHERE id = ?", (entry_id,)).fetchone()
            if not row:
                raise KeyError(f"History entry {entry_id} not found")
            new_val = 0 if row["favorite"] else 1
            conn.execute("UPDATE history SET favorite = ? WHERE id = ?", (new_val, entry_id))
            return bool(new_val)

    def delete_history(self, entry_id: int) -> None:
        with self._connect() as conn:
            conn.execute("DELETE FROM history WHERE id = ?", (entry_id,))

    def clear_history(self, keep_favorites: bool = True) -> int:
        with self._connect() as conn:
            if keep_favorites:
                cur = conn.execute("DELETE FROM history WHERE favorite = 0")
            else:
                cur = conn.execute("DELETE FROM history")
            return cur.rowcount

    # ---- Glossaries ----

    def list_glossary(
        self,
        source_lang: str | None = None,
        target_lang: str | None = None,
        enabled_only: bool = False,
    ) -> list[dict[str, Any]]:
        sql = "SELECT * FROM glossary_entries WHERE 1=1"
        params: list[Any] = []
        if source_lang:
            sql += " AND (source_lang = ? OR source_lang = '*')"
            params.append(source_lang)
        if target_lang:
            sql += " AND (target_lang = ? OR target_lang = '*')"
            params.append(target_lang)
        if enabled_only:
            sql += " AND enabled = 1"
        sql += " ORDER BY source_term COLLATE NOCASE ASC"
        with self._connect() as conn:
            return [dict(r) for r in conn.execute(sql, params).fetchall()]

    def get_active_glossary_map(self, source_lang: str, target_lang: str) -> dict[str, str]:
        rows = self.list_glossary(source_lang=source_lang, target_lang=target_lang, enabled_only=True)
        return {r["source_term"]: r["target_term"] for r in rows}

    def upsert_glossary(
        self,
        source_lang: str,
        target_lang: str,
        source_term: str,
        target_term: str,
        note: str = "",
        enabled: bool = True,
    ) -> dict[str, Any]:
        st = source_term.strip()
        tt = target_term.strip()
        if not st or not tt:
            raise ValueError("Source term and target term must be non-empty.")
        with self._connect() as conn:
            conn.execute(
                """
                INSERT INTO glossary_entries
                    (source_lang, target_lang, source_term, target_term, note, enabled, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT(source_lang, target_lang, source_term) DO UPDATE SET
                    target_term = excluded.target_term,
                    note = excluded.note,
                    enabled = excluded.enabled
                """,
                (source_lang, target_lang, st, tt, note.strip(), int(enabled), _utc_now()),
            )
            row = conn.execute(
                "SELECT * FROM glossary_entries WHERE source_lang = ? AND target_lang = ? AND source_term = ?",
                (source_lang, target_lang, st),
            ).fetchone()
            return dict(row)

    def delete_glossary(self, entry_id: int) -> None:
        with self._connect() as conn:
            conn.execute("DELETE FROM glossary_entries WHERE id = ?", (entry_id,))

    def toggle_glossary(self, entry_id: int, enabled: bool) -> None:
        with self._connect() as conn:
            conn.execute(
                "UPDATE glossary_entries SET enabled = ? WHERE id = ?", (int(enabled), entry_id)
            )

    def import_glossary_csv(
        self, csv_text: str, source_lang: str, target_lang: str
    ) -> int:
        reader = csv.reader(io.StringIO(csv_text.strip()))
        imported = 0
        for row in reader:
            if not row or len(row) < 2:
                continue
            src_term = row[0].strip()
            tgt_term = row[1].strip()
            if src_term.lower() in {"source", "source_term", "zdroj"} and imported == 0:
                continue
            note = row[2].strip() if len(row) > 2 else ""
            if src_term and tgt_term:
                self.upsert_glossary(source_lang, target_lang, src_term, tgt_term, note)
                imported += 1
        return imported

    def export_glossary_csv(
        self, source_lang: str | None = None, target_lang: str | None = None
    ) -> str:
        rows = self.list_glossary(source_lang=source_lang, target_lang=target_lang)
        buf = io.StringIO()
        writer = csv.writer(buf)
        writer.writerow(["source_term", "target_term", "note", "source_lang", "target_lang"])
        for r in rows:
            writer.writerow(
                [r["source_term"], r["target_term"], r["note"], r["source_lang"], r["target_lang"]]
            )
        return buf.getvalue()

    # ---- Context Presets ----

    def list_presets(self) -> list[dict[str, Any]]:
        with self._connect() as conn:
            return [
                dict(r)
                for r in conn.execute("SELECT * FROM context_presets ORDER BY id ASC").fetchall()
            ]

    def save_preset(self, name: str, tone: str, context_note: str) -> dict[str, Any]:
        with self._connect() as conn:
            conn.execute(
                """
                INSERT INTO context_presets (name, tone, context_note, created_at)
                VALUES (?, ?, ?, ?)
                ON CONFLICT(name) DO UPDATE SET
                    tone = excluded.tone,
                    context_note = excluded.context_note
                """,
                (name.strip(), tone, context_note.strip(), _utc_now()),
            )
            row = conn.execute(
                "SELECT * FROM context_presets WHERE name = ?", (name.strip(),)
            ).fetchone()
            return dict(row)

    def delete_preset(self, preset_id: int) -> None:
        with self._connect() as conn:
            conn.execute("DELETE FROM context_presets WHERE id = ?", (preset_id,))

    def stats(self) -> dict[str, int]:
        with self._connect() as conn:
            return {
                "history_count": conn.execute("SELECT COUNT(*) FROM history").fetchone()[0],
                "favorites_count": conn.execute("SELECT COUNT(*) FROM history WHERE favorite = 1").fetchone()[0],
                "tm_entries": conn.execute("SELECT COUNT(*) FROM translation_memory").fetchone()[0],
                "glossary_entries": conn.execute("SELECT COUNT(*) FROM glossary_entries").fetchone()[0],
            }


def _utc_now() -> str:
    return datetime.now(timezone.utc).isoformat(timespec="seconds")
