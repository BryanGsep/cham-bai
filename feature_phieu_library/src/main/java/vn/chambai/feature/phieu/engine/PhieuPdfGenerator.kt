package vn.chambai.feature.phieu.engine

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import vn.chambai.core.data.PhieuDescriptor
import vn.chambai.feature.phieu.model.PhieuTemplate
import vn.chambai.feature.phieu.model.PhieuTemplateStructure
import java.io.File
import java.io.FileOutputStream

/**
 * Renders a BGD-style answer-sheet PDF for a [PhieuTemplate] at runtime.
 *
 * Why generate instead of bundling: shipping the official BGD PDFs would
 * mean re-hosting a third-party document inside the APK. Producing the
 * sheet ourselves keeps the app fully offline AND lets us match the
 * Công văn 1257/1239 layout (mã đề 4 số, SBD 8 số, A/B/C/D bubbles,
 * corner alignment markers) without copyright concerns.
 *
 * The generated layout is OMR-scannable: bubble positions are at
 * deterministic offsets and corner markers (3 black squares) give the
 * scanner four reference points.
 */
object PhieuPdfGenerator {

    /** Result of generating a phiếu — PDF file + scanner descriptor. */
    data class GenerateResult(val pdf: File, val descriptor: PhieuDescriptor)

    fun generate(context: Context, template: PhieuTemplate): File =
        generateWithDescriptor(context, template).pdf

    /**
     * Render [template] to a PDF AND emit the matching [PhieuDescriptor]
     * — same layout maths, but exported as JSON for the OMR scanner.
     */
    fun generateWithDescriptor(context: Context, template: PhieuTemplate): GenerateResult {
        val outFile = File(context.cacheDir, "${template.id}.pdf")
        val doc = PdfDocument()
        val descriptor: PhieuDescriptor
        try {
            val (pageW, pageH) = when (template.format) {
                "A5" -> 420 to 595
                else -> 595 to 842   // A4 portrait
            }
            val page = doc.startPage(
                PdfDocument.PageInfo.Builder(pageW, pageH, 1).create()
            )
            val ctx = LayoutContext(
                canvas = page.canvas,
                pageW = pageW,
                pageH = pageH,
                template = template
            )
            descriptor = draw(ctx)
            doc.finishPage(page)

            FileOutputStream(outFile).use { doc.writeTo(it) }
        } finally {
            doc.close()
        }
        return GenerateResult(outFile, descriptor)
    }

    private class LayoutContext(
        val canvas: Canvas,
        val pageW: Int,
        val pageH: Int,
        val template: PhieuTemplate
    ) {
        val marginH = if (pageW < 500) 18 else 28
        val marginV = if (pageH < 700) 18 else 28
    }

    private fun draw(ctx: LayoutContext): PhieuDescriptor {
        drawCornerMarkers(ctx)
        var y = ctx.marginV + 4
        y = drawHeader(ctx, y)
        y = drawIdentityFields(ctx, y)
        val (codeGrid, sbdGrid) = drawCodeAndSbdGridsTracked(ctx, y)
        y = codeGrid.bottomY

        val sections = when (val s = ctx.template.structure) {
            is PhieuTemplateStructure.ThpThreeSection -> drawThreeSection(ctx, y, s)
            is PhieuTemplateStructure.TrueAndEssay -> drawTncl(ctx, y, s)
            is PhieuTemplateStructure.SimpleChoice -> {
                val cols = when {
                    s.questionCount >= 120 -> 4
                    s.questionCount >= 80 -> 3
                    else -> 2
                }
                listOf(drawChoiceSection(ctx, y, cols, s.questionCount, s.optionCount, "PHẦN TRẢ LỜI"))
            }
        }
        drawFooter(ctx)

        return PhieuDescriptor(
            title = ctx.template.title,
            canvasWidth = ctx.pageW,
            canvasHeight = ctx.pageH,
            anchorPoints = anchorPointList(ctx),
            examCodeGrid = codeGrid.descriptor,
            sbdGrid = sbdGrid?.descriptor,
            sections = sections
        )
    }

