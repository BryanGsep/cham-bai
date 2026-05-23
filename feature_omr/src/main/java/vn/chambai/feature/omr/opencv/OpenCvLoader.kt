package vn.chambai.feature.omr.opencv

import android.util.Log
import org.opencv.android.OpenCVLoader

/**
 * OpenCV ships its native libs inside the AAR, so we just need to make sure
 * the .so files load before the first pipeline call. Calling this multiple
 * times is safe — internally OpenCV no-ops after the first successful init.
 */
object OpenCvLoader {

    private const val TAG = "OpenCvLoader"
    private var initialized = false

    fun ensureInitialized(): Boolean {
        if (initialized) return true
        return try {
            val ok = OpenCVLoader.initLocal()
            initialized = ok
            if (!ok) Log.e(TAG, "OpenCVLoader.initLocal() returned false")
            ok
        } catch (t: Throwable) {
            Log.e(TAG, "OpenCV failed to load", t)
            false
        }
    }
}
