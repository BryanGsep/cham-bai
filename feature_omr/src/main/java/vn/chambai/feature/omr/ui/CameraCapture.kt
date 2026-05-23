package vn.chambai.feature.omr.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import android.util.Size
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Thin wrapper around CameraX. Exposes:
 *   - bindPreview()       — attach a PreviewView to the lifecycle
 *   - captureBitmap()     — take one photo, decode to Bitmap
 *   - setTorchEnabled()   — flip the LED torch on/off
 *   - hasTorch()          — true on devices with a flash unit
 */
class CameraCapture(
    private val context: Context,
    private val lifecycleOwner: LifecycleOwner
) {

    private var imageCapture: ImageCapture? = null
    private var imageAnalysis: ImageAnalysis? = null
    private var camera: Camera? = null
    private val analysisExecutor: ExecutorService = Executors.newSingleThreadExecutor()

    suspend fun bindPreview(previewView: PreviewView) =
        suspendCancellableCoroutine<Unit> { cont ->
            val providerFuture = ProcessCameraProvider.getInstance(context)
            providerFuture.addListener({
                try {
                    val provider = providerFuture.get()

                    val preview = Preview.Builder().build().also {
                        it.surfaceProvider = previewView.surfaceProvider
                    }
                    imageCapture = ImageCapture.Builder()
                        .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
                        .build()
                    @Suppress("DEPRECATION")
                    imageAnalysis = ImageAnalysis.Builder()
                        .setTargetResolution(Size(640, 480))
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build()

                    provider.unbindAll()
                    camera = provider.bindToLifecycle(
                        lifecycleOwner,
                        CameraSelector.DEFAULT_BACK_CAMERA,
                        preview,
                        imageCapture,
                        imageAnalysis
                    )
                    cont.resume(Unit)
                } catch (t: Throwable) {
                    cont.resumeWithException(t)
                }
            }, ContextCompat.getMainExecutor(context))
        }

    /**
     * Install [analyzer] on the bound [ImageAnalysis] use case. Replaces any
     * previously-installed analyzer. Safe to call before [bindPreview] — does
     * nothing until the use case exists.
     */
    fun setAnalyzer(analyzer: ImageAnalysis.Analyzer) {
        imageAnalysis?.setAnalyzer(analysisExecutor, analyzer)
    }

    /** Detach the current analyzer. Call from a DisposableEffect. */
    fun clearAnalyzer() {
        imageAnalysis?.clearAnalyzer()
    }

    /** Shut down the analysis thread when the capture wrapper is discarded. */
    fun shutdown() {
        clearAnalyzer()
        analysisExecutor.shutdown()
    }

    fun hasTorch(): Boolean = camera?.cameraInfo?.hasFlashUnit() == true

    /** Toggle the LED torch. Safe to call before bindPreview — no-ops. */
    fun setTorchEnabled(enabled: Boolean) {
        camera?.cameraControl?.enableTorch(enabled)
    }

    suspend fun captureBitmap(): Bitmap = suspendCancellableCoroutine { cont ->
        val capture = imageCapture ?: run {
            cont.resumeWithException(IllegalStateException("Camera not bound — call bindPreview first"))
            return@suspendCancellableCoroutine
        }

        val tempFile = File.createTempFile("omr_capture_", ".jpg", context.cacheDir)
        val output = ImageCapture.OutputFileOptions.Builder(tempFile).build()

        capture.takePicture(
            output,
            ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(result: ImageCapture.OutputFileResults) {
                    try {
                        val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
                        val bitmap = BitmapFactory.decodeFile(tempFile.absolutePath, opts)
                            ?: throw IllegalStateException("Failed to decode captured image")
                        cont.resume(bitmap)
                    } catch (t: Throwable) {
                        cont.resumeWithException(t)
                    } finally {
                        tempFile.delete()
                    }
                }

                override fun onError(exception: ImageCaptureException) {
                    Log.e(TAG, "ImageCapture error", exception)
                    tempFile.delete()
                    cont.resumeWithException(exception)
                }
            }
        )
    }

    companion object { private const val TAG = "CameraCapture" }
}
