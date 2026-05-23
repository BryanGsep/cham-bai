package vn.chambai.feature.omr

import android.graphics.Bitmap
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import vn.chambai.feature.omr.opencv.OmrPipeline
import vn.chambai.feature.omr.opencv.OpenCvLoader
import vn.chambai.feature.omr.opencv.PipelineResult

/**
 * Instrumented smoke tests for OpenCV — these can't run as unit tests
 * because OpenCV ships native libs that only resolve on a real Android
 * runtime.
 *
 * Run via:
 *   ./gradlew :feature_omr:connectedDebugAndroidTest
 */
@RunWith(AndroidJUnit4::class)
class OpenCvSmokeTest {

    @Test
    fun opencv_loads_at_runtime() {
        // initLocal() returns true once the bundled .so is mapped. If it
        // ever returns false on an emulator we have a packaging bug.
        assertTrue("OpenCV native libs failed to load", OpenCvLoader.ensureInitialized())
    }

    @Test
    fun pipeline_rejects_a_blank_image_gracefully() {
        OpenCvLoader.ensureInitialized()
        // A pure-white 100x100 bitmap can't possibly contain a sheet —
        // the pipeline should return Failed rather than crash.
        val bitmap = Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888)
            .also { it.eraseColor(android.graphics.Color.WHITE) }
        val result = OmrPipeline().process(bitmap)
        assertNotNull(result)
        assertTrue("Empty image should fail cleanly, got $result", result is PipelineResult.Failed)
    }
}
