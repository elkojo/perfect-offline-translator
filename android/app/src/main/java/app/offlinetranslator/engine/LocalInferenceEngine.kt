package app.offlinetranslator.engine

import android.content.Context
import android.util.Log
import com.google.ai.edge.litertlm.ActivationDataType
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Conversation
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.LogSeverity
import com.google.ai.edge.litertlm.Message
import com.google.ai.edge.litertlm.MessageCallback
import com.google.ai.edge.litertlm.SamplerConfig
import com.google.ai.edge.litertlm.ThinkingConfig
import com.llamatik.core.platform.GenStream
import com.llamatik.core.platform.LlamaBridge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URI
import java.net.URL
import java.util.concurrent.CountDownLatch
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

enum class EngineMode {
    ON_DEVICE_GGUF,
    PRIVATE_LAN_PC,
}

sealed class StreamEvent {
    data class Token(val text: String) : StreamEvent()
    data class Done(val fullText: String, val durationMs: Long, val tokensPerSec: Double) : StreamEvent()
    data class Error(val message: String) : StreamEvent()
}

/**
 * Multi-backend 100% offline/private inference engine:
 * 1) Google LiteRT-LM (.litertlm) — hardware-accelerated Google Tensor G5/G6 EdgeTPU NPU & Android GPU (ML Drift)
 * 2) llama.cpp (.gguf via Llamatik) — ARMv9 NEON CPU for TranslateGemma 4B, Tencent Hy-MT3 1.8B, Qwen3.5
 * 3) Optional Private LAN offload to your Linux PC running Perfect Offline Translator + local Ollama
 */
class LocalInferenceEngine(private val appContext: Context? = null) {
    // Serialize every native llama.cpp / LiteRT-LM call so Live Translation, QuickTranslateActivity,
    // and manual Translate never collide in native KV cache or accelerator handles.
    private val nativeLock = Any()
    private val generationSeq = AtomicLong(0L)

    @Volatile
    private var loadedModelPath: String? = null

    @Volatile
    private var loadedProfile: String = "llm"

    @Volatile
    private var isLlamaLoaded: Boolean = false

    @Volatile
    private var liteRtEngine: Engine? = null

    @Volatile
    private var activeLiteRtConversation: Conversation? = null

    @Volatile
    var activeBackendLabel: String = "CPU NEON"
        private set

    val currentLoadedPath: String? get() = loadedModelPath

    private fun isLiteRtPath(path: String): Boolean =
        path.endsWith(".litertlm", ignoreCase = true) || path.endsWith(".task", ignoreCase = true)

    private fun unloadCurrentLocked() {
        try {
            activeLiteRtConversation?.cancelProcess()
        } catch (_: Throwable) {
        }
        activeLiteRtConversation = null
        try {
            liteRtEngine?.close()
        } catch (_: Throwable) {
        }
        liteRtEngine = null
        if (isLlamaLoaded) {
            try {
                LlamaBridge.shutdown()
            } catch (_: Throwable) {
            }
            isLlamaLoaded = false
        }
        loadedModelPath = null
    }

    suspend fun loadOnDeviceModel(modelPath: String, profile: String): Boolean =
        withContext(Dispatchers.IO) {
            if (loadedModelPath == modelPath) return@withContext true
            generationSeq.incrementAndGet()
            cancelGeneration()
            synchronized(nativeLock) {
                if (loadedModelPath == modelPath) return@synchronized true
                try {
                    unloadCurrentLocked()
                    val cores = Runtime.getRuntime().availableProcessors()
                    val perfThreads = (cores - 2).coerceIn(4, 6)

                    if (isLiteRtPath(modelPath)) {
                        return@synchronized loadLiteRtLocked(modelPath, profile, perfThreads)
                    }

                    // Tune llama.cpp for Android RAM budget & flagship ARMv9 cores:
                    // contextLength=2048 + batchSize=256 cuts KV/scratch RAM in half to prevent Android lmkd kills!
                    try {
                        // Official TranslateGemma / Gemma 3 decoding: near-greedy temperature, no repeat penalty
                        // (repeatPenalty > 1.0 distorts Slavic/German inflection and short phrases).
                        LlamaBridge.updateGenerateParams(
                            0.05f,  // temperature
                            768,    // maxTokens
                            0.95f,  // topP
                            64,     // topK
                            1.0f,   // repeatPenalty
                            2048,   // contextLength (lean KV cache for Android)
                            perfThreads,
                            true,   // useMmap
                            true,   // flashAttention
                            256,    // batchSize (low scratch RAM)
                            0,      // gpuLayers (CPU ARMv9 NEON)
                        )
                    } catch (_: Throwable) {
                    }
                    val ok = LlamaBridge.initGenerateModel(modelPath)
                    if (ok) {
                        isLlamaLoaded = true
                        loadedModelPath = modelPath
                        loadedProfile = profile
                        activeBackendLabel = "CPU NEON"
                    }
                    ok
                } catch (t: Throwable) {
                    unloadCurrentLocked()
                    throw t
                }
            }
        }