    private fun anchorPointList(ctx: LayoutContext): List<PhieuDescriptor.Point> {
        val pad = 8
        val size = 14
        val mid = pad + size / 2
        return listOf(
            PhieuDescriptor.Point(mid, mid),
            PhieuDescriptor.Point(ctx.pageW - mid, mid),
            PhieuDescriptor.Point(mid, ctx.pageH - mid),
            PhieuDescriptor.Point(ctx.pageW - mid, ctx.pageH - mid)
        )
    }

    private data class GridTrack(val descriptor: PhieuDescriptor.BubbleGrid, val bottomY: Int)

    /** Three black squares at corners — give OMR scanners a fixed reference frame. */
    private fun drawCornerMarkers(ctx: LayoutContext) {
        val size = 14f
        val pad = 8f
        val paint = fillPaint()
        // Top-left, top-right, bottom-left (BGD convention: 3 markers, not 4).
        ctx.canvas.drawRect(pad, pad, pad + size, pad + size, paint)
        ctx.canvas.drawRect(ctx.pageW - pad - size, pad, ctx.pageW - pad, pad + size, paint)
        ctx.canvas.drawRect(pad, ctx.pageH - pad - size, pad + size, ctx.pageH - pad, paint)
    }

    private fun drawHeader(ctx: LayoutContext, startY: Int): Int {
        val titlePaint = textPaint(if (ctx.pageW < 500) 13f else 16f, bold = true)
        val subPaint = textPaint(if (ctx.pageW < 500) 9f else 10f, bold = false)

        var y = startY + 14
        val title = "PHIẾU TRẢ LỜI TRẮC NGHIỆM"
        val tw = titlePaint.measureText(title)
        ctx.canvas.drawText(title, (ctx.pageW - tw) / 2f, y.toFloat(), titlePaint)
        y += 14

        val sub = ctx.template.sourceCircular
        val sw = subPaint.measureText(sub)
        ctx.canvas.drawText(sub, (ctx.pageW - sw) / 2f, y.toFloat(), subPaint)
        y += 10
        return y
    }

    private fun drawIdentityFields(ctx: LayoutContext, startY: Int): Int {
        val labelPaint = textPaint(9f, bold = false)
        val linePaint = strokePaint(0.6f)
        var y = startY + 12
        val rowH = 16

        val fields = listOf(
            "Họ và tên" to 0.55f,
            "Lớp" to 0.45f
        )
        var x = ctx.marginH.toFloat()
        for ((label, frac) in fields) {
            val labelText = "$label:"
            ctx.canvas.drawText(labelText, x, y.toFloat(), labelPaint)
            val labelW = labelPaint.measureText(labelText) + 4f
            val cellEnd = x + (ctx.pageW - 2 * ctx.marginH) * frac - 8f
            ctx.canvas.drawLine(x + labelW, y + 1f, cellEnd, y + 1f, linePaint)
            x = cellEnd + 8f
        }
        y += rowH

        val row2 = listOf(
            "Trường" to 0.55f,
            "Môn / Ngày" to 0.45f
        )
        x = ctx.marginH.toFloat()
        for ((label, frac) in row2) {
            val labelText = "$label:"
            ctx.canvas.drawText(labelText, x, y.toFloat(), labelPaint)
            val labelW = labelPaint.measureText(labelText) + 4f
            val cellEnd = x + (ctx.pageW - 2 * ctx.marginH) * frac - 8f
            ctx.canvas.drawLine(x + labelW, y + 1f, cellEnd, y + 1f, linePaint)
            x = cellEnd + 8f
        }
        y += 4
        return y
    }

