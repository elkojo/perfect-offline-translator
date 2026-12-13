package sk.lingualocal.translator.engine

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.util.Log
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineTransducerModelConfig
import com.k2fsa.sherpa.onnx.OfflineWhisperModelConfig
import com.k2fsa.sherpa.onnx.SileroVadModelConfig
import com.k2fsa.sherpa.onnx.Vad
import com.k2fsa.sherpa.onnx.VadModelConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.coroutineContext
import kotlin.math.sqrt

data class SttResult(
    val text: String,
    val detectedLang: String,
    val engineBadge: String,
    val durationMs: Long,
)

/**
 * 100% offline Speech-to-Text (ASR) & Real-Time Live Voice Interpreter engine
 * powered by bundled Sherpa-ONNX v1.13.8 (NVIDIA Parakeet-TDT-0.6B-v3 + OpenAI Whisper Large-v3-Turbo + Silero VAD v5).
 */
class OfflineSttEngine(private val context: Context) {
    private val tag = "OfflineSttEngine"
    val sttDir: File = File(context.filesDir, "stt_models").apply { mkdirs() }
    private val vadFile: File = File(sttDir, SttModelCatalog.SILERO_VAD_FILENAME)

    private val asrMutex = Mutex()
    private var loadedKey: String? = null
    private var loadedRecognizer: OfflineRecognizer? = null

    private val stopRequested = AtomicBoolean(false)

    companion object {
        const val SAMPLE_RATE = 16_000
        private const val VAD_WINDOW_SAMPLES = 512 // 32 ms @ 16 kHz (required by Silero VAD v5)
    }

    fun listInstalledModelIds(): Set<String> {
        return sttDir.listFiles()
            ?.filter { dir ->
                dir.isDirectory &&
                    File(dir, ".ready").exists() &&
                    findTokensFile(dir) != null &&
                    findOnnx(dir, "encoder") != null
            }
            ?.map { it.name }
            ?.toSet()
            ?: emptySet()
    }

    fun deleteModel(modelId: String) {
        stopRecording()
        if (loadedKey?.startsWith(modelId) == true) {
            unloadRecognizerLocked()
        }
        val dir = File(sttDir, modelId)
        if (dir.canonicalFile.parentFile == sttDir.canonicalFile && dir.exists()) {
            dir.deleteRecursively()
        }
    }

    fun stopRecording() {
        stopRequested.set(true)
    }

