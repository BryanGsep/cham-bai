package vn.chambai.feature.omr.opencv

import android.graphics.Bitmap
import org.opencv.android.Utils
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.MatOfPoint
import org.opencv.core.MatOfPoint2f
import org.opencv.core.Point
import org.opencv.core.Scalar
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import vn.chambai.feature.omr.model.DetectedBubble

/**
 * The OMR pipeline. Pure function: bitmap in, [PipelineResult] out.
 * No state, no callbacks — runs synchronously on a background thread.
 *
 * Pipeline stages:
 *   1. Pre-process (gray + blur + threshold)
 *   2. Find sheet contour (4 corners)
 *   3. Perspective-warp to a canonical 800×1100 rectangle
 *   4. Validate anchor markers in the four corners
 *   5. Locate bubble grid using known template positions
 *   6. For each cell, measure fill ratio (dark pixel count / total)
 *   7. Pick the most-filled bubble per row above threshold
 */
class OmrPipeline(private val template: SheetTemplate = SheetTemplate.BgdA4_50) {

    fun process(bitmap: Bitmap): PipelineResult {
        val src = Mat()
        Utils.bitmapToMat(bitmap, src)

        try {
            val warped = detectAndWarpSheet(src, template)
                ?: return PipelineResult.Failed(FailureReason.SheetNotFound)

            if (!validateAnchorMarkers(warped, template)) {
                warped.release()
                return PipelineResult.Failed(FailureReason.AnchorMarkersMissing)
            }

            val bubbles = readBubbles(warped)
            return PipelineResult.Success(bubbles)
        } finally {
            src.release()
        }
    }

    private fun readBubbles(warped: Mat): List<DetectedBubble> {
        val gray = Mat()
        Imgproc.cvtColor(warped, gray, Imgproc.COLOR_RGBA2GRAY)
        val thresh = Mat()
        Imgproc.threshold(
            gray, thresh, 0.0, 255.0,
            Imgproc.THRESH_BINARY_INV or Imgproc.THRESH_OTSU
        )

        val results = mutableListOf<DetectedBubble>()
        for (q in 1..template.questionCount) {
            for (option in template.options) {
                val (cx, cy) = template.bubbleCenter(q, option)
                val r = template.bubbleRadius

                val x0 = (cx - r).coerceAtLeast(0)
                val y0 = (cy - r).coerceAtLeast(0)
                val w = (2 * r).coerceAtMost(thresh.cols() - x0)
                val h = (2 * r).coerceAtMost(thresh.rows() - y0)

                val roi = thresh.submat(y0, y0 + h, x0, x0 + w)
                val filled = Core.countNonZero(roi).toFloat()
                val total = (w * h).toFloat()
                val ratio = if (total > 0f) filled / total else 0f
                roi.release()

                results.add(
                    DetectedBubble(
                        questionNumber = q,
                        option = option,
                        centerX = cx,
                        centerY = cy,
                        fillRatio = ratio
                    )
                )
            }
        }
        gray.release(); thresh.release(); warped.release()
        return results
    }

}

/**
 * Result of running the pipeline. Either we got bubbles or we know why
 * we couldn't — the UI layer turns [FailureReason] into Vietnamese error
 * text without the pipeline knowing about UI strings.
 */
sealed class PipelineResult {
    data class Success(val bubbles: List<DetectedBubble>) : PipelineResult()
    data class Failed(val reason: FailureReason) : PipelineResult()
}

enum class FailureReason {
    SheetNotFound,            // couldn't find a 4-corner contour at all
    AnchorMarkersMissing      // contour found but anchor markers absent
}
