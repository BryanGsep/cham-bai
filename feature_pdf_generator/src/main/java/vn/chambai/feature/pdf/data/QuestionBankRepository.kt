package vn.chambai.feature.pdf.data

import android.content.Context
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import vn.chambai.core.data.ChamBaiDatabase
import vn.chambai.core.data.FolderCount
import vn.chambai.core.data.QuestionAnswer
import vn.chambai.core.data.QuestionEntity
import vn.chambai.core.data.QuestionFolderEntity
import vn.chambai.core.data.QuestionStructure
import vn.chambai.feature.pdf.engine.CsvParser
import vn.chambai.feature.pdf.engine.DocxParser
import vn.chambai.feature.pdf.engine.ImportPreview
import vn.chambai.feature.pdf.engine.MathStatsSnapshot
import vn.chambai.feature.pdf.engine.PdfParser
import vn.chambai.feature.pdf.engine.QuestionImageStore
import vn.chambai.feature.pdf.engine.SourceType
import vn.chambai.feature.pdf.engine.TxtParser
import vn.chambai.feature.pdf.engine.XlsxParser
import vn.chambai.feature.pdf.model.Question
import java.io.InputStream

/**
 * Persistence + import for the question bank.
 *
 * Every import format flows through the same gate: parser builds an
 * [ImportPreview], UI shows it to the user with edit affordances, user
 * confirms, [commitPreview] writes to DB. This keeps the UX consistent
 * (one preview dialog for all formats) and lets the user fix imperfect
 * imports before they pollute the bank.
 */
class QuestionBankRepository(context: Context) {

    private val appContext = context.applicationContext
    private val dao = ChamBaiDatabase.get(context).questionDao()
    private val folderDao = ChamBaiDatabase.get(context).questionFolderDao()
    private val json = Json { ignoreUnknownKeys = true }
    private val imageStore = QuestionImageStore(appContext)

    fun observeAll(): Flow<List<QuestionEntity>> = dao.observeAll()
    fun observeBySubject(subject: String): Flow<List<QuestionEntity>> =
        dao.observeBySubject(subject)
    fun observeByFolder(folderId: Long?): Flow<List<QuestionEntity>> =
        if (folderId == null) dao.observeUncategorised() else dao.observeByFolder(folderId)
    fun observeCount(): Flow<Int> = dao.observeCount()

    fun observeFolders(): Flow<List<QuestionFolderEntity>> = folderDao.observeAll()
    fun observeFolderCounts(): Flow<List<FolderCount>> = dao.observeCountsByFolder()

    suspend fun createFolder(name: String): Long =
        folderDao.insert(QuestionFolderEntity(name = name.trim()))

    suspend fun renameFolder(folder: QuestionFolderEntity, newName: String) =
        folderDao.update(folder.copy(name = newName.trim()))

    /** Detaches questions (folderId → null), then removes the folder row. */
    suspend fun deleteFolder(folder: QuestionFolderEntity) {
        dao.clearFolder(folder.id)
        folderDao.delete(folder)
    }

    /** Move existing questions into [folderId] (null = uncategorised). */
    suspend fun moveQuestionsToFolder(ids: List<Long>, folderId: Long?) {
        if (ids.isEmpty()) return
        dao.moveToFolder(ids, folderId)
    }

    /**
     * Duplicate selected questions into [folderId]. Each copy is a brand-new
     * row (autoGenerate id = 0) so deletes don't cascade across the original.
     * Tags + content + difficulty preserved verbatim.
     */
    suspend fun copyQuestionsToFolder(ids: List<Long>, folderId: Long?) {
        if (ids.isEmpty()) return
        val sources = dao.byIds(ids)
        val copies = sources.map { it.copy(id = 0L, folderId = folderId) }
        dao.insertAll(copies)
    }

    suspend fun deleteQuestions(ids: List<Long>) {
        if (ids.isEmpty()) return
        val sources = dao.byIds(ids)
        sources.forEach { q ->
            imageRefs(q).forEach { imageStore.delete(it) }
        }
        dao.deleteByIds(ids)
    }

    /**
     * Extract image marker references (`[IMG:uuid]` etc.) from a question's
     * content + all type-specific text payloads. Used by the cleanup path
     * when a question is deleted or abandoned.
     */
    private fun imageRefs(q: QuestionEntity): Set<String> {
        val texts = mutableListOf<String>()
        texts += q.content
        when (val s = q.decodeStructure()) {
            is QuestionStructure.SingleChoice -> texts += s.options
            is QuestionStructure.MultiSelect -> texts += s.options
            is QuestionStructure.TrueFalseGroup -> texts += s.subStatements
            is QuestionStructure.Matching -> { texts += s.leftItems; texts += s.rightItems }
            is QuestionStructure.Ordering -> texts += s.items
            else -> Unit  // numeric/alpha/essay carry no image markers
        }
        return QuestionImageStore.extractReferences(*texts.toTypedArray())
    }

