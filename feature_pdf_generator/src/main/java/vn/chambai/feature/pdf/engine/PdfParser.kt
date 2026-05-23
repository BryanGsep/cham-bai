package vn.chambai.feature.pdf.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.itextpdf.kernel.pdf.PdfDocument
import com.itextpdf.kernel.pdf.PdfPage
import com.itextpdf.kernel.pdf.PdfReader
import com.itextpdf.kernel.pdf.canvas.parser.EventType
import com.itextpdf.kernel.pdf.canvas.parser.PdfCanvasProcessor
import com.itextpdf.kernel.pdf.canvas.parser.data.IEventData
import com.itextpdf.kernel.pdf.canvas.parser.data.TextRenderInfo
import com.itextpdf.kernel.pdf.canvas.parser.listener.LocationTextExtractionStrategy
import kotlinx.coroutines.suspendCancellableCoroutine
import vn.chambai.core.data.QuestionEntity
import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStream
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.abs

/**
 * Imports questions from a `.pdf` using a positioned-text pipeline:
 *
 *  1. iText custom strategy extracts text WITH per-text-run bounding
 *     boxes — we need positions to crop image regions later.
 *  2. PdfRenderer rasterises each page to a 2× bitmap.
 *  3. Chunks are grouped into "logical lines" by Y position; each line
 *     starting with `Câu N` becomes an anchor.
 *  4. For each anchor at Y_n, we crop the bitmap from Y_n down to the
 *     next anchor's Y (or the page bottom) and save it via
 *     [QuestionImageStore]. That crop becomes the question's visual
 *     ground truth: math/figures appear correctly regardless of how
 *     the text-layer mangles them.
 *  5. The `[IMG:<uuid>]` placeholder is spliced into the page text at
 *     the line where `Câu N` appears, so downstream
 *     [QuestionExtractor] picks it up as part of the question content.
 *  6. If a page's text-layer is sparse (<50 chars) or full of unmapped
 *     private-use glyphs, the page is re-OCR'd via ML Kit before
 *     extraction.
 *
 * Multi-page questions: only the first page's region is attached — a
 * rare-enough edge case to accept the limitation.
 */
object PdfParser {

    private const val TEXT_LAYER_THRESHOLD = 50
    private const val GARBLED_RATIO_THRESHOLD = 0.10  // > 10% garbage chars → OCR
    private val CAU_PATTERN = Regex("""^\s*C[âÂ]u\s*(\d+)""", RegexOption.IGNORE_CASE)

    suspend fun parse(
        stream: InputStream,
        context: Context,
        imageStore: QuestionImageStore? = null
    ): ImportPreview {
        val bytes = stream.use { it.readBytes() }
        val tmp = File(context.cacheDir, "pdf_import_${System.currentTimeMillis()}.pdf")
        tmp.writeBytes(bytes)

        var totalPages = 0
        var ocrPages = 0
        val allQuestions = mutableListOf<QuestionEntity>()
        var totalSkipped = 0
        val allErrors = mutableListOf<String>()
        var firstError: String? = null

        var pfd: ParcelFileDescriptor? = null
        var renderer: PdfRenderer? = null
        var recognizer: TextRecognizer? = null
        var itextDoc: PdfDocument? = null

        try {
            pfd = ParcelFileDescriptor.open(tmp, ParcelFileDescriptor.MODE_READ_ONLY)
            renderer = PdfRenderer(pfd)
            recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
            itextDoc = try {
                PdfDocument(PdfReader(ByteArrayInputStream(bytes)))
            } catch (e: Throwable) {
                firstError = "Không đọc được PDF: ${e.message}"
                null
            }

            totalPages = renderer.pageCount

            for (i in 0 until totalPages) {
                val itextPage = if (itextDoc != null && i + 1 <= itextDoc.numberOfPages)
                    itextDoc.getPage(i + 1) else null

                val pageHeight = itextPage?.mediaBox?.height ?: 0f

                // Extract positioned chunks
                val strategy = PositionedStrategy()
                if (itextPage != null) {
                    runCatching {
                        PdfCanvasProcessor(strategy).processPageContent(itextPage)
                    }
                }
                val rawText = strategy.resultantText.orEmpty()

                // Render bitmap
                val bitmap = renderer.openPage(i).use { page ->
                    val scale = 2.0f
                    val w = (page.width * scale).toInt()
                    val h = (page.height * scale).toInt()
                    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                    bmp.eraseColor(Color.WHITE)
                    page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    bmp
                }
                val scale = if (pageHeight > 0f) bitmap.width.toFloat() / itextPage!!.mediaBox.width else 1f

                // Group chunks into lines (similar Y)
                val cauAnchors = findCauAnchors(strategy.chunks)

                // Crop bitmap per Câu region
                val cauNumberToUuid = mutableMapOf<Int, String>()
                for ((idx, anchor) in cauAnchors.withIndex()) {
                    val nextYAscent = if (idx + 1 < cauAnchors.size) cauAnchors[idx + 1].yAscent else 0f
                    val bmpTop = ((pageHeight - anchor.yAscent) * scale).toInt()
                        .coerceIn(0, bitmap.height)
                    val bmpBottom = ((pageHeight - nextYAscent) * scale).toInt()
                        .coerceIn(0, bitmap.height)
                    val cropH = bmpBottom - bmpTop
                    if (cropH < 30 || bitmap.width < 30) continue
                    val crop = Bitmap.createBitmap(bitmap, 0, bmpTop, bitmap.width, cropH)
                    val uuid = imageStore?.saveBitmap(crop)
                    crop.recycle()
                    if (uuid != null) cauNumberToUuid[anchor.number] = uuid
                }

                // Decide text source: iText vs OCR fallback
                val textCharCount = rawText.replace(Regex("\\s"), "").length
                val garbledRatio = countGarbled(rawText).toDouble() /
                    rawText.length.coerceAtLeast(1).toDouble()
                val finalText = if (
                    textCharCount < TEXT_LAYER_THRESHOLD ||
                    garbledRatio > GARBLED_RATIO_THRESHOLD
                ) {
                    ocrPages++
                    runCatching { ocrBitmap(recognizer, bitmap) }.getOrDefault("")
                } else {
                    sanitize(rawText)
                }
                bitmap.recycle()

                // Splice [IMG:uuid] into the line where each Câu N appears
                val augmentedText = spliceImages(finalText, cauNumberToUuid)

                val pageParsed = QuestionExtractor.extract(augmentedText.lines())
                allQuestions += pageParsed.imported
                totalSkipped += pageParsed.skipped
                allErrors += pageParsed.errors
            }
        } catch (e: Throwable) {
            if (firstError == null) firstError = "Lỗi đọc PDF: ${e.message ?: e.javaClass.simpleName}"
        } finally {
            recognizer?.close()
            try { itextDoc?.close() } catch (_: Throwable) {}
            try { renderer?.close() } catch (_: Throwable) {}
            try { pfd?.close() } catch (_: Throwable) {}
            tmp.delete()
        }

        val errors = firstError?.let { listOf(it) + allErrors } ?: allErrors
        return ImportPreview(
            questions = allQuestions,
            skipped = totalSkipped,
            errors = errors,
            source = SourceType.Pdf,
            pdfPages = totalPages,
            pdfOcrPages = ocrPages
        )
    }

