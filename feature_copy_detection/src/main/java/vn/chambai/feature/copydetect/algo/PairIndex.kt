package vn.chambai.feature.copydetect.algo

import vn.chambai.core.data.QuestionResultDto
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.min

/**
 * Wesolowsky-style pair-similarity analysis for two students who took
 * the same exam.
 *
 * The signal is *not* "do they share many correct answers?" — the whole
 * class shares correct answers on easy questions and that means nothing.
 * The signal is "do they share **wrong** answers, especially uncommon
 * wrong answers?"
 *
 * For each question we know the class-wide distribution of chosen
 * options (from the [DistractorAnalyzer]). The probability that two
 * independent students happen to pick the same option is the sum of
 * squared probabilities, Σ pᵢ². Average that across the questions both
 * students answered, multiply by the number of compared questions, and
 * you get the expected match count under the null hypothesis of
 * independence. If the actual count is far above that, [pValue] is
 * tiny and the pair is suspicious.
 *
 * The algorithm is local, deterministic, and explainable — the [reasons]
 * field tells the teacher *why* a pair was flagged so they can reach
 * their own conclusion.
 */
object PairIndex {

    fun analyze(
        a: List<QuestionResultDto>,
        b: List<QuestionResultDto>,
        classDistractor: Map<Int, Map<Char, Double>>
    ): PairAnalysis {
        // Align by question number, drop pairs where either student left blank
        val aByQ = a.associateBy { it.q }
        val bByQ = b.associateBy { it.q }
        val sharedQs = aByQ.keys.intersect(bByQ.keys).sorted()

        val pairs = sharedQs.map { q ->
            val qa = aByQ[q]!!; val qb = bByQ[q]!!
            QPair(q, qa, qb)
        }.filter { it.a.student != null && it.b.student != null }

        if (pairs.size < 5) {
            // Not enough data — refuse to make a claim
            return PairAnalysis(
                totalCompared = pairs.size,
                matches = 0,
                matchingWrongs = 0,
                expectedMatches = 0.0,
                pValue = 1.0,
                sequentialBlocks = emptyList(),
                pairs = pairs,
                reasons = listOf("Số câu so sánh được quá ít (< 5)")
            )
        }

        val matches = pairs.count { it.a.student == it.b.student }
        val matchingWrongs = pairs.count {
            it.a.student == it.b.student && !it.a.isCorrect
        }

        // Expected matches under independence:
        // For each question, P(match) = Σ p²
        val perQuestionPMatch = pairs.map { qp ->
            val dist = classDistractor[qp.q]
            if (dist == null || dist.isEmpty()) {
                0.25  // uniform prior — 4 options
            } else {
                dist.values.sumOf { it * it }
            }
        }
        val expected = perQuestionPMatch.sum()
        val avgP = expected / pairs.size

        val pValue = binomialUpperTail(pairs.size, avgP, matches)
        val blocks = findSequentialMatches(pairs, minLength = 4)

        val reasons = mutableListOf<String>()
        if (matchingWrongs >= 5) reasons += "$matchingWrongs câu cùng đáp án sai"
        if (blocks.isNotEmpty()) {
            val biggest = blocks.maxBy { it.last - it.first }
            reasons += "Dải câu ${biggest.first}-${biggest.last} cùng đáp án (${biggest.last - biggest.first + 1} câu liên tiếp)"
        }
        if (pValue < 0.001) reasons += "Xác suất ngẫu nhiên < 0.1% — rất bất thường"
        else if (pValue < 0.01) reasons += "Xác suất ngẫu nhiên < 1%"

        return PairAnalysis(
            totalCompared = pairs.size,
            matches = matches,
            matchingWrongs = matchingWrongs,
            expectedMatches = expected,
            pValue = pValue,
            sequentialBlocks = blocks,
            pairs = pairs,
            reasons = reasons
        )
    }

    /**
     * Find runs of [minLength] or more consecutive questions where both
     * students gave identical answers. A run of "all match correct" is
     * less suspicious than "all match wrong"; both kinds are returned —
     * the UI decides how to weight them.
     */
    internal fun findSequentialMatches(
        pairs: List<QPair>,
        minLength: Int = 4
    ): List<IntRange> {
        val out = mutableListOf<IntRange>()
        var runStart = -1
        for (i in pairs.indices) {
            val sameAnswer = pairs[i].a.student == pairs[i].b.student
            if (sameAnswer) {
                if (runStart == -1) runStart = i
            } else {
                if (runStart != -1 && i - runStart >= minLength) {
                    out += pairs[runStart].q..pairs[i - 1].q
                }
                runStart = -1
            }
        }
        if (runStart != -1 && pairs.size - runStart >= minLength) {
            out += pairs[runStart].q..pairs.last().q
        }
        return out
    }

    /**
     * P(X >= k) where X ~ Binomial(n, p). Uses the regularized incomplete
     * beta function approach via log-space accumulation to avoid overflow
     * for n up to a few hundred.
     */
    internal fun binomialUpperTail(n: Int, p: Double, k: Int): Double {
        if (k <= 0) return 1.0
        if (k > n) return 0.0
        if (p <= 0.0) return if (k == 0) 1.0 else 0.0
        if (p >= 1.0) return 1.0

        var sum = 0.0
        for (i in k..n) {
            sum += exp(logBinomialPmf(n, i, p))
        }
        return min(1.0, sum)
    }

    private fun logBinomialPmf(n: Int, k: Int, p: Double): Double {
        return logChoose(n, k) + k * ln(p) + (n - k) * ln(1.0 - p)
    }

    private fun logChoose(n: Int, k: Int): Double {
        if (k < 0 || k > n) return Double.NEGATIVE_INFINITY
        return logFactorial(n) - logFactorial(k) - logFactorial(n - k)
    }

    private fun logFactorial(n: Int): Double {
        var sum = 0.0
        for (i in 2..n) sum += ln(i.toDouble())
        return sum
    }
}

data class QPair(
    val q: Int,
    val a: QuestionResultDto,
    val b: QuestionResultDto
)

data class PairAnalysis(
    val totalCompared: Int,
    val matches: Int,
    val matchingWrongs: Int,
    val expectedMatches: Double,
    val pValue: Double,
    val sequentialBlocks: List<IntRange>,
    val pairs: List<QPair>,
    val reasons: List<String>
) {
    /** Convenience: human-readable suspicion level. */
    val suspicionLevel: SuspicionLevel = when {
        pValue < 0.0001 && matchingWrongs >= 5 -> SuspicionLevel.VeryHigh
        pValue < 0.001 -> SuspicionLevel.High
        pValue < 0.01 -> SuspicionLevel.Medium
        pValue < 0.05 -> SuspicionLevel.Low
        else -> SuspicionLevel.Normal
    }
}

enum class SuspicionLevel { Normal, Low, Medium, High, VeryHigh }
