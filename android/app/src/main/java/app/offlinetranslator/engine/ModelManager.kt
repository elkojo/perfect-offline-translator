package app.offlinetranslator.engine

import android.app.ActivityManager
import android.content.Context
import android.net.Uri
import android.os.StatFs
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import kotlin.coroutines.coroutineContext

data class LocalGgufFile(
    val name: String,
    val path: String,
    val sizeBytes: Long,
    val profile: String,
) {
    val isLiteRt: Boolean
        get() = name.endsWith(".litertlm", ignoreCase = true) || name.endsWith(".task", ignoreCase = true)

    val sizeLabel: String
        get() {
            val gb = sizeBytes / (1024.0 * 1024.0 * 1024.0)
            return if (gb >= 1.0) "%.2f GB".format(gb) else "%.0f MB".format(sizeBytes / (1024.0 * 1024.0))
        }
}

class ModelManager(private val context: Context) {
    val modelsDir: File = File(context.filesDir, "models").apply { mkdirs() }

    fun getDeviceTotalRamBytes(): Long {
        return try {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            val mi = ActivityManager.MemoryInfo()
            am.getMemoryInfo(mi)
            mi.totalMem
        } catch (_: Throwable) {
            8_000_000_000L
        }
    }

    fun getAvailableRamBytes(): Long {
        return try {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            val mi = ActivityManager.MemoryInfo()
            am.getMemoryInfo(mi)
            mi.availMem
        } catch (_: Throwable) {
            4_000_000_000L
        }
    }

    fun getAvailableStorageBytes(): Long {
        return try {
            StatFs(modelsDir.absolutePath).availableBytes
        } catch (_: Throwable) {
            Long.MAX_VALUE
        }
    }

    fun inferProfile(filename: String): String {
        val low = filename.lowercase()
        return when {
            low.endsWith(".litertlm") || low.endsWith(".task") -> when {
                low.contains("translategemma") -> "litert_translategemma"
                low.contains("hy-mt") || low.contains("hymt") || low.contains("hunyuan") -> "litert_hymt3"
                low.contains("google_tensor") || low.contains("tensor_g") || low.contains("_npu") -> "litert_npu"
                low.contains("-gpu") || low.contains("_gpu") -> "litert_gpu"
                else -> "litert_auto"
            }
            low.contains("translategemma") -> "translategemma"
            low.contains("hy-mt") || low.contains("hymt") || low.contains("hunyuan-mt") -> "hymt3"
            low.contains("qwen3") || low.contains("qwen4") -> "qwen_nothink"
            else -> "llm"
        }
    }

    fun listInstalledModels(): List<LocalGgufFile> {
        return modelsDir.listFiles()
            ?.filter {
                it.isFile &&
                    (it.name.endsWith(".gguf", ignoreCase = true) || it.name.endsWith(".litertlm", ignoreCase = true)) &&
                    it.length() > 10_000_000L
            }
            ?.sortedBy { it.name }
            ?.map { f ->
                LocalGgufFile(f.name, f.absolutePath, f.length(), inferProfile(f.name))
            } ?: emptyList()
    }

    fun deleteModel(path: String) {
        val f = File(path)
        if (f.parentFile == modelsDir && f.exists()) {
            f.delete()
        }
    }