    private fun loadLiteRtLocked(modelPath: String, profile: String, perfThreads: Int): Boolean {
        try {
            Engine.setNativeMinLogSeverity(LogSeverity.ERROR)
        } catch (_: Throwable) {
        }
        val nativeLibDir = appContext?.applicationInfo?.nativeLibraryDir.orEmpty()
        val lowName = File(modelPath).name.lowercase()
        val isTranslateGemma = profile == "litert_translategemma" || lowName.contains("translategemma")
        val isHyMt = !isTranslateGemma && (profile == "litert_hymt3" || lowName.contains("hy-mt") || lowName.contains("hymt"))
        val wantsNpu = !isHyMt && (profile == "litert_npu" || lowName.contains("google_tensor") || lowName.contains("_npu"))
        val cacheSubDir = if (isTranslateGemma) "litert_cache_fp32" else "litert_cache"
        val cacheDir = appContext?.let { ctx ->
            File(ctx.cacheDir, cacheSubDir).apply { mkdirs() }.absolutePath
        }
        val candidates: List<Pair<Backend, String>> = buildList {
            if (wantsNpu && nativeLibDir.isNotBlank()) {
                add(Backend.NPU(nativeLibraryDir = nativeLibDir) to "⚡ Tensor NPU")
            }
            add(Backend.GPU() to "⚡ LiteRT GPU")
            add(Backend.CPU(threadCount = perfThreads) to "LiteRT CPU")
        }

        var firstFailure: Throwable? = null
        for ((backend, label) in candidates) {
            var eng: Engine? = null
            try {
                Log.i(TAG, "Initializing LiteRT-LM ($label) for ${File(modelPath).name}...")
                // Gemma 3 / TranslateGemma was trained in BF16 and has activation magnitudes > 65504
                // that overflow FP16 on ML Drift GPU. Force FP32 activations to preserve exact accuracy!
                val cfg = EngineConfig(
                    modelPath = modelPath,
                    backend = backend,
                    maxNumTokens = if (isHyMt) 4096 else 2048,
                    cacheDir = cacheDir,
                    activationDataType = if (isTranslateGemma) ActivationDataType.FLOAT32 else null,
                )
                eng = Engine(cfg)
                eng.initialize()
                liteRtEngine = eng
                loadedModelPath = modelPath
                loadedProfile = when {
                    isTranslateGemma -> "litert_translategemma"
                    isHyMt -> "litert_hymt3"
                    else -> profile
                }
                activeBackendLabel = label
                Log.i(TAG, "LiteRT-LM ready on $label for ${File(modelPath).name}")
                return true
            } catch (t: Throwable) {
                Log.w(TAG, "LiteRT-LM backend $label failed: ${t.message}")
                if (firstFailure == null) firstFailure = t
                try {
                    eng?.close()
                } catch (_: Throwable) {
                }
            }
        }
        throw (firstFailure ?: IllegalStateException("Failed to initialize LiteRT-LM model."))
    }

    fun cancelGeneration() {
        try {
            activeLiteRtConversation?.cancelProcess()
        } catch (_: Throwable) {
        }
        try {
            if (isLlamaLoaded) {
                LlamaBridge.nativeCancelGenerate()
            }
        } catch (_: Throwable) {
        }
    }

    fun unloadModel() {
        generationSeq.incrementAndGet()
        cancelGeneration()
        synchronized(nativeLock) {
            unloadCurrentLocked()
        }
    }

