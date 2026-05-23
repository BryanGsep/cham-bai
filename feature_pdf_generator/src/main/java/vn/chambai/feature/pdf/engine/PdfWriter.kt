package vn.chambai.feature.pdf.engine

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import vn.chambai.core.data.QuestionAnswer
import vn.chambai.feature.pdf.model.ExamVariant
import vn.chambai.feature.pdf.model.Question
import java.io.File
import java.io.FileOutputStream

/**
 * Renders an [ExamVariant] to a PDF using Android's built-in PdfDocument.
 *
 * Why not iText: Android's default font (Roboto) ships with full Vietnamese
 * diacritic support since API 21, and PdfDocument rasterises glyphs into the
 * PDF at print resolution. That gives us correct rendering on every viewer
 * without bundling a 500 KB TTF or wrestling with iText's font registry.
 *
 * Trade-off: text isn't selectable in the output PDF (it's drawn as glyphs,
 * not Unicode text). For exam papers that are printed and scanned, this
 * doesn't matter.
 */
class PdfWriter(private val context: Context) {

    private val pageWidth = 595    // A4 @ 72 DPI
    private val pageHeight = 842
    private val marginH = 40
    private val marginV = 40
    private val contentWidth = pageWidth - 2 * marginH
    private val imageStore = QuestionImageStore(context)

    fun write(
        variant: ExamVariant,
        questionBank: List<Question>,
        title: String = "Đề kiểm tra"
    ): File {
        val doc = PdfDocument()
        val titlePaint = vietnamesePaint(18f, bold = true)
        val codePaint = vietnamesePaint(12f, bold = true)
        val bodyPaint = vietnameseTextPaint(11f)
        val optionPaint = vietnameseTextPaint(11f)

        var pageIndex = 1
        var page = newPage(doc, pageIndex)
        var canvas = page.canvas
        var y = marginV + 24

        canvas.drawText(title, marginH.toFloat(), y.toFloat(), titlePaint)
        y += 24
        canvas.drawText("Mã đề: ${variant.code}", marginH.toFloat(), y.toFloat(), codePaint)
        y += 28

        variant.questionOrder.forEachIndexed { positionIdx, qid ->
            val q = questionBank.first { it.id == qid }
            val perm = variant.optionOrder[qid]

            val (newPageNeeded, newY) = ensureSpace(y, neededLines = 6)
            if (newPageNeeded) {
                doc.finishPage(page)
                pageIndex++
                page = newPage(doc, pageIndex)
                canvas = page.canvas
                y = newY
            }

            val questionText = "Câu ${positionIdx + 1}: ${q.content}"
            y = drawWrapped(canvas, questionText, marginH, y, contentWidth, bodyPaint)
            y += 4
            y = drawQuestionBody(canvas, q, perm, y, optionPaint)
            y += 12
        }

        // Answer-key page at the end of the variant. Lets the teacher
        // tear off the last page for grading without re-keying.
        doc.finishPage(page)
        pageIndex++
        val answerPage = newPage(doc, pageIndex)
        drawAnswerKey(answerPage.canvas, variant)
        doc.finishPage(answerPage)

        val examsDir = File(context.filesDir, "exams").apply { mkdirs() }
        val outFile = File(examsDir, "exam_${variant.code}.pdf")
        FileOutputStream(outFile).use { doc.writeTo(it) }
        doc.close()
        return outFile
    }

