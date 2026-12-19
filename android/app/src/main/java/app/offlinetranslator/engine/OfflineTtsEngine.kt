package app.offlinetranslator.engine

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
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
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

data class SynthesizedAudio(
    val pcm16: ShortArray,
    val sampleRate: Int,
    val engineLabel: String,
)

/**
 * 100% offline Text-to-Speech engine for Android:
 * 1) Primary: Sherpa-ONNX on-device neural TTS (Kokoro-82M + Piper VITS + Coqui/Mimic3/MMS)
 *    with real-time streaming AudioTrack playback and instant cancellation.
 * 2) Automatic fallback: Android's built-in offline TextToSpeech engine (zero extra downloads).
 */
class OfflineTtsEngine(private val context: Context) {
    companion object {
        /**
         * Trims dead leading/trailing air and compresses overly long Piper/VITS internal pauses
         * so audiobooks play smoothly even at 1.25x–2.0x speed.
         */
        fun compressSpeechPauses(
            samples: FloatArray,
            sampleRate: Int,
            speed: Float = 1.0f,
            threshold: Float = 0.008f,
        ): ShortArray {
            val n = samples.size
            if (n == 0 || sampleRate <= 0) return ShortArray(0)
            val spd = speed.coerceIn(0.6f, 2.0f)
            val leadKeep = (sampleRate * 0.015f).toInt().coerceAtLeast(1)
            val trailKeep = (sampleRate * 0.035f).toInt().coerceAtLeast(1)
            val maxPauseSec = (0.18f / spd).coerceIn(0.08f, 0.22f)
            val maxInternalPause = (sampleRate * maxPauseSec).toInt().coerceAtLeast(1)

            var firstVoice = -1
            for (i in 0 until n) {
                val av = if (samples[i] < 0f) -samples[i] else samples[i]
                if (av >= threshold) {
                    firstVoice = i
                    break
                }
            }
            if (firstVoice == -1) {
                val keep = minOf(n, (sampleRate * 0.05f).toInt())
                return ShortArray(keep)
            }

            var lastVoice = firstVoice
            for (i in n - 1 downTo firstVoice) {
                val av = if (samples[i] < 0f) -samples[i] else samples[i]
                if (av >= threshold) {
                    lastVoice = i
                    break
                }
            }

            val start = (firstVoice - leadKeep).coerceAtLeast(0)
            val end = (lastVoice + trailKeep + 1).coerceAtMost(n)
            val tmp = ShortArray(end - start)
            var outLen = 0
            var silentRun = 0
            for (i in start until end) {
                val v = samples[i].coerceIn(-1f, 1f)
                val av = if (v < 0f) -v else v
                if (av < threshold) {
                    silentRun++
                    if (silentRun <= maxInternalPause) {
                        tmp[outLen++] = (v * 32767f).toInt().coerceIn(-32768, 32767).toShort()
                    }
                } else {
                    silentRun = 0
                    tmp[outLen++] = (v * 32767f).toInt().coerceIn(-32768, 32767).toShort()
                }
            }
            return if (outLen == tmp.size) tmp else tmp.copyOf(outLen)
        }

        internal fun buildWavHeader(sampleRate: Int, dataBytes: Long): ByteArray {
            val totalDataLen = (dataBytes + 36L).coerceAtMost(0xFFFFFFFFL)
            val clampedData = dataBytes.coerceAtMost(0xFFFFFFFFL)
            val byteRate = sampleRate * 2 // mono 16-bit PCM
            val bb = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
            bb.put("RIFF".toByteArray(Charsets.US_ASCII))
            bb.putInt(totalDataLen.toInt())
            bb.put("WAVE".toByteArray(Charsets.US_ASCII))
            bb.put("fmt ".toByteArray(Charsets.US_ASCII))
            bb.putInt(16) // PCM chunk size
            bb.putShort(1) // PCM format
            bb.putShort(1) // mono
            bb.putInt(sampleRate)
            bb.putInt(byteRate)
            bb.putShort(2) // block align
            bb.putShort(16) // bits per sample
            bb.put("data".toByteArray(Charsets.US_ASCII))
            bb.putInt(clampedData.toInt())
            return bb.array()
        }
    }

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
                error("Voice download requires HTTPS.")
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
                if (++redirects > 10) error("Too many redirects while downloading voice.")
            } else {
                break
            }
        }

        val respCode = conn.responseCode
        if (respCode !in 200..299) {
            conn.disconnect()
            error("Voice download failed (HTTP $respCode)")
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
                        if (++entryCount > maxEntries) error("Voice archive exceeded maximum entry limit.")
                        val name = entry.name
                        if (name.contains("..") || name.startsWith("/") || name.startsWith("\\")) {
                            error("Invalid path in voice archive: $name")
                        }
                        val outFile = File(destRoot, name)
                        if (!outFile.canonicalPath.startsWith(canonicalRoot) && outFile.canonicalPath != destRoot.canonicalPath) {
                            error("Zip-Slip protection blocked path: $name")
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
                                        error("Voice archive exceeded safety size limit.")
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
        forcedVoiceId: String? = null,
        onEngineResolved: (TtsSpeakOutcome) -> Unit = {},
    ): TtsSpeakOutcome = withContext(Dispatchers.IO) {
        val cleaned = text.trim()
        if (cleaned.isEmpty()) return@withContext TtsSpeakOutcome("", false)

        stop()
        stopRequested.set(false)

        val pack = resolveSherpaPack(langCode, preferredVoiceByLang, forcedVoiceId)

        if (pack != null) {
            val outcome = TtsSpeakOutcome(
                engineLabel = pack.title,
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

    private fun resolveSherpaPack(
        langCode: String,
        preferredVoiceByLang: Map<String, String>,
        forcedVoiceId: String?,
    ): TtsVoicePack? {
        val installedIds = listInstalledVoiceIds()
        if (!forcedVoiceId.isNullOrBlank() && forcedVoiceId in installedIds) {
            TtsVoiceCatalog.findById(forcedVoiceId)?.let { return it }
        }
        return TtsVoiceCatalog.pickInstalledForLanguage(langCode, installedIds, preferredVoiceByLang)
    }

    /**
     * Synthesize a paragraph into silence-trimmed PCM16 audio off the playback thread
     * for seamless lookahead audiobook playback (returns null when falling back to system TTS).
     */
    suspend fun synthesizePcm(
        text: String,
        langCode: String,
        speed: Float = 1.0f,
        preferredVoiceByLang: Map<String, String> = emptyMap(),
        forcedVoiceId: String? = null,
    ): SynthesizedAudio? = withContext(Dispatchers.IO) {
        val cleaned = text.trim()
        if (cleaned.isEmpty()) return@withContext null
        val pack = resolveSherpaPack(langCode, preferredVoiceByLang, forcedVoiceId) ?: return@withContext null

        ttsMutex.withLock {
            if (!coroutineContext.isActive) return@withLock null
            val (tts, sid) = prepareSherpaLocked(pack, langCode)
            val sentences = splitIntoSpeechSentences(cleaned)
            if (sentences.isEmpty()) return@withLock null

            val chunks = mutableListOf<ShortArray>()
            var sr = tts.sampleRate().coerceIn(8000, 48000)
            val gapSamples = (sr * (0.065f / speed.coerceIn(0.6f, 2.0f)).coerceIn(0.03f, 0.1f)).toInt()

            for ((idx, sentence) in sentences.withIndex()) {
                if (!coroutineContext.isActive) return@withLock null
                val audio = tts.generate(text = sentence, sid = sid, speed = speed.coerceIn(0.5f, 2.0f))
                if (audio.samples.isEmpty()) continue
                sr = audio.sampleRate.takeIf { it in 8000..48000 } ?: sr
                val tight = compressSpeechPauses(audio.samples, sr, speed)
                if (tight.isNotEmpty()) {
                    if (chunks.isNotEmpty() && gapSamples > 0) {
                        chunks += ShortArray(gapSamples)
                    }
                    chunks += tight
                }
            }
            if (chunks.isEmpty()) return@withLock null
            val totalLen = chunks.sumOf { it.size }
            val merged = ShortArray(totalLen)
            var pos = 0
            for (c in chunks) {
                System.arraycopy(c, 0, merged, pos, c.size)
                pos += c.size
            }
            SynthesizedAudio(pcm16 = merged, sampleRate = sr, engineLabel = pack.title)
        }
    }

    /** Play pre-synthesized PCM16 audio directly with minimal gap and instant cancellation. */
    suspend fun playPreSynthesized(audio: SynthesizedAudio) = withContext(Dispatchers.IO) {
        if (audio.pcm16.isEmpty()) return@withContext
        stopRequested.set(false)
        val sr = audio.sampleRate.coerceIn(8000, 48000)
        val minBuf = AudioTrack.getMinBufferSize(
            sr,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        ).coerceAtLeast(sr / 2 * 2)

        val track = AudioTrack.Builder()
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

        var totalFramesWritten = 0L
        try {
            activeTrack = track
            track.play()
            var offset = 0
            val chunkSize = 4096
            while (offset < audio.pcm16.size && !stopRequested.get() && coroutineContext.isActive) {
                val toWrite = minOf(chunkSize, audio.pcm16.size - offset)
                val written = track.write(audio.pcm16, offset, toWrite, AudioTrack.WRITE_BLOCKING)
                if (written <= 0) break
                offset += written
                totalFramesWritten += written.toLong()
            }
            if (!stopRequested.get() && coroutineContext.isActive && totalFramesWritten > 0L) {
                val padFrames = (sr * 5) / 100 // crisp 50ms tail so last syllable never clips
                if (padFrames > 0) {
                    val silence = ShortArray(padFrames)
                    val written = track.write(silence, 0, silence.size, AudioTrack.WRITE_BLOCKING)
                    if (written > 0) totalFramesWritten += written.toLong()
                }
                val drainStart = System.currentTimeMillis()
                while (!stopRequested.get() && coroutineContext.isActive && System.currentTimeMillis() - drainStart < 6000L) {
                    val played = track.playbackHeadPosition.toLong() and 0xFFFFFFFFL
                    if (played >= totalFramesWritten) break
                    try {
                        Thread.sleep(15)
                    } catch (_: InterruptedException) {
                        break
                    }
                }
                try { track.stop() } catch (_: Throwable) {}
            }
        } finally {
            if (activeTrack === track) activeTrack = null
            try { track.release() } catch (_: Throwable) {}
        }
    }

    /**
     * Synthesize an entire list of document/book sections directly into a single offline RIFF/WAVE file
     * on disk with constant memory usage and crisp speed-scaled pauses between paragraphs.
     */
    suspend fun exportSectionsToWav(
        sections: List<String>,
        langCode: String,
        speed: Float = 1.0f,
        preferredVoiceByLang: Map<String, String> = emptyMap(),
        forcedVoiceId: String? = null,
        outFile: File,
        onProgress: (done: Int, total: Int) -> Unit = { _, _ -> },
    ): TtsSpeakOutcome = withContext(Dispatchers.IO) {
        val pack = resolveSherpaPack(langCode, preferredVoiceByLang, forcedVoiceId)
            ?: error("No offline Sherpa-ONNX neural voice installed for '$langCode'. Download a voice in the Models tab first.")
        if (sections.isEmpty()) error("No readable text sections to export.")

        val spd = speed.coerceIn(0.5f, 2.0f)
        val pauseSec = (0.14f / spd).coerceIn(0.07f, 0.20f)
        var sampleRate = 22050
        var totalDataBytes = 0L

        ttsMutex.withLock {
            val (tts, sid) = prepareSherpaLocked(pack, langCode)
            sampleRate = tts.sampleRate().coerceIn(8000, 48000)
            val paraPauseBytes = ByteArray((sampleRate * pauseSec).toInt() * 2)

            RandomAccessFile(outFile, "rw").use { raf ->
                raf.setLength(0L)
                raf.write(buildWavHeader(sampleRate, 0L))

                for ((idx, sec) in sections.withIndex()) {
                    if (!coroutineContext.isActive) {
                        outFile.delete()
                        error("WAV export cancelled.")
                    }
                    onProgress(idx, sections.size)
                    val sentences = splitIntoSpeechSentences(sec)
                    for (sentence in sentences) {
                        if (!coroutineContext.isActive) {
                            outFile.delete()
                            error("WAV export cancelled.")
                        }
                        val audio = tts.generate(text = sentence, sid = sid, speed = spd)
                        if (audio.samples.isEmpty()) continue
                        if (totalDataBytes == 0L && audio.sampleRate in 8000..48000) {
                            sampleRate = audio.sampleRate
                        }
                        val pcm = compressSpeechPauses(audio.samples, sampleRate, spd)
                        if (pcm.isNotEmpty()) {
                            val bytes = ByteArray(pcm.size * 2)
                            val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
                            for (s in pcm) bb.putShort(s)
                            raf.write(bytes)
                            totalDataBytes += bytes.size.toLong()
                        }
                    }
                    if (totalDataBytes > 0L && idx < sections.lastIndex) {
                        raf.write(paraPauseBytes)
                        totalDataBytes += paraPauseBytes.size.toLong()
                    }
                }
                if (totalDataBytes == 0L) error("TTS produced empty audio.")
                raf.seek(0L)
                raf.write(buildWavHeader(sampleRate, totalDataBytes))
            }
        }
        onProgress(sections.size, sections.size)
        TtsSpeakOutcome(engineLabel = pack.title, usedNeural = true)
    }

    private fun prepareSherpaLocked(pack: TtsVoicePack, langCode: String): Pair<OfflineTts, Int> {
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
        return tts to sid
    }

    private suspend fun speakWithSherpa(
        pack: TtsVoicePack,
        text: String,
        langCode: String,
        speed: Float,
    ) = ttsMutex.withLock {
        if (stopRequested.get()) return@withLock
        val (tts, sid) = prepareSherpaLocked(pack, langCode)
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

                val pcm16 = compressSpeechPauses(samples, sr, speed)
                if (pcm16.isEmpty()) continue
                Log.i(tag, "Sherpa TTS playing ${pcm16.size} trimmed samples @ ${sr}Hz (raw=${samples.size})")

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
                val padFrames = (trackSampleRate * 6) / 100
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
                        Thread.sleep(15)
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
                if (!voicesBin.isFile) error("Missing voices.bin for Kokoro voice.")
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
