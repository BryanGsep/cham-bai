package vn.chambai.feature.omr.model

/**
 * What the user fills in: which option (A/B/C/D) was bubbled for each
 * question, or null if the question was left blank or had multiple bubbles.
 */
data class StudentAnswers(
    val answers: Map<Int, Char?>,        // question number -> 'A'/'B'/'C'/'D' or null
    val examCode: String,                 // 4-digit exam variant code
    val studentId: String                 // 8-digit student ID
)

/**
 * The teacher-supplied truth that StudentAnswers gets graded against.
 */
data class AnswerKey(
    val examCode: String,
    val correctAnswers: Map<Int, Char>    // question number -> correct option
)

/**
 * The result of grading one sheet.
 */
data class GradingResult(
    val totalQuestions: Int,
    val correctCount: Int,
    val wrongCount: Int,
    val blankCount: Int,
    val score: Float,                     // 0.0 - 10.0
    val perQuestion: List<QuestionResult>
)

data class QuestionResult(
    val questionNumber: Int,
    val studentAnswer: Char?,
    val correctAnswer: Char,
    val isCorrect: Boolean,
    val isBlank: Boolean
)

/**
 * A bubble detected on the answer sheet by OpenCV.
 * Used as the intermediate representation between vision and grading.
 */
data class DetectedBubble(
    val questionNumber: Int,
    val option: Char,
    val centerX: Int,
    val centerY: Int,
    val fillRatio: Float                  // 0.0 - 1.0, how dark/filled the bubble is
)