    /**
     * Wraps the existing `drawCodeAndSbdGrids` to return descriptors for
     * the mã đề and SBD bubble grids (so the OMR scanner can find them).
     */
    private fun drawCodeAndSbdGridsTracked(ctx: LayoutContext, startY: Int): Pair<GridTrack, GridTrack?> {
        val bubbleR = if (ctx.pageW < 500) 4.5f else 5.5f
        val colW = bubbleR * 2 + 4f
        val rowH = bubbleR * 2 + 2f
        val codeCols = 4
        val sbdCols = 8
        val codeBlockW = codeCols * colW
        val sbdBlockW = sbdCols * colW
        val gap = (ctx.pageW - 2 * ctx.marginH - codeBlockW - sbdBlockW) / 3f

        val codeX = ctx.marginH + gap
        val sbdX = codeX + codeBlockW + gap

        // After drawing label + boxes, bubbles start at this y
        val bubbleStartY = startY + 10 + 6 + 14 + 2

        val bottomY = drawCodeAndSbdGrids(ctx, startY)

        val codeDescriptor = PhieuDescriptor.BubbleGrid(
            x = (codeX + (colW - 2f) / 2f).toInt(),
            y = (bubbleStartY + bubbleR).toInt(),
            colSpacing = colW.toInt(),
            rowSpacing = rowH.toInt(),
            columnCount = codeCols,
            labels = (0..9).map { it.toString() },
            bubbleRadius = bubbleR.toInt()
        )
        val sbdDescriptor = PhieuDescriptor.BubbleGrid(
            x = (sbdX + (colW - 2f) / 2f).toInt(),
            y = (bubbleStartY + bubbleR).toInt(),
            colSpacing = colW.toInt(),
            rowSpacing = rowH.toInt(),
            columnCount = sbdCols,
            labels = (0..9).map { it.toString() },
            bubbleRadius = bubbleR.toInt()
        )
        return GridTrack(codeDescriptor, bottomY) to GridTrack(sbdDescriptor, bottomY)
    }

    /** Mã đề (4 digits) + SBD (8 digits): each column is a vertical strip of 0–9 bubbles. */
    private fun drawCodeAndSbdGrids(ctx: LayoutContext, startY: Int): Int {
        val labelPaint = textPaint(9f, bold = true)
        val digitPaint = textPaint(if (ctx.pageW < 500) 6f else 7f, bold = false)

        val bubbleR = if (ctx.pageW < 500) 4.5f else 5.5f
        val colW = bubbleR * 2 + 4f
        val rowH = bubbleR * 2 + 2f

        var y = startY + 10
        val codeCols = 4
        val sbdCols = 8

        val codeBlockW = codeCols * colW
        val sbdBlockW = sbdCols * colW
        val gap = (ctx.pageW - 2 * ctx.marginH - codeBlockW - sbdBlockW) / 3f

        val codeX = ctx.marginH + gap
        val sbdX = codeX + codeBlockW + gap

        ctx.canvas.drawText("Mã đề:", codeX, y.toFloat(), labelPaint)
        ctx.canvas.drawText("Số báo danh:", sbdX, y.toFloat(), labelPaint)
        y += 6

        // Boxes where the digits are written in (above the bubbles)
        val boxH = 14f
        val borderPaint = strokePaint(0.6f)
        for (c in 0 until codeCols) {
            val bx = codeX + c * colW
            ctx.canvas.drawRect(bx, y.toFloat(), bx + colW - 2f, y + boxH, borderPaint)
        }
        for (c in 0 until sbdCols) {
            val bx = sbdX + c * colW
            ctx.canvas.drawRect(bx, y.toFloat(), bx + colW - 2f, y + boxH, borderPaint)
        }
        y += boxH.toInt() + 2

        // Bubble grid 0–9 below each column
        for (digit in 0..9) {
            val cy = y + bubbleR + digit * rowH
            for (c in 0 until codeCols) {
                val cx = codeX + c * colW + (colW - 2f) / 2f
                drawBubble(ctx.canvas, cx, cy, bubbleR, "$digit", digitPaint)
            }
            for (c in 0 until sbdCols) {
                val cx = sbdX + c * colW + (colW - 2f) / 2f
                drawBubble(ctx.canvas, cx, cy, bubbleR, "$digit", digitPaint)
            }
        }
        y += (rowH * 10).toInt() + 4
        return y
    }