    /**
     * One-time download of an offline GGUF weight file with HTTP Range resume support.
     */
    suspend fun downloadModel(
        spec: RecommendedGguf,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit,
    ): File = withContext(Dispatchers.IO) {
        NetworkGuard.assertNetworkAllowed("GGUF model download (${spec.filename})")
        val target = File(modelsDir, spec.filename)
        val tmp = File(modelsDir, "${spec.filename}.part")

        val existingBytes = if (tmp.exists()) tmp.length() else 0L
        val needed = (spec.sizeBytesEstimate - existingBytes).coerceAtLeast(0L) + 150_000_000L
        if (getAvailableStorageBytes() < needed) {
            error("Not enough free space for ${spec.title} (~${spec.sizeLabel} required).")
        }

        var urlStr = spec.downloadUrl
        var conn: HttpURLConnection
        var redirects = 0
        while (true) {
            val parsedUrl = URL(urlStr)
            if (!parsedUrl.protocol.equals("https", ignoreCase = true)) {
                error("Blocked for security: model downloads require HTTPS ($urlStr).")
            }
            conn = (parsedUrl.openConnection() as HttpURLConnection).apply {
                connectTimeout = 20_000
                readTimeout = 30_000
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", "PerfectOfflineTranslator-Android/1.1")
                if (existingBytes > 0L) {
                    setRequestProperty("Range", "bytes=$existingBytes-")
                }
            }
            val code = conn.responseCode
            if (code in 301..308) {
                val loc = conn.getHeaderField("Location") ?: break
                conn.disconnect()
                urlStr = URL(URL(urlStr), loc).toString()
                if (++redirects > 10) error("Too many redirects while downloading model.")
            } else {
                break
            }
        }

        val respCode = conn.responseCode
        if (respCode !in 200..299 && respCode != 206) {
            conn.disconnect()
            error("Download failed (HTTP $respCode)")
        }

        val resuming = (respCode == 206 && existingBytes > 0L)
        val contentLen = conn.contentLengthLong
        val total = when {
            resuming && contentLen > 0L -> existingBytes + contentLen
            contentLen > 0L -> contentLen
            else -> spec.sizeBytesEstimate
        }
        var downloaded = if (resuming) existingBytes else 0L
        var lastReport = 0L

        try {
            onProgress(downloaded, total)
            conn.inputStream.use { input ->
                FileOutputStream(tmp, resuming).use { out ->
                    val buf = ByteArray(128 * 1024)
                    while (coroutineContext.isActive) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        out.write(buf, 0, read)
                        downloaded += read
                        val now = System.currentTimeMillis()
                        if (now - lastReport > 200) {
                            onProgress(downloaded, total)
                            lastReport = now
                        }
                    }
                }
            }
            if (!coroutineContext.isActive) {
                // Keep .part file so next attempt resumes cleanly!
                error("Download paused.")
            }
            onProgress(downloaded, total)
            if (target.exists()) target.delete()
            if (!tmp.renameTo(target)) error("Failed to save downloaded GGUF file.")
            target
        } finally {
            conn.disconnect()
        }
    }

    /**
     * Import any user-supplied .gguf or .litertlm model from phone storage (works 100% offline via USB copy).
     */
    suspend fun importLocalGguf(
        uri: Uri,
        onProgress: (copiedBytes: Long) -> Unit,
    ): File = withContext(Dispatchers.IO) {
        val displayName = resolveFilename(uri) ?: "custom_model.gguf"
        val baseOnly = displayName.substringAfterLast('/').substringAfterLast('\\')
            .replace(Regex("[^A-Za-z0-9._-]"), "_")
            .trim('.')
            .ifBlank { "custom_model.gguf" }
        val safeName = when {
            baseOnly.endsWith(".gguf", ignoreCase = true) -> baseOnly
            baseOnly.endsWith(".litertlm", ignoreCase = true) -> baseOnly
            else -> "$baseOnly.gguf"
        }
        val dest = File(modelsDir, safeName)
        if (dest.canonicalFile.parentFile != modelsDir.canonicalFile) {
            error("Invalid model filename.")
        }
        var copied = 0L
        var lastReport = 0L
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(dest).use { out ->
                val buf = ByteArray(128 * 1024)
                while (coroutineContext.isActive) {
                    val read = input.read(buf)
                    if (read <= 0) break
                    out.write(buf, 0, read)
                    copied += read
                    val now = System.currentTimeMillis()
                    if (now - lastReport > 200) {
                        onProgress(copied)
                        lastReport = now
                    }
                }
            }
        } ?: error("Failed to open selected GGUF file.")
        onProgress(copied)
        dest
    }

    private fun resolveFilename(uri: Uri): String? {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) return c.getString(0)
        }
        return uri.lastPathSegment?.substringAfterLast('/')
    }
}
