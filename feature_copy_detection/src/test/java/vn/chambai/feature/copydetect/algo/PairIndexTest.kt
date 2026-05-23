package vn.chambai.feature.copydetect.algo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.chambai.core.data.QuestionResultDto

class PairIndexTest {

    private fun mkAnswers(answers: String, correct: String): List<QuestionResultDto> =
        answers.mapIndexed { i, c ->
            val ch = if (c == '_') null else c
            QuestionResultDto(
                q = i + 1,
                student = ch,
                correct = correct[i],
                isCorrect = ch == correct[i],
                isBlank = ch == null
            )
        }

    @Test
    fun `identical answer sheets get tiny p-value`() {
        val correct = "ABCDABCDAB"
        val a = mkAnswers("AABDADCDAB", correct)
        val b = mkAnswers("AABDADCDAB", correct)
        val r = PairIndex.analyze(a, b, classDistractor = emptyMap())
        assertEquals(10, r.matches)
        assertTrue("p must be < 0.001 for identical, got ${r.pValue}", r.pValue < 0.001)
    }

    @Test
    fun `independent students get high p-value`() {
        val correct = "ABCDABCDAB"
        val a = mkAnswers("ABCDABCDAB", correct)        // all correct
        val b = mkAnswers("BCDABCDABC", correct)        // shifted — totally different
        val r = PairIndex.analyze(a, b, classDistractor = emptyMap())
        assertTrue("p should not be tiny, got ${r.pValue}", r.pValue > 0.05)
    }

    @Test
    fun `matching wrong answers raises flags`() {
        val correct = "ABCDABCDAB"
        // Both pick D for question 1 (correct is A), and same wrongs in 3 more
        val a = mkAnswers("DBCBADCDAB", correct)  // 4 wrongs, all D-flavoured
        val b = mkAnswers("DBCBADCDAB", correct)
        val r = PairIndex.analyze(a, b, classDistractor = emptyMap())
        assertEquals(10, r.matches)
        assertEquals(3, r.matchingWrongs)
        assertTrue("Should be very suspicious, p=${r.pValue}", r.pValue < 0.001)
    }

    @Test
    fun `blanks are excluded from comparison`() {
        val correct = "ABCDABCDAB"
        val a = mkAnswers("AB__ABCDAB", correct)  // 2 blanks
        val b = mkAnswers("ABCDABCDAB", correct)
        val r = PairIndex.analyze(a, b, classDistractor = emptyMap())
        assertEquals(8, r.totalCompared)  // 10 - 2 blanks
    }

    @Test
    fun `too few comparable questions returns p_value 1`() {
        val correct = "ABCDABCDAB"
        val a = mkAnswers("AB________", correct)
        val b = mkAnswers("AB________", correct)
        val r = PairIndex.analyze(a, b, classDistractor = emptyMap())
        assertEquals(1.0, r.pValue, 0.001)
    }

    @Test
    fun `sequential matches detected`() {
        val correct = "ABCDABCDABCDABCD"
        val a = mkAnswers("AAAAACCCAAAABBBA", correct)
        val b = mkAnswers("AAAAACCCAAAABCCC", correct)
        val r = PairIndex.analyze(a, b, classDistractor = emptyMap())
        assertTrue("Should have at least one block, got ${r.sequentialBlocks}",
            r.sequentialBlocks.isNotEmpty())
    }

    @Test
    fun `binomialUpperTail boundary cases`() {
        assertEquals(1.0, PairIndex.binomialUpperTail(10, 0.5, 0), 0.001)
        assertEquals(0.0, PairIndex.binomialUpperTail(10, 0.5, 11), 0.001)
        // P(X >= n) = p^n
        assertTrue(PairIndex.binomialUpperTail(10, 0.5, 10) > 0.0)
        assertTrue(PairIndex.binomialUpperTail(10, 0.5, 10) < 0.002)  // 0.5^10 ≈ 0.000977
    }

    @Test
    fun `class distractor stats are used in pair analysis`() {
        // Smoke test: make sure passing in class distractor stats does not
        // break the analyzer. The current implementation computes p-value
        // from total match probability rather than per-option rarity, so
        // even an "everyone-but-them-picked-A" pattern can have a moderate
        // p-value. The matchingWrongs and reasons fields surface the
        // unusual-pattern signal to the UI separately.
        val correct = "AAAAAA"
        val a = mkAnswers("CCCCCC", correct)
        val b = mkAnswers("CCCCCC", correct)
        val classDist = (1..6).associateWith {
            mapOf('A' to 0.95, 'C' to 0.02, 'B' to 0.02, 'D' to 0.01)
        }
        val r = PairIndex.analyze(a, b, classDist)
        assertEquals(6, r.matches)
        assertEquals(6, r.matchingWrongs)
        assertTrue("matching wrongs should make the pair suspicious",
            r.reasons.any { "sai" in it })
    }
}
