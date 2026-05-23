package vn.chambai.feature.pdf.data

import android.content.Context
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.nullable
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import vn.chambai.core.data.AnswerKeyEntity
import vn.chambai.core.data.ChamBaiDatabase
import vn.chambai.core.data.ExamPaperEntity
import vn.chambai.feature.pdf.engine.BuildResult
import vn.chambai.feature.pdf.engine.DifficultyMatrix
import vn.chambai.feature.pdf.engine.MatrixShuffler
import vn.chambai.feature.pdf.engine.PdfWriter
import vn.chambai.feature.pdf.engine.Shuffler
import vn.chambai.feature.pdf.model.ExamVariant
import vn.chambai.feature.pdf.model.Question
import vn.chambai.feature.pdf.model.ShuffleConfig

/**
 * Bridges between the UI layer and Room for ExamPaper grouping. Owns the
 * serialization format for ShuffleConfig / DifficultyMatrix snapshots so the
 * UI doesn't need to know about JSON.
 *
 * Exam paper = one "đề" with multiple "mã đề" (AnswerKeyEntity rows tied via
 * [AnswerKeyEntity.examPaperId]).
 */
class ExamRepository(private val context: Context) {

    private val db = ChamBaiDatabase.get(context)
    private val examDao = db.examPaperDao()
    private val answerKeyDao = db.answerKeyDao()
    private val json = Json { ignoreUnknownKeys = true }

    fun observeAllExams(): Flow<List<ExamPaperEntity>> = examDao.observeAll()

    fun observeExam(id: Long): Flow<ExamPaperEntity?> = examDao.observeById(id)

    fun observeVariants(examId: Long): Flow<List<AnswerKeyEntity>> =
        answerKeyDao.observeByExamPaper(examId)

    fun observeStandaloneVariants(): Flow<List<AnswerKeyEntity>> =
        answerKeyDao.observeStandalone()

    suspend fun getExam(id: Long): ExamPaperEntity? = examDao.byId(id)

    suspend fun countVariants(examId: Long): Int = answerKeyDao.countByExamPaper(examId)

    /**
     * Create the exam paper row. Use BEFORE inserting the variant
     * AnswerKeyEntity rows so they can reference [ExamPaperEntity.id].
     */
    suspend fun createExam(
        title: String,
        subject: String,
        phieuTemplateId: String?,
        questionCount: Int,
        folderIds: List<Long?> = emptyList(),
        questionIds: List<Long> = emptyList(),
        shuffleConfig: ShuffleConfigSnapshot,
        matrix: MatrixSnapshot? = null
    ): Long {
        val entity = ExamPaperEntity(
            title = title,
            subject = subject,
            createdAt = System.currentTimeMillis(),
            phieuTemplateId = phieuTemplateId,
            questionCount = questionCount,
            folderIdsJson = json.encodeToString(
                ListSerializer(Long.serializer().nullable),
                folderIds
            ),
            shuffleConfigJson = json.encodeToString(ShuffleConfigSnapshot.serializer(), shuffleConfig),
            matrixJson = matrix?.let { json.encodeToString(MatrixSnapshot.serializer(), it) },
            questionIdsJson = json.encodeToString(
                ListSerializer(Long.serializer()),
                questionIds
            )
        )
        return examDao.insert(entity)
    }

    /** Replace the explicit question cart for [examId]. */
    suspend fun setExamQuestions(examId: Long, questionIds: List<Long>) {
        val exam = examDao.byId(examId) ?: return
        examDao.update(
            exam.copy(
                questionIdsJson = json.encodeToString(
                    ListSerializer(Long.serializer()),
                    questionIds
                ),
                questionCount = questionIds.size.coerceAtLeast(1)
            )
        )
    }

    fun decodeQuestionIds(jsonStr: String): List<Long> = try {
        this.json.decodeFromString(ListSerializer(Long.serializer()), jsonStr)
    } catch (_: Throwable) { emptyList() }

    suspend fun setPhieuTemplate(examId: Long, templateId: String?) {
        examDao.setPhieuTemplate(examId, templateId)
        answerKeyDao.setPhieuTemplateForExam(examId, templateId)
    }

    /**
     * Delete an exam paper AND all its variants. Grading history rows tied
     * to those variants become orphaned (answerKeyId no longer resolves) —
     * intentional, so the teacher still sees past scores.
     */
    suspend fun deleteExam(examId: Long) {
        answerKeyDao.deleteByExamPaper(examId)
        examDao.byId(examId)?.let { examDao.delete(it) }
    }

    /**
     * Wipe all current variants of an exam (keep the paper row + history).
     * Use this before regenerating mã đề so call site can re-shuffle and
     * re-insert with the same [examPaperId].
     */
    suspend fun clearVariants(examId: Long) {
        answerKeyDao.deleteByExamPaper(examId)
    }

    fun decodeFolderIds(json: String): List<Long?> = try {
        this.json.decodeFromString(
            ListSerializer(Long.serializer().nullable),
            json
        )
    } catch (_: Throwable) { emptyList() }

    fun decodeShuffleConfig(json: String): ShuffleConfigSnapshot? = try {
        this.json.decodeFromString(ShuffleConfigSnapshot.serializer(), json)
    } catch (_: Throwable) { null }

    fun decodeMatrix(json: String?): MatrixSnapshot? = json?.let {
        try {
            this.json.decodeFromString(MatrixSnapshot.serializer(), it)
        } catch (_: Throwable) { null }
    }

