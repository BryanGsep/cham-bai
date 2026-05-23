package vn.chambai.feature.pdf.ui

import android.app.Application
import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import vn.chambai.core.data.AnswerKeyEntity
import vn.chambai.core.data.ChamBaiDatabase
import vn.chambai.core.data.QuestionFolderEntity
import vn.chambai.feature.pdf.data.ExamRepository
import vn.chambai.feature.pdf.data.MatrixSnapshot
import vn.chambai.feature.pdf.data.QuestionBankRepository
import vn.chambai.feature.pdf.data.ShuffleConfigSnapshot
import vn.chambai.feature.pdf.engine.AnswerKeyPdfWriter
import vn.chambai.feature.pdf.engine.BuildResult
import vn.chambai.feature.pdf.engine.DifficultyMatrix
import vn.chambai.feature.pdf.engine.MatrixShuffler
import vn.chambai.feature.pdf.engine.PdfWriter
import vn.chambai.feature.pdf.engine.Shuffler
import vn.chambai.feature.pdf.model.ExamVariant
import vn.chambai.feature.pdf.model.Question
import vn.chambai.feature.pdf.model.ShuffleConfig
import java.io.File

/**
 * Drives the PDF-generation screen. Two modes:
 *   - Uniform: pull all questions, run the basic Shuffler. Simple, fast.
 *   - Matrix:  pick questions to satisfy a difficulty distribution. Useful
 *              for tests that need to mirror the BGD ma trận structure.
 *
 * Matrix mode can fail with [GenState.Insufficient] when the bank doesn't
 * have enough questions in a given difficulty level — the UI shows which
 * level is short so the teacher knows what to add.
 */
class PdfGeneratorViewModel(app: Application) : AndroidViewModel(app) {

    private val repo = QuestionBankRepository(app)
    private val examRepo = ExamRepository(app)
    private val answerKeyDao = ChamBaiDatabase.get(app).answerKeyDao()

    // Exam-level metadata captured before generating (ExamPaper grouping).
    private val _examTitle = MutableStateFlow("Đề kiểm tra")
    val examTitle: StateFlow<String> = _examTitle.asStateFlow()

    private val _examSubject = MutableStateFlow("Khác")
    val examSubject: StateFlow<String> = _examSubject.asStateFlow()

    private val _phieuTemplateId = MutableStateFlow<String?>(null)
    val phieuTemplateId: StateFlow<String?> = _phieuTemplateId.asStateFlow()

    private val _createdExamId = MutableStateFlow<Long?>(null)
    val createdExamId: StateFlow<Long?> = _createdExamId.asStateFlow()

    fun setExamTitle(v: String) { _examTitle.value = v }
    fun setExamSubject(v: String) { _examSubject.value = v }
    fun setPhieuTemplate(id: String?) { _phieuTemplateId.value = id }
    fun consumeCreatedExamId() { _createdExamId.value = null }

    /** Explicit cart of question IDs picked from the bank. */
    private val _cartIds = MutableStateFlow<Set<Long>>(emptySet())
    val cartIds: StateFlow<Set<Long>> = _cartIds.asStateFlow()
    fun setCartIds(ids: Set<Long>) { _cartIds.value = ids }

    /** Past exam variants (mã đề + đáp án) persisted to DB — survives app restart. */
    val recentExams: StateFlow<List<AnswerKeyEntity>> =
        answerKeyDao.observeRecent(50)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val questionCount: StateFlow<Int> =
        repo.observeCount()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val folders: StateFlow<List<QuestionFolderEntity>> =
        repo.observeFolders()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Set of folder ids chosen as the question pool. `null` ⇒ uncategorised. Empty ⇒ use the full bank. */
    private val _selectedFolders = MutableStateFlow<Set<Long?>>(emptySet())
    val selectedFolders: StateFlow<Set<Long?>> = _selectedFolders.asStateFlow()

