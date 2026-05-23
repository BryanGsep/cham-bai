package vn.chambai.feature.omr.opencv

import vn.chambai.feature.omr.model.AnswerKey
import vn.chambai.feature.omr.model.DetectedBubble
import vn.chambai.feature.omr.model.GradingResult
import vn.chambai.feature.omr.model.QuestionResult
import vn.chambai.feature.omr.model.StudentAnswers

/**
 * Pure logic: takes the detected bubbles, picks the student's answer per
 * question, then grades against the answer key.
 *
 * Threshold rules:
 *   - A bubble counts as "filled" if [FILL_THRESHOLD] of its area is dark.
 *   - If two or more bubbles in the same row are filled, the row is invalid
 *     (counted as blank). Stops students gaming "tô đậm 2 đáp án".
 *   - If no bubble is filled, the row is blank.
 */
object Grader {

    private const val FILL_THRESHOLD = 0.45f
    private const val DOUBLE_FILL_GAP = 0.10f

    fun extractAnswers(
        bubbles: List<DetectedBubble>,
        examCode: String = "",
        studentId: String = ""
    ): StudentAnswers {
        val byQuestion = bubbles.groupBy { it.questionNumber }
        val answers = byQuestion.mapValues { (_, qBubbles) ->
            val sorted = qBubbles.sortedByDescending { it.fillRatio }
            val top = sorted.firstOrNull() ?: return@mapValues null
            val runnerUp = sorted.getOrNull(1)

            when {
                top.fillRatio < FILL_THRESHOLD -> null  // blank
                runnerUp != null &&
                    runnerUp.fillRatio >= FILL_THRESHOLD &&
                    (top.fillRatio - runnerUp.fillRatio) < DOUBLE_FILL_GAP -> null  // double-filled
                else -> top.option
            }
        }
        return StudentAnswers(answers, examCode, studentId)
    }

    fun grade(student: StudentAnswers, key: AnswerKey): GradingResult {
        val total = key.correctAnswers.size
        val perQuestion = key.correctAnswers.entries.map { (qNum, correct) ->
            val studentAns = student.answers[qNum]
            QuestionResult(
                questionNumber = qNum,
                studentAnswer = studentAns,
                correctAnswer = correct,
                isCorrect = studentAns == correct,
                isBlank = studentAns == null
            )
        }
        val correct = perQuestion.count { it.isCorrect }
        val blank = perQuestion.count { it.isBlank }
        val wrong = total - correct - blank
        val score = (correct.toFloat() / total) * 10f

        return GradingResult(
            totalQuestions = total,
            correctCount = correct,
            wrongCount = wrong,
            blankCount = blank,
            score = score,
            perQuestion = perQuestion
        )
    }
}
