package vn.chambai.feature.omr.opencv

/**
 * Snapshot of camera-preview quality at a single frame, emitted by
 * [LivePreviewAnalyzer]. The UI uses this to colour the alignment overlay
 * and decide when to auto-fire the shutter.
 */
data class LiveQualityState(
    val brightness: Double,          // mean Y-plane intensity (0–255)
    val blurVariance: Double,        // Laplacian variance — higher = sharper
    val sheetDetected: Boolean,      // 4-corner contour found
    val anchorsValid: Boolean,       // ≥3/4 anchor markers dark (only meaningful if sheetDetected)
    val stableCount: Int             // consecutive frames where readyToCapture is true
) {
    val brightEnough: Boolean get() = brightness >= BRIGHTNESS_FLOOR
    val sharpEnough: Boolean get() = blurVariance >= BLUR_FLOOR
    val readyToCapture: Boolean get() =
        sheetDetected && anchorsValid && brightEnough && sharpEnough

    companion object {
        const val BRIGHTNESS_FLOOR = 60.0
        const val BLUR_FLOOR = 100.0
        const val STABLE_FRAMES = 5      // ≈1 s @ 5 fps
    }
}