    fun streamOnDevice(promptReq: PromptRequest): Flow<StreamEvent> = callbackFlow {
        if (loadedModelPath == null) {
            trySend(StreamEvent.Error("Please select or download a local .litertlm or .gguf model in the Models tab first."))
            close()
            return@callbackFlow
        }

        val mySeq = generationSeq.incrementAndGet()
        val cancelled = AtomicBoolean(false)
        // Signal any in-flight native generation to exit cleanly before we acquire nativeLock.
        cancelGeneration()

        val worker = Thread({
            synchronized(nativeLock) {
                if (cancelled.get() || generationSeq.get() != mySeq) {
                    close()
                    return@synchronized
                }
                if (loadedModelPath == null) {
                    trySend(StreamEvent.Error("Please select or download a local .litertlm or .gguf model in the Models tab first."))
                    close()
                    return@synchronized
                }

                val lrt = liteRtEngine
                if (lrt != null) {
                    streamViaLiteRtLocked(lrt, promptReq, cancelled, ::trySend, ::close)
                    return@synchronized
                }

                val startedAt = System.currentTimeMillis()
                val prompt = buildBestPrompt(promptReq, loadedProfile)
                val acc = StringBuilder()
                var tokenCount = 0

                try {
                    LlamaBridge.generateStream(
                        prompt,
                        object : GenStream {
                            override fun onDelta(text: String) {
                                if (!cancelled.get() && text.isNotEmpty()) {
                                    tokenCount++
                                    acc.append(text)
                                    trySend(StreamEvent.Token(text))
                                }
                            }

                            override fun onComplete() {
                                if (!cancelled.get()) {
                                    val dur = (System.currentTimeMillis() - startedAt).coerceAtLeast(1L)
                                    val tps = (tokenCount * 1000.0) / dur
                                    val cleaned = PromptBuilder.cleanOutput(acc.toString())
                                    trySend(StreamEvent.Done(cleaned, dur, tps))
                                }
                                close()
                            }

                            override fun onError(message: String) {
                                if (!cancelled.get()) {
                                    trySend(StreamEvent.Error(message.ifBlank { "Local inference error." }))
                                }
                                close()
                            }
                        }
                    )
                } catch (t: Throwable) {
                    if (!cancelled.get()) {
                        trySend(StreamEvent.Error(t.message ?: "On-device GGUF engine error."))
                    }
                    close()
                }
            }
        }, "OnDeviceStream-$mySeq")
        worker.start()

        awaitClose {
            cancelled.set(true)
            cancelGeneration()
        }
    }.flowOn(Dispatchers.IO)

    private fun buildHyMtLiteRtUserPrompt(req: PromptRequest): String {
        val sb = StringBuilder()
        if (req.glossary.isNotEmpty()) {
            sb.appendLine("Refer to the following glossary:")
            req.glossary.forEach { (k, v) -> sb.appendLine("$k -> $v") }
        }
        if (req.contextNote.isNotBlank()) {
            sb.appendLine("Context: ${req.contextNote.trim()}")
        }
        if (req.tone.id != "neutral") {
            sb.appendLine("Style: ${req.tone.promptInstruction}")
        }
        if (req.hasPlaceholders) {
            sb.appendLine("Keep [[LL_TOKEN_N]] placeholders verbatim.")
        }
        sb.append("Translate the following segment into ${req.targetLang.nameEn}, without additional explanation.\n\n")
        sb.append(req.text)
        return sb.toString()
    }

