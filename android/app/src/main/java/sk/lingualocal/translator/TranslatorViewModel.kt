package sk.lingualocal.translator

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import sk.lingualocal.translator.data.GlossaryItem
import sk.lingualocal.translator.data.HistoryItem
import sk.lingualocal.translator.data.LocalDatabase
import sk.lingualocal.translator.engine.AndroidDocResult
import sk.lingualocal.translator.engine.DeviceBenchmarkReport
import sk.lingualocal.translator.engine.DeviceProfiler
import sk.lingualocal.translator.engine.DocumentTranslator
import sk.lingualocal.translator.engine.DownloadBus
import sk.lingualocal.translator.engine.EngineMode
import sk.lingualocal.translator.engine.LanguageCatalog
import sk.lingualocal.translator.engine.LanguageDetector
import sk.lingualocal.translator.engine.LocalGgufFile
import sk.lingualocal.translator.engine.LocalInferenceEngine
import sk.lingualocal.translator.engine.ModelDownloadService
import sk.lingualocal.translator.engine.ModelManager
import sk.lingualocal.translator.engine.OfflineTtsEngine
import sk.lingualocal.translator.engine.PromptBuilder
import sk.lingualocal.translator.engine.PromptRequest
import sk.lingualocal.translator.engine.RecommendedGguf
import sk.lingualocal.translator.engine.StreamEvent
import sk.lingualocal.translator.engine.TtsVoicePack
import sk.lingualocal.translator.ui.AppStringsCatalog

data class AlternativeItem(val style: String, val translation: String)
data class NuanceItem(val sourcePhrase: String, val explanation: String)
data class PendingVoiceDownloadPrompt(
    val pack: TtsVoicePack,
    val langCode: String,
    val textToSpeak: String,
    val speakTag: String,
)

data class TranslatorUiState(
    val uiLang: String = "auto",
    val sourceText: String = "",
    val translatedText: String = "",
    val lastTranslatedSource: String = "",
    val sourceLang: String = "auto",
    val targetLang: String = "en",
    val detectedLang: String? = null,
    val detectedConfidence: Float = 0f,
    val toneId: String = "neutral",
    val contextNote: String = "",
    val preserveCode: Boolean = true,
    val isTranslating: Boolean = false,
    val statusLine: String = "Ready (100% offline)",
    val errorMessage: String? = null,
    val lastHistoryId: Long? = null,
    val lastIsFavorite: Boolean = false,
    val appliedGlossaryCount: Int = 0,
    val alternatives: List<AlternativeItem> = emptyList(),
    val nuances: List<NuanceItem> = emptyList(),
    val isLoadingAlternatives: Boolean = false,
    // Engine & models
    val engineMode: EngineMode = EngineMode.ON_DEVICE_GGUF,
    val installedModels: List<LocalGgufFile> = emptyList(),
    val activeModelPath: String? = null,
    val isLoadingModel: Boolean = false,
    val downloadingModelId: String? = null,
    val downloadProgress: Float = 0f,
    val downloadLabel: String = "",
    val isAutoDownload: Boolean = false,
    val deviceReport: DeviceBenchmarkReport? = null,
    val deviceRamGb: Double = 8.0,
    val recommendedAutoTitle: String = "",
    val lanServerUrl: String = "http://192.168.1.100:8765",
    val lanModelName: String = "huihui_ai/Qwen4-abliterated",
    // Documents tab
    val selectedDocUri: Uri? = null,
    val selectedDocName: String = "",
    val isTranslatingDoc: Boolean = false,
    val docProgress: Float = 0f,
    val docProgressLabel: String = "",
    val docResult: AndroidDocResult? = null,
    val docError: String? = null,
    // Offline Neural TTS
    val isSpeaking: Boolean = false,
    val speakingTag: String? = null,
    val speakingEngineLabel: String = "",
    val installedVoiceIds: Set<String> = emptySet(),
    val preferredTtsVoices: Map<String, String> = emptyMap(),
    val pendingVoicePrompt: PendingVoiceDownloadPrompt? = null,
    val downloadingVoiceId: String? = null,
    val voiceDownloadProgress: Float = 0f,
    val voiceDownloadLabel: String = "",
    // Data tabs
    val glossary: List<GlossaryItem> = emptyList(),
    val history: List<HistoryItem> = emptyList(),
    val historyQuery: String = "",
    val historyFavoritesOnly: Boolean = false,
)

class TranslatorViewModel(app: Application) : AndroidViewModel(app) {
    private val prefs = app.getSharedPreferences("lingualocal_prefs", Context.MODE_PRIVATE)
    private val db = LocalDatabase(app)
    private val modelManager = ModelManager(app)
    private val docTranslator = DocumentTranslator(app)
    private val engine = LocalInferenceEngine()
    private val ttsEngine = OfflineTtsEngine(app)

    private val _ui = MutableStateFlow(
        run {
            val savedUiLang = prefs.getString("ui_lang", "auto") ?: "auto"
            TranslatorUiState(
                uiLang = savedUiLang,
                statusLine = AppStringsCatalog.resolve(savedUiLang).readyOffline,
                sourceLang = prefs.getString("source_lang", "auto") ?: "auto",
                targetLang = prefs.getString("target_lang", if (java.util.Locale.getDefault().language == "en") "es" else "en") ?: "en",
                toneId = prefs.getString("tone", "neutral") ?: "neutral",
                engineMode = EngineMode.valueOf(
                    prefs.getString("engine_mode", EngineMode.ON_DEVICE_GGUF.name)
                        ?: EngineMode.ON_DEVICE_GGUF.name
                ),
                lanServerUrl = prefs.getString("lan_url", "http://192.168.1.100:8765") ?: "http://192.168.1.100:8765",
                lanModelName = prefs.getString("lan_model", "translategemma:12b") ?: "translategemma:12b",
                preferredTtsVoices = loadPreferredTtsVoices(prefs),
            )
        }
    )
    val ui: StateFlow<TranslatorUiState> = _ui.asStateFlow()

