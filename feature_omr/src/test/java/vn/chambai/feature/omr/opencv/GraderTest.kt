package vn.chambai.feature.omr.opencv

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.chambai.feature.omr.model.AnswerKey
import vn.chambai.feature.omr.model.DetectedBubble
import vn.chambai.feature.omr.model.StudentAnswers

/**
 * The grader translates raw bubble fill ratios into a graded result.
 * Edge cases that matter for trust:
 *   - blank rows must score 0, not random
 *   - rows with two bubbles filled must be flagged as blank (anti-cheating)
 *   - a single confidently-filled bubble must win even if neighbours are
 *     slightly smudged
 */
class GraderTest {

    /** Convenience: build a row of 4 bubbles for one question. */
    private fun row(q: Int, fills: List<Float>): List<DetectedBubble> =
        listOf('A', 'B', 'C', 'D').mapIndexed { i, opt ->
            DetectedBubble(
                questionNumber = q,
                option = opt,
                centerX = 0,
                centerY = 0,
                fillRatio = fills[i]
            )
        }

    @Test
    fun `single confident bubble selects that option`() {
        val bubbles = row(1, listOf(0.05f, 0.85f, 0.04f, 0.10f))
        val student = Grader.extractAnswers(bubbles)
        assertEquals('B', student.answers[1])
    }

    @Test
    fun `all bubbles below threshold means blank`() {
        val bubbles = row(1, listOf(0.05f, 0.10f, 0.15f, 0.20f))
        val student = Grader.extractAnswers(bubbles)
        assertNull(student.answers[1])
    }

    @Test
    fun `two bubbles equally filled is treated as blank to deter cheating`() {
        val bubbles = row(1, listOf(0.80f, 0.78f, 0.05f, 0.05f))
        val student = Grader.extractAnswers(bubbles)
        assertNull("Double-fill should be rejected", student.answers[1])
    }

    @Test
    fun `clear winner over a smudged neighbour still scores`() {
        // 0.85 vs 0.50 — gap of 0.35 is well above the 0.10 threshold,
        // so we trust the confident bubble.
        val bubbles = row(1, listOf(0.05f, 0.85f, 0.50f, 0.05f))
        val student = Grader.extractAnswers(bubbles)
        assertEquals('B', student.answers[1])
    }

    @Test
    fun `grade counts correct, wrong, and blank per question`() {
        val bubbles = row(1, listOf(0.85f, 0.05f, 0.05f, 0.05f)) +  // A
                      row(2, listOf(0.05f, 0.85f, 0.05f, 0.05f)) +  // B
                      row(3, listOf(0.05f, 0.05f, 0.05f, 0.05f)) +  // blank
                      row(4, listOf(0.85f, 0.78f, 0.05f, 0.05f))    // double-fill -> blank

        val student = Grader.extractAnswers(bubbles)
        val key = AnswerKey(
            examCode = "1234",
            correctAnswers = mapOf(1 to 'A', 2 to 'A', 3 to 'C', 4 to 'D')
        )

        val result = Grader.grade(student, key)

        assertEquals(4, result.totalQuestions)
        assertEquals("Q1 should be correct (student A, key A)", 1, result.correctCount)
        assertEquals("Q3 + Q4 are blank", 2, result.blankCount)
        assertEquals("Q2 student B vs key A → wrong", 1, result.wrongCount)
        assertEquals(2.5f, result.score, 0.01f)  // 1/4 * 10
    }

    @Test
    fun `per-question results carry correct flags`() {
        val bubbles = row(1, listOf(0.85f, 0.05f, 0.05f, 0.05f))
        val student = Grader.extractAnswers(bubbles)
        val key = AnswerKey("0001", mapOf(1 to 'A'))
        val result = Grader.grade(student, key)

        val q1 = result.perQuestion.first()
        assertEquals('A', q1.studentAnswer)
        assertEquals('A', q1.correctAnswer)
        assertTrue(q1.isCorrect)
        assertTrue(!q1.isBlank)
    }

    @Test
    fun `score on perfect paper is ten`() {
        val bubbles = (1..10).flatMap { q ->
            row(q, listOf(0.85f, 0.05f, 0.05f, 0.05f))  // always A
        }
        val student = Grader.extractAnswers(bubbles)
        val key = AnswerKey("0001", (1..10).associateWith { 'A' })
        val result = Grader.grade(student, key)

        assertEquals(10f, result.score, 0.001f)
        assertEquals(10, result.correctCount)
        assertEquals(0, result.wrongCount)
        assertEquals(0, result.blankCount)
    }

    @Test
    fun `score on entirely blank paper is zero`() {
        val bubbles = (1..10).flatMap { q ->
            row(q, listOf(0.02f, 0.02f, 0.02f, 0.02f))
        }
        val student = Grader.extractAnswers(bubbles)
        val key = AnswerKey("0001", (1..10).associateWith { 'B' })
        val result = Grader.grade(student, key)

        assertEquals(0f, result.score, 0.001f)
        assertEquals(0, result.correctCount)
        assertEquals(10, result.blankCount)
    }
}
