package sk.lingualocal.translator.engine

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsKokoroModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsVitsModelConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.coroutineContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class TtsSpeakOutcome(
    val engineLabel: String,
    val usedNeural: Boolean,
    val suggestedPackId: String? = null,
)

/**
 * 100% offline Text-to-Speech engine for Android:
 * 1) Primary: Sherpa-ONNX on-device neural TTS (Kokoro-82M + Piper VITS + Coqui/Mimic3/MMS)
 *    with real-time streaming AudioTrack playback and instant cancellation.
 * 2) Automatic fallback: Android's built-in offline TextToSpeech engine (zero extra downloads).
 */
class OfflineTtsEngine(private val context: Context) {
    private val tag = "OfflineTtsEngine"
    val voicesDir: File = File(context.filesDir, "tts_voices").apply { mkdirs() }

    private val ttsMutex = Mutex()
    private var loadedVoiceId: String? = null
    private var loadedSherpaTts: OfflineTts? = null

    @Volatile
    private var activeTrack: AudioTrack? = null
    private val stopRequested = AtomicBoolean(false)

    @Volatile
    private var systemTts: TextToSpeech? = null
    private val systemTtsReady = AtomicBoolean(false)

    fun listInstalledVoiceIds(): Set<String> {
        return voicesDir.listFiles()
            ?.filter { dir -> dir.isDirectory && File(dir, ".ready").exists() && findOnnxModel(dir) != null }
            ?.map { it.name }
            ?.toSet()
            ?: emptySet()
    }

    fun voiceDiskSizeLabel(voiceId: String): String {
        val dir = File(voicesDir, voiceId)
        if (!dir.exists()) return ""
        val bytes = dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        return "%.0f MB".format(bytes / (1024.0 * 1024.0))
    }

    fun deleteVoice(voiceId: String) {
        stop()
        if (loadedVoiceId?.startsWith(voiceId) == true) {
            unloadSherpaLocked()
        }
        val dir = File(voicesDir, voiceId)
        if (dir.canonicalFile.parentFile == voicesDir.canonicalFile && dir.exists()) {
            dir.deleteRecursively()
        }
    }

    /**
     * One-time HTTPS download + path-traversal-safe .tar.bz2 extraction of a neural TTS voice pack.
     */
    suspend fun downloadVoice(
        pack: TtsVoicePack,
        onProgress: (progress: Float, label: String) -> Unit,
    ): File = withContext(Dispatchers.IO) {
        NetworkGuard.assertNetworkAllowed("TTS voice download (${pack.id})")
        val archiveFile = File(voicesDir, "${pack.id}.tar.bz2.part")
        val stagingDir = File(voicesDir, "${pack.id}.staging")
        val targetDir = File(voicesDir, pack.id)
        if (stagingDir.exists()) stagingDir.deleteRecursively()

        var urlStr = pack.downloadUrl
        var conn: HttpURLConnection
        var redirects = 0
        while (true) {
            val parsed = URL(urlStr)
            if (!parsed.protocol.equals("https", ignoreCase = true)) {
                error("Sťahovanie hlasu vyžaduje HTTPS.")
            }
            conn = (parsed.openConnection() as HttpURLConnection).apply {
                connectTimeout = 20_000
                readTimeout = 30_000
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", "PerfectOfflineTranslator-Android/1.2")
            }
            val code = conn.responseCode
            if (code in 301..308) {
                val loc = conn.getHeaderField("Location") ?: break
                conn.disconnect()
                urlStr = URL(URL(urlStr), loc).toString()
                if (++redirects > 10) error("Príliš veľa presmerovaní pri sťahovaní hlasu.")
            } else {
                break
            }
        }

        val respCode = conn.responseCode
        if (respCode !in 200..299) {
            conn.disconnect()
            error("Sťahovanie hlasu zlyhalo (HTTP $respCode)")
        }

        val totalBytes = conn.contentLengthLong.takeIf { it > 0L } ?: pack.sizeBytesEstimate
        var downloaded = 0L
        var lastReport = 0L

        try {
            onProgress(0.02f, "Downloading ${pack.title}...")
            conn.inputStream.use { inp ->
                FileOutputStream(archiveFile).use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (coroutineContext.isActive) {
                        val n = inp.read(buf)
                        if (n <= 0) break
                        out.write(buf, 0, n)
                        downloaded += n
                        val now = System.currentTimeMillis()
                        if (now - lastReport > 180) {
                            val pct = (downloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) * 0.8f
                            val dlMb = downloaded / (1024.0 * 1024.0)
                            val totMb = totalBytes / (1024.0 * 1024.0)
                            onProgress(pct, "${pack.id}: %.1f / %.1f MB".format(dlMb, totMb))
                            lastReport = now
                        }
                    }
                }
            }
            if (!coroutineContext.isActive) {
                archiveFile.delete()
                error("Voice download cancelled.")
            }

            onProgress(0.85f, "Extracting neural voice (${pack.id})...")
            stagingDir.mkdirs()
            extractTarBz2Safely(archiveFile, stagingDir)
            archiveFile.delete()

            // Flatten single top-level directory inside Sherpa-ONNX archives
            val children = stagingDir.listFiles().orEmpty()
            val contentRoot = if (children.size == 1 && children[0].isDirectory) children[0] else stagingDir
            if (findOnnxModel(contentRoot) == null || !File(contentRoot, "tokens.txt").isFile) {
                error("Invalid voice archive (missing .onnx or tokens.txt).")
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
            onProgress(1f, "Voice ready (100% offline)")
            targetDir
        } catch (t: Throwable) {
            archiveFile.delete()
            if (stagingDir.exists()) stagingDir.deleteRecursively()
            throw t
        } finally {
            conn.disconnect()
        }
    }

