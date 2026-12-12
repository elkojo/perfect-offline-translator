package sk.lingualocal.translator.engine

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import org.w3c.dom.Element
import org.w3c.dom.Node
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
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
)

/**
 * Pure-Android offline document translator supporting .docx, .odt, .txt, and .md
 * using standard Android ZIP + DOM XML APIs (zero extra binary bloat).
 * Preserves images, styles, headers, tables, and ODF uncompressed mimetype entry.
 */
class DocumentTranslator(private val context: Context) {

    private val outDir: File = File(context.cacheDir, "translated_docs").apply { mkdirs() }

    fun resolveFilename(uri: Uri): String {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) return c.getString(0)
        }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "document.docx"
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

        val rawBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: error("Nepodarilo sa otvoriť súbor $filename.")

        val outName = "${stem}_${targetLang}$ext"
        when (ext) {
            ".docx" -> translateDocx(rawBytes, outName, sourceLang, targetLang, translateUnit, onProgress)
            ".odt" -> translateOdt(rawBytes, outName, sourceLang, targetLang, translateUnit, onProgress)
            ".txt", ".md", ".markdown" -> translatePlainText(
                rawBytes,
                outName,
                if (ext == ".txt") "text/plain" else "text/markdown",
                sourceLang,
                targetLang,
                translateUnit,
                onProgress,
            )
            else -> error("Nepodporovaný formát '$ext'. Podporované sú: .docx, .odt, .txt, .md")
        }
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
            if (!coroutineContext.isActive) error("Preklad dokumentu zrušený.")
            onProgress(idx, blocks.size.coerceAtLeast(1), "Odsek ${idx + 1}/${blocks.size}")
            val tr = translateUnit(blk.trim(), resolvedSrc, targetLang, prevSrc, prevTgt)
            outBlocks += tr
            prevSrc = blk.takeLast(240)
            prevTgt = tr.takeLast(240)
        }
        onProgress(blocks.size.coerceAtLeast(1), blocks.size.coerceAtLeast(1), "Hotovo")
        val full = outBlocks.joinToString("\n\n")
        val outFile = File(outDir, outName).apply { writeText(full, Charsets.UTF_8) }
        return AndroidDocResult(outFile, outName, mime, blocks.size, resolvedSrc, targetLang, full.take(3000))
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
            ?: error("Neplatný .docx súbor (chýba word/document.xml).")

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
            if (!coroutineContext.isActive) error("Preklad dokumentu zrušený.")
            val (pEl, original) = pair
            onProgress(idx, units.size.coerceAtLeast(1), "Odsek ${idx + 1}/${units.size}")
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
            if (preview.sumOf { it.length } < 3000) preview += translated
        }
        onProgress(units.size.coerceAtLeast(1), units.size.coerceAtLeast(1), "Hotovo")

        entries["word/document.xml"] = serializeXml(xmlDoc)
        val outBytes = writeZipEntries(entries, storeMimetypeFirst = false)
        val outFile = File(outDir, outName).apply { writeBytes(outBytes) }
        return AndroidDocResult(
            outputFile = outFile,
            outputFilename = outName,
            mimeType = "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            unitsTranslated = units.size,
            sourceLang = resolvedSrc,
            targetLang = targetLang,
            previewText = preview.joinToString("\n\n").take(3000),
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
            ?: error("Neplatný .odt súbor (chýba content.xml).")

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
            if (!coroutineContext.isActive) error("Preklad dokumentu zrušený.")
            val (el, original) = pair
            onProgress(idx, units.size.coerceAtLeast(1), "Odsek ${idx + 1}/${units.size}")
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
            if (preview.sumOf { it.length } < 3000) preview += translated
        }
        onProgress(units.size.coerceAtLeast(1), units.size.coerceAtLeast(1), "Hotovo")

        entries["content.xml"] = serializeXml(xmlDoc)
        val outBytes = writeZipEntries(entries, storeMimetypeFirst = true)
        val outFile = File(outDir, outName).apply { writeBytes(outBytes) }
        return AndroidDocResult(
            outputFile = outFile,
            outputFilename = outName,
            mimeType = "application/vnd.oasis.opendocument.text",
            unitsTranslated = units.size,
            sourceLang = resolvedSrc,
            targetLang = targetLang,
            previewText = preview.joinToString("\n\n").take(3000),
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

    private fun readZipEntries(bytes: ByteArray): LinkedHashMap<String, ByteArray> {
        val map = linkedMapOf<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) {
                    map[entry.name] = zis.readBytes()
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        return map
    }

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
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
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
}
