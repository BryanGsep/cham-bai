package vn.chambai.feature.pdf.engine

import android.content.res.Resources
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.text.Spannable
import android.text.SpannableStringBuilder
import android.text.style.ImageSpan
import ru.noties.jlatexmath.JLatexMathDrawable

/**
 * Converts a string with inline placeholders into a styled [Spannable]
 * that the PDF writer and the Compose preview both render the same way.
 *
 * Supported placeholders:
 *  - `$…$`        → LaTeX, rendered by JLatexMath.
 *  - `[IMG:uuid]` → bitmap, loaded from [QuestionImageStore] (skipped
 *                   when the store is null or the image is missing).
 *
 * Sizing: inline images cap at ~8× current text height, preserving
 * aspect ratio. Math glyphs use natural JLatexMath sizing at text size.
 * Both align to the text baseline.
 */
object LatexSpanBuilder {

    private val TOKEN_PATTERN: Regex = Regex(
        """\$([^$]+)\$|\[IMG:([0-9a-fA-F-]{36})]|\[MATHTYPE_LEGACY:([0-9a-fA-F-]{36})]"""
    )

    /** Friendly fallback shown when an image / WMF / EMF can't be rendered. */
    private const val MATHTYPE_LEGACY_TEXT = "[công thức MathType cũ]"
    private const val IMAGE_FAILED_TEXT = "[hình ảnh]"

    fun build(
        input: String,
        textSizePx: Float,
        imageStore: QuestionImageStore? = null
    ): Spannable {
        if ('$' !in input && "[IMG:" !in input && "[MATHTYPE_LEGACY:" !in input) {
            return SpannableStringBuilder(input)
        }

        val sb = SpannableStringBuilder()
        var lastEnd = 0
        for (match in TOKEN_PATTERN.findAll(input)) {
            sb.append(input, lastEnd, match.range.first)
            val latex = match.groupValues[1]
            val imgUuid = match.groupValues[2]
            val mathTypeUuid = match.groupValues[3]
            val drawable: Drawable? = when {
                latex.isNotEmpty() -> renderLatex(latex, textSizePx)
                imgUuid.isNotEmpty() -> renderImage(imgUuid, imageStore, textSizePx)
                // MathType legacy: try image render too — a future native
                // WMF/EMF renderer will plug in there and this path starts
                // returning a real bitmap.
                mathTypeUuid.isNotEmpty() -> renderImage(mathTypeUuid, imageStore, textSizePx)
                else -> null
            }
            if (drawable != null) {
                val anchor = sb.length
                sb.append('￼') // OBJECT REPLACEMENT CHARACTER
                sb.setSpan(
                    ImageSpan(drawable, ImageSpan.ALIGN_BASELINE),
                    anchor, anchor + 1,
                    Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
                )
            } else {
                // Friendly text placeholder when render fails or is deferred
                sb.append(
                    when {
                        latex.isNotEmpty() -> match.value  // literal $…$ is still readable
                        mathTypeUuid.isNotEmpty() -> MATHTYPE_LEGACY_TEXT
                        else -> IMAGE_FAILED_TEXT
                    }
                )
            }
            lastEnd = match.range.last + 1
        }
        sb.append(input, lastEnd, input.length)
        return sb
    }

    private fun renderLatex(latex: String, textSizePx: Float): Drawable? = try {
        JLatexMathDrawable.builder(latex)
            .textSize(textSizePx)
            .padding(2)
            .build()
            .also { it.setBounds(0, 0, it.intrinsicWidth, it.intrinsicHeight) }
    } catch (t: Throwable) {
        null
    }

    private fun renderImage(
        uuid: String,
        store: QuestionImageStore?,
        textSizePx: Float
    ): Drawable? {
        if (store == null) return null
        val bmp = store.loadBitmap(uuid) ?: return null
        val drawable = BitmapDrawable(Resources.getSystem(), bmp)
        val natW = drawable.intrinsicWidth
        val natH = drawable.intrinsicHeight
        if (natW <= 0 || natH <= 0) return null
        // Cap inline images at roughly 8× the surrounding text height so a
        // full-page graph doesn't blow up the layout. Smaller images keep
        // their natural size.
        val maxH = (textSizePx * 8).toInt().coerceAtLeast(48)
        val targetH = natH.coerceAtMost(maxH)
        val targetW = (natW.toFloat() * targetH / natH).toInt().coerceAtLeast(1)
        drawable.setBounds(0, 0, targetW, targetH)
        return drawable
    }
}
