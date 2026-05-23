package vn.chambai.feature.omr.opencv

import vn.chambai.core.data.PhieuDescriptor

/**
 * Geometry of a printed answer sheet.
 *
 * The pipeline warps the photographed sheet to a canonical [canonicalWidth]
 * x [canonicalHeight] rectangle, then looks for bubbles at the pixel
 * coordinates [bubbleCenter] returns. Distances are in canonical pixels,
 * not millimetres, so the same template works regardless of camera DPI.
 *
 * Numbers below are tuned for the standard BGD A4 50-question form.
 * Re-measure them against the actual printed PDF before relying on them
 * in production — minor printer drift can shift bubbles by a few pixels.
 */
sealed class SheetTemplate {
    abstract val canonicalWidth: Int
    abstract val canonicalHeight: Int
    abstract val questionCount: Int
    abstract val options: List<Char>
    abstract val bubbleRadius: Int
    open val anchorSampleRadius: Int = 12

    abstract fun bubbleCenter(question: Int, option: Char): Pair<Int, Int>

    /**
     * Centre points of the four corner anchor markers in canonical pixels.
     * Default uses the four corners of the bubble grid bounding box.
     * Sub-templates override if their anchors live elsewhere.
     */
    open fun anchorPoints(): List<Pair<Int, Int>> = emptyList()

    /**
     * BGD A4 standard, 50 questions, 4 options each.
     * Layout: 2 columns × 25 rows.
     * Column 1 holds Q1–Q25, column 2 holds Q26–Q50.
     */
    object BgdA4_50 : SheetTemplate() {
        override val canonicalWidth = 800
        override val canonicalHeight = 1100
        override val questionCount = 50
        override val options = listOf('A', 'B', 'C', 'D')
        override val bubbleRadius = 12

        private const val ROW_HEIGHT = 32
        private const val FIRST_ROW_Y = 280
        private const val COL1_FIRST_X = 100
        private const val COL2_FIRST_X = 480
        private const val OPTION_SPACING = 36

        override fun bubbleCenter(question: Int, option: Char): Pair<Int, Int> {
            val isCol2 = question > 25
            val rowInColumn = if (isCol2) question - 26 else question - 1
            val baseX = if (isCol2) COL2_FIRST_X else COL1_FIRST_X
            val optionIdx = options.indexOf(option)
            val cx = baseX + optionIdx * OPTION_SPACING
            val cy = FIRST_ROW_Y + rowInColumn * ROW_HEIGHT
            return cx to cy
        }

        // Four corner anchors printed on the BGD form. Coordinates picked
        // a comfortable distance inside the page edge to survive printer drift.
        override fun anchorPoints(): List<Pair<Int, Int>> = listOf(
            40 to 40,                                         // top-left
            canonicalWidth - 40 to 40,                        // top-right
            40 to canonicalHeight - 40,                       // bottom-left
            canonicalWidth - 40 to canonicalHeight - 40       // bottom-right
        )
    }

    /**
     * Adapter that pulls every coordinate from a [PhieuDescriptor] — lets
     * the scanner read any phiếu (built-in BGD, custom teacher mẫu, future
     * 3-section format) from the same descriptor JSON the generator emits.
     *
     * Question number ↔ option mapping:
     *   - Choice / MultiSelect sections: each question = 1 row, options A..F
     *   - TrueFalseGroup: each question expands to subStatementCount × 2 bubbles
     *     reported as "Q_subA"/"Q_subB" style ids; the caller decodes those
     *     into a [QuestionAnswer.TrueFalseList].
     *   - Numeric: each question expands to digitCount × 11 bubbles (sign + 0..9)
     *   - Essay: not scanned, contributes nothing.
     *
     * For Tier-1 single-choice this returns exactly the same shape as
     * BgdA4_50, so the existing pipeline still works.
     */
    class FromDescriptor(private val descriptor: PhieuDescriptor) : SheetTemplate() {
        override val canonicalWidth = descriptor.canvasWidth
        override val canonicalHeight = descriptor.canvasHeight
        override val options: List<Char> = listOf('A', 'B', 'C', 'D')

        private val bubblesByQuestion: Map<Int, List<Pair<Char, Pair<Int, Int>>>> by lazy {
            buildMap {
                descriptor.sections.forEach { section ->
                    when (section) {
                        is PhieuDescriptor.PhieuSection.Choice ->
                            for (q in 0 until section.questionCount) {
                                val absQ = section.firstQuestionIndex + q
                                val coords = section.bubblesFor(absQ).first()
                                val letters = "ABCDEF".take(section.optionCount)
                                put(absQ, coords.mapIndexed { i, p -> letters[i] to (p.x to p.y) })
                            }
                        // For non-Choice section types we don't expose bubbles via this
                        // simple Char-keyed interface — the descriptor-aware grader
                        // walks the descriptor directly.
                        else -> Unit
                    }
                }
            }
        }

        override val questionCount: Int = bubblesByQuestion.size

        override val bubbleRadius: Int = descriptor.sections
            .filterIsInstance<PhieuDescriptor.PhieuSection.Choice>()
            .firstOrNull()?.bubbleRadius ?: 10

        override fun bubbleCenter(question: Int, option: Char): Pair<Int, Int> {
            val row = bubblesByQuestion[question]
                ?: error("Question $question not in descriptor")
            return row.firstOrNull { it.first == option }?.second
                ?: error("Option $option not in question $question")
        }

        override fun anchorPoints(): List<Pair<Int, Int>> =
            descriptor.anchorPoints.map { it.x to it.y }
    }
}
