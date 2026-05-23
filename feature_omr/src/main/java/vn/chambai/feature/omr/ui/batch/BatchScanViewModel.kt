package vn.chambai.feature.omr.ui.batch

import android.app.Application
import android.graphics.Bitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import vn.chambai.feature.omr.data.AnswerKeySummary
import vn.chambai.feature.omr.data.OmrRepository
import vn.chambai.feature.omr.opencv.FailureReason
import vn.chambai.feature.omr.opencv.Grader
import vn.chambai.feature.omr.opencv.HeaderOcr
import vn.chambai.feature.omr.opencv.OmrPipeline
import vn.chambai.feature.omr.opencv.OpenCvLoader
import vn.chambai.feature.omr.opencv.PipelineResult

/**
 * Drives the "scan a stack of papers in one camera session" mode.
 *
 * Lifecycle:
 *   1. Teacher selects an answer key → [selectKey].
 *   2. Camera stays open. Each captured bitmap → [processSheet].
 *   3. Successful scans go into [results] for review at the end.
 *   4. [finish] closes the session; the UI navigates to the summary.
 *
 * Each scan is graded against the same key, so it's literally a loop
 * around the single-shot OMR flow. The big win is UX: no
 * back-out-and-retake-and-back-out trip per paper.
 */
class BatchScanViewModel(app: Application) : AndroidViewModel(app) {

    private val repo = OmrRepository(app)
    private val pipeline = OmrPipeline()
    private val headerOcr = HeaderOcr()

    val savedKeys: StateFlow<List<AnswerKeySummary>> =
        repo.observeAnswerKeys()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _selectedKeyId = MutableStateFlow<Long?>(null)
    val selectedKeyId: StateFlow<Long?> = _selectedKeyId.asStateFlow()

    private val _results = MutableStateFlow<List<BatchEntry>>(emptyList())
    val results: StateFlow<List<BatchEntry>> = _results.asStateFlow()

    private val _state = MutableStateFlow<BatchState>(BatchState.PickingKey)
    val state: StateFlow<BatchState> = _state.asStateFlow()

    fun selectKey(id: Long) {
        _selectedKeyId.value = id
        _state.value = BatchState.Scanning(processingNow = false)
    }

    fun processSheet(bitmap: Bitmap) {
        val keyId = _selectedKeyId.value ?: return
        viewModelScope.launch {
            _state.update { (it as? BatchState.Scanning)?.copy(processingNow = true) ?: it }

            val ocr = runCatching { headerOcr.read(bitmap) }.getOrNull()

            val outcome = withContext(Dispatchers.Default) {
                runCatching {
                    if (!OpenCvLoader.ensureInitialized()) {
                        return@runCatching BatchEntry.Failed("Không khởi tạo được OpenCV")
                    }
                    val key = repo.getAnswerKey(keyId)
                        ?: return@runCatching BatchEntry.Failed("Đáp án không còn tồn tại")

                    val pipelineResult = pipeline.process(bitmap)
                    val bubbles = when (pipelineResult) {
                        is PipelineResult.Success -> pipelineResult.bubbles
                        is PipelineResult.Failed -> {
                            val msg = when (pipelineResult.reason) {
                                FailureReason.SheetNotFound ->
                                    "Không nhận diện được phiếu"
                                FailureReason.AnchorMarkersMissing ->
                                    "Phiếu thiếu điểm neo"
                            }
                            return@runCatching BatchEntry.Failed(msg)
                        }
                    }

                    val student = Grader.extractAnswers(
                        bubbles,
                        examCode = ocr?.examCode?.takeIf { it.isNotBlank() } ?: key.examCode,
                        studentId = ocr?.studentId.orEmpty()
                    )
                    val grade = Grader.grade(student, key)
                    repo.saveGrading(
                        answerKeyId = keyId,
                        studentId = student.studentId,
                        result = grade,
                        examCode = student.examCode
                    )
                    BatchEntry.Success(
                        studentId = student.studentId,
                        examCode = student.examCode,
                        score = grade.score,
                        correctCount = grade.correctCount,
                        wrongCount = grade.wrongCount,
                        blankCount = grade.blankCount
                    )
                }.getOrElse { BatchEntry.Failed(it.message ?: "Lỗi không xác định") }
            }

            _results.update { it + outcome }
            _state.update { (it as? BatchState.Scanning)?.copy(processingNow = false) ?: it }
        }
    }

    fun finish() { _state.value = BatchState.Done(_results.value) }

    override fun onCleared() {
        super.onCleared()
        headerOcr.close()
    }
}

sealed class BatchState {
    data object PickingKey : BatchState()
    data class Scanning(val processingNow: Boolean) : BatchState()
    data class Done(val results: List<BatchEntry>) : BatchState()
}

sealed class BatchEntry {
    data class Success(
        val studentId: String,
        val examCode: String,
        val score: Float,
        val correctCount: Int,
        val wrongCount: Int,
        val blankCount: Int
    ) : BatchEntry()

    data class Failed(val message: String) : BatchEntry()
}
