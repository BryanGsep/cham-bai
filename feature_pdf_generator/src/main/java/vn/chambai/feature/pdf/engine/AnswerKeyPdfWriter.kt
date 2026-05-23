package vn.chambai.feature.pdf.engine

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import vn.chambai.core.data.AnswerKeyEntity
import vn.chambai.core.data.QuestionAnswer
import java.io.File
import java.io.FileOutputStream

/**
 * Renders a standalone answer-key PDF for one variant — separate file
 * so the teacher can print/share đáp án without distributing the exam
 * paper itself.
 *
 * The exam PDF (PdfWriter) also includes an appended answer-key page,
 * but that page travels with the exam. Distribute *this* file to the
 * grading team only.
 */
object AnswerKeyPdfWriter {

    fun write(context: Context, key: AnswerKeyEntity): File {
        val pageW = 595
        val pageH = 842
        val marginH = 40
        val marginV = 40

        val doc = PdfDocument()
        val page = doc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, 1).create())
        val canvas = page.canvas

        val titlePaint = paint(20f, bold = true)
        val codePaint = paint(13f, bold = true)
        val entryPaint = paint(13f, bold = false)
        val warnPaint = paint(10f, bold = false).apply {
            color = android.graphics.Color.rgb(217, 119, 6)
        }

        var y = marginV + 26
        canvas.drawText("ĐÁP ÁN", marginH.toFloat(), y.toFloat(), titlePaint)
        y += 28
        canvas.drawText(key.examTitle, marginH.toFloat(), y.toFloat(), codePaint)
        y += 18
        canvas.drawText("Mã đề: ${key.examCode}", marginH.toFloat(), y.toFloat(), codePaint)
        y += 28

        val answers = key.decodeAnswers().toSortedMap()
        val needsReview = key.decodeNeedsReview()
        val cols = 5
        val rowH = 24
        val colWidth = (pageW - 2 * marginH) / cols
        for ((position, answer) in answers) {
            val col = (position - 1) % cols
            val row = (position - 1) / cols
            val x = marginH + col * colWidth
            val lineY = y + row * rowH
            val mark = if (position in needsReview) "*" else ""
            canvas.drawText("$position. ${formatAnswer(answer)}$mark",
                x.toFloat(), lineY.toFloat(), entryPaint)
        }
        val totalRows = (answers.size + cols - 1) / cols
        y += totalRows * rowH + 24

        if (needsReview.isNotEmpty()) {
            canvas.drawText(
                "* Đáp án chưa hoàn thiện — kiểm tra lại trước khi chấm.",
                marginH.toFloat(), y.toFloat(), warnPaint
            )
        }

        doc.finishPage(page)
        val dir = File(context.filesDir, "exams").apply { mkdirs() }
        val out = File(dir, "answer_${key.examCode}.pdf")
        FileOutputStream(out).use { doc.writeTo(it) }
        doc.close()
        return out
    }

    private fun paint(size: Float, bold: Boolean): Paint = Paint().apply {
        textSize = size
        isAntiAlias = true
        typeface = if (bold) Typeface.create(Typeface.DEFAULT, Typeface.BOLD) else Typeface.DEFAULT
    }

    /** Same rendering as PdfWriter.formatAnswer — duplicated to keep modules decoupled. */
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