    /** Pool size from current folder selection. Updates reactively. */
    val poolCount: StateFlow<Int> =
        kotlinx.coroutines.flow.combine(_selectedFolders, repo.observeFolderCounts()) { sel, counts ->
            if (sel.isEmpty()) counts.sumOf { it.cnt }
            else counts.filter { it.folderId in sel }.sumOf { it.cnt }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    /** Target question count per variant. 0 = use the whole pool. */
    private val _targetCount = MutableStateFlow(0)
    val targetCount: StateFlow<Int> = _targetCount.asStateFlow()

    fun toggleFolder(id: Long?) {
        val cur = _selectedFolders.value
        _selectedFolders.value = if (id in cur) cur - id else cur + id
    }

    fun clearFolderSelection() { _selectedFolders.value = emptySet() }

    fun setTargetCount(n: Int) { _targetCount.value = n.coerceAtLeast(0) }

    private val _config = MutableStateFlow(ShuffleConfig(variantCount = 4))
    val config: StateFlow<ShuffleConfig> = _config.asStateFlow()

    private val _mode = MutableStateFlow(Mode.Uniform)
    val mode: StateFlow<Mode> = _mode.asStateFlow()

    /** Custom matrix the teacher edits in the UI. Defaults to BALANCED_50. */
    private val _matrix = MutableStateFlow(DifficultyMatrix.BALANCED_50)
    val matrix: StateFlow<DifficultyMatrix> = _matrix.asStateFlow()

    private val _state = MutableStateFlow<GenState>(GenState.Idle)
    val state: StateFlow<GenState> = _state.asStateFlow()

    /** When non-null: number of questions tagged needs-review awaiting user confirmation before generation. */
    private val _needsReviewWarning = MutableStateFlow<Int?>(null)
    val needsReviewWarning: StateFlow<Int?> = _needsReviewWarning.asStateFlow()

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val events = _events.asSharedFlow()

    fun setVariantCount(n: Int) = _config.update { it.copy(variantCount = n.coerceIn(1, 99)) }
    fun setShuffleQuestions(b: Boolean) = _config.update { it.copy(shuffleQuestions = b) }
    fun setShuffleOptions(b: Boolean) = _config.update { it.copy(shuffleOptions = b) }

    fun setMode(m: Mode) { _mode.value = m }

    fun setMatrixLevel(level: Int, count: Int) {
        _matrix.update { current ->
            val newMap = current.perLevel.toMutableMap()
            if (count <= 0) newMap.remove(level) else newMap[level] = count
            DifficultyMatrix(newMap)
        }
    }

    fun applyPreset(preset: DifficultyMatrix) { _matrix.value = preset }

    /**
     * Snapshot the question pool, applying:
     *   1. Folder filter (if any folders are selected)
     *   2. Random sampling (if [targetCount] > 0 and < pool.size)
     *
     * Sampling uses [ShuffleConfig.seed] so the same configuration produces
     * the same pool deterministically — important for reproducing a lost
     * variant from the seed alone.
     */
    private suspend fun resolvePool(): List<Question> {
        val all = repo.observeAsDomain().first()
        val cart = _cartIds.value
        val folderSel = _selectedFolders.value
        val filtered = when {
            // Explicit cart wins
            cart.isNotEmpty() -> {
                val keep = cart.map { it.toInt() }.toSet()
                all.filter { it.id in keep }
            }
            folderSel.isNotEmpty() -> {
                val entities = repo.questionsInFolders(folderSel.toList())
                val keptIds = entities.map { it.id.toInt() }.toSet()
                all.filter { it.id in keptIds }
            }
            else -> all
        }
        val target = _targetCount.value
        if (target <= 0 || target >= filtered.size) return filtered
        val rng = kotlin.random.Random(_config.value.seed)
        return filtered.shuffled(rng).take(target)
    }

    fun generate() {
        viewModelScope.launch {
            val questions = resolvePool()
            if (questions.isEmpty()) {
                _events.emit(
                    if (_selectedFolders.value.isEmpty()) "Ngân hàng chưa có câu hỏi nào — import trước"
                    else "Nhóm đã chọn không có câu hỏi nào"
                )
                return@launch
            }
            val pendingCount = questions.count { it.needsReview }
            if (pendingCount > 0) {
                // Block to surface a warning dialog — user must confirm.
                _needsReviewWarning.value = pendingCount
                return@launch
            }
            runGeneration(questions)
        }
    }

    fun confirmGenerateDespiteReview() {
        _needsReviewWarning.value = null
        viewModelScope.launch {
            val questions = resolvePool()
            runGeneration(questions)
        }
    }

    fun dismissNeedsReviewWarning() {
        _needsReviewWarning.value = null
    }

    private suspend fun runGeneration(questions: List<Question>) {
        _state.value = GenState.Working
        val outcome = withContext(Dispatchers.Default) {
                runCatching {
                    val variants = when (_mode.value) {
                        Mode.Uniform -> Shuffler.generate(questions, _config.value)
                        Mode.Matrix -> {
                            when (val r = MatrixShuffler.build(questions, _matrix.value, _config.value)) {
                                is BuildResult.Success -> r.variants
                                is BuildResult.Insufficient ->
                                    return@runCatching GenState.Insufficient(r.missing)
                            }
                        }
                    }
                    val title = _examTitle.value.trim().ifEmpty { "Đề kiểm tra" }
                    val subject = _examSubject.value.trim().ifEmpty { "Khác" }
                    val writer = PdfWriter(getApplication())
                    val files = variants.map { v -> writer.write(v, questions, title = title) }
                    val examPaperId = createExamPaper(title, subject)
                    persistVariants(variants, files, title, subject, examPaperId)
                    _createdExamId.value = examPaperId
                    GenState.Done(files)
                }.getOrElse { GenState.Error(it.message ?: "Lỗi không xác định") }
            }
            _state.value = outcome
            when (outcome) {
                is GenState.Done -> _events.emit("Đã tạo ${outcome.files.size} mã đề")
                is GenState.Error -> _events.emit(outcome.message)
                is GenState.Insufficient -> {
                    val missText = outcome.missing.entries.joinToString(", ") { "Mức ${it.key}: thiếu ${it.value}" }
                    _events.emit("Ngân hàng không đủ — $missText")
                }
                else -> {}
            }
    }

    fun reset() { _state.value = GenState.Idle }

    /**
     * Persist each generated variant to `answer_keys`. Run on Default
     * dispatcher inside [runGeneration] — the DAO insert moves to Room's
     * own executor automatically.
     */
    private suspend fun persistVariants(
        variants: List<ExamVariant>,
        pdfFiles: List<File>,
        title: String,
        subject: String,
        examPaperId: Long?
    ) {
        val now = System.currentTimeMillis()
        val templateId = _phieuTemplateId.value
        variants.zip(pdfFiles).forEach { (v, file) ->
            answerKeyDao.insert(
                AnswerKeyEntity(
                    examTitle = title,
                    examCode = v.code,
                    subject = subject,
                    questionCount = v.answerKey.size,
                    correctAnswersJson = AnswerKeyEntity.encodeAnswers(v.answerKey),
                    createdAt = now,
                    examPdfPath = file.absolutePath,
                    needsReviewJson = AnswerKeyEntity.encodeNeedsReview(v.needsReviewPositions),
                    phieuTemplateId = templateId,
                    examPaperId = examPaperId
                )
            )
        }
    }

    /**
     * Snapshot the current generation config into an [ExamPaperEntity] so the
     * "Tạo lại"/"Tạo thêm" workflows can rerun the same shuffler later.
     */
    private suspend fun createExamPaper(title: String, subject: String): Long {
        val config = _config.value
        val mode = if (_mode.value == Mode.Uniform) "uniform" else "matrix"
        val snap = ShuffleConfigSnapshot(
            mode = mode,
            variantCount = config.variantCount,
            shuffleQuestions = config.shuffleQuestions,
            shuffleOptions = config.shuffleOptions,
            seed = config.seed,
            targetCount = _targetCount.value
        )
        val matrixSnap = if (_mode.value == Mode.Matrix)
            MatrixSnapshot(_matrix.value.perLevel) else null
        val cart = _cartIds.value
        return examRepo.createExam(
            title = title,
            subject = subject,
            phieuTemplateId = _phieuTemplateId.value,
            questionCount = if (cart.isNotEmpty()) cart.size
                else if (_targetCount.value > 0) _targetCount.value
                else _poolCountSnapshot(),
            folderIds = if (cart.isEmpty()) _selectedFolders.value.toList() else emptyList(),
            questionIds = cart.toList(),
            shuffleConfig = snap,
            matrix = matrixSnap
        )
    }

    private fun _poolCountSnapshot(): Int = poolCount.value

    /** Open the exam PDF for a saved variant; surface event if file is gone. */
    fun openExam(context: Context, entity: AnswerKeyEntity) {
        val path = entity.examPdfPath
        if (path == null) {
            viewModelScope.launch { _events.emit("Đề chưa có file PDF — tạo lại để xem") }
            return
        }
        val file = File(path)
        if (!file.exists()) {
            viewModelScope.launch { _events.emit("File đề đã bị xoá — tạo lại để xem") }
            return
        }
        view(context, file)
    }

    /** Generate (on demand) a standalone answer-key PDF and open it. */
    fun openAnswerKey(context: Context, entity: AnswerKeyEntity) {
        viewModelScope.launch {
            val file = withContext(Dispatchers.Default) {
                runCatching { AnswerKeyPdfWriter.write(context, entity) }.getOrNull()
            }
            if (file == null) {
                _events.emit("Không tạo được file đáp án")
                return@launch
            }
            view(context, file)
        }
    }

    fun deleteRecent(entity: AnswerKeyEntity) {
        viewModelScope.launch {
            entity.examPdfPath?.let { runCatching { File(it).delete() } }
            answerKeyDao.delete(entity)
        }
    }

    /** Update mutable metadata on a saved variant (mã đề + tiêu đề). */
    fun updateRecentMetadata(entity: AnswerKeyEntity, newCode: String, newTitle: String) {
        viewModelScope.launch {
            answerKeyDao.update(
                entity.copy(
                    examCode = newCode.trim().ifEmpty { entity.examCode },
                    examTitle = newTitle.trim().ifEmpty { entity.examTitle }
                )
            )
            _events.emit("Đã cập nhật mã đề")
        }
    }

    /**
     * Copy an external PDF chosen via the file picker into our managed
     * `filesDir/exams/` directory and link it to [entity]. The original is
     * left untouched; we own the imported copy.
     */
    fun linkExternalPdf(context: Context, entity: AnswerKeyEntity, uri: android.net.Uri) {
        viewModelScope.launch {
            val saved = withContext(Dispatchers.Default) {
                runCatching {
                    val dir = File(getApplication<Application>().filesDir, "exams").apply { mkdirs() }
                    val dst = File(dir, "linked_${entity.examCode}_${System.currentTimeMillis()}.pdf")
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        java.io.FileOutputStream(dst).use { out -> input.copyTo(out) }
                    } ?: error("Không đọc được file")
                    dst.absolutePath
                }.getOrNull()
            }
            if (saved == null) {
                _events.emit("Không liên kết được file PDF")
                return@launch
            }
            // Delete the previous linked file (if any) before swapping.
            entity.examPdfPath?.let { old ->
                if (old != saved) runCatching { File(old).delete() }
            }
            answerKeyDao.update(entity.copy(examPdfPath = saved))
            _events.emit("Đã liên kết file đề")
        }
    }

    fun unlinkPdf(entity: AnswerKeyEntity) {
        viewModelScope.launch {
            entity.examPdfPath?.let { runCatching { File(it).delete() } }
            answerKeyDao.update(entity.copy(examPdfPath = null))
            _events.emit("Đã gỡ liên kết file đề")
        }
    }

    fun share(context: Context, files: List<File>) {
        val uris = ArrayList<android.net.Uri>(
            files.map { f ->
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", f)
            }
        )
        val intent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = "application/pdf"
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
            putExtra(Intent.EXTRA_SUBJECT, "Đề kiểm tra")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(intent, "Chia sẻ đề"))
    }

    /** Opens a single generated PDF in the system PDF viewer. */
    fun view(context: Context, file: File) {
        val uri = FileProvider.getUriForFile(
            context, "${context.packageName}.fileprovider", file
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/pdf")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val chooser = Intent.createChooser(intent, "Mở đề bằng…").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }

    enum class Mode { Uniform, Matrix }
}

sealed class GenState {
    data object Idle : GenState()
    data object Working : GenState()
    data class Done(val files: List<File>) : GenState()
    data class Error(val message: String) : GenState()
    data class Insufficient(val missing: Map<Int, Int>) : GenState()
}
