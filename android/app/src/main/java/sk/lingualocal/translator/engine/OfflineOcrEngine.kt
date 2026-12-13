package sk.lingualocal.translator.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.util.Log
import com.googlecode.tesseract.android.TessBaseAPI
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import kotlin.coroutines.coroutineContext

/**
 * 100% offline, open-source Tesseract 5 OCR engine for scanned / image-only PDFs and photos.
 * Uses compact tessdata_fast language packs (~1.5–4 MB each) with zero Google Play Services dependencies
 * (runs cleanly on GrapheneOS & de-Googled Android).
 */
class OfflineOcrEngine(private val context: Context) {
    private val tag = "OfflineOcrEngine"
    val ocrRootDir: File = File(context.filesDir, "ocr").apply { mkdirs() }
    val tessDataDir: File = File(ocrRootDir, "tessdata").apply { mkdirs() }
    private val ocrMutex = Mutex()

    companion object {
        private const val TESSDATA_BASE = "https://github.com/tesseract-ocr/tessdata_fast/raw/main"
        private const val MAX_RENDER_PX = 2200

        /** Map our 55 language codes to official Tesseract tessdata_fast codes. */
        val langToTessCode: Map<String, String> = mapOf(
            "en" to "eng",
            "sk" to "slk",
            "cs" to "ces",
            "de" to "deu",
            "fr" to "fra",
            "fr-CA" to "fra",
            "es" to "spa",
            "es-MX" to "spa",
            "it" to "ita",
            "pl" to "pol",
            "hu" to "hun",
            "uk" to "ukr",
            "ru" to "rus",
            "pt" to "por",
            "pt-BR" to "por",
            "nl" to "nld",
            "sv" to "swe",
            "no" to "nor",
            "da" to "dan",
            "fi" to "fin",
            "ro" to "ron",
            "bg" to "bul",
            "hr" to "hrv",
            "sr" to "srp_latn",
            "sl" to "slv",
            "el" to "ell",
            "tr" to "tur",
            "lt" to "lit",
            "lv" to "lav",
            "et" to "est",
            "ca" to "cat",
            "is" to "isl",
            "ar" to "ara",
            "ar-EG" to "ara",
            "he" to "heb",
            "fa" to "fas",
            "zh" to "chi_sim",
            "zh-TW" to "chi_tra",
            "ja" to "jpn",
            "ko" to "kor",
            "vi" to "vie",
            "th" to "tha",
            "id" to "ind",
            "fil" to "tgl",
            "hi" to "hin",
            "bn" to "ben",
            "ur" to "urd",
            "ta" to "tam",
            "te" to "tel",
            "mr" to "mar",
            "gu" to "guj",
            "kn" to "kan",
            "ml" to "mal",
            "pa" to "pan",
            "sw" to "swa",
        )

        fun toTessCode(langCode: String): String {
            val clean = langCode.trim()
            if (clean.isBlank() || clean == "auto") return "eng"
            langToTessCode[clean]?.let { return it }
            langToTessCode[clean.substringBefore('-').lowercase()]?.let { return it }
            return "eng"
        }

        fun tessDataUrl(tessCode: String): String = "$TESSDATA_BASE/$tessCode.traineddata"
    }

    fun listInstalledTessCodes(): Set<String> {
        return tessDataDir.listFiles()
            ?.filter { it.isFile && it.name.endsWith(".traineddata") && it.length() > 100_000L }
            ?.map { it.name.removeSuffix(".traineddata") }
            ?.toSet()
            ?: emptySet()
    }

    fun firstRunTessCodes(appLangCode: String): List<String> {
        val out = linkedSetOf<String>()
        val primary = toTessCode(appLangCode)
        if (primary != "eng") out += primary
        out += "eng"
        return out.toList()
    }

