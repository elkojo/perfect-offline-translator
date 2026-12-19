package app.offlinetranslator.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class HistoryItem(
    val id: Long,
    val sourceLang: String,
    val targetLang: String,
    val tone: String,
    val contextNote: String,
    val modelName: String,
    val sourceText: String,
    val translatedText: String,
    val durationMs: Long,
    val favorite: Boolean,
    val createdAt: String,
)

data class GlossaryItem(
    val id: Long,
    val sourceLang: String,
    val targetLang: String,
    val sourceTerm: String,
    val targetTerm: String,
    val enabled: Boolean,
)

class LocalDatabase(context: Context) : SQLiteOpenHelper(context, resolveDbNameWithMigration(context), null, 1) {

    companion object {
        private const val DB_NAME = "offlinetranslator.db"
        private const val LEGACY_DB_NAME = "lingualocal.db"

        private fun resolveDbNameWithMigration(context: Context): String {
            try {
                val target = context.getDatabasePath(DB_NAME)
                val legacy = context.getDatabasePath(LEGACY_DB_NAME)
                if (!target.exists() && legacy.exists()) {
                    target.parentFile?.mkdirs()
                    if (legacy.renameTo(target)) {
                        for (suffix in listOf("-wal", "-shm", "-journal")) {
                            val legacySide = java.io.File(legacy.path + suffix)
                            if (legacySide.exists()) {
                                legacySide.renameTo(java.io.File(target.path + suffix))
                            }
                        }
                    }
                }
            } catch (_: Throwable) {
            }
            return DB_NAME
        }
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE translation_memory (
                cache_key TEXT PRIMARY KEY,
                translated_text TEXT NOT NULL,
                updated_at TEXT NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE history (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                source_lang TEXT NOT NULL,
                target_lang TEXT NOT NULL,
                tone TEXT NOT NULL,
                context_note TEXT NOT NULL,
                model_name TEXT NOT NULL,
                source_text TEXT NOT NULL,
                translated_text TEXT NOT NULL,
                duration_ms INTEGER NOT NULL,
                favorite INTEGER NOT NULL DEFAULT 0,
                created_at TEXT NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE glossary (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                source_lang TEXT NOT NULL,
                target_lang TEXT NOT NULL,
                source_term TEXT NOT NULL,
                target_term TEXT NOT NULL,
                enabled INTEGER NOT NULL DEFAULT 1,
                UNIQUE(source_lang, target_lang, source_term)
            )
            """.trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    // ---- Translation Memory ----

    fun computeTmKey(
        text: String,
        sourceLang: String,
        targetLang: String,
        tone: String,
        contextNote: String,
        glossary: Map<String, String>,
        model: String,
    ): String {
        val raw = listOf(
            text, sourceLang, targetLang, tone, contextNote.trim(),
            glossary.entries.sortedBy { it.key }.joinToString("|") { "${it.key}=${it.value}" },
            model
        ).joinToString("\u001F")
        val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray())
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun lookupTm(cacheKey: String): String? {
        readableDatabase.rawQuery(
            "SELECT translated_text FROM translation_memory WHERE cache_key = ?",
            arrayOf(cacheKey)
        ).use { c ->
            return if (c.moveToFirst()) c.getString(0) else null
        }
    }

    fun saveTm(cacheKey: String, translatedText: String) {
        val cv = ContentValues().apply {
            put("cache_key", cacheKey)
            put("translated_text", translatedText)
            put("updated_at", nowIso())
        }
        writableDatabase.insertWithOnConflict(
            "translation_memory", null, cv, SQLiteDatabase.CONFLICT_REPLACE
        )
    }

    fun clearTm(): Int {
        return writableDatabase.delete("translation_memory", null, null)
    }

    // ---- History ----

    fun addHistory(
        sourceLang: String,
        targetLang: String,
        tone: String,
        contextNote: String,
        modelName: String,
        sourceText: String,
        translatedText: String,
        durationMs: Long,
    ): Long {
        val cv = ContentValues().apply {
            put("source_lang", sourceLang)
            put("target_lang", targetLang)
            put("tone", tone)
            put("context_note", contextNote)
            put("model_name", modelName)
            put("source_text", sourceText)
            put("translated_text", translatedText)
            put("duration_ms", durationMs)
            put("favorite", 0)
            put("created_at", nowIso())
        }
        return writableDatabase.insert("history", null, cv)
    }

    fun listHistory(query: String = "", favoritesOnly: Boolean = false, limit: Int = 80): List<HistoryItem> {
        val where = mutableListOf<String>()
        val args = mutableListOf<String>()
        if (favoritesOnly) where += "favorite = 1"
        if (query.isNotBlank()) {
            where += "(source_text LIKE ? OR translated_text LIKE ?)"
            val like = "%${query.trim()}%"
            args += like
            args += like
        }
        val whereClause = if (where.isEmpty()) "" else "WHERE ${where.joinToString(" AND ")}"
        val out = mutableListOf<HistoryItem>()
        readableDatabase.rawQuery(
            "SELECT id, source_lang, target_lang, tone, context_note, model_name, source_text, translated_text, duration_ms, favorite, created_at " +
                "FROM history $whereClause ORDER BY id DESC LIMIT $limit",
            args.toTypedArray()
        ).use { c ->
            while (c.moveToNext()) {
                out += HistoryItem(
                    id = c.getLong(0),
                    sourceLang = c.getString(1),
                    targetLang = c.getString(2),
                    tone = c.getString(3),
                    contextNote = c.getString(4),
                    modelName = c.getString(5),
                    sourceText = c.getString(6),
                    translatedText = c.getString(7),
                    durationMs = c.getLong(8),
                    favorite = c.getInt(9) == 1,
                    createdAt = c.getString(10),
                )
            }
        }
        return out
    }

    fun toggleFavorite(id: Long): Boolean {
        var next = false
        readableDatabase.rawQuery("SELECT favorite FROM history WHERE id = ?", arrayOf(id.toString())).use { c ->
            if (c.moveToFirst()) next = c.getInt(0) == 0
        }
        val cv = ContentValues().apply { put("favorite", if (next) 1 else 0) }
        writableDatabase.update("history", cv, "id = ?", arrayOf(id.toString()))
        return next
    }

    fun deleteHistory(id: Long) {
        writableDatabase.delete("history", "id = ?", arrayOf(id.toString()))
    }

    fun clearHistory(keepFavorites: Boolean = true): Int {
        return if (keepFavorites) {
            writableDatabase.delete("history", "favorite = 0", null)
        } else {
            writableDatabase.delete("history", null, null)
        }
    }

    // ---- Glossary ----

    fun listGlossary(): List<GlossaryItem> {
        val out = mutableListOf<GlossaryItem>()
        readableDatabase.rawQuery(
            "SELECT id, source_lang, target_lang, source_term, target_term, enabled FROM glossary ORDER BY source_term COLLATE NOCASE ASC",
            null
        ).use { c ->
            while (c.moveToNext()) {
                out += GlossaryItem(
                    id = c.getLong(0),
                    sourceLang = c.getString(1),
                    targetLang = c.getString(2),
                    sourceTerm = c.getString(3),
                    targetTerm = c.getString(4),
                    enabled = c.getInt(5) == 1,
                )
            }
        }
        return out
    }

    fun activeGlossaryMap(sourceLang: String, targetLang: String): Map<String, String> {
        val out = linkedMapOf<String, String>()
        readableDatabase.rawQuery(
            "SELECT source_term, target_term FROM glossary WHERE enabled = 1 AND (source_lang = ? OR source_lang = '*') AND (target_lang = ? OR target_lang = '*')",
            arrayOf(sourceLang, targetLang)
        ).use { c ->
            while (c.moveToNext()) {
                out[c.getString(0)] = c.getString(1)
            }
        }
        return out
    }

    fun upsertGlossary(sourceLang: String, targetLang: String, sourceTerm: String, targetTerm: String) {
        val s = sourceTerm.trim()
        val t = targetTerm.trim()
        if (s.isEmpty() || t.isEmpty()) return
        val cv = ContentValues().apply {
            put("source_lang", sourceLang)
            put("target_lang", targetLang)
            put("source_term", s)
            put("target_term", t)
            put("enabled", 1)
        }
        writableDatabase.insertWithOnConflict("glossary", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun toggleGlossary(id: Long, enabled: Boolean) {
        val cv = ContentValues().apply { put("enabled", if (enabled) 1 else 0) }
        writableDatabase.update("glossary", cv, "id = ?", arrayOf(id.toString()))
    }

    fun deleteGlossary(id: Long) {
        writableDatabase.delete("glossary", "id = ?", arrayOf(id.toString()))
    }

    private fun nowIso(): String =
        SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date())
}
