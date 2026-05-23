package vn.chambai.feature.pdf.engine

import com.itextpdf.kernel.pdf.PdfDocument
import com.itextpdf.kernel.pdf.PdfReader
import com.itextpdf.kernel.pdf.canvas.parser.PdfTextExtractor
import com.itextpdf.kernel.pdf.canvas.parser.listener.LocationTextExtractionStrategy
import java.io.InputStream

/**
 * Extracts the text layer from a PDF using iText 7's
 * [LocationTextExtractionStrategy], which orders text spans by their
 * on-page Y/X position — important for two-column layouts and headers
 * intermixed with body text.
 *
 * Used as Stage 1 of [PdfParser]; if the extracted text is too short
 * (< [TEXT_LAYER_THRESHOLD] chars), the PDF is presumed scanned and
 * [PdfOcrFallback] takes over.
 *
 * Vietnamese diacritics: iText emits whatever the PDF's ToUnicode CMap
 * resolves to. Word "Save as PDF" embeds proper Unicode mappings so
 * "Tìm đạo hàm" comes out intact.
 *
 * Limitations:
 *  - Math zones (rasterized in the PDF) emit nothing.
 *  - Custom-font PDFs without ToUnicode return garbled text.
 *  - Locked / encrypted PDFs throw `BadPasswordException` → reported as
 *    a fatal error.
 */
object PdfTextLayerExtractor {

    /** Below this many chars total, treat as no text layer. */
    const val TEXT_LAYER_THRESHOLD = 50

    sealed interface Result {
        data class Success(val text: String, val pageCount: Int) : Result
        data class Empty(val pageCount: Int) : Result
        data class Failure(val message: String) : Result
    }

    fun extract(stream: InputStream): Result = try {
        PdfDocument(PdfReader(stream)).use { doc ->
            val pageCount = doc.numberOfPages
            if (pageCount == 0) return Result.Empty(0)
            val sb = StringBuilder()
            for (i in 1..pageCount) {
                val pageText = PdfTextExtractor.getTextFromPage(
                    doc.getPage(i),
                    LocationTextExtractionStrategy()
                )
                sb.append(pageText).append('\n')
            }
            val text = sb.toString()
            if (text.replace(Regex("\\s"), "").length < TEXT_LAYER_THRESHOLD) {
                Result.Empty(pageCount)
            } else {
                Result.Success(text, pageCount)
            }
        }
    } catch (e: Throwable) {
        Result.Failure(e.message ?: e.javaClass.simpleName)
    }
}
