package vn.chambai.feature.pdf.engine

import vn.chambai.core.data.QuestionAnswer
import vn.chambai.feature.pdf.model.ExamVariant
import vn.chambai.feature.pdf.model.Question
import vn.chambai.feature.pdf.model.ShuffleConfig
import kotlin.random.Random

/**
 * Generates exam variants whose questions follow a target difficulty
 * distribution — the "ma trận đề" structure standard in Vietnamese
 * education.
 *
 * Example matrix for a 50-question math exam:
 *   - 20% recall (difficulty 1)        → 10 questions
 *   - 40% understanding (difficulty 2-3) → 20 questions
 *   - 30% application (difficulty 4)    → 15 questions
 *   - 10% advanced (difficulty 5)       → 5 questions
 *
 * If the bank doesn't have enough questions in a slot, [build] returns
 * a [BuildResult.Insufficient] with the missing breakdown so the UI can
 * tell the teacher which level needs more questions.
 */
object MatrixShuffler {

    fun build(
        bank: List<Question>,
        matrix: DifficultyMatrix,
        config: ShuffleConfig
    ): BuildResult {
        // Validate target counts against the bank
        val grouped = bank.groupBy { it.difficulty }
        val shortages = mutableMapOf<Int, Int>()
        for ((level, target) in matrix.perLevel) {
            val available = grouped[level]?.size ?: 0
            if (available < target) shortages[level] = target - available
        }
        if (shortages.isNotEmpty()) return BuildResult.Insufficient(shortages)

        val rootRng = Random(config.seed)
        val variants = (1..config.variantCount).map { idx ->
            buildVariant(bank, matrix, grouped, config, idx, rootRng.nextLong())
        }
        return BuildResult.Success(variants)
    }

    private fun buildVariant(
        @Suppress("UNUSED_PARAMETER") bank: List<Question>,
        matrix: DifficultyMatrix,
        grouped: Map<Int, List<Question>>,
        config: ShuffleConfig,
        variantIndex: Int,
        seed: Long
    ): ExamVariant {
        val rng = Random(seed)

        // Pick required questions per difficulty bucket
        val pickedIds = mutableListOf<Int>()
        for ((level, target) in matrix.perLevel) {
            val pool = grouped[level].orEmpty().shuffled(rng).take(target)
            pickedIds += pool.map { it.id }
        }

        // Combine + optionally shuffle the order across buckets
        val orderedIds = if (config.shuffleQuestions) pickedIds.shuffled(rng)
                         else pickedIds.sortedBy { id -> bank.indexOfFirst { it.id == id } }

        // Per-question option permutation, identical logic to Shuffler
        val perm = mutableMapOf<Int, IntArray>()
        val answerKey = mutableMapOf<Int, QuestionAnswer>()
        val needsReview = mutableSetOf<Int>()
        orderedIds.forEachIndexed { positionIdx, qid ->
            val q = bank.first { it.id == qid }
            val pos = positionIdx + 1
            val answer = shuffleQuestion(q, config.shuffleOptions, rng, perm)
            answerKey[pos] = answer
            if (q.needsReview) needsReview += pos
        }

        return ExamVariant(
            code = generateCode(seed, variantIndex),
            questionOrder = orderedIds,
            optionOrder = perm,
            answerKey = answerKey,
            needsReviewPositions = needsReview
        )
    }

    /** Type-aware variant of Shuffler's logic, reused here to avoid drift. */
    private fun shuffleQuestion(
        q: Question,
        shuffleOptions: Boolean,
        rng: Random,
        perms: MutableMap<Int, IntArray>
    ): QuestionAnswer = when (q) {
        is Question.SingleChoice -> {
            val p = optionsPerm(q.options.size, shuffleOptions, rng)
            perms[q.id] = p
            QuestionAnswer.SingleIndex(p.indexOf(q.correctIndex))
        }
        is Question.MultiSelect -> {
            val p = optionsPerm(q.options.size, shuffleOptions, rng)
            perms[q.id] = p
            QuestionAnswer.MultiIndex(q.correctIndices.map { p.indexOf(it) }.toSet())
        }
        is Question.TrueFalseGroup -> {
            val p = optionsPerm(q.subStatements.size, shuffleOptions, rng)
            perms[q.id] = p
            QuestionAnswer.TrueFalseList(p.map { q.truthValues[it] })
        }
        is Question.ShortNumeric -> QuestionAnswer.NumericValue(q.correctValue)
        is Question.ShortAlpha -> QuestionAnswer.AlphaValue(q.correctValue)
        is Question.Essay -> QuestionAnswer.NoAnswer
        is Question.Matching -> {
            val p = optionsPerm(q.rightItems.size, shuffleOptions, rng)
            perms[q.id] = p
            QuestionAnswer.PairsAnswer(q.correctPairs.mapValues { (_, r) -> p.indexOf(r) })
        }
        is Question.Ordering -> {
            val p = optionsPerm(q.items.size, shuffleOptions, rng)
            perms[q.id] = p
            QuestionAnswer.SequenceAnswer(q.correctSequence.map { p.indexOf(it) })
        }
    }

    private fun optionsPerm(size: Int, shuffle: Boolean, rng: Random): IntArray =
        if (shuffle) (0 until size).shuffled(rng).toIntArray()
        else IntArray(size) { it }

    private fun generateCode(seed: Long, index: Int): String {
        val raw = (seed.toULong() xor index.toULong() * 31u).toLong()
        val code = ((raw and 0x7fffffffL) % 9000L + 1000L).toInt()
        return code.toString()
    }
}

/**
 * Number of questions to pick per difficulty level. Empty levels (level
 * not in the map) contribute 0. Total across all levels = exam length.
 */
data class DifficultyMatrix(val perLevel: Map<Int, Int>) {
    val totalQuestions: Int get() = perLevel.values.sum()

    companion object {
        /** Pre-baked balanced matrix for a 50-question test. */
        val BALANCED_50 = DifficultyMatrix(
            mapOf(1 to 10, 2 to 10, 3 to 15, 4 to 10, 5 to 5)
        )

        /** Pre-baked easy matrix for periodic in-class checks (40 questions). */
        val EASY_40 = DifficultyMatrix(
            mapOf(1 to 16, 2 to 14, 3 to 8, 4 to 2)
        )
    }
}

sealed class BuildResult {
    data class Success(val variants: List<ExamVariant>) : BuildResult()

    /**
     * The bank can't satisfy the matrix: [missing] maps difficulty level
     * to the count short. UI uses this to tell the teacher what to add.
     */
    data class Insufficient(val missing: Map<Int, Int>) : BuildResult()
}
