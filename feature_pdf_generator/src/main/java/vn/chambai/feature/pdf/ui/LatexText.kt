package vn.chambai.feature.pdf.ui

import android.graphics.Typeface
import android.widget.TextView
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import vn.chambai.feature.pdf.engine.LatexSpanBuilder
import vn.chambai.feature.pdf.engine.QuestionImageStore

/**
 * Compose Text replacement that recognises `$…$` LaTeX segments and renders
 * them inline via JLatexMath.
 *
 * Fast path: when the string contains no `$`, falls back to a normal
 * [Text] composable — JLatexMath setup is too heavy to incur for the
 * ~80 % of questions that have no math.
 *
 * Slow path: hosts a plain `TextView` via [AndroidView] and feeds it a
 * Spannable built by [LatexSpanBuilder]. Line spacing is bumped to 1.3×
 * so taller math glyphs (fractions, radicals) don't collide with the
 * adjacent line.
 */
@Composable
fun LatexText(
    text: String,
    modifier: Modifier = Modifier,
    fontSize: TextUnit = 14.sp,
    color: Color = MaterialTheme.colorScheme.onSurface,
    bold: Boolean = false
) {
    if ('$' !in text && "[IMG:" !in text) {
        Text(
            text = text,
            modifier = modifier,
            fontSize = fontSize,
            color = color,
            fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal
        )
        return
    }

    val context = LocalContext.current
    val density = LocalDensity.current
    val imageStore = remember(context) { QuestionImageStore(context) }
    val fontSizePx = with(density) { fontSize.toPx() }
    val argbColor = color.toArgb()

    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            TextView(ctx).apply {
                setLineSpacing(0f, 1.3f)
            }
        },
        update = { tv ->
            tv.textSize = fontSize.value
            tv.setTextColor(argbColor)
            tv.setTypeface(
                null,
                if (bold) Typeface.BOLD else Typeface.NORMAL
            )
            tv.text = LatexSpanBuilder.build(text, fontSizePx, imageStore)
        }
    )
}