    /**
     * One-time HTTPS download + path-traversal-safe .tar.bz2 extraction of a neural ASR model
     * plus automatic 2.3 MB Silero VAD v5 download for instant Live Translation speech segmentation.
     */
    suspend fun downloadModel(
        pack: SttModelPack,
        onProgress: (progress: Float, label: String) -> Unit,
    ): File = withContext(Dispatchers.IO) {
        NetworkGuard.assertNetworkAllowed("ASR model download (${pack.id})")
        val archiveFile = File(sttDir, "${pack.id}.tar.bz2.part")
        val stagingDir = File(sttDir, "${pack.id}.staging")
        val targetDir = File(sttDir, pack.id)
        if (stagingDir.exists()) stagingDir.deleteRecursively()

        try {
            // 1) Ensure Silero VAD v5 (2.3 MB) is present for Live Translation
            if (!vadFile.isFile || vadFile.length() < 100_000L) {
                onProgress(0.01f, "Downloading Silero VAD v5 (2.3 MB)...")
                downloadHttpsFile(SttModelCatalog.SILERO_VAD_URL, vadFile) { _, _ -> }
            }

            // 2) Download ASR archive
            onProgress(0.04f, "Downloading ${pack.engineBadge} (${pack.sizeLabel})...")
            var lastReport = 0L
            downloadHttpsFile(pack.downloadUrl, archiveFile) { got, total ->
                val denom = if (total > 0L) total else pack.sizeBytesEstimate
                val now = System.currentTimeMillis()
                if (now - lastReport > 200) {
                    lastReport = now
                    val pct = 0.04f + (got.toFloat() / denom.toFloat()).coerceIn(0f, 1f) * 0.78f
                    val dlMb = got / (1024.0 * 1024.0)
                    val totMb = denom / (1024.0 * 1024.0)
                    onProgress(pct, "${pack.engineBadge}: %.1f / %.1f MB".format(dlMb, totMb))
                }
            }

            if (!coroutineContext.isActive) {
                archiveFile.delete()
                error("Voice recognition download cancelled.")
            }

            // 3) Safely extract .tar.bz2
            onProgress(0.85f, "Extracting ${pack.engineBadge}...")
            stagingDir.mkdirs()
            extractTarBz2Safely(archiveFile, stagingDir)
            archiveFile.delete()

            val children = stagingDir.listFiles().orEmpty()
            val contentRoot = if (children.size == 1 && children[0].isDirectory) children[0] else stagingDir
            if (findTokensFile(contentRoot) == null || findOnnx(contentRoot, "encoder") == null) {
                error("Invalid ASR model archive (missing encoder .onnx or tokens.txt).")
            }

            if (targetDir.exists()) targetDir.deleteRecursively()
            if (contentRoot != stagingDir) {
                if (!contentRoot.renameTo(targetDir)) {
                    contentRoot.copyRecursively(targetDir, overwrite = true)
                }
                stagingDir.deleteRecursively()
            } else {
                if (!stagingDir.renameTo(targetDir)) {
                    stagingDir.copyRecursively(targetDir, overwrite = true)
                    stagingDir.deleteRecursively()
                }
            }
            File(targetDir, ".ready").writeText("ok\n")
            onProgress(1f, "${pack.engineBadge} ready (100% offline)")
            targetDir
        } catch (t: Throwable) {
            archiveFile.delete()
            if (stagingDir.exists()) stagingDir.deleteRecursively()
            throw t
        }
    }

