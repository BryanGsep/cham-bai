package vn.chambai.feature.pdf.model

import vn.chambai.core.data.QuestionAnswer
import vn.chambai.core.data.QuestionStructure

/**
 * One question in the source bank, shaped by its [QuestionStructure].
 *
 * The shuffler reorders elements within a question (options, sub-statements)
 * and remembers the permutation so the answer key still points at the right
 * spot post-shuffle. Question types that aren't shuffleable (numeric, alpha,
 * essay) carry their answer verbatim.
 */
sealed class Question {
    abstract val id: Int
    abstract val content: String
    abstract val difficulty: Int
    abstract val needsReview: Boolean

    data class SingleChoice(
        override val id: Int,
        override val content: String,
        val options: List<String>,
        val correctIndex: Int,
        override val difficulty: Int = 3,
        override val needsReview: Boolean = false
    ) : Question() {
        init {
            require(options.size in 2..6) { "SingleChoice needs 2..6 options" }
            require(correctIndex in options.indices) { "correctIndex out of range" }
            require(difficulty in 1..5) { "difficulty must be 1..5" }
        }
    }

    data class MultiSelect(
        override val id: Int,
        override val content: String,
        val options: List<String>,
        val correctIndices: Set<Int>,
        override val difficulty: Int = 3,
        override val needsReview: Boolean = false
    ) : Question() {
        init {
            require(options.size in 2..6) { "MultiSelect needs 2..6 options" }
            require(correctIndices.all { it in options.indices })
        }
    }

    /** THPT Phần II: 1 câu, nhiều ý a/b/c/d, mỗi ý đánh Đúng (true) / Sai (false). */
    data class TrueFalseGroup(
        override val id: Int,
        override val content: String,
        val subStatements: List<String>,
        val truthValues: List<Boolean>,
        override val difficulty: Int = 3,
        override val needsReview: Boolean = false
    ) : Question() {
        init {
            require(subStatements.size in 2..6)
            require(truthValues.size == subStatements.size)
        }
    }

    /** THPT Phần III: number with [digitCount] digits, optional minus sign. */
    data class ShortNumeric(
        override val id: Int,
        override val content: String,
        val digitCount: Int,
        val allowNegative: Boolean,
        val correctValue: String,
        override val difficulty: Int = 3,
        override val needsReview: Boolean = false
    ) : Question()

    data class ShortAlpha(
        override val id: Int,
        override val content: String,
        val charCount: Int,
        val correctValue: String,
        override val difficulty: Int = 3,
        override val needsReview: Boolean = false
    ) : Question()

    data class Essay(
        override val id: Int,
        override val content: String,
        val lineCount: Int = 6,
        override val difficulty: Int = 3,
        override val needsReview: Boolean = false
    ) : Question()

    /** Match left[i] with right[correctPairs[i]]. Hand-graded; no OMR. */
    data class Matching(
        override val id: Int,
        override val content: String,
        val leftItems: List<String>,
        val rightItems: List<String>,
        val correctPairs: Map<Int, Int>,
        override val difficulty: Int = 3,
        override val needsReview: Boolean = false
    ) : Question() {
        init {
            require(leftItems.size in 2..6)
            require(rightItems.size in 2..6)
            require(correctPairs.keys.all { it in leftItems.indices })
            require(correctPairs.values.all { it in rightItems.indices })
        }
    }

    /** Put items into the correct order. [correctSequence] holds canonical-index order. */
    data class Ordering(
        override val id: Int,
        override val content: String,
        val items: List<String>,
        val correctSequence: List<Int>,
        override val difficulty: Int = 3,
        override val needsReview: Boolean = false
    ) : Question() {
        init {
            require(items.size in 2..8)
            require(correctSequence.size == items.size)
            require(correctSequence.toSet() == items.indices.toSet())
        }
    }
}

/**
 * One generated exam variant. [questionOrder] holds source question ids in
 * their new order; [optionOrder] holds the option-permutation for the
 * SingleChoice/MultiSelect/TrueFalseGroup questions (absent for numeric/
 * alpha/essay). [answerKey] is type-aware — values are
 * [QuestionAnswer] subclasses matching each question's structure.
 */
data class ExamVariant(
    val code: String,
    val questionOrder: List<Int>,
    val optionOrder: Map<Int, IntArray>,
    val answerKey: Map<Int, QuestionAnswer>,
    val needsReviewPositions: Set<Int> = emptySet()
)

data class ShuffleConfig(
    val variantCount: Int = 4,
    val shuffleQuestions: Boolean = true,
    val shuffleOptions: Boolean = true,
    val seed: Long = System.currentTimeMillis()
)