    /** Pull all questions across a set of folders (`null` ⇒ include uncategorised). */
    suspend fun questionsInFolders(folderIds: List<Long?>): List<QuestionEntity> {
        if (folderIds.isEmpty()) return emptyList()
        val withCategory = folderIds.filterNotNull()
        val includeUncategorised = folderIds.any { it == null }
        val fromCategorised = if (withCategory.isNotEmpty()) dao.byFolders(withCategory) else emptyList()
        val fromUncategorised = if (includeUncategorised) {
            // One-shot snapshot of the unfolded bucket.
            dao.observeUncategorised().first()
        } else emptyList()
        return fromCategorised + fromUncategorised
    }

    fun observeAsDomain(): Flow<List<Question>> =
        dao.observeAll().map { list -> list.mapIndexed(::toDomain) }

    suspend fun addManually(
        content: String,
        options: List<String>,
        correctIndex: Int,
        subject: String,
        tags: String = "",
        difficulty: Int = 3
    ): Long {
        require(options.size in 2..6) { "Cần 2..6 phương án" }
        require(correctIndex in options.indices) { "correctIndex phải trong tầm options" }
        return dao.insert(
            QuestionEntity.singleChoice(
                subject = subject,
                content = content,
                options = options,
                correctIndex = correctIndex,
                difficulty = difficulty.coerceIn(1, 5),
                tags = tags
            )
        )
    }

    /** Direct insertion of a fully-formed entity. Used by the add-question UI. */
    suspend fun insert(entity: QuestionEntity): Long = dao.insert(entity)

    suspend fun update(question: QuestionEntity) = dao.update(question)

    suspend fun delete(question: QuestionEntity) {
        dao.delete(question)
        imageRefs(question).forEach { imageStore.delete(it) }
    }

    suspend fun clearAll() {
        dao.deleteAll()
        imageStore.deleteAll()
    }

    // ---- Preview-based imports ----

    fun previewDocx(stream: InputStream): ImportPreview {
        val r = DocxParser.parse(stream, imageStore)
        return ImportPreview(
            questions = r.imported,
            skipped = r.skipped,
            errors = r.errors,
            source = SourceType.Docx,
            mathStats = r.mathStats
        )
    }

    fun previewTxt(stream: InputStream): ImportPreview {
        val r = TxtParser.parse(stream)
        return ImportPreview(
            questions = r.imported,
            skipped = r.skipped,
            errors = r.errors,
            source = SourceType.Txt
        )
    }

    suspend fun previewPdf(stream: InputStream): ImportPreview =
        PdfParser.parse(stream, appContext, imageStore)

    fun previewCsv(stream: InputStream): ImportPreview = CsvParser.parse(stream)
    fun previewXlsx(stream: InputStream): ImportPreview = XlsxParser.parse(stream)

    fun previewJson(jsonText: String): ImportPreview {
        val parsed = try {
            json.decodeFromString<List<ImportDto>>(jsonText)
        } catch (t: Throwable) {
            return ImportPreview(
                questions = emptyList(),
                skipped = 0,
                errors = listOf("JSON không hợp lệ: ${t.message}"),
                source = SourceType.Json
            )
        }
        val errors = mutableListOf<String>()
        val out = mutableListOf<QuestionEntity>()
        for ((idx, q) in parsed.withIndex()) {
            val problems = mutableListOf<String>()
            if (q.content.isBlank()) problems += "thiếu content"
            if (q.options.size != 4) problems += "options phải có 4 phần tử"
            if (q.correctIndex !in 0..3) problems += "correctIndex phải trong 0..3"
            if (problems.isNotEmpty()) {
                errors += "Câu ${idx + 1}: ${problems.joinToString(", ")}"
                continue
            }
            out += QuestionEntity.singleChoice(
                subject = q.subject ?: "Khác",
                content = q.content,
                options = q.options,
                correctIndex = q.correctIndex,
                difficulty = q.difficulty?.coerceIn(1, 5) ?: 3,
                tags = q.tags ?: ""
            )
        }
        return ImportPreview(
            questions = out,
            skipped = errors.size,
            errors = errors,
            source = SourceType.Json
        )
    }

    /**
     * Commit a (possibly user-edited) preview to the database.
     * Returns the number of rows actually inserted.
     */
    suspend fun commitPreview(
        questions: List<QuestionEntity>,
        defaultSubject: String = "Khác"
    ): Int {
        if (questions.isEmpty()) return 0
        val tagged = questions.map {
            if (it.subject == "Khác") it.copy(subject = defaultSubject) else it
        }
        dao.insertAll(tagged)
        return tagged.size
    }