    private val modelLoadMutex = Mutex()
    private var translateJob: Job? = null
    private var docJob: Job? = null
    private var downloadJob: Job? = null
    private var ttsJob: Job? = null
    private var voiceDownloadJob: Job? = null

    init {
        val report = DeviceProfiler.evaluate(app, modelManager.modelsDir)
        _ui.update {
            it.copy(
                deviceReport = report,
                deviceRamGb = report.totalRamGb,
                recommendedAutoTitle = report.recommendedModel.title,
            )
        }

        refreshInstalledModels()
        refreshInstalledVoices()
        refreshGlossary()
        refreshHistory()
        observeDownloadService()

        val installed = _ui.value.installedModels
        if (installed.isNotEmpty() && _ui.value.engineMode == EngineMode.ON_DEVICE_GGUF) {
            ensureModelReadyInBackground()
        } else if (installed.isEmpty() && _ui.value.engineMode == EngineMode.ON_DEVICE_GGUF) {
            // Automatic first-launch download matched to actual hardware benchmark tier
            val dismissed = prefs.getBoolean("auto_download_dismissed", false)
            if (!dismissed && !DownloadBus.state.value.active) {
                downloadRecommendedModel(report.recommendedModel, isAuto = true)
            }
        }
    }

    /**
     * Picks which installed model should be active by default:
     * - If only 1 model is installed: always pick it automatically.
     * - If multiple models are installed: respect an explicit user 'Switch' choice;
     *   otherwise automatically pick the highest-quality model that fits available RAM.
     */
    private fun pickPreferredModel(installed: List<LocalGgufFile>): LocalGgufFile? {
        if (installed.isEmpty()) return null
        if (installed.size == 1) return installed.first()

        val explicitPath = prefs.getString("user_explicit_model_path", null)
        if (explicitPath != null) {
            installed.firstOrNull { it.path == explicitPath }?.let { return it }
        }

        val totalRam = modelManager.getDeviceTotalRamBytes()
        val maxSafeModelBytes = (totalRam * 0.42).toLong()
        fun qualityRank(file: LocalGgufFile): Int {
            val low = file.name.lowercase()
            return when {
                low.contains("translategemma-4b") && low.contains("q6") -> 100
                low.contains("translategemma-4b") && low.contains("q5") -> 95
                low.contains("translategemma-4b") && low.contains("q4") -> 90
                low.contains("translategemma-12b") -> 110
                low.contains("translategemma") -> 85
                low.contains("qwen") && low.contains("4b") -> 75
                low.contains("qwen") && low.contains("2b") -> 60
                else -> 70
            }
        }

        val sorted = installed.sortedWith(
            compareByDescending<LocalGgufFile> { qualityRank(it) }
                .thenByDescending { it.sizeBytes }
        )
        // Prefer the best model that safely fits within the device's total RAM budget (useMmap=true lets Android evict cached background apps)
        val ramSafe = sorted.firstOrNull { f -> f.sizeBytes <= maxSafeModelBytes }
        return ramSafe ?: sorted.first()
    }

    fun onAppResumed() {
        refreshInstalledModels()
        ensureModelReadyInBackground()
    }

    fun ensureModelReadyInBackground() {
        val cur = _ui.value
        if (cur.engineMode != EngineMode.ON_DEVICE_GGUF) return
        if (cur.activeModelPath != null && engine.currentLoadedPath == cur.activeModelPath) return
        if (cur.isLoadingModel) return
        if (cur.installedModels.isEmpty()) return
        viewModelScope.launch {
            ensureModelLoaded(targetFile = null, isExplicitSwitch = false)
        }
    }

    private suspend fun ensureModelLoaded(
        targetFile: LocalGgufFile? = null,
        isExplicitSwitch: Boolean = false,
    ): Boolean = modelLoadMutex.withLock {
        if (_ui.value.engineMode != EngineMode.ON_DEVICE_GGUF) return@withLock true
        refreshInstalledModels()
        val installed = _ui.value.installedModels
        if (installed.isEmpty()) return@withLock false

        val file = targetFile ?: pickPreferredModel(installed) ?: return@withLock false

        if (engine.currentLoadedPath == file.path && _ui.value.activeModelPath == file.path) {
            if (isExplicitSwitch) {
                prefs.edit().putString("user_explicit_model_path", file.path).apply()
            }
            return@withLock true
        }

        // On Android, MemAvailable excludes gigabytes of cached background apps that the OS immediately
        // reclaims when a foreground app maps a GGUF file (useMmap=true). Guard against truly oversized
        // models using total device RAM (~42% max GGUF size, e.g. ~6.0 GB on 16 GB phones, ~3.2 GB on 8 GB phones).
        val totalRam = modelManager.getDeviceTotalRamBytes()
        val maxSafeModelBytes = (totalRam * 0.42).toLong()
        if (file.sizeBytes > maxSafeModelBytes) {
            val totalGb = totalRam / (1024.0 * 1024.0 * 1024.0)
            val sizeGb = file.sizeBytes / (1024.0 * 1024.0 * 1024.0)
            _ui.update {
                it.copy(
                    isLoadingModel = false,
                    errorMessage = "Model ${file.name} (%.1f GB) is too large for this device's RAM (%.1f GB total) and Android lmkd would kill the app. Please choose a smaller model in Models.".format(sizeGb, totalGb),
                )
            }
            return@withLock false
        }

        _ui.update { it.copy(isLoadingModel = true, errorMessage = null, statusLine = "Loading ${file.name}...") }
        return@withLock try {
            val ok = engine.loadOnDeviceModel(file.path, file.profile)
            if (ok) {
                val ed = prefs.edit().putString("active_model_path", file.path)
                if (isExplicitSwitch) {
                    ed.putString("user_explicit_model_path", file.path)
                }
                ed.apply()
                _ui.update {
                    it.copy(
                        isLoadingModel = false,
                        activeModelPath = file.path,
                        statusLine = "Ready (100% offline • ${file.name})",
                    )
                }
                true
            } else {
                _ui.update {
                    it.copy(
                        isLoadingModel = false,
                        errorMessage = "Failed to load ${file.name} (insufficient RAM or unsupported GGUF).",
                    )
                }
                false
            }
        } catch (t: Throwable) {
            _ui.update { it.copy(isLoadingModel = false, errorMessage = "Model load error: ${t.message}") }
            false
        }
    }