    /**
     * Render a single A/B/C/D section + return the matching Choice descriptor.
     * Wrapper around the legacy [drawAnswerGrid].
     */
    private fun drawChoiceSection(
        ctx: LayoutContext,
        startY: Int,
        cols: Int,
        questionCount: Int,
        optionCount: Int,
        title: String,
        firstQuestion: Int = 1
    ): PhieuDescriptor.PhieuSection.Choice {
        val titleHeight = 12 + 8  // matches drawAnswerGrid offsets
        val originY = startY + titleHeight + (if (ctx.pageW < 500) 4 else 5)
        val perCol = (questionCount + cols - 1) / cols
        val colW = (ctx.pageW - 2 * ctx.marginH) / cols
        val numColW = 18
        val bubbleR = if (ctx.pageW < 500) 4.2f else 5.0f
        val optionSpacing = ((colW - numColW - 12f) / optionCount).toInt()
        val rowH = (bubbleR * 2 + 3f).toInt()
        // Reuse legacy renderer; ignore its returned y here, descriptor is geometry-based.
        drawAnswerGrid(ctx, startY, cols, questionCount)
        return PhieuDescriptor.PhieuSection.Choice(
            title = title,
            firstQuestionIndex = firstQuestion,
            questionCount = questionCount,
            optionCount = optionCount,
            columns = cols,
            originX = ctx.marginH + numColW + optionSpacing / 2,
            originY = originY + bubbleR.toInt(),
            colWidth = colW,
            rowHeight = rowH,
            optionSpacing = optionSpacing,
            bubbleRadius = bubbleR.toInt()
        )
    }

    /**
     * Question grid: [columns] equal-width columns, [questions] total bubbles.
     * Each row: number "n." + 4 lettered bubbles A B C D.
     */
    private fun drawAnswerGrid(
        ctx: LayoutContext,
        startY: Int,
        columns: Int,
        questions: Int
    ): Int {
        val headPaint = textPaint(9f, bold = true)
        val numPaint = textPaint(if (ctx.pageW < 500) 7f else 8f, bold = false)
        val letterPaint = textPaint(if (ctx.pageW < 500) 6f else 7f, bold = false)

        var y = startY + 12
        val title = "PHẦN TRẢ LỜI TRẮC NGHIỆM (tô đậm phương án chọn)"
        ctx.canvas.drawText(title, ctx.marginH.toFloat(), y.toFloat(), headPaint)
        y += 8

        val bubbleR = if (ctx.pageW < 500) 4.2f else 5.0f
        val perCol = (questions + columns - 1) / columns
        val colW = (ctx.pageW - 2 * ctx.marginH) / columns.toFloat()
        val numColW = 18f
        val bubbleSpacing = (colW - numColW - 12f) / 4f
        val rowH = bubbleR * 2 + 3f

        for (q in 1..questions) {
            val col = (q - 1) / perCol
            val rowInCol = (q - 1) % perCol
            val x0 = ctx.marginH + col * colW
            val cy = y + bubbleR + rowInCol * rowH

            // Question number
            ctx.canvas.drawText("$q.", x0 + 2f, cy + bubbleR * 0.6f, numPaint)

            // 4 bubbles A B C D
            "ABCD".forEachIndexed { idx, ch ->
                val cx = x0 + numColW + idx * bubbleSpacing + bubbleSpacing / 2f
                drawBubble(ctx.canvas, cx, cy, bubbleR, ch.toString(), letterPaint)
            }
        }

        y += (perCol * rowH).toInt() + 6
        return y
    }

