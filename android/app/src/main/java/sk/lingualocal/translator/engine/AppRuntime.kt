package sk.lingualocal.translator.engine

import android.content.Context
import kotlinx.coroutines.sync.Mutex
import sk.lingualocal.translator.data.LocalDatabase

/**
 * Process-wide singleton runtime shared between MainActivity and QuickTranslateActivity
 * so the floating highlight-to-translate popup reuses the already-loaded GGUF model & TTS
 * instantly with zero duplicate RAM usage.
 */
object AppRuntime {
    @Volatile
    private var initialized = false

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

    fun ensureInit(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            val appCtx = context.applicationContext
            NetworkGuard.init(appCtx)
            db = LocalDatabase(appCtx)
            modelManager = ModelManager(appCtx)
            inferenceEngine = LocalInferenceEngine()
            ttsEngine = OfflineTtsEngine(appCtx)
            sttEngine = OfflineSttEngine(appCtx)
            ocrEngine = OfflineOcrEngine(appCtx)
            docTranslator = DocumentTranslator(appCtx, ocrEngine)
            initialized = true
        }
    }
}