    private fun observeDownloadService() {
        viewModelScope.launch {
            DownloadBus.state.collect { ds ->
                if (ds.active) {
                    _ui.update {
                        it.copy(
                            downloadingModelId = ds.modelId,
                            isAutoDownload = ds.isAuto,
                            downloadProgress = ds.progress,
                            downloadLabel = ds.label,
                            errorMessage = null,
                        )
                    }
                } else {
                    if (ds.completedPath != null) {
                        refreshInstalledModels()
                        _ui.update {
                            it.copy(
                                downloadingModelId = null,
                                isAutoDownload = false,
                                downloadProgress = 1f,
                                downloadLabel = "",
                            )
                        }
                        val installed = _ui.value.installedModels.firstOrNull { it.path == ds.completedPath }
                        DownloadBus.clearCompletionAndError()
                        if (installed != null) {
                            // Auto-load newly downloaded model (unless user already switched explicitly to another? Actually auto-load if single or better)
                            viewModelScope.launch { ensureModelLoaded(targetFile = null, isExplicitSwitch = false) }
                        }
                    } else if (ds.error != null) {
                        _ui.update {
                            it.copy(
                                downloadingModelId = null,
                                isAutoDownload = false,
                                downloadLabel = "",
                                errorMessage = ds.error,
                            )
                        }
                        DownloadBus.clearCompletionAndError()
                    } else if (_ui.value.downloadingModelId != "import") {
                        _ui.update {
                            it.copy(
                                downloadingModelId = null,
                                isAutoDownload = false,
                                downloadLabel = "",
                            )
                        }
                    }
                }
            }
        }
    }

    fun onIncomingExternalText(text: String) {
        val cleaned = text.trim()
        if (cleaned.isEmpty()) return
        onSourceTextChange(cleaned)
        if (_ui.value.activeModelPath != null || _ui.value.installedModels.isNotEmpty() || _ui.value.engineMode == EngineMode.PRIVATE_LAN_PC) {
            translate()
        }
    }

    fun onSourceTextChange(text: String) {
        if (text.isNotBlank()) {
            ensureModelReadyInBackground()
        }
        var detCode: String? = null
        var detConf = 0f
        var newTarget = _ui.value.targetLang
        if (_ui.value.sourceLang == "auto" && text.trim().length >= 3) {
            val d = LanguageDetector.detect(text)
            if (d.confidence >= 0.35f) {
                detCode = d.code
                detConf = d.confidence
                if (newTarget == d.code) {
                    newTarget = if (d.code == "sk") "en" else "sk"
                }
            }
        }
        _ui.update {
            it.copy(
                sourceText = text,
                detectedLang = detCode,
                detectedConfidence = detConf,
                targetLang = newTarget,
                errorMessage = null,
            )
        }
    }

    fun setUiLang(code: String) {
        prefs.edit().putString("ui_lang", code).apply()
        _ui.update { it.copy(uiLang = code) }
    }

    fun setSourceLang(code: String) {
        prefs.edit().putString("source_lang", code).apply()
        _ui.update { it.copy(sourceLang = code, detectedLang = if (code == "auto") it.detectedLang else null) }
    }

    fun setTargetLang(code: String) {
        prefs.edit().putString("target_lang", code).apply()
        _ui.update { it.copy(targetLang = code) }
    }

    fun swapLanguages() {
        val cur = _ui.value
        val effSrc = if (cur.sourceLang == "auto") (cur.detectedLang ?: "sk") else cur.sourceLang
        val newSrc = cur.targetLang
        val newTgt = effSrc
        prefs.edit().putString("source_lang", newSrc).putString("target_lang", newTgt).apply()
        // Only swap translated text back into source when the user hasn't typed a new sentence yet.
        // If they already edited sourceText (e.g. typed a new sentence before noticing wrong direction),
        // preserve their newly typed text instead of overwriting it with the previous translation!
        val shouldRoundTripTranslation = cur.translatedText.isNotBlank() &&
            cur.lastTranslatedSource.isNotBlank() &&
            cur.sourceText.trim() == cur.lastTranslatedSource
        _ui.update {
            it.copy(
                sourceLang = newSrc,
                targetLang = newTgt,
                detectedLang = null,
                sourceText = if (shouldRoundTripTranslation) cur.translatedText else cur.sourceText,
                translatedText = "",
                lastTranslatedSource = "",
                alternatives = emptyList(),
                nuances = emptyList(),
            )
        }
    }

    fun setTone(toneId: String) {
        prefs.edit().putString("tone", toneId).apply()
        _ui.update { it.copy(toneId = toneId) }
    }

    fun setContextNote(note: String) {
        _ui.update { it.copy(contextNote = note) }
    }