    /**
     * THPT 2026 3-phần layout (Math template): Phần I single-choice,
     * Phần II Đúng/Sai groups, Phần III short-numeric grid.
     *
     * Sections stack vertically. Each gets its title + a compact grid.
     */
    private fun drawThreeSection(
        ctx: LayoutContext,
        startY: Int,
        s: PhieuTemplateStructure.ThpThreeSection
    ): List<PhieuDescriptor.PhieuSection> {
        var y = startY
        val sections = mutableListOf<PhieuDescriptor.PhieuSection>()

        // Phần I — trắc nghiệm
        sections += drawChoiceSection(
            ctx, y, cols = 2,
            questionCount = s.mcCount,
            optionCount = s.mcOptionCount,
            title = "PHẦN I — TRẮC NGHIỆM NHIỀU LỰA CHỌN",
            firstQuestion = 1
        )
        y += approxChoiceHeight(ctx, s.mcCount, 2)

        // Phần II — đúng sai
        sections += drawTrueFalseSection(
            ctx, y,
            firstQ = s.mcCount + 1,
            count = s.tfCount,
            subCount = s.tfSubCount
        )
        y += approxTrueFalseHeight(ctx, s.tfCount)

        // Phần III — trả lời ngắn
        sections += drawNumericSection(
            ctx, y,
            firstQ = s.mcCount + s.tfCount + 1,
            count = s.numericCount,
            digitCount = s.numericDigitCount
        )
        return sections
    }

    /** TNCL hybrid: choice section on top, essay area on bottom. */
    private fun drawTncl(
        ctx: LayoutContext,
        startY: Int,
        s: PhieuTemplateStructure.TrueAndEssay
    ): List<PhieuDescriptor.PhieuSection> {
        val choice = drawChoiceSection(
            ctx, startY, cols = 2,
            questionCount = s.mcCount,
            optionCount = s.mcOptionCount,
            title = "PHẦN I — TRẮC NGHIỆM"
        )
        val choiceHeight = approxChoiceHeight(ctx, s.mcCount, 2)
        drawEssaySection(ctx, startY + choiceHeight)
        val essay = PhieuDescriptor.PhieuSection.Essay(
            title = "PHẦN II — TỰ LUẬN",
            firstQuestionIndex = s.mcCount + 1,
            questionCount = s.essayCount,
            originY = startY + choiceHeight,
            height = ctx.pageH - (startY + choiceHeight) - ctx.marginV - 12,
            lineCount = 6 * s.essayCount
        )
        return listOf(choice, essay)
    }

    /** Section drawer for THPT Phần II — Đúng/Sai. */
    private fun drawTrueFalseSection(
        ctx: LayoutContext,
        startY: Int,
        firstQ: Int,
        count: Int,
        subCount: Int
    ): PhieuDescriptor.PhieuSection.TrueFalseGroup {
        val headPaint = textPaint(9f, bold = true)
        val labelPaint = textPaint(if (ctx.pageW < 500) 7f else 8f, bold = false)

        var y = startY + 12
        canvasDrawTextSafe(
            ctx, "PHẦN II — ĐÚNG / SAI (tô Đ hoặc S cho mỗi ý)",
            ctx.marginH.toFloat(), y.toFloat(), headPaint
        )
        y += 8

        val bubbleR = if (ctx.pageW < 500) 4.2f else 5.0f
        val cols = 2
        val perCol = (count + cols - 1) / cols
        val colW = (ctx.pageW - 2 * ctx.marginH) / cols
        val subRowH = (bubbleR * 2 + 4f).toInt()
        val blockH = subRowH * subCount + 8

        for (q in 0 until count) {
            val col = q / perCol
            val rowInCol = q % perCol
            val x0 = ctx.marginH + col * colW
            val by = y + rowInCol * blockH
            canvasDrawTextSafe(ctx, "Câu ${firstQ + q}:",
                (x0 + 2).toFloat(), (by + 8).toFloat(), labelPaint)
            for (sub in 0 until subCount) {
                val letter = "abcdef"[sub]
                val subY = by + 10 + sub * subRowH
                canvasDrawTextSafe(ctx, "$letter)", (x0 + 36).toFloat(),
                    (subY + bubbleR).toFloat(), labelPaint)
                drawBubbleSimple(ctx.canvas, x0 + 56f, subY + bubbleR, bubbleR, "Đ", labelPaint)
                drawBubbleSimple(ctx.canvas, x0 + 76f, subY + bubbleR, bubbleR, "S", labelPaint)
            }
        }

        return PhieuDescriptor.PhieuSection.TrueFalseGroup(
            title = "PHẦN II — ĐÚNG / SAI",
            firstQuestionIndex = firstQ,
            questionCount = count,
            subStatementCount = subCount,
            columns = cols,
            originX = ctx.marginH + 56,
            originY = y + 10 + bubbleR.toInt(),
            colWidth = colW,
            questionBlockHeight = blockH,
            subRowHeight = subRowH,
            truthSpacing = 20,
            bubbleRadius = bubbleR.toInt()
        )
    }