    private suspend fun downloadHttpsFile(
        initialUrl: String,
        destFile: File,
        onBytes: (got: Long, total: Long) -> Unit,
    ) {
        val partFile = File(destFile.parentFile, "${destFile.name}.dl")
        var urlStr = initialUrl
        var conn: HttpURLConnection
        var redirects = 0
        while (true) {
            val parsed = URL(urlStr)
            if (!parsed.protocol.equals("https", ignoreCase = true)) {
                error("ASR model download requires HTTPS.")
            }
            conn = (parsed.openConnection() as HttpURLConnection).apply {
                connectTimeout = 20_000
                readTimeout = 45_000
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", "PerfectOfflineTranslator-Android/1.3")
            }
            val code = conn.responseCode
            if (code in 301..308) {
                val loc = conn.getHeaderField("Location") ?: break
                conn.disconnect()
                urlStr = URL(URL(urlStr), loc).toString()
                if (++redirects > 10) error("Too many redirects while downloading ASR model.")
            } else {
                break
            }
        }
        val respCode = conn.responseCode
        if (respCode !in 200..299) {
            conn.disconnect()
            error("ASR model download failed (HTTP $respCode).")
        }
        val total = conn.contentLengthLong
        var downloaded = 0L
        try {
            conn.inputStream.use { inp ->
                FileOutputStream(partFile).use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (coroutineContext.isActive) {
                        val n = inp.read(buf)
                        if (n <= 0) break
                        out.write(buf, 0, n)
                        downloaded += n
                        onBytes(downloaded, total)
                    }
                }
            }
            if (!coroutineContext.isActive) {
                partFile.delete()
                error("Download cancelled.")
            }
            if (destFile.exists()) destFile.delete()
            if (!partFile.renameTo(destFile)) {
                partFile.copyTo(destFile, overwrite = true)
                partFile.delete()
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun extractTarBz2Safely(archive: File, destRoot: File) {
        val canonicalRoot = destRoot.canonicalPath + File.separator
        val maxTotalBytes = 1_600L * 1024L * 1024L // 1.6 GB safety cap (Whisper Large-v3-Turbo int8 extracts ~900 MB)
        val maxEntries = 5_000
        var totalWritten = 0L
        var entryCount = 0

        BufferedInputStream(archive.inputStream()).use { bis ->
            BZip2CompressorInputStream(bis).use { bzis ->
                TarArchiveInputStream(bzis).use { tis ->
                    var entry = tis.nextEntry
                    val buf = ByteArray(64 * 1024)
                    while (entry != null) {
                        if (++entryCount > maxEntries) error("ASR archive exceeded file count limit.")
                        val name = entry.name
                        if (name.contains("..") || name.startsWith("/") || name.startsWith("\\")) {
                            error("Unsafe path in ASR archive: $name")
                        }
                        val outFile = File(destRoot, name)
                        if (!outFile.canonicalPath.startsWith(canonicalRoot) && outFile.canonicalPath != destRoot.canonicalPath) {
                            error("Zip-Slip blocked path: $name")
                        }
                        if (entry.isDirectory) {
                            outFile.mkdirs()
                        } else if (entry.isFile) {
                            outFile.parentFile?.mkdirs()
                            FileOutputStream(outFile).use { fos ->
                                while (true) {
                                    val n = tis.read(buf)
                                    if (n <= 0) break
                                    totalWritten += n
                                    if (totalWritten > maxTotalBytes) {
                                        error("ASR archive exceeded safety size limit.")
                                    }
                                    fos.write(buf, 0, n)
                                }
                            }
                        }
                        entry = tis.nextEntry
                    }
                }
            }
        }
    }

    /**
     * Single-utterance Dictate mode: listens via microphone until user taps Stop OR natural silence
     * after speech, then transcribes 100% locally in studio quality.
     */
    @SuppressLint("MissingPermission")
    suspend fun recordAndTranscribeOnce(
        pack: SttModelPack,
        langHint: String = "auto",
        onLevel: (level: Float, speechDetected: Boolean) -> Unit = { _, _ -> },
    ): SttResult = withContext(Dispatchers.IO) {
        stopRequested.set(false)
        // Warm up recognizer while preparing audio so transcription feels instantaneous
        val captured = captureSingleUtterance(onLevel)
        if (captured.size < SAMPLE_RATE / 5) {
            return@withContext SttResult("", "", pack.engineBadge, 0L)
        }
        transcribeSamples(pack, captured, langHint)
    }

    @SuppressLint("MissingPermission")
    private suspend fun captureSingleUtterance(
        onLevel: (level: Float, speechDetected: Boolean) -> Unit,
    ): FloatArray {
        val minBuf = AudioRecord.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        ).coerceAtLeast(VAD_WINDOW_SAMPLES * 4)

        val recorder = AudioRecord(
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            minBuf * 2,
        )
        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder.release()
            error("Could not initialize microphone AudioRecord.")
        }

        val vad = createVadOrNull(minSilenceDuration = 1.25f, maxSpeechDuration = 28.0f)
        val pcmBuf = ShortArray(VAD_WINDOW_SAMPLES)
        val floatChunk = FloatArray(VAD_WINDOW_SAMPLES)
        val allSamples = FloatArrayList(SAMPLE_RATE * 10)
        var heardSpeech = false
        var silentFramesAfterSpeech = 0
        val maxSamples = SAMPLE_RATE * 30 // 30s single utterance cap
        val silenceStopFrames = (1.35f * SAMPLE_RATE / VAD_WINDOW_SAMPLES).toInt()

        try {
            recorder.startRecording()
            while (coroutineContext.isActive && !stopRequested.get() && allSamples.size < maxSamples) {
                val read = recorder.read(pcmBuf, 0, pcmBuf.size)
                if (read <= 0) continue

                var sumSq = 0.0
                for (i in 0 until read) {
                    val f = pcmBuf[i] / 32768.0f
                    floatChunk[i] = f
                    sumSq += f * f
                }
                val rms = sqrt(sumSq / read).toFloat().coerceIn(0f, 1f)
                allSamples.append(floatChunk, read)

                val isSpeech = if (vad != null && read == VAD_WINDOW_SAMPLES) {
                    vad.acceptWaveform(floatChunk)
                    vad.isSpeechDetected()
                } else {
                    rms > 0.018f
                }

                onLevel((rms * 5f).coerceIn(0f, 1f), isSpeech)

                if (isSpeech) {
                    heardSpeech = true
                    silentFramesAfterSpeech = 0
                } else if (heardSpeech) {
                    silentFramesAfterSpeech++
                    if (vad != null && !vad.empty()) {
                        val seg = vad.front()
                        vad.pop()
                        return seg.samples
                    }
                    if (silentFramesAfterSpeech >= silenceStopFrames) {
                        break
                    }
                }
            }
            if (vad != null) {
                vad.flush()
                if (!vad.empty()) {
                    val seg = vad.front()
                    vad.pop()
                    if (seg.samples.size >= SAMPLE_RATE / 4) {
                        return seg.samples
                    }
                }
            }
            return allSamples.toFloatArray()
        } finally {
            try {
                recorder.stop()
            } catch (_: Throwable) {
            }
            recorder.release()
            try {
                vad?.release()
            } catch (_: Throwable) {
            }
        }
    }

