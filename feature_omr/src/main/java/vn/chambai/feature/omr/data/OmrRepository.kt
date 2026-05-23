package vn.chambai.feature.omr.data

import android.content.Context
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.builtins.ListSerializer
import vn.chambai.core.data.AnswerKeyEntity
import vn.chambai.core.data.ChamBaiDatabase
import vn.chambai.core.data.GradingHistoryEntity
import vn.chambai.core.data.QuestionAnswer
import vn.chambai.core.data.QuestionResultDto
import vn.chambai.feature.omr.model.AnswerKey
import vn.chambai.feature.omr.model.GradingResult

/**
 * Thin wrapper that translates between the OMR domain models (AnswerKey,
 * GradingResult) and the storage entities (AnswerKeyEntity, GradingHistoryEntity).
 *
 * Lives in the feature module so the core schema can stay pure; the feature
 * owns its translation layer.
 */
class OmrRepository(context: Context) {

    private val db = ChamBaiDatabase.get(context)
    private val keysDao = db.answerKeyDao()
    private val historyDao = db.gradingHistoryDao()

    fun observeAnswerKeys(): Flow<List<AnswerKeySummary>> =
        keysDao.observeAll().map { list ->
            list.map { e ->
                AnswerKeySummary(
                    id = e.id,
                    title = e.examTitle,
                    examCode = e.examCode,
                    subject = e.subject,
                    questionCount = e.questionCount,
                    createdAt = e.createdAt
                )
            }
        }

    suspend fun getAnswerKey(id: Long): AnswerKey? {
        val e = keysDao.byId(id) ?: return null
        // OMR currently only handles single-choice. Project any non-Single
        // answers to '?' so the caller doesn't get NPEs — full type support
        // lands when the scanner is descriptor-driven.
        val charMap = e.decodeAnswers().mapValues { (_, ans) ->
            (ans as? QuestionAnswer.SingleIndex)
                ?.index
                ?.let { "ABCDEF".getOrNull(it) }
                ?: '?'
        }
        return AnswerKey(examCode = e.examCode, correctAnswers = charMap)
    }

    suspend fun saveAnswerKey(
        title: String,
        subject: String,
        examCode: String,
        answers: Map<Int, Char>,
        phieuTemplateId: String? = null
    ): Long {
        val typed = answers.mapValues { (_, letter) ->
            QuestionAnswer.SingleIndex("ABCDEF".indexOf(letter).coerceAtLeast(0))
        }
        val entity = AnswerKeyEntity(
            examTitle = title,
            examCode = examCode,
            subject = subject,
            questionCount = answers.size,
            correctAnswersJson = AnswerKeyEntity.encodeAnswers(typed),
            createdAt = System.currentTimeMillis(),
            phieuTemplateId = phieuTemplateId
        )
        return keysDao.insert(entity)
    }

    suspend fun updateAnswerKey(
        id: Long,
        title: String,
        subject: String,
        examCode: String,
        answers: Map<Int, Char>,
        phieuTemplateId: String? = null
    ) {
        val current = keysDao.byId(id) ?: return
        val typed = answers.mapValues { (_, letter) ->
            QuestionAnswer.SingleIndex("ABCDEF".indexOf(letter).coerceAtLeast(0))
        }
        keysDao.update(
            current.copy(
                examTitle = title,
                examCode = examCode,
                subject = subject,
                questionCount = answers.size,
                correctAnswersJson = AnswerKeyEntity.encodeAnswers(typed),
                phieuTemplateId = phieuTemplateId
            )
        )
    }

    /**
     * Polymorphic answer view used for phiếu-compatibility checks. Unlike
     * [getAnswerKey] which projects to Char for the legacy Grader, this
     * preserves the full sealed-class hierarchy so callers can detect TF /
     * Numeric / MultiSelect answers.
     */
    suspend fun getAnswerKeyTyped(id: Long): TypedAnswerKey? {
        val e = keysDao.byId(id) ?: return null
        return TypedAnswerKey(
            id = e.id,
            questionCount = e.questionCount,
            answers = e.decodeAnswers()
        )
    }

    /** Update only the phiếu template link on an existing answer key. */
    suspend fun setPhieuTemplate(answerKeyId: Long, templateId: String?) {
        keysDao.setPhieuTemplate(answerKeyId, templateId)
    }

    /** Load just the linked phiếu template id (without decoding the whole entity). */
    suspend fun getPhieuTemplateId(answerKeyId: Long): String? =
        keysDao.byId(answerKeyId)?.phieuTemplateId

    suspend fun deleteAnswerKey(id: Long) {
        keysDao.byId(id)?.let { keysDao.delete(it) }
    }

    fun observeHistory(): Flow<List<GradingHistoryEntity>> = historyDao.observeAll()

    suspend fun saveGrading(
        answerKeyId: Long,
        studentId: String,
        result: GradingResult,
        examCode: String
    ): Long {
        val perQ = result.perQuestion.map {
            QuestionResultDto(
                q = it.questionNumber,
                student = it.studentAnswer,
                correct = it.correctAnswer,
                isCorrect = it.isCorrect,
                isBlank = it.isBlank
            )
        }
        val entity = GradingHistoryEntity(
            answerKeyId = answerKeyId,
            studentId = studentId,
            examCode = examCode,
            totalQuestions = result.totalQuestions,
            correctCount = result.correctCount,
            wrongCount = result.wrongCount,
            blankCount = result.blankCount,
            score = result.score,
            gradedAt = System.currentTimeMillis(),
            perQuestionJson = kotlinx.serialization.json.Json.encodeToString(
                ListSerializer(QuestionResultDto.serializer()), perQ
            )
        )
        return historyDao.insert(entity)
    }

    suspend fun deleteHistory(id: Long) = historyDao.deleteById(id)
}

/** Typed snapshot of an answer key for compatibility checking. */
data class TypedAnswerKey(
    val id: Long,
    val questionCount: Int,
    val answers: Map<Int, QuestionAnswer>
)

/** UI-facing projection of an answer key — no decoded answer map. */
data class AnswerKeySummary(
    val id: Long,
    val title: String,
    val examCode: String,
    val subject: String,
    val questionCount: Int,
    val createdAt: Long
)