    /** Section drawer for THPT Phần III — trả lời ngắn (số). */
    private fun drawNumericSection(
        ctx: LayoutContext,
        startY: Int,
        firstQ: Int,
        count: Int,
        digitCount: Int
    ): PhieuDescriptor.PhieuSection.Numeric {
        val headPaint = textPaint(9f, bold = true)
        val labelPaint = textPaint(if (ctx.pageW < 500) 5f else 6f, bold = false)

        var y = startY + 12
        canvasDrawTextSafe(
            ctx, "PHẦN III — TRẢ LỜI NGẮN (tô từng chữ số)",
            ctx.marginH.toFloat(), y.toFloat(), headPaint
        )
        y += 8

        val bubbleR = if (ctx.pageW < 500) 3.5f else 4.0f
        val rowSpacing = (bubbleR * 2 + 1f).toInt()
        val digitSpacing = (bubbleR * 2 + 4f).toInt()
        val blockH = rowSpacing * 11 + 12  // sign row + digits 0–9 + label
        val cols = 2
        val perCol = (count + cols - 1) / cols
        val colW = (ctx.pageW - 2 * ctx.marginH) / cols
        val labelPaint2 = textPaint(if (ctx.pageW < 500) 6f else 7f, bold = true)

        for (q in 0 until count) {
            val col = q / perCol
            val rowInCol = q % perCol
            val x0 = ctx.marginH + col * colW + 4
            val by = y + rowInCol * blockH
            canvasDrawTextSafe(ctx, "Câu ${firstQ + q}",
                x0.toFloat(), by.toFloat() + 8, labelPaint2)
            for (digitIdx in 0 until digitCount) {
                val cx = x0 + 28f + digitIdx * digitSpacing
                // Sign row
                drawBubbleSimple(ctx.canvas, cx, by + 16f, bubbleR, "−", labelPaint)
                for (d in 0..9) {
                    drawBubbleSimple(ctx.canvas, cx, by + 16f + (d + 1) * rowSpacing,
                        bubbleR, d.toString(), labelPaint)
                }
            }
        }

        return PhieuDescriptor.PhieuSection.Numeric(
            title = "PHẦN III — TRẢ LỜI NGẮN",
            firstQuestionIndex = firstQ,
            questionCount = count,
            digitCount = digitCount,
            allowNegative = true,
            columns = cols,
            originX = ctx.marginH + 4 + 28,
            originY = y + 16,
            colWidth = colW,
            questionBlockHeight = blockH,
            digitSpacing = digitSpacing,
            rowSpacing = rowSpacing,
            bubbleRadius = bubbleR.toInt()
        )
    }

    private fun canvasDrawTextSafe(
        ctx: LayoutContext, text: String, x: Float, y: Float, paint: android.graphics.Paint
    ) {
        ctx.canvas.drawText(text, x, y, paint)
    }