    /**
     * Patch top-level fields on an exam paper. Pass null to leave unchanged.
     * The shuffle config snapshot is rewritten in place when [variantCount] /
     * [shuffleQuestions] / [shuffleOptions] / [targetCount] differ.
     */
    suspend fun updateExam(
        examId: Long,
        title: String? = null,
        subject: String? = null,
        variantCount: Int? = null,
        shuffleQuestions: Boolean? = null,
        shuffleOptions: Boolean? = null,
        targetCount: Int? = null,
        questionCount: Int? = null
    ) {
        val exam = examDao.byId(examId) ?: return
        val cfg = decodeShuffleConfig(exam.shuffleConfigJson) ?: return
        val newCfg = cfg.copy(
            variantCount = variantCount ?: cfg.variantCount,
            shuffleQuestions = shuffleQuestions ?: cfg.shuffleQuestions,
            shuffleOptions = shuffleOptions ?: cfg.shuffleOptions,
            targetCount = targetCount ?: cfg.targetCount
        )
        examDao.update(
            exam.copy(
                title = title ?: exam.title,
                subject = subject ?: exam.subject,
                questionCount = questionCount ?: exam.questionCount,
                shuffleConfigJson = json.encodeToString(ShuffleConfigSnapshot.serializer(), newCfg)
            )
        )
    }

    sealed interface GenerationOutcome {
        data class Success(val inserted: Int) : GenerationOutcome
        data class Insufficient(val missing: Map<Int, Int>) : GenerationOutcome
        data class Error(val message: String) : GenerationOutcome
    }

    /**
     * Re-run the shuffle for [examId]. If [append] is false the existing
     * variants are wiped first; if true the new variants are added on top.
     *
     * [variantCountOverride] lets the caller bump the count without writing
     * back to the exam config (used by "Tạo thêm N mã").
     *
     * [seedOffset] is XOR'd into the saved seed so consecutive regenerations
     * don't produce identical mã đề when nothing else changed.
     */
    suspend fun regenerateForExam(
        examId: Long,
        append: Boolean,
        variantCountOverride: Int? = null,
        seedOffset: Long = System.currentTimeMillis()
    ): GenerationOutcome {
        val exam = examDao.byId(examId) ?: return GenerationOutcome.Error("Đề không tồn tại")
        val cfg = decodeShuffleConfig(exam.shuffleConfigJson)
            ?: return GenerationOutcome.Error("Không đọc được cấu hình đề")
        val questionIds = decodeQuestionIds(exam.questionIdsJson)
        val folderIds = decodeFolderIds(exam.folderIdsJson)
        val bank = QuestionBankRepository(context)
        val pool: List<Question> = run {
            val all = bank.observeAsDomain().first()
            // Explicit cart wins; fall back to folder pool for legacy exams.
            val filtered = when {
                questionIds.isNotEmpty() -> {
                    val keep = questionIds.map { it.toInt() }.toSet()
                    all.filter { it.id in keep }
                }
                folderIds.isNotEmpty() -> {
                    val keep = bank.questionsInFolders(folderIds).map { it.id.toInt() }.toSet()
                    all.filter { it.id in keep }
                }
                else -> all
            }
            val target = cfg.targetCount
            if (target <= 0 || target >= filtered.size) filtered
            else filtered.shuffled(kotlin.random.Random(cfg.seed)).take(target)
        }
        if (pool.isEmpty()) return GenerationOutcome.Error("Pool câu hỏi rỗng — kiểm tra folder hoặc bộ câu hỏi")

        val effectiveCount = variantCountOverride ?: cfg.variantCount
        val effectiveSeed = cfg.seed xor seedOffset
        val runConfig = ShuffleConfig(
            variantCount = effectiveCount,
            shuffleQuestions = cfg.shuffleQuestions,
            shuffleOptions = cfg.shuffleOptions,
            seed = effectiveSeed
        )
        val variants: List<ExamVariant> = if (cfg.mode == "matrix") {
            val matrix = decodeMatrix(exam.matrixJson) ?: MatrixSnapshot(emptyMap())
            when (val r = MatrixShuffler.build(pool, DifficultyMatrix(matrix.perLevel), runConfig)) {
                is BuildResult.Success -> r.variants
                is BuildResult.Insufficient -> return GenerationOutcome.Insufficient(r.missing)
            }
        } else {
            Shuffler.generate(pool, runConfig)
        }

        if (!append) answerKeyDao.deleteByExamPaper(examId)

        val writer = PdfWriter(context)
        val now = System.currentTimeMillis()
        val templateId = exam.phieuTemplateId
        variants.forEach { v ->
            val file = writer.write(v, pool, title = exam.title)
            answerKeyDao.insert(
                AnswerKeyEntity(
                    examTitle = exam.title,
                    examCode = v.code,
                    subject = exam.subject,
                    questionCount = v.answerKey.size,
                    correctAnswersJson = AnswerKeyEntity.encodeAnswers(v.answerKey),
                    createdAt = now,
                    examPdfPath = file.absolutePath,
                    needsReviewJson = AnswerKeyEntity.encodeNeedsReview(v.needsReviewPositions),
                    phieuTemplateId = templateId,
                    examPaperId = examId
                )
            )
        }
        return GenerationOutcome.Success(variants.size)
    }
}

/**
 * Plain-data snapshot of the shuffle config used when creating an exam.
 * Carries enough info to re-run the shuffler when regenerating mã đề.
 */
@Serializable
data class ShuffleConfigSnapshot(
    val mode: String,                  // "uniform" | "matrix"
    val variantCount: Int,
    val shuffleQuestions: Boolean,
    val shuffleOptions: Boolean,
    val seed: Long,
    val targetCount: Int = 0           // 0 = use full pool
)

/** Difficulty distribution per level for Matrix mode. */
@Serializable
data class MatrixSnapshot(val perLevel: Map<Int, Int>)