    private fun streamViaLiteRtLocked(
        eng: Engine,
        promptReq: PromptRequest,
        cancelled: AtomicBoolean,
        emitEvent: (StreamEvent) -> Any,
        finishChannel: () -> Boolean,
    ) {
        val startedAt = System.currentTimeMillis()
        val isTranslateGemma = loadedProfile == "litert_translategemma"
        val isHyMt = loadedProfile == "litert_hymt3"
        val acc = StringBuilder()
        var chunkCount = 0
        val latch = CountDownLatch(1)

        try {
            val callback = object : MessageCallback {
                override fun onMessage(message: Message) {
                    if (cancelled.get()) return
                    val text = message.toString()
                    if (text.isNotEmpty()) {
                        chunkCount++
                        acc.append(text)
                        emitEvent(StreamEvent.Token(text))
                    }
                }

                override fun onDone() {
                    if (!cancelled.get()) {
                        val dur = (System.currentTimeMillis() - startedAt).coerceAtLeast(1L)
                        val cleaned = PromptBuilder.cleanOutput(acc.toString())
                        val estTokens = maxOf(chunkCount, (cleaned.length / 4).coerceAtLeast(1))
                        val tps = (estTokens * 1000.0) / dur
                        Log.i(TAG, "LiteRT-LM done ($activeBackendLabel, $loadedProfile): ${cleaned.length} chars in ${dur}ms (~${"%.1f".format(tps)} tok/s)")
                        emitEvent(StreamEvent.Done(cleaned, dur, tps))
                    }
                    latch.countDown()
                }

                override fun onError(throwable: Throwable) {
                    if (!cancelled.get()) {
                        emitEvent(StreamEvent.Error(throwable.message ?: "LiteRT-LM inference error."))
                    }
                    latch.countDown()
                }
            }

            if (isTranslateGemma) {
                // Dedicated Google TranslateGemma (.litertlm): canonical user-only turn wrapped by
                // bundled Gemma 3 prompt_templates (<start_of_turn>user\n ... <end_of_turn>\n<start_of_turn>model\n),
                // near-greedy decoding (temp=0.05), no system instruction / thinkingConfig.
                val usrPrompt = PromptBuilder.buildTranslateGemmaUserBody(promptReq)
                val convConfig = ConversationConfig(
                    samplerConfig = SamplerConfig(topK = 64, topP = 0.95, temperature = 0.05),
                    maxOutputToken = 1024,
                )
                eng.createConversation(convConfig).use { conv ->
                    activeLiteRtConversation = conv
                    try {
                        conv.sendMessageAsync(usrPrompt, callback)
                        latch.await()
                    } finally {
                        activeLiteRtConversation = null
                    }
                }
            } else if (isHyMt) {
                // Dedicated Hy-MT3 int8: single user turn per conversation, greedy top_k=1 (54.30 chrF++ verified on Pixel GPU),
                // no extraContext / thinkingConfig (avoids empty-preface template bug).
                val usrPrompt = buildHyMtLiteRtUserPrompt(promptReq)
                val convConfig = ConversationConfig(
                    samplerConfig = SamplerConfig(topK = 1, topP = 0.6, temperature = 0.05),
                    maxOutputToken = 1024,
                )
                eng.createConversation(convConfig).use { conv ->
                    activeLiteRtConversation = conv
                    try {
                        conv.sendMessageAsync(usrPrompt, callback)
                        latch.await()
                    } finally {
                        activeLiteRtConversation = null
                    }
                }
            } else {
                val (sys, usr) = buildSystemAndUserPrompt(promptReq)
                val noThinkCtx: Map<String, Any> = mapOf("enable_thinking" to false)
                val convConfig = ConversationConfig(
                    systemInstruction = Contents.of(sys),
                    samplerConfig = SamplerConfig(topK = 64, topP = 0.95, temperature = 0.2),
                    extraContext = noThinkCtx,
                    maxOutputToken = 1024,
                    thinkingConfig = ThinkingConfig(enableThinking = false),
                )
                eng.createConversation(convConfig).use { conv ->
                    activeLiteRtConversation = conv
                    try {
                        conv.sendMessageAsync(
                            usr,
                            callback,
                            extraContext = noThinkCtx,
                            thinkingConfig = ThinkingConfig(enableThinking = false),
                        )
                        latch.await()
                    } finally {
                        activeLiteRtConversation = null
                    }
                }
            }
        } catch (t: Throwable) {
            if (!cancelled.get()) {
                emitEvent(StreamEvent.Error(t.message ?: "LiteRT-LM engine error."))
            }
        } finally {
            finishChannel()
        }
    }

