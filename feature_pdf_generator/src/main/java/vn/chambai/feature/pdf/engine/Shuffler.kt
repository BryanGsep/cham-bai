package vn.chambai.feature.pdf.engine

import vn.chambai.core.data.QuestionAnswer
import vn.chambai.feature.pdf.model.ExamVariant
import vn.chambai.feature.pdf.model.Question
import vn.chambai.feature.pdf.model.ShuffleConfig
import kotlin.random.Random

/**
 * Builds N exam variants from a source question bank.
 *
 * Pure function: same [config.seed] -> same variants, byte-for-byte.
 *
 * Type behaviour:
 *   - SingleChoice / MultiSelect: options can be permuted (controlled by
 *     [ShuffleConfig.shuffleOptions]); answer key updated to match new
 *     positions.
 *   - TrueFalseGroup: sub-statements can be permuted; truth values follow.
 *   - ShortNumeric / ShortAlpha / Essay: structure is fixed, answer copied
 *     verbatim. Only the question order can change.
 */
object Shuffler {

    fun generate(
        questions: List<Question>,
        config: ShuffleConfig
    ): List<ExamVariant> {
        require(questions.isNotEmpty()) { "Question bank is empty" }
        require(config.variantCount in 1..999) { "variantCount out of range" }

        val rootRandom = Random(config.seed)

        return (1..config.variantCount).map { variantIndex ->
            val variantSeed = rootRandom.nextLong()
            buildVariant(questions, config, variantIndex, variantSeed)
        }
    }

    private fun buildVariant(
        questions: List<Question>,
        config: ShuffleConfig,
        variantIndex: Int,
        seed: Long
    ): ExamVariant {
        val rng = Random(seed)

        val questionOrder = if (config.shuffleQuestions) {
            questions.map { it.id }.shuffled(rng)
        } else {
            questions.map { it.id }
        }

        val optionPermutations = mutableMapOf<Int, IntArray>()
        val answerKey = mutableMapOf<Int, QuestionAnswer>()
        val needsReviewPositions = mutableSetOf<Int>()

        questionOrder.forEachIndexed { positionIndex, qid ->
            val q = questions.first { it.id == qid }
            val position = positionIndex + 1
            val answer = shuffleAndAnswer(q, config.shuffleOptions, rng, optionPermutations)
            answerKey[position] = answer
            if (q.needsReview) needsReviewPositions += position
        }

        return ExamVariant(
            code = generateCode(seed, variantIndex),
            questionOrder = questionOrder,
            optionOrder = optionPermutations,
            answerKey = answerKey,
            needsReviewPositions = needsReviewPositions
        )
    }

    /**
     * Permute [q]'s internal structure (when applicable) and produce the
     * post-shuffle [QuestionAnswer]. Stores the permutation in [perms].
     */
    private fun shuffleAndAnswer(
        q: Question,
        shuffleOptions: Boolean,
        rng: Random,
        perms: MutableMap<Int, IntArray>
    ): QuestionAnswer = when (q) {
        is Question.SingleChoice -> {
            val perm = optionsPerm(q.options.size, shuffleOptions, rng)
            perms[q.id] = perm
            QuestionAnswer.SingleIndex(perm.indexOf(q.correctIndex))
        }
        is Question.MultiSelect -> {
            val perm = optionsPerm(q.options.size, shuffleOptions, rng)
            perms[q.id] = perm
            val newIndices = q.correctIndices.map { perm.indexOf(it) }.toSet()
            QuestionAnswer.MultiIndex(newIndices)
        }
        is Question.TrueFalseGroup -> {
            val perm = optionsPerm(q.subStatements.size, shuffleOptions, rng)
            perms[q.id] = perm
            // truthValues[newPos] = original truthValues[perm[newPos]]
            val shuffled = perm.map { q.truthValues[it] }
            QuestionAnswer.TrueFalseList(shuffled)
        }
        is Question.ShortNumeric -> QuestionAnswer.NumericValue(q.correctValue)
        is Question.ShortAlpha -> QuestionAnswer.AlphaValue(q.correctValue)
        is Question.Essay -> QuestionAnswer.NoAnswer
        is Question.Matching -> {
            // Permute the right column only — left stays in natural order so
            // students can read "1, 2, 3..." top-to-bottom. Update pairs to
            // point into the new right-column positions.
            val perm = optionsPerm(q.rightItems.size, shuffleOptions, rng)
            perms[q.id] = perm
            val newPairs = q.correctPairs.mapValues { (_, rightIdx) -> perm.indexOf(rightIdx) }
            QuestionAnswer.PairsAnswer(newPairs)
        }
        is Question.Ordering -> {
            // Permute display order; the answer references the original-item
            // ids in correct order, then we translate to the new positions.
            val perm = optionsPerm(q.items.size, shuffleOptions, rng)
            perms[q.id] = perm
            // After shuffling, displayed item at pos i is originally q.items[perm[i]].
            // The correct sequence (original ids) maps to new display positions via perm.indexOf().
            val newOrder = q.correctSequence.map { perm.indexOf(it) }
            QuestionAnswer.SequenceAnswer(newOrder)
        }
    }

    private fun optionsPerm(size: Int, shuffle: Boolean, rng: Random): IntArray =
        if (shuffle) (0 until size).shuffled(rng).toIntArray()
        else IntArray(size) { it }

    private fun generateCode(seed: Long, index: Int): String {
        // Deterministic 4-digit code in [1000, 9999]
        val raw = (seed.toULong() xor index.toULong() * 31u).toLong()
        val code = ((raw and 0x7fffffffL) % 9000L + 1000L).toInt()
        return code.toString()
    }
}