    /**
     * Continuous Real-Time Live Translation session:
     * Streams microphone audio through Silero VAD v5, auto-segments natural utterances on 0.65s pauses,
     * transcribes each utterance locally via Sherpa-ONNX, and invokes onUtterance() for instant translation + TTS.
     */
    @SuppressLint("MissingPermission")
    suspend fun runLiveSession(
        pack: SttModelPack,
        langHintProvider: () -> String,
        isMutedForTts: () -> Boolean,
        onLevel: (level: Float, speechDetected: Boolean) -> Unit,
        onUtterance: suspend (SttResult) -> Unit,
    ) = withContext(Dispatchers.IO) {
        stopRequested.set(false)
        // Pre-load ASR model before opening live mic so the first utterance translates with minimal latency
        asrMutex.withLock {
            ensureRecognizerLoadedLocked(pack, langHintProvider())
        }

        val minBuf = AudioRecord.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        ).coerceAtLeast(VAD_WINDOW_SAMPLES * 4)

        val recorder = AudioRecord(
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            minBuf * 2,
        )
        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder.release()
            error("Could not initialize microphone for Live Translation.")
        }

        val vad = createVadOrNull(minSilenceDuration = 0.65f, maxSpeechDuration = 12.0f)
        val pcmBuf = ShortArray(VAD_WINDOW_SAMPLES)
        val floatChunk = FloatArray(VAD_WINDOW_SAMPLES)
        val fallbackBuf = FloatArrayList(SAMPLE_RATE * 6)
        var fallbackSpeaking = false
        var fallbackSilenceFrames = 0
        val fallbackSilenceThresholdFrames = (0.7f * SAMPLE_RATE / VAD_WINDOW_SAMPLES).toInt()
        var wasMuted = false

        try {
            recorder.startRecording()
            while (coroutineContext.isActive && !stopRequested.get()) {
                val read = recorder.read(pcmBuf, 0, pcmBuf.size)
                if (read <= 0) continue

                // Avoid hearing our own TTS audio output during Live Interpreter playback
                if (isMutedForTts()) {
                    if (!wasMuted) {
                        wasMuted = true
                        vad?.clear()
                        fallbackBuf.clear()
                        fallbackSpeaking = false
                        fallbackSilenceFrames = 0
                        onLevel(0f, false)
                    }
                    continue
                } else if (wasMuted) {
                    wasMuted = false
                }

                var sumSq = 0.0
                for (i in 0 until read) {
                    val f = pcmBuf[i] / 32768.0f
                    floatChunk[i] = f
                    sumSq += f * f
                }
                val rms = sqrt(sumSq / read).toFloat().coerceIn(0f, 1f)

                if (vad != null && read == VAD_WINDOW_SAMPLES) {
                    vad.acceptWaveform(floatChunk)
                    val speech = vad.isSpeechDetected()
                    onLevel((rms * 5f).coerceIn(0f, 1f), speech)

                    while (!vad.empty() && coroutineContext.isActive && !stopRequested.get()) {
                        val seg = vad.front()
                        vad.pop()
                        if (seg.samples.size >= SAMPLE_RATE / 4) {
                            val res = transcribeSamples(pack, seg.samples, langHintProvider())
                            if (res.text.isNotBlank()) {
                                onUtterance(res)
                            }
                        }
                    }
                } else {
                    // Fallback RMS energy segmentation if Silero VAD file is missing
                    val speech = rms > 0.02f
                    onLevel((rms * 5f).coerceIn(0f, 1f), speech)
                    if (speech) {
                        fallbackSpeaking = true
                        fallbackSilenceFrames = 0
                        fallbackBuf.append(floatChunk, read)
                    } else if (fallbackSpeaking) {
                        fallbackBuf.append(floatChunk, read)
                        fallbackSilenceFrames++
                        if (fallbackSilenceFrames >= fallbackSilenceThresholdFrames || fallbackBuf.size >= SAMPLE_RATE * 10) {
                            val segSamples = fallbackBuf.toFloatArray()
                            fallbackBuf.clear()
                            fallbackSpeaking = false
                            fallbackSilenceFrames = 0
                            if (segSamples.size >= SAMPLE_RATE / 3) {
                                val res = transcribeSamples(pack, segSamples, langHintProvider())
                                if (res.text.isNotBlank()) {
                                    onUtterance(res)
                                }
                            }
                        }
                    }
                }
            }
        } finally {
            try {
                recorder.stop()
            } catch (_: Throwable) {
            }
            recorder.release()
            try {
                vad?.release()
            } catch (_: Throwable) {
            }
        }
    }

    suspend fun transcribeSamples(
        pack: SttModelPack,
        samples: FloatArray,
        langHint: String = "auto",
    ): SttResult = asrMutex.withLock {
        val t0 = System.currentTimeMillis()
        val recognizer = ensureRecognizerLoadedLocked(pack, langHint)
        val stream = recognizer.createStream()
        try {
            stream.acceptWaveform(samples, SAMPLE_RATE)
            recognizer.decode(stream)
            val result = recognizer.getResult(stream)
            val cleaned = result.text
                .replace(Regex("\\s+"), " ")
                .trim()
            val detLang = result.lang.trim().lowercase().ifBlank {
                if (cleaned.length >= 3) LanguageDetector.detect(cleaned).code else ""
            }
            val dur = (System.currentTimeMillis() - t0).coerceAtLeast(1L)
            Log.i(tag, "ASR (${pack.id}) ${dur}ms [${detLang}]: ${cleaned.take(80)}")
            SttResult(cleaned, detLang, pack.engineBadge, dur)
        } finally {
            stream.release()
        }
    }

    private fun createVadOrNull(minSilenceDuration: Float, maxSpeechDuration: Float): Vad? {
        if (!vadFile.isFile || vadFile.length() < 100_000L) return null
        return try {
            val cfg = VadModelConfig(
                sileroVadModelConfig = SileroVadModelConfig(
                    model = vadFile.absolutePath,
                    threshold = 0.45f,
                    minSilenceDuration = minSilenceDuration,
                    minSpeechDuration = 0.25f,
                    windowSize = VAD_WINDOW_SAMPLES,
                    maxSpeechDuration = maxSpeechDuration,
                ),
                sampleRate = SAMPLE_RATE,
                numThreads = 1,
                provider = "cpu",
                debug = false,
            )
            Vad(assetManager = null, config = cfg)
        } catch (t: Throwable) {
            Log.w(tag, "Failed to init Silero VAD, using RMS fallback: ${t.message}")
            null
        }
    }

    private fun ensureRecognizerLoadedLocked(pack: SttModelPack, langHint: String): OfflineRecognizer {
        val whisperLang = if (pack.type == SttModelType.WHISPER && langHint != "auto" && langHint.isNotBlank()) {
            langHint.substringBefore('-').lowercase()
        } else {
            ""
        }
        val key = if (whisperLang.isEmpty()) pack.id else "${pack.id}:$whisperLang"
        if (loadedKey == key && loadedRecognizer != null) {
            return loadedRecognizer!!
        }
        unloadRecognizerLocked()

        val dir = File(sttDir, pack.id)
        val tokensFile = findTokensFile(dir) ?: error("Missing tokens.txt for ASR model ${pack.id}.")
        val threads = Runtime.getRuntime().availableProcessors().coerceIn(2, 4)

        val modelCfg = when (pack.type) {
            SttModelType.NEMO_TRANSDUCER -> {
                val enc = findOnnx(dir, "encoder") ?: error("Missing encoder .onnx for ${pack.id}.")
                val dec = findOnnx(dir, "decoder") ?: error("Missing decoder .onnx for ${pack.id}.")
                val join = findOnnx(dir, "joiner") ?: error("Missing joiner .onnx for ${pack.id}.")
                OfflineModelConfig(
                    transducer = OfflineTransducerModelConfig(
                        encoder = enc.absolutePath,
                        decoder = dec.absolutePath,
                        joiner = join.absolutePath,
                    ),
                    tokens = tokensFile.absolutePath,
                    modelType = "nemo_transducer",
                    numThreads = threads,
                    provider = "cpu",
                    debug = false,
                )
            }
            SttModelType.WHISPER -> {
                val enc = findOnnx(dir, "encoder") ?: error("Missing Whisper encoder .onnx for ${pack.id}.")
                val dec = findOnnx(dir, "decoder") ?: error("Missing Whisper decoder .onnx for ${pack.id}.")
                OfflineModelConfig(
                    whisper = OfflineWhisperModelConfig(
                        encoder = enc.absolutePath,
                        decoder = dec.absolutePath,
                        language = whisperLang,
                        task = "transcribe",
                        tailPaddings = -1,
                    ),
                    tokens = tokensFile.absolutePath,
                    numThreads = threads,
                    provider = "cpu",
                    debug = false,
                )
            }
        }

        val cfg = OfflineRecognizerConfig(
            featConfig = FeatureConfig(sampleRate = SAMPLE_RATE, featureDim = 80),
            modelConfig = modelCfg,
            decodingMethod = "greedy_search",
        )
        Log.i(tag, "Loading Sherpa-ONNX ASR model $key (threads=$threads)")
        val rec = OfflineRecognizer(assetManager = null, config = cfg)
        loadedKey = key
        loadedRecognizer = rec
        return rec
    }

    private fun unloadRecognizerLocked() {
        try {
            loadedRecognizer?.release()
        } catch (_: Throwable) {
        }
        loadedRecognizer = null
        loadedKey = null
    }

    private fun findOnnx(dir: File, keyword: String): File? {
        val matches = dir.listFiles()
            ?.filter { it.isFile && it.name.endsWith(".onnx", ignoreCase = true) && it.name.contains(keyword, ignoreCase = true) }
            .orEmpty()
        return matches.firstOrNull { it.name.contains("int8", ignoreCase = true) } ?: matches.firstOrNull()
    }

    private fun findTokensFile(dir: File): File? {
        val files = dir.listFiles()?.filter { it.isFile && it.name.endsWith("tokens.txt", ignoreCase = true) }.orEmpty()
        return files.firstOrNull { it.name.equals("tokens.txt", ignoreCase = true) } ?: files.firstOrNull()
    }

    fun release() {
        stopRecording()
        unloadRecognizerLocked()
    }
}

private class FloatArrayList(initialCapacity: Int) {
    private var data = FloatArray(initialCapacity.coerceAtLeast(1024))
    var size: Int = 0
        private set

    fun append(src: FloatArray, count: Int) {
        val needed = size + count
        if (needed > data.size) {
            data = data.copyOf(maxOf(data.size * 2, needed))
        }
        System.arraycopy(src, 0, data, size, count)
        size = needed
    }

    fun clear() {
        size = 0
    }

    fun toFloatArray(): FloatArray = data.copyOf(size)
}