    suspend fun ensureTessData(tessCode: String): File = withContext(Dispatchers.IO) {
        val safeCode = tessCode.replace(Regex("[^a-zA-Z0-9_]"), "")
        if (safeCode.isBlank()) error("Invalid OCR language code.")
        val dest = File(tessDataDir, "$safeCode.traineddata")
        if (dest.isFile && dest.length() > 100_000L) return@withContext dest

        NetworkGuard.assertNetworkAllowed("OCR language pack download ($safeCode)")

        val tmp = File(tessDataDir, "$safeCode.traineddata.part")
        var urlStr = tessDataUrl(safeCode)
        var conn: HttpURLConnection
        var redirects = 0
        while (true) {
            val parsed = URL(urlStr)
            if (!parsed.protocol.equals("https", ignoreCase = true)) {
                error("OCR download requires HTTPS.")
            }
            conn = (parsed.openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 30_000
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", "PerfectOfflineTranslator-Android/1.4")
            }
            val code = conn.responseCode
            if (code in 301..308) {
                val loc = conn.getHeaderField("Location") ?: break
                conn.disconnect()
                urlStr = URL(URL(urlStr), loc).toString()
                if (++redirects > 10) error("Too many redirects downloading OCR pack.")
            } else {
                break
            }
        }
        val rc = conn.responseCode
        if (rc !in 200..299) {
            conn.disconnect()
            error("OCR pack download failed for $safeCode (HTTP $rc).")
        }
        try {
            var written = 0L
            val maxBytes = 40L * 1024L * 1024L // 40 MB safety cap per tessdata file
            conn.inputStream.use { inp ->
                FileOutputStream(tmp).use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (coroutineContext.isActive) {
                        val n = inp.read(buf)
                        if (n <= 0) break
                        written += n
                        if (written > maxBytes) error("OCR pack exceeded safety size limit.")
                        out.write(buf, 0, n)
                    }
                }
            }
            if (!coroutineContext.isActive) {
                tmp.delete()
                error("OCR download cancelled.")
            }
            if (dest.exists()) dest.delete()
            if (!tmp.renameTo(dest)) {
                tmp.copyTo(dest, overwrite = true)
                tmp.delete()
            }
            dest
        } finally {
            conn.disconnect()
        }
    }

    /**
     * Resolve Tesseract multi-language string (e.g. "slk+eng") and download missing tiny packs if network is allowed.
     */
    private suspend fun resolveOcrLangString(langHint: String): String {
        val wanted = linkedSetOf<String>()
        if (langHint.isNotBlank() && langHint != "auto") {
            wanted += toTessCode(langHint)
        } else {
            val deviceTess = toTessCode(java.util.Locale.getDefault().language)
            if (deviceTess != "eng") wanted += deviceTess
        }
        wanted += "eng"

        val installed = listInstalledTessCodes()
        val ready = mutableListOf<String>()
        for (code in wanted) {
            if (code in installed) {
                ready += code
            } else if (!NetworkGuard.isLockedDown()) {
                try {
                    ensureTessData(code)
                    ready += code
                } catch (t: Throwable) {
                    Log.w(tag, "Could not fetch tessdata $code: ${t.message}")
                }
            }
        }
        if (ready.isEmpty()) {
            // Fall back to any installed pack when completely offline
            val anyInstalled = listInstalledTessCodes().firstOrNull()
            if (anyInstalled != null) return anyInstalled
            error(
                if (NetworkGuard.isLockedDown()) {
                    "Scanned PDF/image requires offline OCR data, but Network Lockdown is ON and no OCR pack is installed yet."
                } else {
                    "Could not download offline OCR language pack (check internet once to fetch ~2 MB Tesseract data)."
                }
            )
        }
        return ready.joinToString("+")
    }

    suspend fun recognizeBitmap(bitmap: Bitmap, langHint: String = "auto"): String = withContext(Dispatchers.IO) {
        val tessLang = resolveOcrLangString(langHint)
        ocrMutex.withLock {
            val argb = if (bitmap.config == Bitmap.Config.ARGB_8888) {
                bitmap
            } else {
                bitmap.copy(Bitmap.Config.ARGB_8888, false)
            }
            val api = TessBaseAPI()
            try {
                val ok = api.init(ocrRootDir.absolutePath, tessLang, TessBaseAPI.OEM_LSTM_ONLY)
                if (!ok) {
                    error("Failed to initialize offline Tesseract OCR ($tessLang).")
                }
                api.pageSegMode = TessBaseAPI.PageSegMode.PSM_AUTO
                api.setImage(argb)
                val raw = api.utF8Text.orEmpty()
                raw.replace(Regex("[ \\t]+\\n"), "\n")
                    .replace(Regex("\\n{3,}"), "\n\n")
                    .trim()
            } finally {
                try {
                    api.recycle()
                } catch (_: Throwable) {
                }
                if (argb !== bitmap) {
                    argb.recycle()
                }
            }
        }
    }

    /**
     * Render a single page of a scanned/image-only PDF at ~200 DPI via native Android PdfRenderer
     * and extract all readable text 100% offline via Tesseract 5.
     */
    suspend fun ocrPdfPage(pdfFile: File, pageIndexZeroBased: Int, langHint: String = "auto"): String =
        withContext(Dispatchers.IO) {
            val pfd = ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY)
            try {
                PdfRenderer(pfd).use { renderer ->
                    if (pageIndexZeroBased < 0 || pageIndexZeroBased >= renderer.pageCount) return@withContext ""
                    renderer.openPage(pageIndexZeroBased).use { page ->
                        // Scale ~2.5x (~180-200 DPI) capped cleanly at MAX_RENDER_PX to stay memory-safe
                        val scale = minOf(
                            2.6f,
                            MAX_RENDER_PX.toFloat() / page.width.coerceAtLeast(1),
                            MAX_RENDER_PX.toFloat() / page.height.coerceAtLeast(1),
                        ).coerceAtLeast(1.0f)
                        val w = (page.width * scale).toInt().coerceAtLeast(1)
                        val h = (page.height * scale).toInt().coerceAtLeast(1)
                        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                        try {
                            Canvas(bmp).drawColor(Color.WHITE)
                            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                            recognizeBitmap(bmp, langHint)
                        } finally {
                            bmp.recycle()
                        }
                    }
                }
            } finally {
                try {
                    pfd.close()
                } catch (_: Throwable) {
                }
            }
        }

    /**
     * Extract text from an image file (.png, .jpg, .jpeg, .webp) with OOM-safe downsampling.
     */
    suspend fun ocrImageUri(uri: Uri, langHint: String = "auto"): String = withContext(Dispatchers.IO) {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        val maxDim = maxOf(bounds.outWidth, bounds.outHeight)
        var sample = 1
        while (maxDim / sample > MAX_RENDER_PX) sample *= 2

        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val bmp = context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, opts)
        } ?: error("Could not decode image for offline OCR.")
        try {
            recognizeBitmap(bmp, langHint)
        } finally {
            bmp.recycle()
        }
    }
}