    /**
     * Renders the body of one question — options, sub-statements, lined area,
     * etc. Returns the y-coordinate after drawing.
     *
     * For SingleChoice/MultiSelect: shows A. B. C. D. with the post-shuffle order.
     * For TrueFalseGroup: lists each sub-statement with a marker "(Đ / S)".
     * For ShortNumeric/ShortAlpha: prints a placeholder "Trả lời: ____".
     * For Essay: draws horizontal rules for written response.
     */
    private fun drawQuestionBody(
        canvas: Canvas,
        q: Question,
        perm: IntArray?,
        startY: Int,
        bodyPaint: TextPaint
    ): Int {
        var y = startY
        when (q) {
            is Question.SingleChoice -> {
                val order = perm ?: IntArray(q.options.size) { it }
                order.forEachIndexed { displayIdx, originalIdx ->
                    val letter = "ABCDEF"[displayIdx]
                    y = drawWrapped(canvas, "$letter. ${q.options[originalIdx]}",
                        marginH + 16, y, contentWidth - 16, bodyPaint)
                    y += 2
                }
            }
            is Question.MultiSelect -> {
                val order = perm ?: IntArray(q.options.size) { it }
                order.forEachIndexed { displayIdx, originalIdx ->
                    val letter = "ABCDEF"[displayIdx]
                    y = drawWrapped(canvas, "$letter. ${q.options[originalIdx]}",
                        marginH + 16, y, contentWidth - 16, bodyPaint)
                    y += 2
                }
                y = drawWrapped(canvas, "(Chọn tất cả phương án đúng)",
                    marginH + 16, y, contentWidth - 16, bodyPaint)
            }
            is Question.TrueFalseGroup -> {
                val order = perm ?: IntArray(q.subStatements.size) { it }
                "abcdef".take(order.size).forEachIndexed { displayIdx, letter ->
                    val originalIdx = order[displayIdx]
                    y = drawWrapped(canvas, "$letter) ${q.subStatements[originalIdx]}    Đ / S",
                        marginH + 16, y, contentWidth - 16, bodyPaint)
                    y += 2
                }
            }
            is Question.ShortNumeric -> {
                val sign = if (q.allowNegative) "(có thể âm)" else ""
                y = drawWrapped(canvas, "Trả lời: ${"_".repeat(q.digitCount)} $sign",
                    marginH + 16, y, contentWidth - 16, bodyPaint)
            }
            is Question.ShortAlpha -> {
                y = drawWrapped(canvas, "Trả lời: ${"_".repeat(q.charCount)}",
                    marginH + 16, y, contentWidth - 16, bodyPaint)
            }
            is Question.Essay -> {
                val linePaint = android.graphics.Paint().apply {
                    isAntiAlias = true
                    style = android.graphics.Paint.Style.STROKE
                    strokeWidth = 0.5f
                    color = android.graphics.Color.GRAY
                }
                repeat(q.lineCount) {
                    canvas.drawLine(
                        (marginH + 16).toFloat(), (y + 14).toFloat(),
                        (marginH + contentWidth).toFloat(), (y + 14).toFloat(),
                        linePaint
                    )
                    y += 18
                }
            }
            is Question.Matching -> {
                // Two columns: left in natural numeric order, right in (possibly
                // permuted) lettered order.
                val order = perm ?: IntArray(q.rightItems.size) { it }
                val rows = maxOf(q.leftItems.size, q.rightItems.size)
                val colWidth = (contentWidth - 32) / 2
                for (i in 0 until rows) {
                    val leftText = if (i < q.leftItems.size) "${i + 1}. ${q.leftItems[i]}" else ""
                    val rightLetter = "abcdef".getOrNull(i)?.toString() ?: ""
                    val rightText = if (i < q.rightItems.size) "$rightLetter) ${q.rightItems[order[i]]}" else ""
                    val yLeft = drawWrapped(canvas, leftText, marginH + 16, y, colWidth, bodyPaint)
                    val yRight = drawWrapped(canvas, rightText, marginH + 16 + colWidth + 16, y, colWidth, bodyPaint)
                    y = maxOf(yLeft, yRight) + 2
                }
                y = drawWrapped(
                    canvas,
                    "Ghép đôi (ví dụ: 1-c, 2-a, ...):",
                    marginH + 16, y, contentWidth - 16, bodyPaint
                )
                y = drawWrapped(canvas, "${"_".repeat(q.leftItems.size * 6)}",
                    marginH + 16, y, contentWidth - 16, bodyPaint)
            }
            is Question.Ordering -> {
                val order = perm ?: IntArray(q.items.size) { it }
                "abcdef".take(order.size).forEachIndexed { displayIdx, letter ->
                    val originalIdx = order[displayIdx]
                    y = drawWrapped(
                        canvas, "$letter) ${q.items[originalIdx]}",
                        marginH + 16, y, contentWidth - 16, bodyPaint
                    )
                    y += 2
                }
                y = drawWrapped(
                    canvas,
                    "Sắp xếp thứ tự đúng (ví dụ: b → a → d → c):",
                    marginH + 16, y, contentWidth - 16, bodyPaint
                )
                y = drawWrapped(canvas, "${"_".repeat(q.items.size * 4)}",
                    marginH + 16, y, contentWidth - 16, bodyPaint)
            }
        }
        return y
    }