    fun applyPreset(toneId: String, note: String) {
        setTone(toneId)
        _ui.update { it.copy(contextNote = note) }
    }

    fun setPreserveCode(enabled: Boolean) {
        _ui.update { it.copy(preserveCode = enabled) }
    }

    fun clearEditor() {
        cancelTranslation()
        stopSpeaking()
        _ui.update {
            it.copy(
                sourceText = "",
                translatedText = "",
                lastTranslatedSource = "",
                detectedLang = null,
                alternatives = emptyList(),
                nuances = emptyList(),
                lastHistoryId = null,
                errorMessage = null,
                appliedGlossaryCount = 0,
                statusLine = AppStringsCatalog.resolve(_ui.value.uiLang).readyOffline,
            )
        }
    }

    fun adoptAlternative(text: String) {
        _ui.update { it.copy(translatedText = text) }
    }

    fun translate() {
        val cur = _ui.value
        val raw = cur.sourceText.trim()
        if (raw.isEmpty()) return

        translateJob?.cancel()

        val resolvedSrcCode = if (cur.sourceLang == "auto") {
            LanguageDetector.detect(raw).code
        } else {
            cur.sourceLang
        }
        val srcLang = LanguageCatalog.find(resolvedSrcCode)
        val tgtLang = LanguageCatalog.find(cur.targetLang)
        val tone = LanguageCatalog.findTone(cur.toneId)
        val fullGlossary = db.activeGlossaryMap(srcLang.code, tgtLang.code)
        val relevantGlossary = PromptBuilder.relevantGlossary(raw, fullGlossary)

        val modelLabel = when (cur.engineMode) {
            EngineMode.ON_DEVICE_GGUF -> cur.installedModels.firstOrNull { it.path == cur.activeModelPath }?.name ?: ""
            EngineMode.PRIVATE_LAN_PC -> cur.lanModelName.ifBlank { "LAN Qwen4" }
        }

        // Instant Translation Memory check (0 ms)
        val tmKey = db.computeTmKey(raw, srcLang.code, tgtLang.code, tone.id, cur.contextNote, relevantGlossary, modelLabel)
        val cached = db.lookupTm(tmKey)
        if (cached != null) {
            val hid = db.addHistory(srcLang.code, tgtLang.code, tone.id, cur.contextNote, modelLabel, raw, cached, 0L)
            refreshHistory()
            val uiStrings = AppStringsCatalog.resolve(cur.uiLang)
            _ui.update {
                it.copy(
                    translatedText = cached,
                    lastTranslatedSource = raw.trim(),
                    detectedLang = if (cur.sourceLang == "auto") srcLang.code else null,
                    appliedGlossaryCount = relevantGlossary.size,
                    lastHistoryId = hid,
                    lastIsFavorite = false,
                    statusLine = "${uiStrings.cacheHit} • $modelLabel",
                    errorMessage = null,
                )
            }
            return
        }

        val protected = if (cur.preserveCode) PromptBuilder.protectInline(raw) else null
        val promptText = protected?.masked ?: raw
        val uiStrings = AppStringsCatalog.resolve(cur.uiLang)

        _ui.update {
            it.copy(
                isTranslating = true,
                translatedText = "",
                lastTranslatedSource = "",
                errorMessage = null,
                alternatives = emptyList(),
                nuances = emptyList(),
                appliedGlossaryCount = relevantGlossary.size,
                detectedLang = if (cur.sourceLang == "auto") srcLang.code else null,
                statusLine = if (cur.engineMode == EngineMode.ON_DEVICE_GGUF)
                    uiStrings.translatingLocal
                else
                    "${uiStrings.translatingLan} (${cur.lanModelName})",
            )
        }

        translateJob = viewModelScope.launch {
            if (cur.engineMode == EngineMode.ON_DEVICE_GGUF && (_ui.value.activeModelPath == null || engine.currentLoadedPath == null)) {
                val loaded = ensureModelLoaded(targetFile = null, isExplicitSwitch = false)
                if (!loaded) {
                    val s = AppStringsCatalog.resolve(_ui.value.uiLang)
                    _ui.update {
                        it.copy(
                            isTranslating = false,
                            errorMessage = it.errorMessage ?: s.docNeedModel,
                            statusLine = s.noInstalledModels,
                        )
                    }
                    return@launch
                }
            }

            val effCur = _ui.value
            val effModelLabel = when (effCur.engineMode) {
                EngineMode.ON_DEVICE_GGUF -> effCur.installedModels.firstOrNull { it.path == effCur.activeModelPath }?.name ?: modelLabel
                EngineMode.PRIVATE_LAN_PC -> effCur.lanModelName.ifBlank { "LAN" }
            }
            val effTmKey = db.computeTmKey(raw, srcLang.code, tgtLang.code, tone.id, effCur.contextNote, relevantGlossary, effModelLabel)

            val flow = when (effCur.engineMode) {
                EngineMode.ON_DEVICE_GGUF -> {
                    val req = PromptRequest(
                        text = promptText,
                        sourceLang = srcLang,
                        targetLang = tgtLang,
                        tone = tone,
                        contextNote = effCur.contextNote,
                        glossary = relevantGlossary,
                        hasPlaceholders = protected != null && protected.tokens.isNotEmpty(),
                    )
                    engine.streamOnDevice(req)
                }
                EngineMode.PRIVATE_LAN_PC -> {
                    engine.streamPrivateLanPc(
                        serverBaseUrl = effCur.lanServerUrl,
                        sourceText = raw,
                        sourceLang = srcLang.code,
                        targetLang = tgtLang.code,
                        toneId = tone.id,
                        contextNote = effCur.contextNote,
                        glossary = relevantGlossary,
                        preserveCode = effCur.preserveCode,
                        modelName = effCur.lanModelName.ifBlank { null },
                    )
                }
            }

            val streamBuf = StringBuilder()
            flow.collect { ev ->
                when (ev) {
                    is StreamEvent.Token -> {
                        streamBuf.append(ev.text)
                        val live = if (protected != null && protected.tokens.isNotEmpty()) {
                            PromptBuilder.restoreInline(PromptBuilder.cleanOutput(streamBuf.toString()), protected.tokens)
                        } else {
                            PromptBuilder.cleanOutput(streamBuf.toString())
                        }
                        _ui.update { it.copy(translatedText = live) }
                    }
                    is StreamEvent.Done -> {
                        val finalOut = if (protected != null && protected.tokens.isNotEmpty()) {
                            PromptBuilder.restoreInline(ev.fullText, protected.tokens)
                        } else {
                            ev.fullText
                        }
                        if (finalOut.isNotBlank()) {
                            db.saveTm(effTmKey, finalOut)
                        }
                        val hid = if (finalOut.isNotBlank()) {
                            db.addHistory(srcLang.code, tgtLang.code, tone.id, effCur.contextNote, effModelLabel, raw, finalOut, ev.durationMs)
                        } else null
                        refreshHistory()
                        val sec = "%.2f".format(ev.durationMs / 1000.0)
                        val tps = "%.1f".format(ev.tokensPerSec)
                        _ui.update {
                            it.copy(
                                isTranslating = false,
                                translatedText = finalOut,
                                lastTranslatedSource = if (finalOut.isNotBlank()) raw.trim() else "",
                                lastHistoryId = hid,
                                lastIsFavorite = false,
                                statusLine = "${sec}s • $tps tok/s • $effModelLabel",
                            )
                        }
                    }
                    is StreamEvent.Error -> {
                        _ui.update {
                            it.copy(
                                isTranslating = false,
                                errorMessage = ev.message,
                                statusLine = AppStringsCatalog.resolve(_ui.value.uiLang).stopped,
                            )
                        }
                    }
                }
            }
        }
    }

