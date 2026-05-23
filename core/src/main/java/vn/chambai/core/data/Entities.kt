package vn.chambai.core.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * One answer key for one exam variant. Stored locally — never leaves the device.
 *
 * [correctAnswersJson] is a JSON-encoded `Map<Int, Char>` so Room can persist it
 * as a single column without needing a junction table for 50 rows of trivia.
 */
/**
 * Answer key for an exam variant. Stores a position → [QuestionAnswer]
 * map so it can carry any of the Tier 1+2 question types uniformly.
 *
 * Also stores the [phieuDescriptorJson] — the layout descriptor used to
 * render the printed phiếu. The OMR scanner resolves a scanned sheet to
 * this row via [examCode], then uses the descriptor to know where to
 * look for bubbles. This is the join key that makes custom phiếu
 * scannable.
 */
@Entity(tableName = "answer_keys")
data class AnswerKeyEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val examTitle: String,                 // e.g. "Toán THPT QG 2026 - Đề 1"
    val examCode: String,                  // mã đề (variable length depending on phiếu)
    val subject: String,                   // "Toán", "Văn", ...
    val questionCount: Int,                // total positions on the sheet
    val correctAnswersJson: String,        // serialized Map<Int, QuestionAnswer>
    val createdAt: Long,                   // epoch millis
    val examPdfPath: String? = null,       // absolute path to persisted exam PDF (filesDir/exams/)
    val needsReviewJson: String = "[]",    // serialized Set<Int> — positions whose answer is tentative
    val phieuDescriptorJson: String? = null, // PhieuDescriptor for the scanner; null = legacy/no descriptor
    val phieuTemplateId: String? = null,   // id of bundled/custom phiếu used to print; scanner resolves descriptor from this
    val examPaperId: Long? = null          // FK (logical) to ExamPaperEntity; null = standalone variant
) {
    fun decodeAnswers(): Map<Int, QuestionAnswer> {
        if (correctAnswersJson.isBlank()) return emptyMap()
        // Wire format: { "1": <polymorphic answer>, "2": ..., ... }
        val parsed = QuestionJson.instance
            .parseToJsonElement(correctAnswersJson).let {
                if (it is kotlinx.serialization.json.JsonObject) it else null
            } ?: return emptyMap()
        return parsed.mapNotNull { (k, v) ->
            val pos = k.toIntOrNull() ?: return@mapNotNull null
            val ans = runCatching {
                QuestionJson.instance.decodeFromJsonElement(QuestionAnswer.serializer(), v)
            }.getOrNull() ?: return@mapNotNull null
            pos to ans
        }.toMap()
    }

    fun decodeNeedsReview(): Set<Int> =
        if (needsReviewJson.isBlank()) emptySet() else Json.decodeFromString(needsReviewJson)

    companion object {
        fun encodeAnswers(map: Map<Int, QuestionAnswer>): String {
            val obj = buildMap {
                map.forEach { (pos, ans) ->
                    put(
                        pos.toString(),
                        QuestionJson.instance.encodeToJsonElement(QuestionAnswer.serializer(), ans)
                    )
                }
            }
            return QuestionJson.instance.encodeToString(
                kotlinx.serialization.builtins.MapSerializer(
                    String.serializer(),
                    kotlinx.serialization.json.JsonElement.serializer()
                ),
                obj
            )
        }

        fun encodeNeedsReview(set: Set<Int>): String =
            Json.encodeToString(set)
    }
}

/**
 * One past grading event — what was scanned, against which key, and the result.
 * Lets the teacher review their class history without re-scanning.
 */
@Entity(tableName = "grading_history")
data class GradingHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val answerKeyId: Long,                  // FK to AnswerKeyEntity (logical, not enforced)
    val studentId: String,                  // 8-digit SBD or "" if unknown
    val examCode: String,
    val totalQuestions: Int,
    val correctCount: Int,
    val wrongCount: Int,
    val blankCount: Int,
    val score: Float,
    val gradedAt: Long,
    val perQuestionJson: String             // serialized List<QuestionResultDto>
)

/** Lightweight DTO for storing per-question results inside JSON. */
@kotlinx.serialization.Serializable
data class QuestionResultDto(
    val q: Int,
    val student: Char?,
    val correct: Char,
    val isCorrect: Boolean,
    val isBlank: Boolean
)