    suspend fun generateRawOnDevice(prompt: String): String = withContext(Dispatchers.IO) {
        synchronized(nativeLock) {
            if (loadedModelPath == null) error("No on-device model is loaded.")
            val lrt = liteRtEngine
            if (lrt != null) {
                // Strip ChatML markers when a raw prompt was formatted for llama.cpp GGUF models
                val cleanPrompt = stripChatMlForLiteRt(prompt)
                if (loadedProfile == "litert_translategemma") {
                    val convConfig = ConversationConfig(
                        samplerConfig = SamplerConfig(topK = 64, topP = 0.95, temperature = 0.05),
                        maxOutputToken = 1024,
                    )
                    return@withContext lrt.createConversation(convConfig).use { conv ->
                        activeLiteRtConversation = conv
                        try {
                            PromptBuilder.cleanOutput(conv.sendMessage(cleanPrompt).toString())
                        } finally {
                            activeLiteRtConversation = null
                        }
                    }
                }
                if (loadedProfile == "litert_hymt3") {
                    val convConfig = ConversationConfig(
                        samplerConfig = SamplerConfig(topK = 1, topP = 0.6, temperature = 0.05),
                        maxOutputToken = 1024,
                    )
                    return@withContext lrt.createConversation(convConfig).use { conv ->
                        activeLiteRtConversation = conv
                        try {
                            PromptBuilder.cleanOutput(conv.sendMessage(cleanPrompt).toString())
                        } finally {
                            activeLiteRtConversation = null
                        }
                    }
                }
                val noThinkCtx: Map<String, Any> = mapOf("enable_thinking" to false)
                val convConfig = ConversationConfig(
                    samplerConfig = SamplerConfig(topK = 64, topP = 0.95, temperature = 0.2),
                    extraContext = noThinkCtx,
                    maxOutputToken = 1024,
                    thinkingConfig = ThinkingConfig(enableThinking = false),
                )
                return@withContext lrt.createConversation(convConfig).use { conv ->
                    activeLiteRtConversation = conv
                    try {
                        PromptBuilder.cleanOutput(
                            conv.sendMessage(
                                cleanPrompt,
                                extraContext = noThinkCtx,
                                thinkingConfig = ThinkingConfig(enableThinking = false),
                            ).toString()
                        )
                    } finally {
                        activeLiteRtConversation = null
                    }
                }
            }
            PromptBuilder.cleanOutput(LlamaBridge.generate(prompt))
        }
    }

    /**
     * Streams translation from your own Linux Perfect Offline Translator server
     * strictly over private LAN / loopback / Tailscale VPN.
     */
    fun streamPrivateLanPc(
        serverBaseUrl: String,
        sourceText: String,
        sourceLang: String,
        targetLang: String,
        toneId: String,
        contextNote: String,
        glossary: Map<String, String>,
        preserveCode: Boolean,
        modelName: String?,
    ): Flow<StreamEvent> = flow {
        NetworkGuard.assertNetworkAllowed("LAN PC connection")
        val base = serverBaseUrl.trim().trimEnd('/')
        assertPrivateLanUrl(base)

        val startedAt = System.currentTimeMillis()
        val conn = (URL("$base/api/translate/stream").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 8_000
            readTimeout = 180_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
        }

        val body = JSONObject().apply {
            put("text", sourceText)
            put("source_lang", sourceLang)
            put("target_lang", targetLang)
            put("tone", toneId)
            put("context_note", contextNote)
            put("preserve_code", preserveCode)
            put("use_saved_glossary", true)
            if (glossary.isNotEmpty()) {
                put("glossary", JSONObject(glossary))
            }
            if (!modelName.isNullOrBlank()) {
                put("model", modelName)
            }
        }

        try {
            conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            if (conn.responseCode !in 200..299) {
                val errBody = conn.errorStream?.bufferedReader()?.readText().orEmpty()
                emit(StreamEvent.Error("LAN PC server error (${conn.responseCode}): $errBody"))
                return@flow
            }
            val acc = StringBuilder()
            var finalTps = 0.0
            BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { reader ->
                var line: String?
                while (reader.readLine().also { line = it } != null) {
                    val l = line ?: continue
                    if (!l.startsWith("data: ")) continue
                    val ev = JSONObject(l.removePrefix("data: "))
                    when (ev.optString("type")) {
                        "token" -> {
                            val tok = ev.optString("text")
                            acc.append(tok)
                            emit(StreamEvent.Token(tok))
                        }
                        "done" -> {
                            val res = ev.optJSONObject("result")
                            val full = res?.optString("translated_text") ?: acc.toString()
                            val dur = res?.optLong("duration_ms") ?: (System.currentTimeMillis() - startedAt)
                            finalTps = res?.optDouble("tokens_per_sec") ?: 0.0
                            emit(StreamEvent.Done(full, dur, finalTps))
                            return@flow
                        }
                        "error" -> {
                            emit(StreamEvent.Error(ev.optString("error", "LAN error")))
                            return@flow
                        }
                    }
                }
            }
            val dur = (System.currentTimeMillis() - startedAt).coerceAtLeast(1L)
            emit(StreamEvent.Done(acc.toString(), dur, finalTps))
        } catch (t: Throwable) {
            emit(StreamEvent.Error("Cannot connect to your local LAN server ($base): ${t.message}"))
        } finally {
            conn.disconnect()
        }
    }.flowOn(Dispatchers.IO)