    // ---- iText custom strategy ----

    private data class Chunk(
        val text: String,
        val xLeft: Float,
        val xRight: Float,
        val yAscent: Float,    // higher = nearer top of page (PDF y-up)
        val yDescent: Float
    )

    private data class CauAnchor(val number: Int, val yAscent: Float)

    private class PositionedStrategy : LocationTextExtractionStrategy() {
        val chunks = mutableListOf<Chunk>()
        override fun eventOccurred(data: IEventData?, type: EventType?) {
            super.eventOccurred(data, type)
            if (type == EventType.RENDER_TEXT && data is TextRenderInfo) {
                val text = data.text
                if (text.isNullOrBlank()) return
                runCatching {
                    val baseline = data.baseline
                    val ascent = data.ascentLine
                    val descent = data.descentLine
                    chunks += Chunk(
                        text = text,
                        xLeft = baseline.startPoint.get(0).toFloat(),
                        xRight = baseline.endPoint.get(0).toFloat(),
                        yAscent = ascent.startPoint.get(1).toFloat(),
                        yDescent = descent.startPoint.get(1).toFloat()
                    )
                }
            }
        }
    }

    /** Group chunks by similar Y, locate lines whose concatenation matches Câu N. */
    private fun findCauAnchors(chunks: List<Chunk>): List<CauAnchor> {
        if (chunks.isEmpty()) return emptyList()
        val sorted = chunks.sortedByDescending { it.yAscent }
        val grouped: MutableList<MutableList<Chunk>> = mutableListOf()
        var currentY = Float.NaN
        for (c in sorted) {
            if (currentY.isNaN() || abs(c.yAscent - currentY) < 5f) {
                if (grouped.isEmpty()) grouped.add(mutableListOf())
                grouped.last().add(c)
                currentY = c.yAscent
            } else {
                grouped.add(mutableListOf(c))
                currentY = c.yAscent
            }
        }
        return grouped.mapNotNull { line ->
            val lineText = line.sortedBy { it.xLeft }.joinToString(" ") { it.text }
            val m = CAU_PATTERN.find(lineText) ?: return@mapNotNull null
            CauAnchor(
                number = m.groupValues[1].toInt(),
                yAscent = line.maxOf { it.yAscent }
            )
        }.distinctBy { it.number }.sortedByDescending { it.yAscent }
    }

    /** Insert `[IMG:uuid]` at the line containing each Câu marker. */
    private fun spliceImages(pageText: String, cauNumberToUuid: Map<Int, String>): String {
        if (cauNumberToUuid.isEmpty()) return pageText
        val lines = pageText.lines().toMutableList()
        for ((idx, line) in lines.withIndex()) {
            val m = CAU_PATTERN.find(line) ?: continue
            val n = m.groupValues[1].toIntOrNull() ?: continue
            val uuid = cauNumberToUuid[n] ?: continue
            if ("[IMG:" in line) continue // already spliced
            lines[idx] = "$line [IMG:$uuid]"
        }
        return lines.joinToString("\n")
    }

    /** Count characters in Unicode private-use / control ranges — proxy for "garbled". */
    private fun countGarbled(s: String): Int = s.count { c ->
        val code = c.code
        code in 0xE000..0xF8FF ||   // Private Use Area
            code in 0xFFFD..0xFFFD || // replacement char
            (code < 0x20 && c != '\n' && c != '\t' && c != '\r')
    }

    /** Drop garbled glyphs so the user doesn't see unreadable boxes. */
    private fun sanitize(s: String): String = s.filter { c ->
        val code = c.code
        when {
            code in 0xE000..0xF8FF -> false
            code == 0xFFFD -> false
            code < 0x20 && c != '\n' && c != '\t' && c != '\r' -> false
            else -> true
        }
    }

    private suspend fun ocrBitmap(recognizer: TextRecognizer, bitmap: Bitmap): String =
        suspendCancellableCoroutine { cont ->
            val image = InputImage.fromBitmap(bitmap, 0)
            recognizer.process(image)
                .addOnSuccessListener { result -> cont.resume(result.text) }
                .addOnFailureListener { e -> cont.resumeWithException(e) }
        }
}