    fun cancelTranslation() {
        translateJob?.cancel()
        engine.cancelGeneration()
        _ui.update { it.copy(isTranslating = false, statusLine = "Zastavené") }
    }

    fun analyzeAlternatives() {
        val cur = _ui.value
        if (cur.sourceText.isBlank() || cur.translatedText.isBlank()) return
        if (cur.engineMode != EngineMode.ON_DEVICE_GGUF || cur.activeModelPath == null) return

        val src = LanguageCatalog.find(cur.detectedLang ?: if (cur.sourceLang == "auto") "en" else cur.sourceLang)
        val tgt = LanguageCatalog.find(cur.targetLang)
        val prompt = PromptBuilder.buildAlternativesPrompt(
            cur.sourceText, cur.translatedText, src, tgt, cur.contextNote
        )

        _ui.update { it.copy(isLoadingAlternatives = true) }
        viewModelScope.launch {
            try {
                val raw = engine.generateRawOnDevice(prompt)
                val start = raw.indexOf('{')
                val end = raw.lastIndexOf('}')
                val json = if (start != -1 && end > start) JSONObject(raw.substring(start, end + 1)) else JSONObject()
                val alts = mutableListOf<AlternativeItem>()
                val altArr = json.optJSONArray("alternatives")
                if (altArr != null) {
                    for (i in 0 until altArr.length()) {
                        val o = altArr.getJSONObject(i)
                        alts += AlternativeItem(o.optString("style", "Alternatíva"), o.optString("translation"))
                    }
                }
                val nu = mutableListOf<NuanceItem>()
                val nuArr = json.optJSONArray("nuances")
                if (nuArr != null) {
                    for (i in 0 until nuArr.length()) {
                        val o = nuArr.getJSONObject(i)
                        nu += NuanceItem(o.optString("source_phrase"), o.optString("explanation"))
                    }
                }
                _ui.update { it.copy(isLoadingAlternatives = false, alternatives = alts, nuances = nu) }
            } catch (t: Throwable) {
                _ui.update { it.copy(isLoadingAlternatives = false, errorMessage = "Analýza zlyhala: ${t.message}") }
            }
        }
    }

    fun toggleCurrentFavorite() {
        val id = _ui.value.lastHistoryId ?: return
        val fav = db.toggleFavorite(id)
        _ui.update { it.copy(lastIsFavorite = fav) }
        refreshHistory()
    }

    // ---- Offline Document Translation (.docx / .odt / .txt / .md) ----

    fun pickDocument(uri: Uri) {
        ensureModelReadyInBackground()
        val name = docTranslator.resolveFilename(uri)
        _ui.update {
            it.copy(
                selectedDocUri = uri,
                selectedDocName = name,
                docResult = null,
                docError = null,
                docProgress = 0f,
                docProgressLabel = "",
            )
        }
    }