    private fun drawBubbleSimple(
        canvas: android.graphics.Canvas, cx: Float, cy: Float, r: Float,
        label: String, labelPaint: android.graphics.Paint
    ) {
        drawBubble(canvas, cx, cy, r, label, labelPaint)
    }

    private fun approxChoiceHeight(ctx: LayoutContext, questionCount: Int, cols: Int): Int {
        val bubbleR = if (ctx.pageW < 500) 4.2f else 5.0f
        val perCol = (questionCount + cols - 1) / cols
        return 12 + 8 + (perCol * (bubbleR * 2 + 3f).toInt()) + 6
    }

    private fun approxTrueFalseHeight(ctx: LayoutContext, count: Int): Int {
        val bubbleR = if (ctx.pageW < 500) 4.2f else 5.0f
        val subRowH = (bubbleR * 2 + 4f).toInt()
        val blockH = subRowH * 4 + 8
        val perCol = (count + 1) / 2
        return 12 + 8 + perCol * blockH + 4
    }

    /** Lined area at the bottom for written-answer questions (TNCL hybrid sheet). */
    private fun drawEssaySection(ctx: LayoutContext, startY: Int) {
        val headPaint = textPaint(9f, bold = true)
        val labelPaint = textPaint(8f, bold = false)
        val linePaint = strokePaint(0.4f)

        var y = startY + 8
        ctx.canvas.drawText(
            "PHẦN TỰ LUẬN (viết câu trả lời)",
            ctx.marginH.toFloat(), y.toFloat(), headPaint
        )
        y += 6

        val sectionH = ctx.pageH - y - ctx.marginV - 12
        val perQ = sectionH / 3
        for (q in 1..3) {
            val top = y + (q - 1) * perQ
            ctx.canvas.drawText("Câu $q:", ctx.marginH.toFloat(), (top + 8).toFloat(), labelPaint)
            // Horizontal rules every 16pt
            var ly = top + 16
            while (ly < top + perQ - 4) {
                ctx.canvas.drawLine(
                    (ctx.marginH + 32).toFloat(), ly.toFloat(),
                    (ctx.pageW - ctx.marginH).toFloat(), ly.toFloat(),
                    linePaint
                )
                ly += 16
            }
        }
    }

    private fun drawFooter(ctx: LayoutContext) {
        val paint = textPaint(7f, bold = false).apply {
            color = android.graphics.Color.rgb(120, 120, 120)
        }
        val text = "Mẫu in nội bộ ChấmBài · ${ctx.template.title}"
        val tw = paint.measureText(text)
        ctx.canvas.drawText(
            text,
            (ctx.pageW - tw) / 2f,
            (ctx.pageH - ctx.marginV + 8).toFloat(),
            paint
        )
    }

    private fun drawBubble(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        radius: Float,
        label: String,
        labelPaint: Paint
    ) {
        canvas.drawCircle(cx, cy, radius, strokePaint(0.6f))
        // Center the label inside the bubble
        val bounds = Rect()
        labelPaint.getTextBounds(label, 0, label.length, bounds)
        canvas.drawText(
            label,
            cx - bounds.width() / 2f - bounds.left,
            cy + bounds.height() / 2f - bounds.bottom,
            labelPaint
        )
    }

    private fun textPaint(size: Float, bold: Boolean): Paint = Paint().apply {
        textSize = size
        isAntiAlias = true
        typeface = if (bold) Typeface.create(Typeface.DEFAULT, Typeface.BOLD) else Typeface.DEFAULT
    }

    private fun strokePaint(width: Float): Paint = Paint().apply {
        isAntiAlias = true
        style = Paint.Style.STROKE
        strokeWidth = width
        color = android.graphics.Color.BLACK
    }

    private fun fillPaint(): Paint = Paint().apply {
        isAntiAlias = true
        style = Paint.Style.FILL
        color = android.graphics.Color.BLACK
    }
}
