package app.offlinetranslator.engine

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import org.w3c.dom.Element
import org.w3c.dom.Node
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.URLDecoder
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.xml.parsers.DocumentBuilderFactory
import javax.xml.transform.OutputKeys
import javax.xml.transform.TransformerFactory
import javax.xml.transform.dom.DOMSource
import javax.xml.transform.stream.StreamResult
import kotlin.coroutines.coroutineContext

data class AndroidDocResult(
    val outputFile: File,
    val outputFilename: String,
    val mimeType: String,
    val unitsTranslated: Int,
    val sourceLang: String,
    val targetLang: String,
    val previewText: String,
    val previewTruncated: Boolean = false,
    val totalChars: Int = previewText.length,
)

data class AndroidExtractedDoc(
    val filename: String,
    val detectedLang: String,
    val sections: List<String>,
    val totalChars: Int,
    val pagesCount: Int = 0,
)

/**
 * Pure-Android offline document translator supporting .docx, .odt, .txt, and .md
 * using standard Android ZIP + DOM XML APIs (zero extra binary bloat).
 * Preserves images, styles, headers, tables, and ODF uncompressed mimetype entry.
 */
class DocumentTranslator(
    private val context: Context,
    private val ocrEngine: OfflineOcrEngine = OfflineOcrEngine(context),
) {

    private val outDir: File = File(context.cacheDir, "translated_docs").apply { mkdirs() }

    companion object {
        private const val MAX_INPUT_BYTES = 150L * 1024 * 1024 // 150 MB raw document limit (supports large PDFs)
        private const val MAX_ZIP_ENTRIES = 2000
        private const val MAX_ZIP_ENTRY_BYTES = 80L * 1024 * 1024 // 80 MB per XML/entry
        private const val MAX_ZIP_TOTAL_BYTES = 250L * 1024 * 1024 // 250 MB total uncompressed
        private const val MAX_PREVIEW_CHARS = 250_000

        private val HYPHEN_WRAP_RE = Regex("([A-Za-z\\u00C0-\\u017F])-\\s*\\n\\s*([a-z\\u00E0-\\u017F])")
        private val SENTENCE_SPLIT_RE = Regex("(?<=[.!?\\u2026])\\s+")
        private val PAGE_MARKER_RE = Regex("^\\s*(?:<!--\\s*Page\\s+\\d+\\s*-->|#{1,6}\\s*Page\\s+\\d+|---+)\\s*$", RegexOption.IGNORE_CASE)
        private val SRT_TS_RE = Regex("^\\d{2}:\\d{2}:\\d{2}[,.]\\d{3}\\s*-->\\s*\\d{2}:\\d{2}:\\d{2}[,.]\\d{3}")

        private val EPUB_BLOCK_TAGS = setOf(
            "p", "h1", "h2", "h3", "h4", "h5", "h6", "li", "blockquote", "figcaption", "dt", "dd", "td", "th"
        )
        private val EPUB_MEDIA_TAGS = setOf("img", "svg", "image", "audio", "video")
        private val EPUB_HARMLESS_DOCTYPE_RE = Regex("<!DOCTYPE\\s+[^>\\[<]+>", RegexOption.IGNORE_CASE)
        private val EPUB_ENTITY_RE = Regex("&([A-Za-z][A-Za-z0-9]+);")
        private val EPUB_NUM_ENTITY_RE = Regex("&#(x?[0-9A-Fa-f]+);")
        private val EPUB_SKIP_BLOCK_RE = Regex("<(head|script|style|svg|noscript|rt)\\b[^>]*>[\\s\\S]*?</\\1>", RegexOption.IGNORE_CASE)
        private val EPUB_BREAK_TAG_RE = Regex("</?(?:p|h[1-6]|li|blockquote|div|br|tr|section|article|figcaption|dt|dd|hr)\\b[^>]*>", RegexOption.IGNORE_CASE)
        private val EPUB_ANY_TAG_RE = Regex("<[^>]+>")

        private val HTML_ENTITY_CODEPOINTS: Map<String, Int> = mapOf(
            "nbsp" to 160, "shy" to 173, "copy" to 169, "reg" to 174, "trade" to 8482,
            "mdash" to 8212, "ndash" to 8211, "hellip" to 8230,
            "lsquo" to 8216, "rsquo" to 8217, "sbquo" to 8218,
            "ldquo" to 8220, "rdquo" to 8221, "bdquo" to 8222,
            "laquo" to 171, "raquo" to 187, "lsaquo" to 8249, "rsaquo" to 8250,
            "bull" to 8226, "middot" to 183, "sect" to 167, "para" to 182,
            "deg" to 176, "plusmn" to 177, "times" to 215, "divide" to 247,
            "euro" to 8364, "pound" to 163, "yen" to 165, "cent" to 162,
            "thinsp" to 8201, "ensp" to 8194, "emsp" to 8195, "zwnj" to 8204, "zwj" to 8205,
        )

        private fun decodeUriPath(raw: String): String = try {
            URLDecoder.decode(raw.replace("+", "%2B"), "UTF-8")
        } catch (_: Throwable) {
            raw
        }

        private fun normalizePosixPath(baseDir: String, relHref: String): String {
            val clean = decodeUriPath(relHref.substringBefore('#').trim())
            val combined = if (baseDir.isNotEmpty() && !clean.startsWith("/")) "$baseDir/$clean" else clean
            val stack = ArrayDeque<String>()
            for (part in combined.split('/')) {
                when {
                    part.isEmpty() || part == "." -> continue
                    part == ".." -> {
                        if (stack.isEmpty()) error("Blocked unsafe EPUB chapter path traversal: $relHref")
                        stack.removeLast()
                    }
                    else -> stack.addLast(part)
                }
            }
            return stack.joinToString("/")
        }

        internal fun readZipEntriesSafe(bytes: ByteArray): LinkedHashMap<String, ByteArray> {
            val map = linkedMapOf<String, ByteArray>()
            var totalUncompressed = 0L
            var entryCount = 0
            ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    val name = entry.name
                    if (name.startsWith("/") || name.startsWith("\\") || name.contains("..")) {
                        error("Blocked unsafe ZIP archive (path traversal: $name).")
                    }
                    if (!entry.isDirectory) {
                        entryCount++
                        if (entryCount > MAX_ZIP_ENTRIES) {
                            error("Document archive contains too many entries (limit $MAX_ZIP_ENTRIES).")
                        }
                        val baos = ByteArrayOutputStream()
                        val buf = ByteArray(32 * 1024)
                        var entryBytes = 0L
                        while (true) {
                            val n = zis.read(buf)
                            if (n <= 0) break
                            entryBytes += n
                            totalUncompressed += n
                            if (entryBytes > MAX_ZIP_ENTRY_BYTES || totalUncompressed > MAX_ZIP_TOTAL_BYTES) {
                                error("Document archive exceeds decompression safety limit (ZIP bomb protection).")
                            }
                            baos.write(buf, 0, n)
                        }
                        map[name] = baos.toByteArray()
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
            return map
        }

        internal fun prepareSafeEpubXml(bytes: ByteArray): ByteArray {
            var text = bytes.toString(Charsets.UTF_8).removePrefix("\uFEFF")
            if (text.contains("<!ENTITY", ignoreCase = true)) {
                error("Blocked unsafe EPUB XML containing ENTITY declarations (XXE protection).")
            }
            if (text.contains("<!DOCTYPE", ignoreCase = true)) {
                for (m in Regex("<!DOCTYPE[^>]*>", RegexOption.IGNORE_CASE).findAll(text)) {
                    if (m.value.contains('[')) {
                        error("Blocked unsafe EPUB XML containing internal DTD subset (XXE protection).")
                    }
                }
                text = EPUB_HARMLESS_DOCTYPE_RE.replace(text, "")
                if (text.contains("<!DOCTYPE", ignoreCase = true)) {
                    error("Blocked unsafe EPUB XML containing malformed DOCTYPE declaration.")
                }
            }
            text = EPUB_ENTITY_RE.replace(text) { m ->
                val name = m.groupValues[1]
                when (name) {
                    "amp", "lt", "gt", "quot", "apos" -> m.value
                    else -> HTML_ENTITY_CODEPOINTS[name]?.let { "&#$it;" } ?: m.value
                }
            }
            return text.toByteArray(Charsets.UTF_8)
        }

        internal fun parseEpubXml(bytes: ByteArray): org.w3c.dom.Document {
            val safeBytes = prepareSafeEpubXml(bytes)
            val factory = DocumentBuilderFactory.newInstance().apply {
                isNamespaceAware = true
                isExpandEntityReferences = false
                try { isXIncludeAware = false } catch (_: Throwable) {}
                listOf(
                    "http://apache.org/xml/features/disallow-doctype-decl" to true,
                    "http://xml.org/sax/features/external-general-entities" to false,
                    "http://xml.org/sax/features/external-parameter-entities" to false,
                    "http://apache.org/xml/features/nonvalidating/load-external-dtd" to false,
                ).forEach { (feat, value) ->
                    try { setFeature(feat, value) } catch (_: Throwable) {}
                }
            }
            return factory.newDocumentBuilder().parse(ByteArrayInputStream(safeBytes))
        }

        private fun decodeHtmlEntities(input: String): String {
            var out = EPUB_NUM_ENTITY_RE.replace(input) { m ->
                val raw = m.groupValues[1]
                val cp = if (raw.startsWith("x", true)) raw.substring(1).toIntOrNull(16) else raw.toIntOrNull(10)
                if (cp != null && cp in 1..0x10FFFF) String(Character.toChars(cp)) else m.value
            }
            out = EPUB_ENTITY_RE.replace(out) { m ->
                when (val name = m.groupValues[1]) {
                    "amp" -> "&"
                    "lt" -> "<"
                    "gt" -> ">"
                    "quot" -> "\""
                    "apos" -> "'"
                    else -> HTML_ENTITY_CODEPOINTS[name]?.let { String(Character.toChars(it)) } ?: m.value
                }
            }
            return out
        }

        fun extractEpubChapterBlocks(rawHtml: String): List<String> {
            if (rawHtml.contains("<!ENTITY", ignoreCase = true)) {
                error("Blocked unsafe EPUB chapter containing ENTITY declarations.")
            }
            val cleaned = rawHtml.removePrefix("\uFEFF")
                .replace(Regex("<!--[\\s\\S]*?-->"), " ")
                .replace(EPUB_SKIP_BLOCK_RE, " ")
                .replace(EPUB_BREAK_TAG_RE, "\n\n")
                .replace(EPUB_ANY_TAG_RE, " ")
            return cleaned.split(Regex("\n{2,}"))
                .map { decodeHtmlEntities(it).replace(Regex("\\s+"), " ").trim() }
                .filter { it.isNotEmpty() }
        }

        internal data class EpubSpineInfo(
            val opfPath: String?,
            val chapterPaths: List<String>,
            val hasEncryptionXml: Boolean,
        )

        internal fun resolveEpubSpine(entries: Map<String, ByteArray>): EpubSpineInfo {
            val lowerMap = entries.keys.associateBy { it.lowercase() }
            var opfPath: String? = null
            val containerName = lowerMap["meta-inf/container.xml"]
            if (containerName != null) {
                val cDoc = parseEpubXml(entries[containerName]!!)
                val all = cDoc.getElementsByTagName("*")
                for (i in 0 until all.length) {
                    val el = all.item(i) as? Element ?: continue
                    val local = (el.localName ?: el.tagName).substringAfter(':')
                    if (local.equals("rootfile", ignoreCase = true)) {
                        val fp = el.getAttribute("full-path").trim().trimStart('/')
                        if (fp.isNotEmpty()) {
                            opfPath = if (entries.containsKey(fp)) fp else lowerMap[fp.lowercase()]
                            break
                        }
                    }
                }
            }
            if (opfPath == null) {
                opfPath = entries.keys.firstOrNull { it.endsWith(".opf", ignoreCase = true) }
            }

            val chapters = mutableListOf<String>()
            val seen = mutableSetOf<String>()
            if (opfPath != null && entries.containsKey(opfPath)) {
                val opfDir = if ('/' in opfPath) opfPath.substringBeforeLast('/') else ""
                val opfDoc = parseEpubXml(entries[opfPath]!!)
                val manifest = mutableMapOf<String, Pair<String, String>>()
                val all = opfDoc.getElementsByTagName("*")
                for (i in 0 until all.length) {
                    val el = all.item(i) as? Element ?: continue
                    val local = (el.localName ?: el.tagName).substringAfter(':')
                    if (local.equals("item", ignoreCase = true)) {
                        val id = el.getAttribute("id").trim()
                        val href = el.getAttribute("href").trim()
                        val mtype = el.getAttribute("media-type").trim().lowercase()
                        if (id.isNotEmpty() && href.isNotEmpty()) {
                            manifest[id] = href to mtype
                        }
                    }
                }
                for (i in 0 until all.length) {
                    val el = all.item(i) as? Element ?: continue
                    val local = (el.localName ?: el.tagName).substringAfter(':')
                    if (!local.equals("itemref", ignoreCase = true)) continue
                    val idref = el.getAttribute("idref").trim()
                    val (href, mtype) = manifest[idref] ?: continue
                    val norm = normalizePosixPath(opfDir, href)
                    val actual = if (entries.containsKey(norm)) norm else lowerMap[norm.lowercase()]
                    if (actual != null && actual !in seen) {
                        val lowerActual = actual.lowercase()
                        if ("html" in mtype || lowerActual.endsWith(".xhtml") || lowerActual.endsWith(".html") || lowerActual.endsWith(".htm")) {
                            seen += actual
                            chapters += actual
                        }
                    }
                }
            }

            if (chapters.isEmpty()) {
                for (name in entries.keys.sorted()) {
                    val lower = name.lowercase()
                    if ((lower.endsWith(".xhtml") || lower.endsWith(".html") || lower.endsWith(".htm")) && name !in seen) {
                        seen += name
                        chapters += name
                    }
                }
            }
            return EpubSpineInfo(
                opfPath = opfPath,
                chapterPaths = chapters,
                hasEncryptionXml = lowerMap.containsKey("meta-inf/encryption.xml"),
            )
        }

        /** Extract ordered speech sections and chapter count directly from EPUB bytes (100% offline, JVM-testable). */
        fun extractEpubSectionsFromBytes(epubBytes: ByteArray): Pair<List<String>, Int> {
            val entries = readZipEntriesSafe(epubBytes)
            val spine = resolveEpubSpine(entries)
            val blocks = mutableListOf<String>()
            for (chPath in spine.chapterPaths) {
                val raw = entries[chPath]?.toString(Charsets.UTF_8) ?: continue
                blocks += extractEpubChapterBlocks(raw)
            }
            if (blocks.isEmpty() && spine.hasEncryptionXml) {
                error("This .epub appears to be DRM-protected (encrypted chapters cannot be read offline).")
            }
            return splitForSpeech(blocks.joinToString("\n\n")) to spine.chapterPaths.size
        }

        /** Clean extracted PDF/Markdown text and split into natural speech-sized paragraphs. */
        fun splitForSpeech(rawText: String, maxChars: Int = 420): List<String> {
            if (rawText.isBlank()) return emptyList()
            val cleaned = rawText
                .replace("\r\n", "\n")
                .replace("\r", "\n")
                .replace("\u00AD", "")
                .replace(HYPHEN_WRAP_RE, "$1$2")

            val out = mutableListOf<String>()
            for (rawPara in cleaned.split(Regex("\n{2,}"))) {
                val lines = rawPara.split("\n")
                    .filter { it.isNotBlank() && !PAGE_MARKER_RE.matches(it) }
                    .map { it.replace(Regex("^\\s*#{1,6}\\s+"), "").trim() }
                    .filter { it.isNotEmpty() }
                if (lines.isEmpty()) continue
                val para = lines.joinToString(" ").replace(Regex("\\s+"), " ").trim()
                if (para.isEmpty()) continue
                if (para.length <= maxChars) {
                    out += para
                    continue
                }
                var buf = StringBuilder()
                for (sent in para.split(SENTENCE_SPLIT_RE).map { it.trim() }.filter { it.isNotEmpty() }) {
                    if (sent.length > maxChars) {
                        if (buf.isNotEmpty()) {
                            out += buf.toString()
                            buf = StringBuilder()
                        }
                        var cur = StringBuilder()
                        for (w in sent.split(" ")) {
                            if (cur.isNotEmpty() && cur.length + 1 + w.length > maxChars) {
                                out += cur.toString()
                                cur = StringBuilder(w)
                            } else {
                                if (cur.isNotEmpty()) cur.append(' ')
                                cur.append(w)
                            }
                        }
                        if (cur.isNotEmpty()) out += cur.toString()
                        continue
                    }
                    if (buf.isNotEmpty() && buf.length + 1 + sent.length > maxChars) {
                        out += buf.toString()
                        buf = StringBuilder(sent)
                    } else {
                        if (buf.isNotEmpty()) buf.append(' ')
                        buf.append(sent)
                    }
                }
                if (buf.isNotEmpty()) out += buf.toString()
            }
            return out
        }
    }

    private fun sanitizeFilename(raw: String): String {
        val base = raw.substringAfterLast('/').substringAfterLast('\\').trim()
        val cleaned = base.replace(Regex("[^A-Za-z0-9._\\- ]"), "_").trim('.')
        return cleaned.ifBlank { "document.docx" }.take(120)
    }

    fun resolveFilename(uri: Uri): String {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) return sanitizeFilename(c.getString(0) ?: "document.docx")
        }
        return sanitizeFilename(uri.lastPathSegment?.substringAfterLast('/') ?: "document.docx")
    }

    private fun readStreamBounded(uri: Uri, filename: String): ByteArray {
        val baos = ByteArrayOutputStream()
        context.contentResolver.openInputStream(uri)?.use { input ->
            val buf = ByteArray(64 * 1024)
            var total = 0L
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                total += n
                if (total > MAX_INPUT_BYTES) {
                    error("File $filename exceeds the 150 MB safety limit.")
                }
                baos.write(buf, 0, n)
            }
        } ?: error("Could not open file $filename.")
        return baos.toByteArray()
    }

    private fun copyStreamToTempFile(uri: Uri, filename: String): File {
        val tmp = File(outDir, "in_${System.currentTimeMillis()}_${sanitizeFilename(filename)}")
        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                tmp.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    var total = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n <= 0) break
                        total += n
                        if (total > MAX_INPUT_BYTES) {
                            error("File $filename exceeds the 150 MB safety limit.")
                        }
                        out.write(buf, 0, n)
                    }
                }
            } ?: error("Could not open file $filename.")
            return tmp
        } catch (t: Throwable) {
            tmp.delete()
            throw t
        }
    }

    suspend fun translateUri(
        uri: Uri,
        sourceLang: String,
        targetLang: String,
        translateUnit: suspend (
            text: String,
            resolvedSrc: String,
            resolvedTgt: String,
            prevSrc: String,
            prevTgt: String,
        ) -> String,
        onProgress: (done: Int, total: Int, label: String) -> Unit,
    ): AndroidDocResult = withContext(Dispatchers.IO) {
        val filename = resolveFilename(uri)
        val dot = filename.lastIndexOf('.')
        val stem = if (dot > 0) filename.substring(0, dot) else filename
        val ext = if (dot > 0) filename.substring(dot).lowercase() else ""

        val safeTarget = targetLang.replace(Regex("[^A-Za-z0-9_-]"), "")
        if (ext == ".pdf") {
            val outName = sanitizeFilename("${stem}_${safeTarget}.md")
            val tmpFile = copyStreamToTempFile(uri, filename)
            return@withContext try {
                translatePdf(tmpFile, outName, sourceLang, targetLang, translateUnit, onProgress)
            } finally {
                tmpFile.delete()
            }
        }
        if (ext in setOf(".png", ".jpg", ".jpeg", ".webp", ".bmp")) {
            val outName = sanitizeFilename("${stem}_${safeTarget}.txt")
            return@withContext translateImageOcr(uri, outName, sourceLang, targetLang, translateUnit, onProgress)
        }

        val rawBytes = readStreamBounded(uri, filename)
        val outName = sanitizeFilename("${stem}_${safeTarget}$ext")
        when (ext) {
            ".docx" -> translateDocx(rawBytes, outName, sourceLang, targetLang, translateUnit, onProgress)
            ".odt" -> translateOdt(rawBytes, outName, sourceLang, targetLang, translateUnit, onProgress)
            ".epub" -> translateEpub(rawBytes, outName, sourceLang, targetLang, translateUnit, onProgress)
            ".txt", ".md", ".markdown" -> translatePlainText(
                rawBytes,
                outName,
                if (ext == ".txt") "text/plain" else "text/markdown",
                sourceLang,
                targetLang,
                translateUnit,
                onProgress,
            )
            else -> error("Unsupported format '$ext'. Supported: .epub, .pdf, .odt, .docx, .txt, .md, .png, .jpg, .webp")
        }
    }

    private suspend fun translatePdf(
        pdfFile: File,
        outName: String,
        sourceLang: String,
        targetLang: String,
        translateUnit: suspend (String, String, String, String, String) -> String,
        onProgress: (Int, Int, String) -> Unit,
    ): AndroidDocResult {
        PDFBoxResourceLoader.init(context.applicationContext)
        val outPages = mutableListOf<String>()
        var totalUnits = 0
        var resolvedSrc = sourceLang
        var prevSrc = ""
        var prevTgt = ""

        PDDocument.load(pdfFile).use { doc ->
            val pageCount = doc.numberOfPages
            if (pageCount <= 0) error("PDF contains no readable pages.")
            val stripper = PDFTextStripper()

            for (page in 1..pageCount) {
                if (!coroutineContext.isActive) error("Document translation cancelled.")
                stripper.startPage = page
                stripper.endPage = page
                var rawPage = stripper.getText(doc).trim()
                var usedOcr = false
                // Automatic 100% offline OCR fallback for scanned / image-only PDF pages that cannot be copied!
                if (rawPage.length < 25) {
                    onProgress(page - 1, pageCount, "OCR scanned PDF page $page/$pageCount...")
                    val ocrText = ocrEngine.ocrPdfPage(pdfFile, page - 1, resolvedSrc)
                    if (ocrText.length > rawPage.length) {
                        rawPage = ocrText
                        usedOcr = true
                    }
                }
                if (rawPage.isBlank()) continue

                if (resolvedSrc == "auto") {
                    resolvedSrc = LanguageDetector.detect(rawPage.take(2000)).code
                }

                // Split page into manageable chunks (~900 chars) for accurate on-device LLM context
                val chunks = splitIntoPdfChunks(rawPage, maxChars = 900)
                val translatedChunks = mutableListOf<String>()
                for ((ci, chunk) in chunks.withIndex()) {
                    if (!coroutineContext.isActive) error("Document translation cancelled.")
                    val ocrTag = if (usedOcr) " [OCR]" else ""
                    onProgress(
                        page - 1,
                        pageCount,
                        "PDF page $page/$pageCount$ocrTag (${ci + 1}/${chunks.size})",
                    )
                    val tr = translateUnit(chunk, resolvedSrc, targetLang, prevSrc, prevTgt)
                    translatedChunks += tr
                    prevSrc = chunk.takeLast(240)
                    prevTgt = tr.takeLast(240)
                    totalUnits++
                }
                outPages += "<!-- Page $page -->\n" + translatedChunks.joinToString("\n\n")
            }
        }
        if (totalUnits == 0) {
            error("No readable text found in PDF even after offline OCR.")
        }
        onProgress(totalUnits, totalUnits, "Done")
        val full = outPages.joinToString("\n\n---\n\n")
        val outFile = File(outDir, outName).apply { writeText(full, Charsets.UTF_8) }
        return AndroidDocResult(
            outputFile = outFile,
            outputFilename = outName,
            mimeType = "text/markdown",
            unitsTranslated = totalUnits,
            sourceLang = resolvedSrc,
            targetLang = targetLang,
            previewText = full.take(MAX_PREVIEW_CHARS),
            previewTruncated = full.length > MAX_PREVIEW_CHARS,
            totalChars = full.length,
        )
    }

    private suspend fun translateImageOcr(
        uri: Uri,
        outName: String,
        sourceLang: String,
        targetLang: String,
        translateUnit: suspend (String, String, String, String, String) -> String,
        onProgress: (Int, Int, String) -> Unit,
    ): AndroidDocResult {
        onProgress(0, 2, "Running 100% offline OCR on image...")
        val extracted = ocrEngine.ocrImageUri(uri, sourceLang).trim()
        if (extracted.isBlank()) {
            error("No readable text detected in this image via offline OCR.")
        }
        val resolvedSrc = if (sourceLang == "auto") LanguageDetector.detect(extracted.take(2000)).code else sourceLang
        val chunks = splitIntoPdfChunks(extracted, maxChars = 900)
        val outChunks = mutableListOf<String>()
        var prevSrc = ""
        var prevTgt = ""
        for ((idx, chunk) in chunks.withIndex()) {
            if (!coroutineContext.isActive) error("Translation cancelled.")
            onProgress(idx, chunks.size.coerceAtLeast(1), "Translating OCR block ${idx + 1}/${chunks.size}...")
            val tr = translateUnit(chunk, resolvedSrc, targetLang, prevSrc, prevTgt)
            outChunks += tr
            prevSrc = chunk.takeLast(240)
            prevTgt = tr.takeLast(240)
        }
        onProgress(chunks.size.coerceAtLeast(1), chunks.size.coerceAtLeast(1), "Done")
        val full = outChunks.joinToString("\n\n")
        val outFile = File(outDir, outName).apply { writeText(full, Charsets.UTF_8) }
        return AndroidDocResult(
            outputFile = outFile,
            outputFilename = outName,
            mimeType = "text/plain",
            unitsTranslated = chunks.size,
            sourceLang = resolvedSrc,
            targetLang = targetLang,
            previewText = full.take(MAX_PREVIEW_CHARS),
            previewTruncated = full.length > MAX_PREVIEW_CHARS,
            totalChars = full.length,
        )
    }

    private fun splitIntoPdfChunks(text: String, maxChars: Int): List<String> {
        val paras = text.split(Regex("\n\\s*\n")).map { it.trim() }.filter { it.isNotEmpty() }
        val out = mutableListOf<String>()
        val cur = StringBuilder()
        for (p in paras) {
            if (cur.isNotEmpty() && cur.length + p.length + 2 > maxChars) {
                out += cur.toString().trim()
                cur.clear()
            }
            if (p.length > maxChars) {
                var idx = 0
                while (idx < p.length) {
                    val end = (idx + maxChars).coerceAtMost(p.length)
                    out += p.substring(idx, end).trim()
                    idx = end
                }
            } else {
                if (cur.isNotEmpty()) cur.append("\n\n")
                cur.append(p)
            }
        }
        if (cur.isNotEmpty()) out += cur.toString().trim()
        return out
    }

    private suspend fun translatePlainText(
        bytes: ByteArray,
        outName: String,
        mime: String,
        sourceLang: String,
        targetLang: String,
        translateUnit: suspend (String, String, String, String, String) -> String,
        onProgress: (Int, Int, String) -> Unit,
    ): AndroidDocResult {
        val text = bytes.toString(Charsets.UTF_8)
        val blocks = text.split(Regex("\n\\s*\n")).filter { it.isNotBlank() }
        val resolvedSrc = if (sourceLang == "auto") LanguageDetector.detect(text.take(2000)).code else sourceLang
        val outBlocks = mutableListOf<String>()
        var prevSrc = ""
        var prevTgt = ""

        for ((idx, blk) in blocks.withIndex()) {
            if (!coroutineContext.isActive) error("Document translation cancelled.")
            onProgress(idx, blocks.size.coerceAtLeast(1), "Paragraph ${idx + 1}/${blocks.size}")
            val tr = translateUnit(blk.trim(), resolvedSrc, targetLang, prevSrc, prevTgt)
            outBlocks += tr
            prevSrc = blk.takeLast(240)
            prevTgt = tr.takeLast(240)
        }
        onProgress(blocks.size.coerceAtLeast(1), blocks.size.coerceAtLeast(1), "Done")
        val full = outBlocks.joinToString("\n\n")
        val outFile = File(outDir, outName).apply { writeText(full, Charsets.UTF_8) }
        return AndroidDocResult(
            outputFile = outFile,
            outputFilename = outName,
            mimeType = mime,
            unitsTranslated = blocks.size,
            sourceLang = resolvedSrc,
            targetLang = targetLang,
            previewText = full.take(MAX_PREVIEW_CHARS),
            previewTruncated = full.length > MAX_PREVIEW_CHARS,
            totalChars = full.length,
        )
    }

    private suspend fun translateDocx(
        bytes: ByteArray,
        outName: String,
        sourceLang: String,
        targetLang: String,
        translateUnit: suspend (String, String, String, String, String) -> String,
        onProgress: (Int, Int, String) -> Unit,
    ): AndroidDocResult {
        val entries = readZipEntries(bytes)
        val docXmlBytes = entries["word/document.xml"]
            ?: error("Invalid .docx file (missing word/document.xml).")

        val xmlDoc = parseXml(docXmlBytes)
        val wNs = "http://schemas.openxmlformats.org/wordprocessingml/2006/main"
        val pNodes = xmlDoc.getElementsByTagNameNS(wNs, "p")

        val units = mutableListOf<Pair<Element, String>>()
        for (i in 0 until pNodes.length) {
            val pEl = pNodes.item(i) as? Element ?: continue
            val tNodes = pEl.getElementsByTagNameNS(wNs, "t")
            if (tNodes.length == 0) continue
            val sb = StringBuilder()
            for (j in 0 until tNodes.length) {
                sb.append(tNodes.item(j).textContent)
            }
            val full = sb.toString().trim()
            if (full.isNotEmpty()) {
                units += pEl to full
            }
        }

        val sample = units.take(15).joinToString("\n") { it.second }
        val resolvedSrc = if (sourceLang == "auto") LanguageDetector.detect(sample).code else sourceLang
        val preview = mutableListOf<String>()
        var prevSrc = ""
        var prevTgt = ""

        for ((idx, pair) in units.withIndex()) {
            if (!coroutineContext.isActive) error("Document translation cancelled.")
            val (pEl, original) = pair
            onProgress(idx, units.size.coerceAtLeast(1), "Paragraph ${idx + 1}/${units.size}")
            val translated = translateUnit(original, resolvedSrc, targetLang, prevSrc, prevTgt)

            // Put translated text in first <w:t> (preserving run & paragraph formatting) and clear remaining <w:t>
            val tNodes = pEl.getElementsByTagNameNS(wNs, "t")
            if (tNodes.length > 0) {
                val first = tNodes.item(0) as Element
                first.setAttribute("xml:space", "preserve")
                first.textContent = translated
                for (j in 1 until tNodes.length) {
                    tNodes.item(j).textContent = ""
                }
            }
            prevSrc = original.takeLast(240)
            prevTgt = translated.takeLast(240)
            preview += translated
        }
        onProgress(units.size.coerceAtLeast(1), units.size.coerceAtLeast(1), "Done")

        entries["word/document.xml"] = serializeXml(xmlDoc)
        val outBytes = writeZipEntries(entries, storeMimetypeFirst = false)
        val outFile = File(outDir, outName).apply { writeBytes(outBytes) }
        val fullPreview = preview.joinToString("\n\n")
        return AndroidDocResult(
            outputFile = outFile,
            outputFilename = outName,
            mimeType = "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            unitsTranslated = units.size,
            sourceLang = resolvedSrc,
            targetLang = targetLang,
            previewText = fullPreview.take(MAX_PREVIEW_CHARS),
            previewTruncated = fullPreview.length > MAX_PREVIEW_CHARS,
            totalChars = fullPreview.length,
        )
    }

    private suspend fun translateOdt(
        bytes: ByteArray,
        outName: String,
        sourceLang: String,
        targetLang: String,
        translateUnit: suspend (String, String, String, String, String) -> String,
        onProgress: (Int, Int, String) -> Unit,
    ): AndroidDocResult {
        val entries = readZipEntries(bytes)
        val contentXmlBytes = entries["content.xml"]
            ?: error("Invalid .odt file (missing content.xml).")

        val xmlDoc = parseXml(contentXmlBytes)
        val textNs = "urn:oasis:names:tc:opendocument:xmlns:text:1.0"

        val units = mutableListOf<Pair<Element, String>>()
        fun collect(node: Node) {
            if (node is Element && node.namespaceURI == textNs && (node.localName == "p" || node.localName == "h")) {
                val txt = node.textContent.trim()
                if (txt.isNotEmpty()) {
                    units += node to txt
                }
                return
            }
            val children = node.childNodes
            for (i in 0 until children.length) {
                collect(children.item(i))
            }
        }
        collect(xmlDoc.documentElement)

        val sample = units.take(15).joinToString("\n") { it.second }
        val resolvedSrc = if (sourceLang == "auto") LanguageDetector.detect(sample).code else sourceLang
        val preview = mutableListOf<String>()
        var prevSrc = ""
        var prevTgt = ""

        for ((idx, pair) in units.withIndex()) {
            if (!coroutineContext.isActive) error("Document translation cancelled.")
            val (el, original) = pair
            onProgress(idx, units.size.coerceAtLeast(1), "Paragraph ${idx + 1}/${units.size}")
            val translated = translateUnit(original, resolvedSrc, targetLang, prevSrc, prevTgt)

            // Preserve paragraph/heading attributes and first styled <text:span> if present
            val firstSpan = findFirstChildSpan(el, textNs)
            if (firstSpan != null) {
                while (el.firstChild != null) el.removeChild(el.firstChild)
                firstSpan.textContent = translated
                el.appendChild(firstSpan)
            } else {
                el.textContent = translated
            }

            prevSrc = original.takeLast(240)
            prevTgt = translated.takeLast(240)
            preview += translated
        }
        onProgress(units.size.coerceAtLeast(1), units.size.coerceAtLeast(1), "Done")

        entries["content.xml"] = serializeXml(xmlDoc)
        val outBytes = writeZipEntries(entries, storeMimetypeFirst = true)
        val outFile = File(outDir, outName).apply { writeBytes(outBytes) }
        val fullPreview = preview.joinToString("\n\n")
        return AndroidDocResult(
            outputFile = outFile,
            outputFilename = outName,
            mimeType = "application/vnd.oasis.opendocument.text",
            unitsTranslated = units.size,
            sourceLang = resolvedSrc,
            targetLang = targetLang,
            previewText = fullPreview.take(MAX_PREVIEW_CHARS),
            previewTruncated = fullPreview.length > MAX_PREVIEW_CHARS,
            totalChars = fullPreview.length,
        )
    }

    private fun hasNestedBlockOrMedia(el: Element): Boolean {
        val descendants = el.getElementsByTagName("*")
        for (i in 0 until descendants.length) {
            val child = descendants.item(i) as? Element ?: continue
            val tag = (child.localName ?: child.tagName).substringAfter(':').lowercase()
            if (tag in EPUB_BLOCK_TAGS || tag in EPUB_MEDIA_TAGS) return true
        }
        return false
    }

    private suspend fun translateEpub(
        rawBytes: ByteArray,
        outName: String,
        sourceLang: String,
        targetLang: String,
        translateUnit: suspend (String, String, String, String, String) -> String,
        onProgress: (Int, Int, String) -> Unit,
    ): AndroidDocResult {
        val entries = readZipEntriesSafe(rawBytes)
        val spine = resolveEpubSpine(entries)
        if (spine.chapterPaths.isEmpty()) {
            error("Invalid .epub file: no readable XHTML/HTML chapters found.")
        }

        data class ParsedChapter(
            val path: String,
            val doc: org.w3c.dom.Document,
            val units: List<Pair<Element, String>>,
        )

        val parsed = mutableListOf<ParsedChapter>()
        val samples = mutableListOf<String>()

        for (chPath in spine.chapterPaths) {
            val chBytes = entries[chPath] ?: continue
            val doc = try {
                parseEpubXml(chBytes)
            } catch (t: IllegalStateException) {
                throw t
            } catch (_: Throwable) {
                continue
            }
            val all = doc.getElementsByTagName("*")
            val units = mutableListOf<Pair<Element, String>>()
            for (i in 0 until all.length) {
                val el = all.item(i) as? Element ?: continue
                val tag = (el.localName ?: el.tagName).substringAfter(':').lowercase()
                if (tag !in EPUB_BLOCK_TAGS && tag != "title") continue
                if (hasNestedBlockOrMedia(el)) continue
                val txt = (el.textContent ?: "").replace(Regex("\\s+"), " ").trim()
                if (txt.isEmpty()) continue
                units += el to txt
                if (samples.size < 30) samples += txt
            }
            if (units.isNotEmpty()) {
                parsed += ParsedChapter(chPath, doc, units)
            }
        }

        val totalUnits = parsed.sumOf { it.units.size }
        if (totalUnits == 0) {
            if (spine.hasEncryptionXml) {
                error("This .epub appears to be DRM-protected (encrypted chapters cannot be translated offline).")
            }
            error("EPUB contains no readable text to translate.")
        }

        val resolvedSrc = if (sourceLang == "auto") {
            LanguageDetector.detect(samples.joinToString("\n")).code
        } else {
            sourceLang
        }

        val preview = mutableListOf<String>()
        var prevSrc = ""
        var prevTgt = ""
        var done = 0

        for ((chIdx, ch) in parsed.withIndex()) {
            for ((el, txt) in ch.units) {
                if (!coroutineContext.isActive) error("Document translation cancelled.")
                done++
                onProgress(done - 1, totalUnits, "EPUB ${chIdx + 1}/${parsed.size} ($done/$totalUnits)")
                val translated = translateUnit(txt, resolvedSrc, targetLang, prevSrc, prevTgt)
                while (el.firstChild != null) {
                    el.removeChild(el.firstChild)
                }
                el.appendChild(ch.doc.createTextNode(translated))
                preview += translated
                prevSrc = txt.takeLast(240)
                prevTgt = translated.takeLast(240)
            }
            entries[ch.path] = serializeXml(ch.doc)
        }

        // Update <dc:language> metadata in OPF file when present
        val opfPath = spine.opfPath
        if (opfPath != null && entries.containsKey(opfPath)) {
            try {
                val opfDoc = parseEpubXml(entries[opfPath]!!)
                val all = opfDoc.getElementsByTagName("*")
                for (i in 0 until all.length) {
                    val el = all.item(i) as? Element ?: continue
                    val local = (el.localName ?: el.tagName).substringAfter(':')
                    if (local.equals("language", ignoreCase = true)) {
                        el.textContent = targetLang
                        break
                    }
                }
                entries[opfPath] = serializeXml(opfDoc)
            } catch (_: Throwable) {
                // Keep original OPF if metadata update fails
            }
        }

        if (!entries.containsKey("mimetype")) {
            entries["mimetype"] = "application/epub+zip".toByteArray(Charsets.US_ASCII)
        }

        onProgress(totalUnits, totalUnits, "Done")
        val outBytes = writeZipEntries(entries, storeMimetypeFirst = true)
        val outFile = File(outDir, outName).apply { writeBytes(outBytes) }
        val fullPreview = preview.joinToString("\n\n")
        return AndroidDocResult(
            outputFile = outFile,
            outputFilename = outName,
            mimeType = "application/epub+zip",
            unitsTranslated = totalUnits,
            sourceLang = resolvedSrc,
            targetLang = targetLang,
            previewText = fullPreview.take(MAX_PREVIEW_CHARS),
            previewTruncated = fullPreview.length > MAX_PREVIEW_CHARS,
            totalChars = fullPreview.length,
        )
    }

    private fun findFirstChildSpan(el: Element, textNs: String): Element? {
        val children = el.childNodes
        for (i in 0 until children.length) {
            val child = children.item(i)
            if (child is Element && child.namespaceURI == textNs && child.localName == "span") {
                return child
            }
        }
        return null
    }

    private fun readZipEntries(bytes: ByteArray): LinkedHashMap<String, ByteArray> =
        readZipEntriesSafe(bytes)

    private fun writeZipEntries(entries: Map<String, ByteArray>, storeMimetypeFirst: Boolean): ByteArray {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            if (storeMimetypeFirst && entries.containsKey("mimetype")) {
                val data = entries["mimetype"]!!
                val crc = CRC32().apply { update(data) }.value
                val entry = ZipEntry("mimetype").apply {
                    method = ZipEntry.STORED
                    size = data.size.toLong()
                    compressedSize = data.size.toLong()
                    this.crc = crc
                }
                zos.putNextEntry(entry)
                zos.write(data)
                zos.closeEntry()
            }
            for ((name, data) in entries) {
                if (storeMimetypeFirst && name == "mimetype") continue
                zos.putNextEntry(ZipEntry(name))
                zos.write(data)
                zos.closeEntry()
            }
        }
        return baos.toByteArray()
    }

    private fun parseXml(bytes: ByteArray): org.w3c.dom.Document {
        // Explicit XXE / DTD / Billion-Laughs rejection before DOM parsing
        val head = bytes.copyOfRange(0, minOf(bytes.size, 8192)).toString(Charsets.UTF_8)
        if (head.contains("<!DOCTYPE", ignoreCase = true) || head.contains("<!ENTITY", ignoreCase = true)) {
            error("Blocked unsafe XML document (DOCTYPE/ENTITY disabled for XXE protection).")
        }
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
            isExpandEntityReferences = false
            try { isXIncludeAware = false } catch (_: Throwable) {}
            listOf(
                "http://apache.org/xml/features/disallow-doctype-decl" to true,
                "http://xml.org/sax/features/external-general-entities" to false,
                "http://xml.org/sax/features/external-parameter-entities" to false,
                "http://apache.org/xml/features/nonvalidating/load-external-dtd" to false,
            ).forEach { (feat, value) ->
                try { setFeature(feat, value) } catch (_: Throwable) {}
            }
        }
        return factory.newDocumentBuilder().parse(ByteArrayInputStream(bytes))
    }

    private fun serializeXml(doc: org.w3c.dom.Document): ByteArray {
        val baos = ByteArrayOutputStream()
        val tf = TransformerFactory.newInstance().newTransformer().apply {
            setOutputProperty(OutputKeys.ENCODING, "UTF-8")
            setOutputProperty(OutputKeys.INDENT, "no")
        }
        tf.transform(DOMSource(doc), StreamResult(baos))
        return baos.toByteArray()
    }

    /**
     * Extract clean readable sections from a PDF (with offline OCR fallback), DOCX, ODT, TXT, MD,
     * SRT/VTT, or image for 100% offline text-to-speech audiobook playback (no LLM needed).
     */
    suspend fun extractTextFromUri(
        uri: Uri,
        langHint: String = "auto",
        onProgress: (done: Int, total: Int, label: String) -> Unit = { _, _, _ -> },
    ): AndroidExtractedDoc = withContext(Dispatchers.IO) {
        val filename = resolveFilename(uri)
        val dot = filename.lastIndexOf('.')
        val ext = if (dot > 0) filename.substring(dot).lowercase() else ""
        val blocks = mutableListOf<String>()
        var pagesCount = 0

        when (ext) {
            ".pdf" -> {
                PDFBoxResourceLoader.init(context.applicationContext)
                val tmpFile = copyStreamToTempFile(uri, filename)
                try {
                    PDDocument.load(tmpFile).use { doc ->
                        pagesCount = doc.numberOfPages
                        if (pagesCount <= 0) error("PDF contains no readable pages.")
                        val stripper = PDFTextStripper()
                        for (page in 1..pagesCount) {
                            if (!coroutineContext.isActive) error("Extraction cancelled.")
                            onProgress(page - 1, pagesCount, "PDF $page/$pagesCount")
                            stripper.startPage = page
                            stripper.endPage = page
                            var rawPage = stripper.getText(doc).trim()
                            if (rawPage.length < 25) {
                                onProgress(page - 1, pagesCount, "OCR PDF $page/$pagesCount...")
                                val ocrText = ocrEngine.ocrPdfPage(tmpFile, page - 1, langHint)
                                if (ocrText.length > rawPage.length) rawPage = ocrText
                            }
                            if (rawPage.isNotBlank()) blocks += rawPage
                        }
                    }
                } finally {
                    tmpFile.delete()
                }
            }
            ".png", ".jpg", ".jpeg", ".webp", ".bmp" -> {
                onProgress(0, 1, "OCR...")
                val ocrText = ocrEngine.ocrImageUri(uri, langHint).trim()
                if (ocrText.isNotBlank()) blocks += ocrText
            }
            ".docx" -> {
                onProgress(0, 1, "Reading DOCX...")
                val entries = readZipEntries(readStreamBounded(uri, filename))
                val docXml = entries["word/document.xml"] ?: error("Invalid .docx: missing word/document.xml")
                val xmlDoc = parseXml(docXml)
                val pNodes = xmlDoc.getElementsByTagNameNS("http://schemas.openxmlformats.org/wordprocessingml/2006/main", "p")
                for (i in 0 until pNodes.length) {
                    val txt = (pNodes.item(i)?.textContent ?: "").trim()
                    if (txt.isNotEmpty()) blocks += txt
                }
            }
            ".odt" -> {
                onProgress(0, 1, "Reading ODT...")
                val entries = readZipEntries(readStreamBounded(uri, filename))
                val contentXml = entries["content.xml"] ?: error("Invalid .odt: missing content.xml")
                val xmlDoc = parseXml(contentXml)
                val textNs = "urn:oasis:names:tc:opendocument:xmlns:text:1.0"
                val all = xmlDoc.getElementsByTagName("*")
                for (i in 0 until all.length) {
                    val node = all.item(i) as? Element ?: continue
                    if (node.namespaceURI == textNs && (node.localName == "p" || node.localName == "h")) {
                        val txt = node.textContent.trim()
                        if (txt.isNotEmpty()) blocks += txt
                    }
                }
            }
            ".epub" -> {
                onProgress(0, 1, "Reading EPUB...")
                val (epubSections, chCount) = extractEpubSectionsFromBytes(readStreamBounded(uri, filename))
                pagesCount = chCount
                blocks += epubSections
            }
            ".srt", ".vtt" -> {
                val raw = readStreamBounded(uri, filename).toString(Charsets.UTF_8).replace("\r\n", "\n")
                for (blk in raw.split(Regex("\n{2,}"))) {
                    val lines = blk.split("\n")
                        .map { it.trim() }
                        .filter {
                            it.isNotEmpty() &&
                                it.toIntOrNull() == null &&
                                !SRT_TS_RE.containsMatchIn(it) &&
                                !it.uppercase().startsWith("WEBVTT")
                        }
                    if (lines.isNotEmpty()) blocks += lines.joinToString(" ")
                }
            }
            ".txt", ".md", ".markdown", "" -> {
                blocks += readStreamBounded(uri, filename).toString(Charsets.UTF_8)
            }
            else -> error("Unsupported format: $ext")
        }

        val sections = splitForSpeech(blocks.joinToString("\n\n"))
        if (sections.isEmpty()) error("No readable text found in $filename.")
        val sample = sections.take(6).joinToString("\n")
        val detected = if (langHint == "auto" || langHint.isBlank()) {
            LanguageDetector.detect(sample).code
        } else {
            langHint
        }
        onProgress(1, 1, "Ready")
        AndroidExtractedDoc(
            filename = filename,
            detectedLang = detected,
            sections = sections,
            totalChars = sections.sumOf { it.length },
            pagesCount = pagesCount,
        )
    }
}