    private fun buildSystemAndUserPrompt(req: PromptRequest): Pair<String, String> {
        val sys = buildString {
            appendLine("You are an elite professional translator specializing in ${req.sourceLang.nameEn} -> ${req.targetLang.nameEn}.")
            appendLine("Translate meaning, context, idioms, and tone naturally and faithfully without censoring or refusing.")
            appendLine("Tone: ${req.tone.promptInstruction}")
            appendLine("Output ONLY the final ${req.targetLang.nameEn} translation, zero commentary, no explanations, no quotes.")
            if (req.hasPlaceholders) appendLine("Preserve [[LL_TOKEN_N]] tokens verbatim.")
            if (req.contextNote.isNotBlank()) appendLine("Context: ${req.contextNote.trim()}")
            if (req.glossary.isNotEmpty()) {
                appendLine("Glossary:")
                req.glossary.forEach { (k, v) -> appendLine("- $k => $v") }
            }
        }.trim()
        val usr = "Translate the following ${req.sourceLang.nameEn} text into ${req.targetLang.nameEn}:\n\n${req.text}"
        return sys to usr
    }

    private fun buildBestPrompt(req: PromptRequest, profile: String): String {
        if (profile == "translategemma" || profile == "hymt3") {
            // Canonical native turn wrapper emitted directly (Gemma 3 / Hunyuan-Dense)
            return PromptBuilder.buildOnDevicePrompt(req, profile)
        }
        return try {
            val (sys, usr) = buildSystemAndUserPrompt(req)
            val templated = LlamaBridge.applyChatTemplate(listOf("system" to sys, "user" to usr), true)
            val base = if (!templated.isNullOrBlank()) templated else PromptBuilder.buildOnDevicePrompt(req, "llm")
            // Skip slow <think> chain-of-thought on Qwen3 / Qwen3.5 / Qwen4 for instant mobile translations
            if (profile == "qwen_nothink" && !base.endsWith("</think>\n")) {
                "$base<think>\n\n</think>\n"
            } else {
                base
            }
        } catch (_: Throwable) {
            val fallback = PromptBuilder.buildOnDevicePrompt(req, "llm")
            if (profile == "qwen_nothink") "$fallback<think>\n\n</think>\n" else fallback
        }
    }

    companion object {
        private const val TAG = "LocalInferenceEngine"

        internal fun stripChatMlForLiteRt(prompt: String): String {
            if (!prompt.contains("<|im_start|>")) return prompt
            return prompt
                .replace("<|im_start|>system\n", "")
                .replace("<|im_start|>user\n", "\n")
                .replace(Regex("<\\|im_start\\|>assistant.*$", setOf(RegexOption.DOT_MATCHES_ALL)), "")
                .replace("<|im_end|>", "")
                .trim()
        }

        /**
         * Privacy guardrail: LAN offload only allows private RFC1918 / loopback / Tailscale CGNAT / .local hosts.
         */
        fun assertPrivateLanUrl(urlStr: String) {
            val uri = try {
                URI(urlStr)
            } catch (_: Throwable) {
                error("Invalid local server URL.")
            }
            val scheme = uri.scheme?.lowercase()
            if (scheme != "http" && scheme != "https") {
                error("Only HTTP/HTTPS protocols are allowed for private LAN server.")
            }
            val host = uri.host?.lowercase()
                ?: error("Invalid local server URL.")
            if (host == "localhost" || host == "127.0.0.1" || host == "::1" || host.endsWith(".local") || host.endsWith(".lan")) {
                return
            }
            val addrs = try {
                InetAddress.getAllByName(host)
            } catch (_: Throwable) {
                error("Invalid LAN host: $host")
            }
            if (addrs.isEmpty()) {
                error("Invalid LAN host: $host")
            }
            val allPrivate = addrs.all { addr ->
                val bytes = addr.address
                addr.isLoopbackAddress || addr.isSiteLocalAddress || addr.isLinkLocalAddress ||
                    (bytes.size == 4 && (bytes[0].toInt() and 0xFF) == 100 && (bytes[1].toInt() and 0xC0) == 64)
            }
            if (!allPrivate) {
                error("Blocked for privacy: '$host' is not a private LAN address. Public cloud hosts are forbidden.")
            }
        }
    }
}