    private fun extractTarBz2Safely(archive: File, destRoot: File) {
        val canonicalRoot = destRoot.canonicalPath + File.separator
        val maxTotalBytes = 600L * 1024L * 1024L
        val maxEntries = 10_000
        var totalWritten = 0L
        var entryCount = 0

        BufferedInputStream(archive.inputStream()).use { bis ->
            BZip2CompressorInputStream(bis).use { bzis ->
                TarArchiveInputStream(bzis).use { tis ->
                    var entry = tis.nextEntry
                    val buf = ByteArray(64 * 1024)
                    while (entry != null) {
                        if (++entryCount > maxEntries) error("Archív hlasu prekročil limit súborov.")
                        val name = entry.name
                        if (name.contains("..") || name.startsWith("/") || name.startsWith("\\")) {
                            error("Neplatná cesta v archíve: $name")
                        }
                        val outFile = File(destRoot, name)
                        if (!outFile.canonicalPath.startsWith(canonicalRoot) && outFile.canonicalPath != destRoot.canonicalPath) {
                            error("Zip-Slip ochrana zablokovala cestu: $name")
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
                                        error("Archív hlasu prekročil bezpečnostný limit veľkosti.")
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

    fun stop() {
        stopRequested.set(true)
        try {
            activeTrack?.let { tr ->
                if (tr.playState == AudioTrack.PLAYSTATE_PLAYING) {
                    tr.pause()
                    tr.flush()
                }
                tr.stop()
            }
        } catch (_: Throwable) {
        }
        try {
            systemTts?.stop()
        } catch (_: Throwable) {
        }
    }

    suspend fun speak(
        text: String,
        langCode: String,
        speed: Float = 1.0f,
        preferredVoiceByLang: Map<String, String> = emptyMap(),
        onEngineResolved: (TtsSpeakOutcome) -> Unit = {},
    ): TtsSpeakOutcome = withContext(Dispatchers.IO) {
        val cleaned = text.trim()
        if (cleaned.isEmpty()) return@withContext TtsSpeakOutcome("", false)

        stop()
        stopRequested.set(false)

        val installedIds = listInstalledVoiceIds()
        val pack = TtsVoiceCatalog.pickInstalledForLanguage(langCode, installedIds, preferredVoiceByLang)

        if (pack != null) {
            val outcome = TtsSpeakOutcome(
                engineLabel = pack.engineBadge,
                usedNeural = true,
                suggestedPackId = null,
            )
            onEngineResolved(outcome)
            speakWithSherpa(pack, cleaned, langCode, speed)
            return@withContext outcome
        }

        // Instant zero-download fallback to Android's built-in offline TextToSpeech
        val suggested = TtsVoiceCatalog.recommendedForLanguage(langCode)?.id
        val outcome = TtsSpeakOutcome(
            engineLabel = "System Offline TTS",
            usedNeural = false,
            suggestedPackId = suggested,
        )
        onEngineResolved(outcome)
        speakWithSystemOfflineTts(cleaned, langCode, speed)
        outcome
    }

    private suspend fun speakWithSherpa(
        pack: TtsVoicePack,
        text: String,
        langCode: String,
        speed: Float,
    ) = ttsMutex.withLock {
        if (stopRequested.get()) return@withLock
        val kokoroMapping = if (pack.type == TtsVoiceType.KOKORO_MULTI) {
            TtsVoiceCatalog.kokoroSpeakers[langCode]
                ?: TtsVoiceCatalog.kokoroSpeakers[langCode.substringBefore('-')]
                ?: KokoroSpeakerMapping(3, "en-us", "af_heart")
        } else {
            null
        }
        val kokoroConfigLang = when (kokoroMapping?.espeakLang) {
            null, "en-us", "zh" -> ""
            else -> kokoroMapping.espeakLang
        }

        val tts = ensureSherpaLoadedLocked(pack, kokoroConfigLang)
        val sid = kokoroMapping?.speakerId ?: 0
        val sentences = splitIntoSpeechSentences(text)
        if (sentences.isEmpty()) return@withLock

        var track: AudioTrack? = null
        var totalFramesWritten = 0L
        var trackSampleRate = tts.sampleRate().coerceIn(8000, 48000)

        try {
            for (sentence in sentences) {
                if (stopRequested.get()) break
                val audio = tts.generate(text = sentence, sid = sid, speed = speed)
                if (stopRequested.get()) break
                val samples = audio.samples
                if (samples.isEmpty()) continue

                val sr = audio.sampleRate.takeIf { it in 8000..48000 } ?: trackSampleRate
                if (track == null) {
                    trackSampleRate = sr
                    val minBuf = AudioTrack.getMinBufferSize(
                        sr,
                        AudioFormat.CHANNEL_OUT_MONO,
                        AudioFormat.ENCODING_PCM_16BIT,
                    ).coerceAtLeast(sr / 2 * 2)

                    val created = AudioTrack.Builder()
                        .setAudioAttributes(
                            AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_MEDIA)
                                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                                .build()
                        )
                        .setAudioFormat(
                            AudioFormat.Builder()
                                .setSampleRate(sr)
                                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                                .build()
                        )
                        .setBufferSizeInBytes(minBuf * 2)
                        .setTransferMode(AudioTrack.MODE_STREAM)
                        .build()

                    track = created
                    activeTrack = created
                    created.play()
                }

                val pcm16 = ShortArray(samples.size)
                var peak = 0f
                for (i in samples.indices) {
                    val v = samples[i].coerceIn(-1f, 1f)
                    val av = if (v < 0f) -v else v
                    if (av > peak) peak = av
                    pcm16[i] = (v * 32767f).toInt().coerceIn(-32768, 32767).toShort()
                }
                Log.i(tag, "Sherpa TTS playing ${pcm16.size} samples @ ${sr}Hz (peak=%.3f)".format(peak))

                var offset = 0
                val chunkSize = 4096
                while (offset < pcm16.size && !stopRequested.get()) {
                    val toWrite = minOf(chunkSize, pcm16.size - offset)
                    val written = track.write(
                        pcm16,
                        offset,
                        toWrite,
                        AudioTrack.WRITE_BLOCKING,
                    )
                    if (written <= 0) break
                    offset += written
                    totalFramesWritten += written.toLong()
                }
            }

            val tr = track
            if (tr != null && !stopRequested.get() && totalFramesWritten > 0L) {
                val padFrames = (trackSampleRate * 15) / 100
                if (padFrames > 0) {
                    val silence = ShortArray(padFrames)
                    val written = tr.write(silence, 0, silence.size, AudioTrack.WRITE_BLOCKING)
                    if (written > 0) totalFramesWritten += written.toLong()
                }
                val drainStart = System.currentTimeMillis()
                while (!stopRequested.get() && System.currentTimeMillis() - drainStart < 6000L) {
                    val played = tr.playbackHeadPosition.toLong() and 0xFFFFFFFFL
                    if (played >= totalFramesWritten) break
                    try {
                        Thread.sleep(25)
                    } catch (_: InterruptedException) {
                        break
                    }
                }
                try {
                    tr.stop()
                } catch (_: Throwable) {
                }
            }
        } finally {
            activeTrack = null
            try {
                track?.release()
            } catch (_: Throwable) {
            }
        }
    }

    private fun splitIntoSpeechSentences(text: String): List<String> {
        val cleaned = text.trim()
        if (cleaned.isEmpty()) return emptyList()
        if (cleaned.length <= 220) return listOf(cleaned)

        val parts = mutableListOf<String>()
        val current = StringBuilder()
        for (paragraph in cleaned.split(Regex("\\n+"))) {
            val trimmedPara = paragraph.trim()
            if (trimmedPara.isEmpty()) continue
            val rawSentences = trimmedPara.split(Regex("(?<=[.!?。！？;])\\s+"))
            for (s in rawSentences) {
                val piece = s.trim()
                if (piece.isEmpty()) continue
                if (current.isNotEmpty() && current.length + piece.length + 1 > 220) {
                    parts.add(current.toString().trim())
                    current.clear()
                }
                if (current.isNotEmpty()) current.append(' ')
                current.append(piece)
            }
            if (current.isNotEmpty()) {
                parts.add(current.toString().trim())
                current.clear()
            }
        }
        return if (parts.isEmpty()) listOf(cleaned) else parts
    }

    private fun ensureSherpaLoadedLocked(pack: TtsVoicePack, kokoroLang: String): OfflineTts {
        val cacheKey = if (kokoroLang.isEmpty()) pack.id else "${pack.id}:$kokoroLang"
        if (loadedVoiceId == cacheKey && loadedSherpaTts != null) {
            return loadedSherpaTts!!
        }
        unloadSherpaLocked()

        val dir = File(voicesDir, pack.id)
        val onnxFile = findOnnxModel(dir) ?: error("Missing .onnx model for voice ${pack.id}.")
        val tokensFile = File(dir, "tokens.txt")
        if (!tokensFile.isFile) error("Missing tokens.txt for voice ${pack.id}.")
        val espeakDir = File(dir, "espeak-ng-data").takeIf { it.isDirectory }?.absolutePath ?: ""

        val ttsThreads = Runtime.getRuntime().availableProcessors().coerceIn(2, 4)
        val modelCfg = when (pack.type) {
            TtsVoiceType.KOKORO_MULTI -> {
                val voicesBin = File(dir, "voices.bin")
                if (!voicesBin.isFile) error("Chýba voices.bin pre Kokoro.")
                val dictDir = File(dir, "dict").takeIf { it.isDirectory }?.absolutePath ?: ""
                val lexicons = listOf("lexicon-us-en.txt", "lexicon-zh.txt")
                    .map { File(dir, it) }
                    .filter { it.isFile }
                    .joinToString(",") { it.absolutePath }
                OfflineTtsModelConfig(
                    kokoro = OfflineTtsKokoroModelConfig(
                        model = onnxFile.absolutePath,
                        voices = voicesBin.absolutePath,
                        tokens = tokensFile.absolutePath,
                        dataDir = espeakDir,
                        lexicon = lexicons,
                        lang = kokoroLang,
                        dictDir = dictDir,
                    ),
                    numThreads = ttsThreads,
                    debug = false,
                    provider = "cpu",
                )
            }
            TtsVoiceType.VITS -> {
                val lexFile = File(dir, "lexicon.txt").takeIf { it.isFile }?.absolutePath ?: ""
                OfflineTtsModelConfig(
                    vits = OfflineTtsVitsModelConfig(
                        model = onnxFile.absolutePath,
                        lexicon = lexFile,
                        tokens = tokensFile.absolutePath,
                        dataDir = espeakDir,
                    ),
                    numThreads = ttsThreads,
                    debug = false,
                    provider = "cpu",
                )
            }
        }

        val ruleFsts = listOf("phone-zh.fst", "date-zh.fst", "number-zh.fst")
            .map { File(dir, it) }
            .filter { it.isFile }
            .joinToString(",") { it.absolutePath }

        val cfg = OfflineTtsConfig(
            model = modelCfg,
            ruleFsts = ruleFsts,
            maxNumSentences = 1,
            silenceScale = 0.2f,
        )
        Log.i(tag, "Loading Sherpa-ONNX voice $cacheKey from ${onnxFile.name}")
        val tts = OfflineTts(assetManager = null, config = cfg)
        loadedVoiceId = cacheKey
        loadedSherpaTts = tts
        return tts
    }

    private fun unloadSherpaLocked() {
        try {
            loadedSherpaTts?.free()
        } catch (_: Throwable) {
        }
        loadedSherpaTts = null
        loadedVoiceId = null
    }

    private suspend fun ensureSystemTtsReady(): TextToSpeech? {
        if (systemTts != null && systemTtsReady.get()) return systemTts
        return withTimeoutOrNull(4500L) {
            suspendCancellableCoroutine { cont ->
                var engine: TextToSpeech? = null
                engine = TextToSpeech(context.applicationContext) { status ->
                    if (status == TextToSpeech.SUCCESS) {
                        systemTts = engine
                        systemTtsReady.set(true)
                        if (cont.isActive) cont.resume(engine)
                    } else {
                        if (cont.isActive) cont.resume(null)
                    }
                }
            }
        }
    }

    private suspend fun speakWithSystemOfflineTts(text: String, langCode: String, speed: Float) {
        val tts = ensureSystemTtsReady()
            ?: error("System offline TTS is not available. Download a neural voice in the Models tab.")

        val langInfo = LanguageCatalog.find(langCode)
        val locale = Locale.forLanguageTag(langInfo.bcp47)
        val avail = tts.isLanguageAvailable(locale)
        if (avail == TextToSpeech.LANG_MISSING_DATA || avail == TextToSpeech.LANG_NOT_SUPPORTED) {
            val baseAvail = tts.isLanguageAvailable(Locale.forLanguageTag(langInfo.code.substringBefore('-')))
            if (baseAvail == TextToSpeech.LANG_MISSING_DATA || baseAvail == TextToSpeech.LANG_NOT_SUPPORTED) {
                error("No offline voice installed for ${langInfo.nameEn}. Download a neural voice in the Models tab.")
            } else {
                tts.language = Locale.forLanguageTag(langInfo.code.substringBefore('-'))
            }
        } else {
            tts.language = locale
        }

        tts.setSpeechRate(speed.coerceIn(0.5f, 2.0f))

        // Prefer strictly offline voice when available on device
        try {
            val offlineVoice = tts.voices
                ?.filter { !it.isNetworkConnectionRequired }
                ?.firstOrNull { it.locale.language.equals(locale.language, ignoreCase = true) }
            if (offlineVoice != null) {
                tts.voice = offlineVoice
            }
        } catch (_: Throwable) {
        }

        val utteranceId = UUID.randomUUID().toString()
        suspendCancellableCoroutine<Unit> { cont ->
            tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(id: String?) {}
                override fun onDone(id: String?) {
                    if (id == utteranceId && cont.isActive) cont.resume(Unit)
                }
                @Deprecated("Deprecated in Java")
                override fun onError(id: String?) {
                    if (id == utteranceId && cont.isActive) {
                        cont.resumeWithException(IllegalStateException("System offline TTS failed for ${langInfo.nameEn}."))
                    }
                }
                override fun onError(id: String?, errorCode: Int) {
                    if (id == utteranceId && cont.isActive) {
                        cont.resumeWithException(IllegalStateException("System offline TTS error ($errorCode) for ${langInfo.nameEn}."))
                    }
                }
            })
            val params = Bundle().apply {
                putString(TextToSpeech.Engine.KEY_FEATURE_NETWORK_SYNTHESIS, "false")
            }
            val res = tts.speak(text, TextToSpeech.QUEUE_FLUSH, params, utteranceId)
            if (res == TextToSpeech.ERROR && cont.isActive) {
                cont.resumeWithException(IllegalStateException("System offline TTS failed for ${langInfo.nameEn}."))
            }
            cont.invokeOnCancellation {
                try { tts.stop() } catch (_: Throwable) {}
            }
        }
    }

    private fun findOnnxModel(dir: File): File? {
        val files = dir.listFiles()?.filter { it.isFile && it.name.endsWith(".onnx", ignoreCase = true) }.orEmpty()
        return files.firstOrNull { it.name.contains("int8", ignoreCase = true) } ?: files.firstOrNull()
    }

    fun release() {
        stop()
        unloadSherpaLocked()
        try {
            systemTts?.shutdown()
        } catch (_: Throwable) {
        }
        systemTts = null
        systemTtsReady.set(false)
    }
}
