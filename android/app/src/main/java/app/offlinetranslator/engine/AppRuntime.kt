package app.offlinetranslator.engine

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.sync.Mutex
import app.offlinetranslator.data.LocalDatabase

/**
 * Process-wide singleton runtime shared between MainActivity and QuickTranslateActivity
 * so the floating highlight-to-translate popup reuses the already-loaded GGUF model & TTS
 * instantly with zero duplicate RAM usage.
 */
object AppRuntime {
    const val PREFS_NAME = "offlinetranslator_prefs"
    private const val LEGACY_PREFS_NAME = "lingualocal_prefs"
    private const val KEY_PREFS_MIGRATED = "_migrated_from_legacy_prefs"

    @Volatile
    private var initialized = false
    @Volatile
    private var prefsMigrated = false

    lateinit var db: LocalDatabase
        private set
    lateinit var modelManager: ModelManager
        private set
    lateinit var inferenceEngine: LocalInferenceEngine
        private set
    lateinit var ttsEngine: OfflineTtsEngine
        private set
    lateinit var sttEngine: OfflineSttEngine
        private set
    lateinit var ocrEngine: OfflineOcrEngine
        private set
    lateinit var docTranslator: DocumentTranslator
        private set

    val modelLoadMutex = Mutex()

    /**
     * Returns the app's SharedPreferences ("offlinetranslator_prefs"), transparently migrating
     * all pre-1.4.1 keys from the legacy preferences file on first launch after upgrade.
     */
    fun prefs(context: Context): SharedPreferences {
        val appCtx = context.applicationContext
        val target = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (!prefsMigrated) {
            synchronized(this) {
                if (!prefsMigrated) {
                    if (!target.getBoolean(KEY_PREFS_MIGRATED, false)) {
                        val legacy = appCtx.getSharedPreferences(LEGACY_PREFS_NAME, Context.MODE_PRIVATE)
                        val legacyAll = legacy.all
                        val editor = target.edit()
                        if (legacyAll.isNotEmpty() && target.all.isEmpty()) {
                            for ((k, v) in legacyAll) {
                                when (v) {
                                    is String -> editor.putString(k, v)
                                    is Boolean -> editor.putBoolean(k, v)
                                    is Int -> editor.putInt(k, v)
                                    is Long -> editor.putLong(k, v)
                                    is Float -> editor.putFloat(k, v)
                                    is Set<*> -> {
                                        @Suppress("UNCHECKED_CAST")
                                        editor.putStringSet(k, (v as Set<String>).toSet())
                                    }
                                }
                            }
                        }
                        editor.putBoolean(KEY_PREFS_MIGRATED, true).commit()
                    }
                    prefsMigrated = true
                }
            }
        }
        return target
    }

    fun ensureInit(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            val appCtx = context.applicationContext
            prefs(appCtx)
            NetworkGuard.init(appCtx)
            db = LocalDatabase(appCtx)
            modelManager = ModelManager(appCtx)
            inferenceEngine = LocalInferenceEngine(appCtx)
            ttsEngine = OfflineTtsEngine(appCtx)
            sttEngine = OfflineSttEngine(appCtx)
            ocrEngine = OfflineOcrEngine(appCtx)
            docTranslator = DocumentTranslator(appCtx, ocrEngine)
            initialized = true
        }
    }
}