    /**
     * Renders a single-page answer key for the variant:
     *   Đáp án — Mã đề 1234
     *   1. A     2. B*    3. C(b:Đ,d:S)    4. -123   ...
     *
     * Each entry's text is generated by [formatAnswer]; the layout is a
     * fixed 5-column grid for compactness.
     */
    private fun drawAnswerKey(canvas: Canvas, variant: ExamVariant) {
        val titlePaint = vietnamesePaint(18f, bold = true)
        val codePaint = vietnamesePaint(12f, bold = true)
        val entryPaint = vietnameseTextPaint(12f)
        val warnPaint = vietnameseTextPaint(10f).apply {
            color = android.graphics.Color.rgb(217, 119, 6)  // amber warning tone
        }

        var y = marginV + 24
        canvas.drawText("ĐÁP ÁN", marginH.toFloat(), y.toFloat(), titlePaint)
        y += 24
        canvas.drawText("Mã đề: ${variant.code}", marginH.toFloat(), y.toFloat(), codePaint)
        y += 28

        val entries = variant.answerKey.toSortedMap()
        val cols = 5
        val rowHeight = 22
        val colWidth = contentWidth / cols
        for ((position, answer) in entries) {
            val col = (position - 1) % cols
            val row = (position - 1) / cols
            val x = marginH + col * colWidth
            val lineY = y + row * rowHeight
            val mark = if (position in variant.needsReviewPositions) "*" else ""
            canvas.drawText("$position. ${formatAnswer(answer)}$mark",
                x.toFloat(), lineY.toFloat(), entryPaint)
        }
        val totalRows = (entries.size + cols - 1) / cols
        y += totalRows * rowHeight + 24

        if (variant.needsReviewPositions.isNotEmpty()) {
            canvas.drawText(
                "* Đáp án chưa hoàn thiện — kiểm tra lại trước khi chấm.",
                marginH.toFloat(), y.toFloat(), warnPaint
            )
        }
    }

    private fun newPage(doc: PdfDocument, index: Int): PdfDocument.Page =
        doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, index).create())

    /** Returns (needsNewPage, newY). */
    private fun ensureSpace(currentY: Int, neededLines: Int): Pair<Boolean, Int> {
        val approximate = currentY + neededLines * 14
        return if (approximate > pageHeight - marginV) true to (marginV + 24)
        else false to currentY
    }

    /**
     * Draw text using StaticLayout so it wraps at word boundaries and
     * respects diacritic glyph widths. `$…$` segments are rendered inline
     * as math via [LatexSpanBuilder]. Returns the new y after drawing.
     *
     * Line spacing is bumped from 1.1× to 1.4× so taller math glyphs
     * (fractions, radicals) don't overlap with the line below.
     */
    private fun drawWrapped(
        canvas: Canvas,
        text: String,
        x: Int,
        startY: Int,
        maxWidth: Int,
        paint: TextPaint
    ): Int {
        val spanned = LatexSpanBuilder.build(text, paint.textSize, imageStore)
        val layout = StaticLayout.Builder
            .obtain(spanned, 0, spanned.length, paint, maxWidth)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(0f, 1.4f)
            .setIncludePad(false)
            .build()

        canvas.save()
        canvas.translate(x.toFloat(), startY.toFloat())
        layout.draw(canvas)
        canvas.restore()
        return startY + layout.height + 2
    }

    private fun vietnamesePaint(size: Float, bold: Boolean = false): Paint = Paint().apply {
        textSize = size
        isAntiAlias = true
        typeface = if (bold) Typeface.create(Typeface.DEFAULT, Typeface.BOLD) else Typeface.DEFAULT
    }

    private fun vietnameseTextPaint(size: Float): TextPaint = TextPaint().apply {
        textSize = size
        isAntiAlias = true
        typeface = Typeface.DEFAULT
    }

    /**
     * Compact textual rendering of any [QuestionAnswer] for the answer-key
     * page. SingleIndex → letter, MultiIndex → "AB", TrueFalseList → "ĐSĐS",
     * NumericValue → string verbatim, AlphaValue → verbatim, NoAnswer → "—".
     */
    private fun formatAnswer(a: QuestionAnswer): String = when (a) {
        is QuestionAnswer.SingleIndex -> "ABCDEF".getOrNull(a.index)?.toString() ?: "?"
        is QuestionAnswer.MultiIndex -> a.indices.sorted()
            .map { "ABCDEF".getOrNull(it) ?: '?' }.joinToString("")
        is QuestionAnswer.TrueFalseList -> a.truthValues
            .joinToString("") { if (it) "Đ" else "S" }
        is QuestionAnswer.NumericValue -> a.value
        is QuestionAnswer.AlphaValue -> a.value
        QuestionAnswer.NoAnswer -> "—"
        is QuestionAnswer.PairsAnswer -> a.pairs.toSortedMap().entries
            .joinToString(",") { (l, r) -> "${l + 1}-${"abcdef".getOrNull(r) ?: '?'}" }
        is QuestionAnswer.SequenceAnswer -> a.order
            .joinToString("→") { "abcdef".getOrNull(it)?.toString() ?: "?" }
    }
}
