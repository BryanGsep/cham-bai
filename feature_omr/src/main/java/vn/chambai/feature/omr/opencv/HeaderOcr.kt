package vn.chambai.feature.omr.opencv

import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Reads the printed digits from the top of an answer sheet:
 *   - 4-digit exam code (mã đề), e.g. "3527"
 *   - 8-digit student ID (SBD),    e.g. "84567843"
 *
 * Uses Google ML Kit Latin text recognizer — runs entirely on-device, free,
 * and the Latin model handles digits even on Vietnamese forms.
 *
 * The teacher's bubble pattern below the printed digits is what actually
 * gets graded; the OCR'd value is stored alongside the result for
 * convenience and as a sanity check.
 */
class HeaderOcr {

    private val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

    /**
     * Run OCR over [bitmap] and return whatever 4-digit and 8-digit
     * numbers we find, picking the first plausible match. If nothing
     * matches, returns empty strings — the caller decides whether to
     * fall back to manual entry.
     */
    suspend fun read(bitmap: Bitmap): HeaderOcrResult =
        suspendCancellableCoroutine { cont ->
            val image = InputImage.fromBitmap(bitmap, 0)
            recognizer.process(image)
                .addOnSuccessListener { result ->
                    val text = result.text
                    val digitGroups = digitsRegex.findAll(text).map { it.value }.toList()
                    val examCode = digitGroups.firstOrNull { it.length == 4 } ?: ""
                    val studentId = digitGroups.firstOrNull { it.length == 8 } ?: ""
                    cont.resume(HeaderOcrResult(examCode, studentId, text))
                }
                .addOnFailureListener { e -> cont.resumeWithException(e) }
        }

    fun close() { recognizer.close() }

    companion object {
        private val digitsRegex = Regex("\\d+")
    }
}

data class HeaderOcrResult(
    val examCode: String,
    val studentId: String,
    val rawText: String
)
