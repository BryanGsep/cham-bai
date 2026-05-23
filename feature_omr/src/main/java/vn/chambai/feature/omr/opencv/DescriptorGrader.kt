package vn.chambai.feature.omr.opencv

import android.graphics.Bitmap
import org.opencv.android.Utils
import org.opencv.core.Core
import org.opencv.core.Mat
import org.opencv.imgproc.Imgproc
import vn.chambai.core.data.PhieuDescriptor
import vn.chambai.core.data.QuestionAnswer

/**
 * Type-aware grader: given a warped sheet image + a [PhieuDescriptor],
 * walks every bubble group on the sheet and produces one
 * [QuestionAnswer] per question position.
 *
 * Replaces the legacy single-choice-only `Grader.extractAnswers` for any
 * caller that has a descriptor in hand. Both grader paths still coexist
 * during the transition.
 */
object DescriptorGrader {

    private const val FILL_THRESHOLD = 0.45f
    private const val DOUBLE_FILL_GAP = 0.10f

    /**
     * @param warped sheet image already perspective-warped to the descriptor's
     *               canvas size — i.e. `descriptor.canvasWidth × canvasHeight`.
     */
    fun extract(
        warped: Mat,
        descriptor: PhieuDescriptor
    ): DescriptorReading {
        val gray = Mat()
        Imgproc.cvtColor(warped, gray, Imgproc.COLOR_RGBA2GRAY)
        val thresh = Mat()
        Imgproc.threshold(
            gray, thresh, 0.0, 255.0,
            Imgproc.THRESH_BINARY_INV or Imgproc.THRESH_OTSU
        )

        val results = mutableMapOf<Int, QuestionAnswer>()
        try {
            for (section in descriptor.sections) {
                for (q in 0 until section.questionCount) {
                    val absQ = section.firstQuestionIndex + q
                    results[absQ] = readSectionAnswer(section, absQ, thresh, descriptor)
                }
            }
        } finally {
            gray.release(); thresh.release()
        }

        val examCode = descriptor.examCodeGrid?.let { readDigits(thresh, it) }.orEmpty()
        val sbd = descriptor.sbdGrid?.let { readDigits(thresh, it) }.orEmpty()

        return DescriptorReading(results, examCode, sbd)
    }

    fun extract(bitmap: Bitmap, descriptor: PhieuDescriptor): DescriptorReading {
        val src = Mat()
        Utils.bitmapToMat(bitmap, src)
        try {
            // Caller is expected to have warped already; if not, this is best-effort.
            return extract(src, descriptor)
        } finally {
            src.release()
        }
    }

    private fun readSectionAnswer(
        section: PhieuDescriptor.PhieuSection,
        absQ: Int,
        thresh: Mat,
        descriptor: PhieuDescriptor
    ): QuestionAnswer = when (section) {
        is PhieuDescriptor.PhieuSection.Choice -> {
            val coords = section.bubblesFor(absQ).first()
            val ratios = coords.map { fillRatio(thresh, it.x, it.y, section.bubbleRadius) }
            if (section.multiSelect) {
                val picks = ratios.mapIndexedNotNull { idx, r ->
                    if (r >= FILL_THRESHOLD) idx else null
                }.toSet()
                QuestionAnswer.MultiIndex(picks)
            } else {
                pickSingle(ratios)?.let { QuestionAnswer.SingleIndex(it) }
                    ?: QuestionAnswer.SingleIndex(-1)  // blank
            }
        }

        is PhieuDescriptor.PhieuSection.TrueFalseGroup -> {
            val rows = section.bubblesFor(absQ)
            val truth = rows.map { (truePt, falsePt) ->
                val tr = fillRatio(thresh, truePt.x, truePt.y, section.bubbleRadius)
                val fr = fillRatio(thresh, falsePt.x, falsePt.y, section.bubbleRadius)
                tr > fr && tr >= FILL_THRESHOLD
            }
            QuestionAnswer.TrueFalseList(truth)
        }

        is PhieuDescriptor.PhieuSection.Numeric -> {
            // Each column is digits 0..9 (plus optional sign at index -1).
            // sign-row offset is row 0; digit 0 is row 1; …; digit 9 is row 10
            val cols = section.bubblesFor(absQ)
            val sb = StringBuilder()
            var sign = ""
            cols.forEachIndexed { colIdx, columnBubbles ->
                // columnBubbles is sign-row then digits 0..9
                val ratios = columnBubbles.map { fillRatio(thresh, it.x, it.y, section.bubbleRadius) }
                if (section.allowNegative && colIdx == 0 && ratios.firstOrNull()?.let { it >= FILL_THRESHOLD } == true) {
                    sign = "-"
                }
                val digitRatios = ratios.drop(1)
                val pick = pickSingle(digitRatios)
                sb.append(pick?.toString() ?: "_")
            }
            QuestionAnswer.NumericValue(sign + sb.toString())
        }

        is PhieuDescriptor.PhieuSection.Essay -> QuestionAnswer.NoAnswer
    }

    /** Index of the strongest-filled bubble in [ratios], or null if blank/ambiguous. */
    private fun pickSingle(ratios: List<Float>): Int? {
        val sortedDesc = ratios.withIndex().sortedByDescending { it.value }
        val top = sortedDesc.firstOrNull() ?: return null
        if (top.value < FILL_THRESHOLD) return null
        val runnerUp = sortedDesc.getOrNull(1)
        if (runnerUp != null &&
            runnerUp.value >= FILL_THRESHOLD &&
            (top.value - runnerUp.value) < DOUBLE_FILL_GAP
        ) {
            return null  // double-filled → ambiguous
        }
        return top.index
    }

    /** Read digit grid (mã đề / SBD) — each column picks the row with highest fill. */
    private fun readDigits(thresh: Mat, grid: PhieuDescriptor.BubbleGrid): String {
        val sb = StringBuilder()
        for (col in 0 until grid.columnCount) {
            val ratios = grid.labels.indices.map { row ->
                val pt = grid.centreOf(col, row)
                fillRatio(thresh, pt.x, pt.y, grid.bubbleRadius)
            }
            val pick = pickSingle(ratios)
            sb.append(pick?.let { grid.labels.getOrNull(it) } ?: "_")
        }
        return sb.toString()
    }

    private fun fillRatio(thresh: Mat, cx: Int, cy: Int, r: Int): Float {
        val x0 = (cx - r).coerceAtLeast(0)
        val y0 = (cy - r).coerceAtLeast(0)
        val w = (2 * r).coerceAtMost(thresh.cols() - x0)
        val h = (2 * r).coerceAtMost(thresh.rows() - y0)
        if (w <= 0 || h <= 0) return 0f
        val roi = thresh.submat(y0, y0 + h, x0, x0 + w)
        val filled = Core.countNonZero(roi).toFloat()
        val total = (w * h).toFloat()
        roi.release()
        return if (total > 0f) filled / total else 0f
    }
}

/**
 * Output of [DescriptorGrader.extract]. Per-question answers + decoded
 * mã đề/SBD strings (digit-grid bubbles, not OCR). Empty digit positions
 * appear as `_` so the caller can spot un-filled columns.
 */
data class DescriptorReading(
    val answers: Map<Int, QuestionAnswer>,
    val examCode: String,
    val studentId: String
)
