package vn.chambai.core.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Machine-readable layout of a printed answer sheet.
 *
 * Generated alongside each phiếu PDF and stored as JSON on the linked
 * AnswerKey row. The OMR scanner reads this descriptor (resolved by mã đề
 * → AnswerKey lookup) to know where each bubble lives on the page, so any
 * custom layout becomes scannable without code changes.
 *
 * Coordinate system: same canonical space as the PDF generator (1 unit =
 * 1 pt at 72 DPI). The scanner warps photographed sheets into this canvas
 * via [anchorPoints] then samples bubble centres.
 */
@Serializable
data class PhieuDescriptor(
    val schemaVersion: Int = 1,
    /** Display name shown in the UI; not used by the scanner. */
    val title: String,
    /** Canonical canvas size; the scanner warps the photo to these dims. */
    val canvasWidth: Int,
    val canvasHeight: Int,
    /** Top-left, top-right, bottom-left, bottom-right corner markers (in canonical pt). */
    val anchorPoints: List<Point>,
    /** Bubble grid for reading mã đề (4 columns × 10 rows of 0–9). */
    val examCodeGrid: BubbleGrid?,
    /** Bubble grid for reading SBD. Optional — may be omitted for non-BGD sheets. */
    val sbdGrid: BubbleGrid?,
    /** Sections in print order; each holds the questions of one type. */
    val sections: List<PhieuSection>
) {
    @Serializable
    data class Point(val x: Int, val y: Int)

    /**
     * A vertical bubble grid where each column is a digit position and each
     * row is one of [labels]. Used for mã đề and SBD.
     */
    @Serializable
    data class BubbleGrid(
        /** Top-left of the grid. */
        val x: Int,
        val y: Int,
        /** Pixel pitch between bubble centres. */
        val colSpacing: Int,
        val rowSpacing: Int,
        val columnCount: Int,
        /** What each row represents (typically "0".."9" or "A".."Z"). */
        val labels: List<String>,
        val bubbleRadius: Int
    ) {
        /** Centre of the bubble at column [col] (0-based), row [row] (0-based). */
        fun centreOf(col: Int, row: Int): Point =
            Point(x + col * colSpacing, y + row * rowSpacing)
    }

    /**
     * A region of the phiếu rendering [questionCount] questions of one
     * [questionType]. Every supported type is here — the renderer picks
     * the right one off [PhieuSection.questionType].
     */
    @Serializable
    sealed class PhieuSection {
        abstract val title: String
        abstract val firstQuestionIndex: Int   // 1-based: question number this section starts at
        abstract val questionCount: Int

        /** Position of question [index] (1-based, absolute on the sheet). */
        abstract fun bubblesFor(index: Int): List<List<Point>>

        /**
         * For type "single" or "multi": each question has 1 row of N option bubbles.
         */
        @Serializable
        @SerialName("choice")
        data class Choice(
            override val title: String,
            override val firstQuestionIndex: Int,
            override val questionCount: Int,
            val optionCount: Int,                 // 2–6
            val columns: Int = 2,                 // visual columns on the sheet
            val originX: Int,
            val originY: Int,
            val colWidth: Int,
            val rowHeight: Int,
            val optionSpacing: Int,
            val bubbleRadius: Int,
            val multiSelect: Boolean = false      // true = multi-select section
        ) : PhieuSection() {
            override fun bubblesFor(index: Int): List<List<Point>> {
                val localIdx = index - firstQuestionIndex
                val col = localIdx / questionsPerColumn()
                val rowInCol = localIdx % questionsPerColumn()
                val y = originY + rowInCol * rowHeight
                val baseX = originX + col * colWidth
                return listOf(
                    (0 until optionCount).map { optIdx ->
                        Point(baseX + optIdx * optionSpacing, y)
                    }
                )
            }

            private fun questionsPerColumn(): Int =
                (questionCount + columns - 1) / columns
        }

        /**
         * THPT Phần II: each question has K sub-statements (a/b/c/d…), each
         * sub-statement has 2 bubbles (Đúng / Sai).
         */
        @Serializable
        @SerialName("tf_group")
        data class TrueFalseGroup(
            override val title: String,
            override val firstQuestionIndex: Int,
            override val questionCount: Int,
            val subStatementCount: Int = 4,
            val columns: Int = 2,
            val originX: Int,
            val originY: Int,
            val colWidth: Int,
            val questionBlockHeight: Int,    // height taken by one full question (all sub-statements)
            val subRowHeight: Int,
            val truthSpacing: Int,            // distance between Đ and S bubbles
            val bubbleRadius: Int
        ) : PhieuSection() {
            override fun bubblesFor(index: Int): List<List<Point>> {
                val localIdx = index - firstQuestionIndex
                val col = localIdx / questionsPerColumn()
                val rowInCol = localIdx % questionsPerColumn()
                val baseX = originX + col * colWidth
                val baseY = originY + rowInCol * questionBlockHeight
                return (0 until subStatementCount).map { sub ->
                    val y = baseY + sub * subRowHeight
                    listOf(  // [Đ, S]
                        Point(baseX, y),
                        Point(baseX + truthSpacing, y)
                    )
                }
            }

            private fun questionsPerColumn(): Int =
                (questionCount + columns - 1) / columns
        }

        /**
         * THPT Phần III: each question has [digitCount] digit columns, each
         * with 10 bubbles 0–9. Plus optional sign row at the top.
         */
        @Serializable
        @SerialName("numeric")
        data class Numeric(
            override val title: String,
            override val firstQuestionIndex: Int,
            override val questionCount: Int,
            val digitCount: Int = 4,
            val allowNegative: Boolean = true,
            val columns: Int = 2,
            val originX: Int,
            val originY: Int,
            val colWidth: Int,
            val questionBlockHeight: Int,
            val digitSpacing: Int,
            val rowSpacing: Int,         // distance between digit-row bubbles (0,1,2,…)
            val bubbleRadius: Int
        ) : PhieuSection() {
            override fun bubblesFor(index: Int): List<List<Point>> {
                val localIdx = index - firstQuestionIndex
                val col = localIdx / questionsPerColumn()
                val rowInCol = localIdx % questionsPerColumn()
                val baseX = originX + col * colWidth
                val baseY = originY + rowInCol * questionBlockHeight
                return (0 until digitCount).map { digitIdx ->
                    val x = baseX + digitIdx * digitSpacing
                    (0..9).map { digit ->
                        val signOffset = if (allowNegative) rowSpacing else 0
                        Point(x, baseY + signOffset + digit * rowSpacing)
                    }
                }
            }

            private fun questionsPerColumn(): Int =
                (questionCount + columns - 1) / columns
        }

        /** Free-form essay area, never scanned. */
        @Serializable
        @SerialName("essay")
        data class Essay(
            override val title: String,
            override val firstQuestionIndex: Int,
            override val questionCount: Int,
            val originY: Int,
            val height: Int,
            val lineCount: Int
        ) : PhieuSection() {
            override fun bubblesFor(index: Int): List<List<Point>> = emptyList()
        }
    }

    fun toJson(): String = JSON.encodeToString(serializer(), this)

    companion object {
        val JSON = Json {
            classDiscriminator = "kind"
            ignoreUnknownKeys = true
        }

        fun fromJson(text: String): PhieuDescriptor =
            JSON.decodeFromString(serializer(), text)
    }
}
