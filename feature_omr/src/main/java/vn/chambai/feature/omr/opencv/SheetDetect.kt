package vn.chambai.feature.omr.opencv

import org.opencv.core.Core
import org.opencv.core.Mat
import org.opencv.core.MatOfPoint
import org.opencv.core.MatOfPoint2f
import org.opencv.core.Point
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc

/**
 * Shared sheet-detection helpers used by both [OmrPipeline] (one-shot capture)
 * and `LivePreviewAnalyzer` (realtime preview frames).
 *
 * Inputs are colour-flexible: accept an RGBA Mat (cvtColor handled inline) or
 * a single-channel grayscale Mat (skip cvtColor). The analyzer feeds Y-plane
 * data directly to avoid colour conversion overhead.
 */
internal const val ANCHOR_DARKNESS_THRESHOLD = 80.0

internal fun detectAndWarpSheet(src: Mat, template: SheetTemplate): Mat? {
    val gray = Mat()
    if (src.channels() == 1) {
        src.copyTo(gray)
    } else {
        Imgproc.cvtColor(src, gray, Imgproc.COLOR_RGBA2GRAY)
    }
    Imgproc.GaussianBlur(gray, gray, Size(5.0, 5.0), 0.0)

    val edges = Mat()
    Imgproc.Canny(gray, edges, 75.0, 200.0)
    Imgproc.dilate(edges, edges, Mat(), Point(-1.0, -1.0), 1)

    val contours = mutableListOf<MatOfPoint>()
    val hierarchy = Mat()
    Imgproc.findContours(
        edges, contours, hierarchy,
        Imgproc.RETR_EXTERNAL,
        Imgproc.CHAIN_APPROX_SIMPLE
    )

    val sortedByArea = contours.sortedByDescending { Imgproc.contourArea(it) }
    for (contour in sortedByArea.take(5)) {
        val curve = MatOfPoint2f(*contour.toArray())
        val approx = MatOfPoint2f()
        val peri = Imgproc.arcLength(curve, true)
        Imgproc.approxPolyDP(curve, approx, 0.02 * peri, true)
        curve.release()
        if (approx.total() == 4L) {
            val warped = warpToCanonical(src, approx, template)
            approx.release()
            gray.release(); edges.release(); hierarchy.release()
            return warped
        }
        approx.release()
    }
    gray.release(); edges.release(); hierarchy.release()
    return null
}

internal fun warpToCanonical(src: Mat, corners: MatOfPoint2f, template: SheetTemplate): Mat {
    val ordered = orderCorners(corners.toArray())
    val srcPts = MatOfPoint2f(*ordered)
    val dstPts = MatOfPoint2f(
        Point(0.0, 0.0),
        Point(template.canonicalWidth.toDouble(), 0.0),
        Point(template.canonicalWidth.toDouble(), template.canonicalHeight.toDouble()),
        Point(0.0, template.canonicalHeight.toDouble())
    )
    val matrix = Imgproc.getPerspectiveTransform(srcPts, dstPts)
    val warped = Mat()
    Imgproc.warpPerspective(
        src, warped, matrix,
        Size(template.canonicalWidth.toDouble(), template.canonicalHeight.toDouble())
    )
    srcPts.release(); dstPts.release(); matrix.release()
    return warped
}

internal fun orderCorners(pts: Array<Point>): Array<Point> {
    val sums = pts.map { it.x + it.y }
    val diffs = pts.map { it.y - it.x }
    return arrayOf(
        pts[sums.indexOf(sums.min())],
        pts[diffs.indexOf(diffs.min())],
        pts[sums.indexOf(sums.max())],
        pts[diffs.indexOf(diffs.max())]
    )
}

internal fun validateAnchorMarkers(warped: Mat, template: SheetTemplate): Boolean {
    val gray = Mat()
    if (warped.channels() == 1) {
        warped.copyTo(gray)
    } else {
        Imgproc.cvtColor(warped, gray, Imgproc.COLOR_RGBA2GRAY)
    }
    val anchors = template.anchorPoints()
    var hits = 0
    for ((x, y) in anchors) {
        val r = template.anchorSampleRadius
        val x0 = (x - r).coerceAtLeast(0)
        val y0 = (y - r).coerceAtLeast(0)
        val w = (2 * r).coerceAtMost(gray.cols() - x0)
        val h = (2 * r).coerceAtMost(gray.rows() - y0)
        if (w <= 0 || h <= 0) continue
        val roi = gray.submat(y0, y0 + h, x0, x0 + w)
        val mean = Core.mean(roi).`val`[0]
        roi.release()
        if (mean < ANCHOR_DARKNESS_THRESHOLD) hits++
    }
    gray.release()
    return hits >= 3
}