/**
 * One question in the local question bank, used by the PDF shuffler.
 */
/**
 * Generic question row. Type-specific shape lives in [structureJson] /
 * [answerJson] — see [vn.chambai.core.data.QuestionStructure] for the
 * polymorphic payload schema.
 *
 * The legacy 4-MC schema (optionA-D + correctIndex) is gone — all callers
 * must go through [QuestionJson] to decode. Use [singleChoice] helper for
 * the most common case.
 */
@Entity(tableName = "questions")
data class QuestionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val subject: String,
    val content: String,
    val questionType: String,               // one of QuestionTypeCode.*
    val structureJson: String,              // polymorphic QuestionStructure
    val answerJson: String,                 // polymorphic QuestionAnswer
    val tags: String = "",                  // comma-separated, e.g. "lop12,dao-ham"
    val difficulty: Int = 3,                // 1..5; 1 = easy, 5 = hard. Default = mid.
    val folderId: Long? = null,             // null = uncategorised; FK to question_folders.id (logical, not enforced)
    val createdAt: Long = System.currentTimeMillis()
) {
    fun decodeStructure(): QuestionStructure = QuestionJson.decodeStructure(structureJson)
    fun decodeAnswer(): QuestionAnswer = QuestionJson.decodeAnswer(answerJson)

    companion object {
        /** Build a single-choice (4-MC) entity — the historical default. */
        fun singleChoice(
            subject: String,
            content: String,
            options: List<String>,
            correctIndex: Int,
            tags: String = "",
            difficulty: Int = 3,
            folderId: Long? = null
        ): QuestionEntity {
            val s = QuestionStructure.SingleChoice(options)
            val a = QuestionAnswer.SingleIndex(correctIndex)
            return QuestionEntity(
                subject = subject,
                content = content,
                questionType = QuestionTypeCode.SINGLE,
                structureJson = QuestionJson.encodeStructure(s),
                answerJson = QuestionJson.encodeAnswer(a),
                tags = tags,
                difficulty = difficulty,
                folderId = folderId
            )
        }

        /** Build from already-decoded structure + answer. Validates pairing. */
        fun fromDecoded(
            subject: String,
            content: String,
            structure: QuestionStructure,
            answer: QuestionAnswer,
            tags: String = "",
            difficulty: Int = 3,
            folderId: Long? = null
        ): QuestionEntity {
            require(QuestionJson.validate(structure, answer)) {
                "Answer shape does not match structure"
            }
            return QuestionEntity(
                subject = subject,
                content = content,
                questionType = QuestionTypeCode.forStructure(structure),
                structureJson = QuestionJson.encodeStructure(structure),
                answerJson = QuestionJson.encodeAnswer(answer),
                tags = tags,
                difficulty = difficulty,
                folderId = folderId
            )
        }
    }
}

/**
 * One generated exam. Groups multiple [AnswerKeyEntity] rows (mã đề) under
 * a single logical paper so the teacher can: view all variants of one exam,
 * regenerate them, add more, change the phiếu, export as a bundle.
 *
 * Persists the snapshot of generation config so "tạo lại" / "tạo thêm" can
 * rerun the shuffler with the same intent.
 */
@Entity(tableName = "exam_papers")
data class ExamPaperEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val subject: String,
    val createdAt: Long,
    val phieuTemplateId: String?,           // phiếu chosen for the printed sheet
    val questionCount: Int,                 // questions per variant (preview only — actual = questionIds.size)
    val folderIdsJson: String,              // JSON List<Long?> — legacy pool by folder; "[]" when cart used
    val shuffleConfigJson: String,          // JSON ShuffleConfig (mode, variantCount, seeds, toggles)
    val matrixJson: String? = null,         // JSON DifficultyMatrix when mode == Matrix
    val questionIdsJson: String = "[]"      // JSON List<Long> — explicit cart of question ids
)

/**
 * User-created bucket for grouping questions. The teacher creates one per
 * unit/topic/lớp so a single bank can hold years of material.
 *
 * Deletion: removing a folder NULLs `QuestionEntity.folderId` for its
 * contents instead of cascading the delete — questions are too valuable
 * to wipe by accident.
 */
@Entity(tableName = "question_folders")
data class QuestionFolderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val createdAt: Long = System.currentTimeMillis()
)

