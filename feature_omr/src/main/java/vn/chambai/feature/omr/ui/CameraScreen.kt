package vn.chambai.feature.omr.ui

import android.graphics.Bitmap
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Camera
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.MotionPhotosAuto
import androidx.compose.material.icons.filled.MotionPhotosOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.launch
import vn.chambai.feature.omr.opencv.LivePreviewAnalyzer
import vn.chambai.feature.omr.opencv.LiveQualityState
import vn.chambai.feature.omr.opencv.SheetTemplate

@Composable
fun CameraScreen(
    onClose: () -> Unit,
    onCaptured: (Bitmap) -> Unit,
    transientFailure: String? = null
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    val capture = remember { CameraCapture(context, lifecycleOwner) }
    var capturing by remember { mutableStateOf(false) }
    var bindError by remember { mutableStateOf<String?>(null) }
    var torchOn by remember { mutableStateOf(false) }
    var hasTorch by remember { mutableStateOf(false) }
    var liveQuality by remember { mutableStateOf<LiveQualityState?>(null) }
    var autoCapture by remember { mutableStateOf(true) }
    var cameraReady by remember { mutableStateOf(false) }

    // The live analyzer just needs a generic phiếu silhouette to detect — we
    // don't have the actual descriptor here. BgdA4_50 anchor positions are a
    // good proxy for "looks like a BGD answer sheet"; the precise template
    // gets resolved later during processImage().
    val genericTemplate = remember { SheetTemplate.BgdA4_50 }

    Box(Modifier.fillMaxSize().background(Color.Black)) {

        AndroidView(
            factory = { ctx ->
                PreviewView(ctx).also { previewView ->
                    scope.launch {
                        runCatching { capture.bindPreview(previewView) }
                            .onSuccess {
                                hasTorch = capture.hasTorch()
                                cameraReady = true
                            }
                            .onFailure { bindError = it.message ?: "Camera bind failed" }
                    }
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        // Hook the live analyzer once the camera is bound; tear it down on exit.
        DisposableEffect(cameraReady) {
            if (cameraReady) {
                val analyzer = LivePreviewAnalyzer(genericTemplate) { state ->
                    liveQuality = state
                }
                capture.setAnalyzer(analyzer)
            }
            onDispose {
                capture.clearAnalyzer()
            }
        }
        DisposableEffect(Unit) {
            onDispose { capture.shutdown() }
        }

        // Auto-fire the shutter when conditions stay green for STABLE_FRAMES.
        LaunchedEffect(liveQuality?.stableCount, autoCapture, capturing) {
            val q = liveQuality
            if (autoCapture && !capturing && q != null &&
                q.readyToCapture && q.stableCount >= LiveQualityState.STABLE_FRAMES
            ) {
                capturing = true
                runCatching { capture.captureBitmap() }
                    .onSuccess { bmp ->
                        capturing = false
                        onCaptured(bmp)
                    }
                    .onFailure {
                        capturing = false
                        bindError = it.message
                    }
            }
        }

        AlignmentOverlay(
            quality = liveQuality,
            autoCapture = autoCapture,
            capturing = capturing,
            transientFailure = transientFailure
        )

        // Top bar
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 16.dp, start = 8.dp, end = 8.dp),
            verticalAlignment = Alignment.Top
        ) {
            IconButton(onClick = onClose) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Đóng",
                    tint = Color.White
                )
            }
            Spacer(Modifier.width(8.dp))
            Text(
                if (autoCapture) "Tự động chụp" else "Chụp thủ công",
                color = Color.White,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .background(Color.Black.copy(alpha = 0.5f), shape = CircleShape)
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            )
            Spacer(Modifier.weight(1f))
            IconButton(onClick = { autoCapture = !autoCapture }) {
                Icon(
                    if (autoCapture) Icons.Default.MotionPhotosAuto else Icons.Default.MotionPhotosOff,
                    contentDescription = if (autoCapture) "Tắt tự động" else "Bật tự động",
                    tint = Color.White
                )
            }
            if (hasTorch) {
                IconButton(onClick = {
                    torchOn = !torchOn
                    capture.setTorchEnabled(torchOn)
                }) {
                    Icon(
                        if (torchOn) Icons.Default.FlashOn else Icons.Default.FlashOff,
                        contentDescription = "Đèn flash",
                        tint = Color.White
                    )
                }
            }
        }

        // Capture button — kept enabled even in auto mode so user can fire
        // manually whenever they want, regardless of analyzer readiness.
        Column(
            modifier = Modifier.fillMaxSize().padding(bottom = 32.dp),
            verticalArrangement = Arrangement.Bottom,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            bindError?.let { err ->
                Text(
                    err,
                    color = Color.Red,
                    modifier = Modifier
                        .background(Color.Black.copy(alpha = 0.6f))
                        .padding(8.dp)
                )
                Spacer(Modifier.height(16.dp))
            }

            Box(
                modifier = Modifier
                    .size(80.dp)
                    .clip(CircleShape)
                    .background(if (capturing) Color.Gray else Color.White),
                contentAlignment = Alignment.Center
            ) {
                if (capturing) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                } else {
                    IconButton(
                        onClick = {
                            capturing = true
                            scope.launch {
                                runCatching { capture.captureBitmap() }
                                    .onSuccess { bmp ->
                                        capturing = false
                                        onCaptured(bmp)
                                    }
                                    .onFailure {
                                        capturing = false
                                        bindError = it.message
                                    }
                            }
                        },
                        modifier = Modifier.size(72.dp)
                    ) {
                        Icon(
                            Icons.Default.Camera,
                            contentDescription = "Chụp",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(40.dp)
                        )
                    }
                }
            }
        }
    }
}
