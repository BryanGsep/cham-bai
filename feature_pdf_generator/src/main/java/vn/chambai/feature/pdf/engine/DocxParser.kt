package vn.chambai.feature.pdf.engine

import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import vn.chambai.core.data.QuestionEntity
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.util.zip.ZipInputStream

/**
 * Parses a `.docx` file containing Vietnamese-format exam questions into
 * QuestionEntity rows.
 *
 * `.docx` is just a zip archive. We unzip all entries into memory once
 * (.docx files for exam-prep are small — a few hundred KB at most), then
 * traverse `word/document.xml` in document order. Inline content is
 * emitted as text plus `$…$` LaTeX zones:
 *
 *  - `<w:t>` text run → plain text
 *  - `<m:oMath>` → [OmmlToLatex] converts to LaTeX (Word 2007+ / MathType ≥6.9)
 *  - `<w:object>` containing `<o:OLEObject r:id="rIdN"/>` → MathType
 *    legacy binary; resolved through `word/_rels/document.xml.rels` and
 *    decoded by [MathTypeBinaryParser]. If decoding fails, falls back to
 *    a `[công thức ảnh]` placeholder.
 *  - `<w:drawing>` (without OLE) → image, also treated as placeholder.
 *
 * Supported question patterns:
 *
 *     Câu 1: <content>
 *     A. <option a>            (or "A) ..." or "A: ...")
 *     B. <option b>
 *     C. <option c>
 *     D. <option d>
 *     Đáp án: A                (or "ĐÁP ÁN: A" — case insensitive)
 *
 * Anything we can't unambiguously parse is dropped and reported in the
 * skipped count rather than crashing the import.
 */
object DocxParser {

    fun parse(stream: InputStream, imageStore: QuestionImageStore? = null): ParseResult {
        val zipEntries = try {
            unzipAll(stream)
        } catch (t: Throwable) {
            return ParseResult.empty(
                errors = listOf("Không đọc được file (.docx hỏng?): ${t.message}")
            )
        }
        val documentBytes = zipEntries["word/document.xml"] ?: return ParseResult.empty(
            errors = listOf("Không tìm thấy word/document.xml — file có phải .docx không?")
        )
        val rels = zipEntries["word/_rels/document.xml.rels"]
            ?.let { parseRelationships(ByteArrayInputStream(it)) }
            ?: emptyMap()

        val stats = MathStats()
        val text = readDocumentXml(ByteArrayInputStream(documentBytes), zipEntries, rels, stats, imageStore)
        val lines = text.lines()
        return QuestionExtractor.extract(lines, stats.snapshot())
    }