    fun startDocumentTranslation() {
        val cur = _ui.value
        val uri = cur.selectedDocUri ?: return
        if (cur.isTranslatingDoc) return
        if (cur.engineMode == EngineMode.ON_DEVICE_GGUF && cur.installedModels.isEmpty()) {
            _ui.update { it.copy(docError = "Najprv počkajte na dokončenie stiahnutia offline modelu.") }
            return
        }

        docJob?.cancel()
        _ui.update {
            it.copy(
                isTranslatingDoc = true,
                docProgress = 0.02f,
                docProgressLabel = "Pripravujem model a dokument ${cur.selectedDocName}...",
                docResult = null,
                docError = null,
            )
        }

        docJob = viewModelScope.launch {
            try {
                if (cur.engineMode == EngineMode.ON_DEVICE_GGUF && (_ui.value.activeModelPath == null || engine.currentLoadedPath == null)) {
                    val loaded = ensureModelLoaded(targetFile = null, isExplicitSwitch = false)
                    if (!loaded) {
                        error(_ui.value.errorMessage ?: "Nepodarilo sa automaticky načítať offline model.")
                    }
                }
                val tone = LanguageCatalog.findTone(cur.toneId)
                val res = docTranslator.translateUri(
                    uri = uri,
                    sourceLang = cur.sourceLang,
                    targetLang = cur.targetLang,
                    translateUnit = { unitText, srcCode, tgtCode, prevSrc, prevTgt ->
                        translateSingleUnit(
                            unitText = unitText,
                            srcCode = srcCode,
                            tgtCode = tgtCode,
                            tone = tone,
                            contextNote = cur.contextNote,
                            preserveCode = cur.preserveCode,
                            prevSrc = prevSrc,
                            prevTgt = prevTgt,
                        )
                    },
                    onProgress = { done, total, label ->
                        val pct = (done.toFloat() / total.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
                        _ui.update { it.copy(docProgress = pct, docProgressLabel = "$label (${(pct * 100).toInt()}%)") }
                    },
                )
                _ui.update {
                    it.copy(
                        isTranslatingDoc = false,
                        docProgress = 1f,
                        docProgressLabel = "Hotovo • ${res.unitsTranslated} odsekov (${res.sourceLang} → ${res.targetLang})",
                        docResult = res,
                    )
                }
            } catch (t: Throwable) {
                val cancelled = t is kotlinx.coroutines.CancellationException
                _ui.update {
                    it.copy(
                        isTranslatingDoc = false,
                        docProgressLabel = if (cancelled) "Zastavené" else "",
                        docError = if (cancelled) null else (t.message ?: "Preklad dokumentu zlyhal."),
                    )
                }
            }
        }
    }

    fun cancelDocumentTranslation() {
        docJob?.cancel()
        engine.cancelGeneration()
        _ui.update { it.copy(isTranslatingDoc = false, docProgressLabel = "Zastavené") }
    }

    fun saveTranslatedDocumentTo(targetUri: Uri, onDone: (Boolean, String) -> Unit) {
        val result = _ui.value.docResult ?: return
        viewModelScope.launch {
            try {
                getApplication<Application>().contentResolver.openOutputStream(targetUri)?.use { out ->
                    result.outputFile.inputStream().use { inp -> inp.copyTo(out) }
                } ?: error("Nepodarilo sa zapísať výstupný súbor.")
                onDone(true, "Uložené: ${result.outputFilename}")
            } catch (t: Throwable) {
                onDone(false, "Chyba ukladania: ${t.message}")
            }
        }
    }

    private suspend fun translateSingleUnit(
        unitText: String,
        srcCode: String,
        tgtCode: String,
        tone: sk.lingualocal.translator.engine.ToneProfile,
        contextNote: String,
        preserveCode: Boolean,
        prevSrc: String,
        prevTgt: String,
    ): String {
        val cur = _ui.value
        val srcLang = LanguageCatalog.find(srcCode)
        val tgtLang = LanguageCatalog.find(tgtCode)
        val glossary = PromptBuilder.relevantGlossary(unitText, db.activeGlossaryMap(srcCode, tgtCode))
        val protected = if (preserveCode) PromptBuilder.protectInline(unitText) else null
        val promptText = protected?.masked ?: unitText

        val event = when (cur.engineMode) {
            EngineMode.ON_DEVICE_GGUF -> {
                val req = PromptRequest(
                    text = promptText,
                    sourceLang = srcLang,
                    targetLang = tgtLang,
                    tone = tone,
                    contextNote = contextNote,
                    glossary = glossary,
                    previousSource = prevSrc,
                    previousTranslation = prevTgt,
                    hasPlaceholders = protected != null && protected.tokens.isNotEmpty(),
                )
                engine.streamOnDevice(req).last()
            }
            EngineMode.PRIVATE_LAN_PC -> {
                engine.streamPrivateLanPc(
                    serverBaseUrl = cur.lanServerUrl,
                    sourceText = unitText,
                    sourceLang = srcCode,
                    targetLang = tgtCode,
                    toneId = tone.id,
                    contextNote = contextNote,
                    glossary = glossary,
                    preserveCode = preserveCode,
                    modelName = cur.lanModelName.ifBlank { null },
                ).last()
            }
        }

        return when (event) {
            is StreamEvent.Done -> {
                if (protected != null && protected.tokens.isNotEmpty()) {
                    PromptBuilder.restoreInline(event.fullText, protected.tokens)
                } else {
                    event.fullText
                }
            }
            is StreamEvent.Error -> error(event.message)
            else -> unitText
        }
    }

    // ---- Models & Engine Mode ----

    fun setEngineMode(mode: EngineMode) {
        prefs.edit().putString("engine_mode", mode.name).apply()
        _ui.update { it.copy(engineMode = mode, errorMessage = null) }
        if (mode == EngineMode.ON_DEVICE_GGUF) {
            ensureModelReadyInBackground()
        }
    }

    fun updateLanSettings(url: String, modelName: String) {
        prefs.edit().putString("lan_url", url.trim()).putString("lan_model", modelName.trim()).apply()
        _ui.update { it.copy(lanServerUrl = url.trim(), lanModelName = modelName.trim()) }
    }

    fun refreshInstalledModels() {
        val list = modelManager.listInstalledModels()
        _ui.update { it.copy(installedModels = list) }
    }

    fun switchToModel(file: LocalGgufFile) {
        viewModelScope.launch {
            ensureModelLoaded(targetFile = file, isExplicitSwitch = true)
        }
    }

    fun downloadRecommendedModel(spec: RecommendedGguf, isAuto: Boolean = false) {
        if (DownloadBus.state.value.active) return
        if (!isAuto) {
            prefs.edit().putBoolean("auto_download_dismissed", false).apply()
        }
        ModelDownloadService.start(getApplication(), spec.id, isAuto)
    }

    fun cancelDownload() {
        prefs.edit().putBoolean("auto_download_dismissed", true).apply()
        downloadJob?.cancel()
        ModelDownloadService.cancel(getApplication())
        _ui.update { it.copy(downloadingModelId = null, isAutoDownload = false, downloadLabel = "") }
    }

    fun importLocalGguf(uri: Uri) {
        viewModelScope.launch {
            _ui.update { it.copy(downloadingModelId = "import", downloadLabel = "Kopírujem lokálny .gguf súbor...") }
            try {
                val dest = modelManager.importLocalGguf(uri) { bytes ->
                    _ui.update { it.copy(downloadLabel = "Kopírujem GGUF: ${bytes / (1024 * 1024)} MB") }
                }
                refreshInstalledModels()
                _ui.update { it.copy(downloadingModelId = null, downloadLabel = "") }
                _ui.value.installedModels.firstOrNull { it.path == dest.absolutePath }?.let { switchToModel(it) }
            } catch (t: Throwable) {
                _ui.update { it.copy(downloadingModelId = null, downloadLabel = "", errorMessage = t.message) }
            }
        }
    }

    fun deleteInstalledModel(file: LocalGgufFile) {
        if (prefs.getString("user_explicit_model_path", null) == file.path) {
            prefs.edit().remove("user_explicit_model_path").apply()
        }
        if (_ui.value.activeModelPath == file.path) {
            engine.unloadModel()
            _ui.update { it.copy(activeModelPath = null) }
        }
        modelManager.deleteModel(file.path)
        refreshInstalledModels()
        if (_ui.value.installedModels.isNotEmpty()) {
            ensureModelReadyInBackground()
        }
    }

    // ---- Offline Neural Text-to-Speech (Sherpa-ONNX Kokoro / Piper / MMS + System Offline Fallback) ----

    fun refreshInstalledVoices() {
        _ui.update { it.copy(installedVoiceIds = ttsEngine.listInstalledVoiceIds()) }
    }

    fun speakText(text: String, langCode: String, tag: String) {
        val cleaned = text.trim()
        if (cleaned.isEmpty()) return

        // Toggle off if tapping the currently playing button
        if (_ui.value.isSpeaking && _ui.value.speakingTag == tag) {
            stopSpeaking()
            return
        }

        stopSpeaking()
        val effLang = if (langCode == "auto") {
            _ui.value.detectedLang ?: LanguageDetector.detect(cleaned).code
        } else {
            langCode
        }

        _ui.update {
            it.copy(
                isSpeaking = true,
                speakingTag = tag,
                speakingEngineLabel = "...",
                errorMessage = null,
            )
        }

        ttsJob = viewModelScope.launch {
            try {
                val outcome = ttsEngine.speak(
                    text = cleaned,
                    langCode = effLang,
                    speed = 1.0f,
                    preferredVoiceByLang = _ui.value.preferredTtsVoices,
                    onEngineResolved = { info ->
                        _ui.update { cur ->
                            cur.copy(
                                speakingEngineLabel = info.engineLabel,
                                statusLine = "🔊 ${info.engineLabel} (${effLang.uppercase()})",
                            )
                        }
                    },
                )
                _ui.update { cur ->
                    if (cur.speakingTag == tag) {
                        cur.copy(
                            isSpeaking = false,
                            speakingTag = null,
                            speakingEngineLabel = outcome.engineLabel,
                        )
                    } else cur
                }
            } catch (t: Throwable) {
                val cancelled = t is kotlinx.coroutines.CancellationException
                if (!cancelled) {
                    val recommended = sk.lingualocal.translator.engine.TtsVoiceCatalog.recommendedForLanguage(effLang)
                    val alreadyHasRecommended = recommended != null && recommended.id in _ui.value.installedVoiceIds
                    if (recommended != null && !alreadyHasRecommended && _ui.value.downloadingVoiceId == null) {
                        _ui.update { cur ->
                            cur.copy(
                                isSpeaking = false,
                                speakingTag = null,
                                errorMessage = null,
                                pendingVoicePrompt = PendingVoiceDownloadPrompt(
                                    pack = recommended,
                                    langCode = effLang,
                                    textToSpeak = cleaned,
                                    speakTag = tag,
                                ),
                            )
                        }
                        return@launch
                    }
                }
                _ui.update { cur ->
                    cur.copy(
                        isSpeaking = false,
                        speakingTag = null,
                        errorMessage = if (cancelled) cur.errorMessage else (t.message ?: "TTS synthesis error."),
                    )
                }
            }
        }
    }

    fun dismissVoicePrompt() {
        _ui.update { it.copy(pendingVoicePrompt = null) }
    }

    fun confirmDownloadPendingVoice() {
        val prompt = _ui.value.pendingVoicePrompt ?: return
        _ui.update { it.copy(pendingVoicePrompt = null) }
        downloadVoicePack(
            pack = prompt.pack,
            autoSpeakText = prompt.textToSpeak,
            autoSpeakLang = prompt.langCode,
            autoSpeakTag = prompt.speakTag,
        )
    }

    fun stopSpeaking() {
        ttsJob?.cancel()
        ttsJob = null
        ttsEngine.stop()
        _ui.update { it.copy(isSpeaking = false, speakingTag = null) }
    }

    fun downloadVoicePack(
        pack: TtsVoicePack,
        autoSpeakText: String? = null,
        autoSpeakLang: String? = null,
        autoSpeakTag: String? = null,
    ) {
        if (_ui.value.downloadingVoiceId != null) return
        voiceDownloadJob?.cancel()
        _ui.update {
            it.copy(
                downloadingVoiceId = pack.id,
                voiceDownloadProgress = 0.02f,
                voiceDownloadLabel = "Downloading ${pack.title}...",
                errorMessage = null,
            )
        }
        voiceDownloadJob = viewModelScope.launch {
            try {
                ttsEngine.downloadVoice(pack) { progress, label ->
                    _ui.update {
                        it.copy(
                            voiceDownloadProgress = progress,
                            voiceDownloadLabel = label,
                        )
                    }
                }
                refreshInstalledVoices()
                _ui.update {
                    it.copy(
                        downloadingVoiceId = null,
                        voiceDownloadProgress = 1f,
                        voiceDownloadLabel = "",
                        statusLine = "🔊 ${pack.title} (100% offline)",
                    )
                }
                if (!autoSpeakText.isNullOrBlank() && !autoSpeakLang.isNullOrBlank()) {
                    speakText(autoSpeakText, autoSpeakLang, autoSpeakTag ?: "target")
                }
            } catch (t: Throwable) {
                val cancelled = t is kotlinx.coroutines.CancellationException
                _ui.update {
                    it.copy(
                        downloadingVoiceId = null,
                        voiceDownloadProgress = 0f,
                        voiceDownloadLabel = "",
                        errorMessage = if (cancelled) null else (t.message ?: "Voice download failed."),
                    )
                }
            }
        }
    }

    fun selectPreferredTtsVoice(pack: TtsVoicePack) {
        val updated = _ui.value.preferredTtsVoices.toMutableMap()
        pack.languages.forEach { lang -> updated[lang] = pack.id }
        savePreferredTtsVoices(updated)
        _ui.update {
            it.copy(
                preferredTtsVoices = updated,
                statusLine = "🔊 ${pack.title}",
            )
        }
    }

    fun cancelVoiceDownload() {
        voiceDownloadJob?.cancel()
        voiceDownloadJob = null
        _ui.update { it.copy(downloadingVoiceId = null, voiceDownloadProgress = 0f, voiceDownloadLabel = "") }
    }

    fun deleteVoicePack(voiceId: String) {
        ttsEngine.deleteVoice(voiceId)
        val cleanedPrefs = _ui.value.preferredTtsVoices.filterValues { it != voiceId }
        if (cleanedPrefs.size != _ui.value.preferredTtsVoices.size) {
            savePreferredTtsVoices(cleanedPrefs)
            _ui.update { it.copy(preferredTtsVoices = cleanedPrefs) }
        }
        refreshInstalledVoices()
    }

    private fun savePreferredTtsVoices(map: Map<String, String>) {
        val obj = JSONObject()
        map.forEach { (k, v) -> obj.put(k, v) }
        prefs.edit().putString("tts_preferred_voices", obj.toString()).apply()
    }

    private fun loadPreferredTtsVoices(sp: android.content.SharedPreferences): Map<String, String> {
        val raw = sp.getString("tts_preferred_voices", null) ?: return emptyMap()
        return try {
            val obj = JSONObject(raw)
            val out = mutableMapOf<String, String>()
            val it = obj.keys()
            while (it.hasNext()) {
                val k = it.next()
                val v = obj.optString(k, "")
                if (v.isNotBlank()) out[k] = v
            }
            out
        } catch (_: Throwable) {
            emptyMap()
        }
    }

    // ---- Glossary & History ----

    fun refreshGlossary() {
        _ui.update { it.copy(glossary = db.listGlossary()) }
    }

    fun addGlossary(srcLang: String, tgtLang: String, srcTerm: String, tgtTerm: String) {
        db.upsertGlossary(srcLang, tgtLang, srcTerm, tgtTerm)
        refreshGlossary()
    }

    fun toggleGlossary(id: Long, enabled: Boolean) {
        db.toggleGlossary(id, enabled)
        refreshGlossary()
    }

    fun deleteGlossary(id: Long) {
        db.deleteGlossary(id)
        refreshGlossary()
    }

    fun refreshHistory() {
        val cur = _ui.value
        _ui.update { it.copy(history = db.listHistory(cur.historyQuery, cur.historyFavoritesOnly)) }
    }

    fun setHistoryFilter(query: String, favOnly: Boolean) {
        _ui.update { it.copy(historyQuery = query, historyFavoritesOnly = favOnly) }
        refreshHistory()
    }

    fun toggleHistoryFavorite(id: Long) {
        db.toggleFavorite(id)
        refreshHistory()
    }

    fun deleteHistoryItem(id: Long) {
        db.deleteHistory(id)
        refreshHistory()
    }

    fun clearTranslationMemory() {
        db.clearTm()
        _ui.update { it.copy(statusLine = "Pamäť prekladov vyčistená") }
    }

    fun restoreFromHistory(item: HistoryItem) {
        _ui.update {
            it.copy(
                sourceText = item.sourceText,
                translatedText = item.translatedText,
                sourceLang = item.sourceLang,
                targetLang = item.targetLang,
                toneId = item.tone,
                contextNote = item.contextNote,
                lastHistoryId = item.id,
                lastIsFavorite = item.favorite,
            )
        }
    }

    fun onMemoryPressure() {
        if (!_ui.value.isTranslating && !_ui.value.isTranslatingDoc && _ui.value.activeModelPath != null) {
            engine.unloadModel()
            _ui.update { it.copy(activeModelPath = null) }
        }
    }

    override fun onCleared() {
        super.onCleared()
        ttsEngine.release()
        engine.unloadModel()
    }
}
