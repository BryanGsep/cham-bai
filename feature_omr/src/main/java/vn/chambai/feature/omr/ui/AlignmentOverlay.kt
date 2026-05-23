package vn.chambai.feature.omr.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import vn.chambai.feature.omr.opencv.LiveQualityState

/**
 * Four-corner alignment guide whose colour + caption reflect the live frame
 * quality. The shape (dashed rect + corner brackets) stays the same; only
 * the colour, opacity and instructional text change as conditions improve.
 *
 * Colour ladder (worst → best):
 *   gray   — analyzer not initialised yet
 *   red    — sheet not detected
 *   orange — sheet detected, anchors missing (skewed/cropped)
 *   yellow — environment problem (too dim / blurry)
 *   green  — ready (auto-capture fires after STABLE_FRAMES)
 *   blue   — shutter firing now
 */
@Composable
fun AlignmentOverlay(
    quality: LiveQualityState?,
    autoCapture: Boolean,
    capturing: Boolean,
    transientFailure: String?,
    modifier: Modifier = Modifier
) {
    val (color, label) = overlayStateFor(quality, autoCapture, capturing, transientFailure)

    Box(modifier = modifier.fillMaxSize()) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val marginH = w * 0.08f
            val marginV = h * 0.15f
            val cornerLen = w * 0.08f
            val strokeWidth = 4.dp.toPx()

            val tl = Offset(marginH, marginV)
            val tr = Offset(w - marginH, marginV)
            val bl = Offset(marginH, h - marginV)
            val br = Offset(w - marginH, h - marginV)

            // Dashed rectangle outline (slightly dimmer)
            drawRect(
                color = color.copy(alpha = 0.55f),
                topLeft = tl,
                size = Size(tr.x - tl.x, bl.y - tl.y),
                style = Stroke(
                    width = strokeWidth * 0.6f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(20f, 12f))
                )
            )

            // Solid corner brackets
            listOf(
                tl to listOf(Offset(tl.x + cornerLen, tl.y), Offset(tl.x, tl.y + cornerLen)),
                tr to listOf(Offset(tr.x - cornerLen, tr.y), Offset(tr.x, tr.y + cornerLen)),
                bl to listOf(Offset(bl.x + cornerLen, bl.y), Offset(bl.x, bl.y - cornerLen)),
                br to listOf(Offset(br.x - cornerLen, br.y), Offset(br.x, br.y - cornerLen))
            ).forEach { (corner, ends) ->
                ends.forEach { end ->
                    drawLine(color = color, start = corner, end = end, strokeWidth = strokeWidth)
                }
            }
        }

        // Status caption near the top
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 96.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Color.Black.copy(alpha = 0.55f))
                .padding(horizontal = 12.dp, vertical = 6.dp)
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(label, color = color, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                quality?.takeIf { it.readyToCapture }?.let {
                    Text(
                        "${it.stableCount}/${LiveQualityState.STABLE_FRAMES}",
                        color = Color.White.copy(alpha = 0.7f),
                        fontSize = 11.sp
                    )
                }
            }
        }
    }
}

private fun overlayStateFor(
    q: LiveQualityState?,
    autoCapture: Boolean,
    capturing: Boolean,
    transientFailure: String?
): Pair<Color, String> {
    val gray = Color(0xFFBDBDBD)
    val red = Color(0xFFE53935)
    val orange = Color(0xFFFB8C00)
    val yellow = Color(0xFFFDD835)
    val green = Color(0xFF43A047)
    val blue = Color(0xFF1E88E5)

    if (capturing) return blue to "Đang chụp…"
    if (transientFailure != null) return orange to transientFailure
    if (q == null) return gray to "Đang khởi tạo camera…"
    if (!q.sheetDetected) return red to "Đưa phiếu vào khung"
    if (!q.anchorsValid) return orange to "Phiếu nghiêng — căn lại 4 góc"
    if (!q.brightEnough) return yellow to "Quá tối — bật đèn ☀"
    if (!q.sharpEnough) return yellow to "Mờ — giữ máy yên"
    return if (autoCapture)
        green to "Sẵn sàng — đang chụp tự động"
    else
        green to "Sẵn sàng — bấm để chụp"
}