    private fun unzipAll(stream: InputStream): Map<String, ByteArray> {
        val out = HashMap<String, ByteArray>()
        ZipInputStream(stream).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) {
                    out[entry.name] = zip.readBytes()
                }
                entry = zip.nextEntry
            }
        }
        return out
    }

    /** Parse `word/_rels/document.xml.rels` into rId → target-path mapping. */
    private fun parseRelationships(stream: InputStream): Map<String, String> {
        val out = HashMap<String, String>()
        val parser = newParser()
        parser.setInput(stream, "UTF-8")
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG && parser.name == "Relationship") {
                val id = parser.getAttributeValue(null, "Id")
                val target = parser.getAttributeValue(null, "Target")
                if (id != null && target != null) out[id] = target
            }
            event = parser.next()
        }
        return out
    }

    /**
     * Walk the OOXML structure, gathering text per paragraph. Each `<w:p>`
     * becomes one line. Within a paragraph, inline content is emitted in
     * document order: `<w:t>` runs, `<m:oMath>` zones as LaTeX, MathType
     * legacy OLE objects via best-effort binary decode.
     */
    private fun readDocumentXml(
        stream: InputStream,
        zipEntries: Map<String, ByteArray>,
        rels: Map<String, String>,
        stats: MathStats,
        imageStore: QuestionImageStore?
    ): String {
        val parser = newParser()
        parser.setInput(stream, "UTF-8")

        val out = StringBuilder()
        val paragraph = StringBuilder()

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    when (parser.name) {
                        "w:p" -> paragraph.clear()
                        "w:t" -> paragraph.append(readLeafText(parser))
                        "w:tab", "w:br" -> paragraph.append(' ')
                        "m:oMath", "m:oMathPara" -> {
                            val latex = OmmlToLatex.convertFrom(parser)
                            if (latex.isNotBlank()) {
                                paragraph.append('$').append(latex).append('$')
                                stats.ommlCount++
                            }
                        }
                        "w:object" -> {
                            paragraph.append(
                                handleOleObject(parser, zipEntries, rels, imageStore, stats)
                            )
                        }
                        "w:drawing" -> {
                            paragraph.append(handleDrawing(parser, zipEntries, rels, imageStore, stats))
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    if (parser.name == "w:p") {
                        if (paragraph.isNotBlank()) {
                            out.append(paragraph).append('\n')
                        }
                        paragraph.clear()
                    }
                }
            }
            event = parser.next()
        }
        return out.toString()
    }

    /**
     * Walk a `<w:object>` subtree. Word stores two sibling references
     * inside it for legacy MathType:
     *
     *  - `<v:imagedata r:id="rIdN"/>` → a cached metafile rendering
     *    (usually `.wmf`/`.emf`, occasionally `.png`/`.jpeg` on Word
     *    2016+). This is what Word displays when the MathType OLE
     *    server isn't installed.
     *  - `<o:OLEObject r:id="rIdM"/>` → the MTEF binary blob.
     *
     * Strategy:
     *   1. Always prefer the image fallback. If Word saved a PNG/JPEG
     *      (some versions do), [QuestionImageStore] can render it and
     *      we get correct visual output — same UX as inline DOCX images.
     *   2. If it's a vector metafile (WMF/EMF) we still save the bytes
     *      via [QuestionImageStore] so a future native renderer can pick
     *      them up; meanwhile we emit a marker `[MATHTYPE_LEGACY:<uuid>]`
     *      which the span builder treats as a friendly placeholder.
     *   3. If neither image nor OLE is resolvable, fall back to
     *      [MathTypeBinaryParser] for sniffing the MathType signature.
     */
    private fun handleOleObject(
        parser: XmlPullParser,
        zipEntries: Map<String, ByteArray>,
        rels: Map<String, String>,
        imageStore: QuestionImageStore?,
        stats: MathStats
    ): String {
        var imageRid: String? = null
        var oleRid: String? = null
        var nesting = 1
        while (nesting > 0) {
            val event = parser.next()
            when (event) {
                XmlPullParser.END_DOCUMENT -> return mathTypePlaceholder(stats)
                XmlPullParser.START_TAG -> {
                    nesting++
                    val name = parser.name
                    if (imageRid == null && name == "v:imagedata") {
                        imageRid = parser.getAttributeValue(null, "r:id")
                            ?: parser.getAttributeValue(null, "r:embed")
                            ?: parser.getAttributeValue(null, "id")
                    }
                    if (oleRid == null &&
                        (name == "o:OLEObject" || name == "OLEObject")
                    ) {
                        oleRid = parser.getAttributeValue(null, "r:id")
                            ?: parser.getAttributeValue(null, "id")
                    }
                }
                XmlPullParser.END_TAG -> nesting--
            }
        }

        // Image fallback path — Word's cached rendering.
        if (imageRid != null && imageStore != null) {
            val target = rels[imageRid]
            if (target != null) {
                val embedPath = if (target.startsWith("/")) target.trimStart('/')
                else "word/${target.removePrefix("./")}"
                val bytes = zipEntries[embedPath]
                if (bytes != null) {
                    stats.mathTypeCount++
                    return when (detectImageFormat(bytes)) {
                        ImageFormat.Png, ImageFormat.Jpeg -> {
                            // BitmapFactory can decode these directly.
                            "[IMG:${imageStore.saveBytes(bytes)}]"
                        }
                        ImageFormat.WmfOrEmf, ImageFormat.Unknown -> {
                            // Vector metafile from MathType OLE — preserve
                            // bytes for a future AI-assisted conversion
                            // pipeline. The marker renders as a friendly
                            // placeholder in the meantime.
                            "[MATHTYPE_LEGACY:${imageStore.saveBytes(bytes)}]"
                        }
                    }
                }
            }
        }

        // OLE binary path (no image fallback available).
        if (oleRid != null) {
            val target = rels[oleRid]
            val bytes = target?.let { t ->
                val path = if (t.startsWith("/")) t.trimStart('/')
                else "word/${t.removePrefix("./")}"
                zipEntries[path]
            }
            if (bytes != null && MathTypeBinaryParser.looksLikeMathType(bytes)) {
                stats.mathTypeCount++
                val latex = MathTypeBinaryParser.tryDecode(bytes)
                return if (latex.isNotBlank()) "\$${latex}\$"
                else "[công thức MathType cũ — cần kiểm tra]"
            }
        }

        return mathTypePlaceholder(stats)
    }

    private fun mathTypePlaceholder(stats: MathStats): String {
        stats.placeholderCount++
        return "[công thức ảnh]"
    }

    private enum class ImageFormat { Png, Jpeg, WmfOrEmf, Unknown }

    /** Sniff the file format from magic bytes — enough for the formats we route on. */
    private fun detectImageFormat(bytes: ByteArray): ImageFormat {
        if (bytes.size < 8) return ImageFormat.Unknown
        // PNG: 89 50 4E 47 0D 0A 1A 0A
        if (bytes[0] == 0x89.toByte() && bytes[1] == 0x50.toByte() &&
            bytes[2] == 0x4E.toByte() && bytes[3] == 0x47.toByte()
        ) return ImageFormat.Png
        // JPEG: FF D8 FF
        if (bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte() &&
            bytes[2] == 0xFF.toByte()
        ) return ImageFormat.Jpeg
        // Placeable WMF: D7 CD C6 9A
        if (bytes[0] == 0xD7.toByte() && bytes[1] == 0xCD.toByte() &&
            bytes[2] == 0xC6.toByte() && bytes[3] == 0x9A.toByte()
        ) return ImageFormat.WmfOrEmf
        // Classic WMF (memory): 01 00 09 00 or 02 00 09 00
        if ((bytes[0] == 0x01.toByte() || bytes[0] == 0x02.toByte()) &&
            bytes[1] == 0x00.toByte() &&
            bytes[2] == 0x09.toByte() && bytes[3] == 0x00.toByte()
        ) return ImageFormat.WmfOrEmf
        // EMF: starts with EMR_HEADER + size DWORD, at offset 0x28 has " EMF".
        if (bytes.size >= 44 &&
            bytes[0] == 0x01.toByte() && bytes[1] == 0x00.toByte() &&
            bytes[2] == 0x00.toByte() && bytes[3] == 0x00.toByte() &&
            bytes[40] == 0x20.toByte() && bytes[41] == 0x45.toByte() &&
            bytes[42] == 0x4D.toByte() && bytes[43] == 0x46.toByte()
        ) return ImageFormat.WmfOrEmf
        return ImageFormat.Unknown
    }

    /**
     * Walk a `<w:drawing>` subtree to find an `<a:blip r:embed="rIdN"/>`
     * reference. If found and an [QuestionImageStore] is provided, copy
     * the embedded media file into the store and emit `[IMG:<uuid>]`. If
     * the store is null or the embed can't be resolved, fall back to the
     * `[công thức ảnh]` placeholder.
     */
    private fun handleDrawing(
        parser: XmlPullParser,
        zipEntries: Map<String, ByteArray>,
        rels: Map<String, String>,
        imageStore: QuestionImageStore?,
        stats: MathStats
    ): String {
        var rid: String? = null
        var nesting = 1
        while (nesting > 0) {
            val event = parser.next()
            when (event) {
                XmlPullParser.END_DOCUMENT -> {
                    stats.placeholderCount++
                    return "[công thức ảnh]"
                }
                XmlPullParser.START_TAG -> {
                    nesting++
                    if (rid == null && parser.name == "a:blip") {
                        rid = parser.getAttributeValue(null, "r:embed")
                            ?: parser.getAttributeValue(null, "embed")
                    }
                }
                XmlPullParser.END_TAG -> nesting--
            }
        }

        val target = rid?.let { rels[it] }
        if (target == null || imageStore == null) {
            stats.placeholderCount++
            return "[công thức ảnh]"
        }
        val embedPath = if (target.startsWith("/")) target.trimStart('/')
        else "word/${target.removePrefix("./")}"
        val bytes = zipEntries[embedPath]
        if (bytes == null) {
            stats.placeholderCount++
            return "[công thức ảnh]"
        }
        val uuid = imageStore.saveBytes(bytes)
        stats.placeholderCount++  // still counts as an image for stats
        return "[IMG:$uuid]"
    }

    /**
     * Reads char data inside the current element (e.g. `<w:t>`) up to its
     * END_TAG. `w:t` is a leaf element so the first END_TAG is necessarily
     * ours.
     */
    private fun readLeafText(parser: XmlPullParser): String {
        val sb = StringBuilder()
        while (true) {
            val event = parser.next()
            if (event == XmlPullParser.END_DOCUMENT) break
            if (event == XmlPullParser.END_TAG) break
            if (event == XmlPullParser.TEXT) sb.append(parser.text)
        }
        return sb.toString()
    }

    /**
     * Advances past the current element's contents to its matching END_TAG.
     * Uses a nesting counter rather than `parser.depth` because Android's
     * bundled kxml2 decrements depth before reporting END_TAG, which makes
     * naive depth comparisons fire on the wrong event.
     */
    private fun skipElement(parser: XmlPullParser) {
        var nesting = 1
        while (nesting > 0) {
            val event = parser.next()
            when (event) {
                XmlPullParser.END_DOCUMENT -> return
                XmlPullParser.START_TAG -> nesting++
                XmlPullParser.END_TAG -> nesting--
            }
        }
    }

    private fun newParser(): XmlPullParser =
        XmlPullParserFactory.newInstance().apply { isNamespaceAware = false }.newPullParser()
}

/** Counts of each kind of math encountered during a single import. */
internal class MathStats(
    var ommlCount: Int = 0,
    var mathTypeCount: Int = 0,
    var placeholderCount: Int = 0
) {
    fun snapshot() = MathStatsSnapshot(ommlCount, mathTypeCount, placeholderCount)
}

data class MathStatsSnapshot(
    val ommlCount: Int,
    val mathTypeCount: Int,
    val placeholderCount: Int
) {
    val total: Int get() = ommlCount + mathTypeCount + placeholderCount

    companion object {
        val EMPTY = MathStatsSnapshot(0, 0, 0)
    }
}

data class ParseResult(
    val imported: List<QuestionEntity>,
    val skipped: Int,
    val errors: List<String>,
    val mathStats: MathStatsSnapshot = MathStatsSnapshot.EMPTY
) {
    companion object {
        fun empty(errors: List<String> = emptyList()) =
            ParseResult(emptyList(), errors.size, errors, MathStatsSnapshot.EMPTY)
    }
}