    /**
     * Test-only shim that mirrors the legacy `importFromDocx(stream)`
     * single-call shape (preview → auto-commit). Production code goes
     * through [previewDocx] + [commitPreview] so the user gets a chance
     * to review.
     */
    suspend fun importFromDocx(
        stream: java.io.InputStream,
        defaultSubject: String = "Khác"
    ): ImportResult {
        val preview = previewDocx(stream)
        val saved = if (preview.questions.isNotEmpty()) {
            commitPreview(preview.questions, defaultSubject)
        } else 0
        return ImportResult(
            imported = saved,
            skipped = preview.skipped,
            errors = preview.errors,
            mathStats = preview.mathStats
        )
    }

    /**
     * Delete any image files referenced ONLY by an abandoned (un-committed)
     * preview. Call from the ViewModel after the user cancels a preview.
     */
    fun discardPreviewImages(questions: List<QuestionEntity>) {
        val refs = questions.flatMap { imageRefs(it) }.toSet()
        refs.forEach { imageStore.delete(it) }
    }

    @Serializable
    private data class ImportDto(
        val content: String = "",
        val options: List<String> = emptyList(),
        val correctIndex: Int = -1,
        val subject: String? = null,
        val tags: String? = null,
        val difficulty: Int? = null
    )
}

/**
 * Compact result for the legacy single-call import path used by tests
 * and by feature_community_bank (PackImportResult was its own variant).
 */
data class ImportResult(
    val imported: Int,
    val skipped: Int,
    val errors: List<String>,
    val mathStats: MathStatsSnapshot = MathStatsSnapshot.EMPTY
)

/**
 * Map a stored entity back to the shuffler-domain Question. Dispatches on
 * [QuestionEntity.questionType] to produce the right subclass — keeps the
 * shuffler/PdfWriter from having to know about polymorphic JSON.
 */
private fun toDomain(idx: Int, e: QuestionEntity): Question {
    val id = e.id.toInt().takeIf { it > 0 } ?: (idx + 1)
    val needs = vn.chambai.feature.pdf.engine.QuestionExtractor.NEEDS_REVIEW_TAG in e.tags
    val structure = e.decodeStructure()
    val answer = e.decodeAnswer()
    return when (structure) {
        is QuestionStructure.SingleChoice -> Question.SingleChoice(
            id = id,
            content = e.content,
            options = structure.options,
            correctIndex = (answer as? QuestionAnswer.SingleIndex)?.index ?: 0,
            difficulty = e.difficulty,
            needsReview = needs
        )
        is QuestionStructure.MultiSelect -> Question.MultiSelect(
            id = id,
            content = e.content,
            options = structure.options,
            correctIndices = (answer as? QuestionAnswer.MultiIndex)?.indices ?: emptySet(),
            difficulty = e.difficulty,
            needsReview = needs
        )
        is QuestionStructure.TrueFalseGroup -> Question.TrueFalseGroup(
            id = id,
            content = e.content,
            subStatements = structure.subStatements,
            truthValues = (answer as? QuestionAnswer.TrueFalseList)?.truthValues
                ?: List(structure.subStatements.size) { false },
            difficulty = e.difficulty,
            needsReview = needs
        )
        is QuestionStructure.ShortNumeric -> Question.ShortNumeric(
            id = id,
            content = e.content,
            digitCount = structure.digitCount,
            allowNegative = structure.allowNegative,
            correctValue = (answer as? QuestionAnswer.NumericValue)?.value ?: "",
            difficulty = e.difficulty,
            needsReview = needs
        )
        is QuestionStructure.ShortAlpha -> Question.ShortAlpha(
            id = id,
            content = e.content,
            charCount = structure.charCount,
            correctValue = (answer as? QuestionAnswer.AlphaValue)?.value ?: "",
            difficulty = e.difficulty,
            needsReview = needs
        )
        is QuestionStructure.Essay -> Question.Essay(
            id = id,
            content = e.content,
            lineCount = structure.lineCount,
            difficulty = e.difficulty,
            needsReview = needs
        )
        is QuestionStructure.Matching -> Question.Matching(
            id = id,
            content = e.content,
            leftItems = structure.leftItems,
            rightItems = structure.rightItems,
            correctPairs = (answer as? QuestionAnswer.PairsAnswer)?.pairs ?: emptyMap(),
            difficulty = e.difficulty,
            needsReview = needs
        )
        is QuestionStructure.Ordering -> Question.Ordering(
            id = id,
            content = e.content,
            items = structure.items,
            correctSequence = (answer as? QuestionAnswer.SequenceAnswer)?.order
                ?: structure.items.indices.toList(),
            difficulty = e.difficulty,
            needsReview = needs
        )
    }
}
