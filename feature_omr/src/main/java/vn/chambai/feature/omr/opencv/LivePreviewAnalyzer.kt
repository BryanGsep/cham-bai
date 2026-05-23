package vn.chambai.feature.omr.opencv

import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.MatOfDouble
import org.opencv.imgproc.Imgproc

/**
 * Realtime preview-frame analyzer for camera UX. Runs the same sheet detector
 * + anchor validator as the capture pipeline, plus brightness + blur metrics,
 * and pushes a [LiveQualityState] up to the UI ~5 times/sec.
 *
 * Designed to be cheap:
 *   - Takes only the Y-plane (luminance) from YUV_420 — no colour conversion.
 *   - Reuses [Mat] instances across frames.
 *   - Skips frames if invoked sooner than [throttleMs] after the last emit.
 *
 * Performance budget on Xiaomi MIX_2S: < 200 ms/frame target. Bump [throttleMs]
 * to 300 ms if profiling shows lag.
 */
class LivePreviewAnalyzer(
    private val template: SheetTemplate,
    private val onUpdate: (LiveQualityState) -> Unit
) : ImageAnalysis.Analyzer {

    private val throttleMs = 200L
    private var lastEmitMs = 0L
    private var stableCount = 0

    // Reused across frames to avoid GC churn. The Y-plane Mat is re-sized each
    // call (Mat.create is a no-op when dims already match) but the underlying
    // buffer is recycled.
    private val grayMat = Mat()

    override fun analyze(image: ImageProxy) {
        val now = System.currentTimeMillis()
        if (now - lastEmitMs < throttleMs) {
            image.close()
            return
        }
        lastEmitMs = now

        try {
            val gray = yPlaneToMat(image, grayMat)

            // Brightness — single pass over Y-plane.
            val brightness = Core.mean(gray).`val`[0]

            // Blur — variance of Laplacian. Higher value = sharper image.
            val blurVariance = laplacianVariance(gray)

            // Sheet detection. Pass grayscale directly so SheetDetect skips
            // its own cvtColor.
            val warped = detectAndWarpSheet(gray, template)
            val sheetDetected = warped != null
            val anchorsValid = warped?.let { validateAnchorMarkers(it, template) } ?: false
            warped?.release()

            val frameOk = sheetDetected &&
                anchorsValid &&
                brightness >= LiveQualityState.BRIGHTNESS_FLOOR &&
                blurVariance >= LiveQualityState.BLUR_FLOOR
            stableCount = if (frameOk) stableCount + 1 else 0

            onUpdate(
                LiveQualityState(
                    brightness = brightness,
                    blurVariance = blurVariance,
                    sheetDetected = sheetDetected,
                    anchorsValid = anchorsValid,
                    stableCount = stableCount
                )
            )
        } catch (t: Throwable) {
            // Defensive: never let analysis errors crash the camera. Emit a
            // zeroed state so the UI shows "initialising" instead.
            onUpdate(
                LiveQualityState(
                    brightness = 0.0,
                    blurVariance = 0.0,
                    sheetDetected = false,
                    anchorsValid = false,
                    stableCount = 0
                )
            )
        } finally {
            image.close()
        }
    }
}

private fun yPlaneToMat(image: ImageProxy, out: Mat): Mat {
    val yPlane = image.planes[0]
    val buf = yPlane.buffer
    val rowStride = yPlane.rowStride
    val w = image.width
    val h = image.height
    out.create(h, w, CvType.CV_8UC1)
    if (rowStride == w) {
        val bytes = ByteArray(w * h)
        buf.get(bytes)
        out.put(0, 0, bytes)
    } else {
        // Stride padding — copy row by row from the planar buffer.
        val row = ByteArray(w)
        val padded = ByteArray(rowStride)
        for (r in 0 until h) {
            buf.position(r * rowStride)
            buf.get(padded, 0, rowStride)
            System.arraycopy(padded, 0, row, 0, w)
            out.put(r, 0, row)
        }
    }
    return out
}

private fun laplacianVariance(gray: Mat): Double {
    val dst = Mat()
    Imgproc.Laplacian(gray, dst, CvType.CV_64F)
    val mean = MatOfDouble()
    val stddev = MatOfDouble()
    Core.meanStdDev(dst, mean, stddev)
    val s = stddev.toArray().getOrNull(0) ?: 0.0
    dst.release()
    mean.release(); stddev.release()
    return s * s
}
