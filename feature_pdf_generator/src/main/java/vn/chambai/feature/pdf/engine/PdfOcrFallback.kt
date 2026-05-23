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
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.File
import java.io.InputStream
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Stage 2 of [PdfParser]: renders each PDF page to a bitmap via Android's
 * built-in [PdfRenderer], then runs ML Kit Latin-script text recognition
 * (Vietnamese diacritics are Latin-based, so the default recognizer fits).
 *
 * Caveats accepted as honest limitations:
 *  - Math symbols / formulas in the rendered image come out garbled or
 *    missing — there's no math-aware OCR available offline.
 *  - Old / blurry scans yield broken Vietnamese diacritics. Snackbar
 *    surfaces the OCR page count so the user knows to spot-check.
 *  - Cost: ~1-2s per page on a mid-range Android. 20-page scan = ~30 s.
 *    Caller must run this off the main thread.
 *
 * Implementation notes:
 *  - [PdfRenderer] only accepts a `ParcelFileDescriptor` (not InputStream),
 *    so the stream is first copied to `context.cacheDir` and deleted in
 *    `finally`.
 *  - Bitmap is rendered at 2× device-page-size for OCR accuracy, then
 *    immediately recycled before moving to the next page so peak memory
 *    stays around one page worth (~8 MB for A4).
 */
object PdfOcrFallback {

    data class Result(val text: String, val pageCount: Int, val ocrPagesUsed: Int)

    suspend fun extract(stream: InputStream, context: Context): Result {
        val tmp = File(context.cacheDir, "pdf_ocr_${System.currentTimeMillis()}.pdf")
        stream.use { input -> tmp.outputStream().use { input.copyTo(it) } }
        return try {
            ocrFromFile(tmp)
        } finally {
            tmp.delete()
        }
    }

    private suspend fun ocrFromFile(file: File): Result {
        val pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        try {
            PdfRenderer(pfd).use { renderer ->
                val pageCount = renderer.pageCount
                if (pageCount == 0) return Result("", 0, 0)
                val sb = StringBuilder()
                var ocrPagesUsed = 0
                for (i in 0 until pageCount) {
                    val pageText = renderPageAndOcr(renderer, i, recognizer)
                    if (pageText.isNotBlank()) {
                        sb.append(pageText).append('\n')
                        ocrPagesUsed++
                    }
                }
                return Result(sb.toString(), pageCount, ocrPagesUsed)
            }
        } finally {
            recognizer.close()
            pfd.close()
        }
    }

    private suspend fun renderPageAndOcr(
        renderer: PdfRenderer,
        pageIndex: Int,
        recognizer: TextRecognizer
    ): String {
        val bitmap = renderer.openPage(pageIndex).use { page ->
            val scale = 2.0
            val w = (page.width * scale).toInt()
            val h = (page.height * scale).toInt()
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            bmp.eraseColor(Color.WHITE)
            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            bmp
        }
        return try {
            ocrBitmap(recognizer, bitmap)
        } catch (e: Throwable) {
            // One bad page shouldn't sink the whole import.
            ""
        } finally {
            bitmap.recycle()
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
