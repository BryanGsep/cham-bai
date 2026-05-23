package vn.chambai.feature.omr.ui

import android.app.Application
import android.graphics.Bitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import vn.chambai.core.data.PhieuDescriptor
import vn.chambai.feature.omr.data.AnswerKeySummary
import vn.chambai.feature.omr.data.OmrRepository
import vn.chambai.feature.omr.data.TypedAnswerKey
import vn.chambai.feature.phieu.matcher.PhieuMatchReport
import vn.chambai.feature.phieu.matcher.PhieuMatcher
import vn.chambai.feature.omr.model.GradingResult
import vn.chambai.feature.omr.opencv.Grader
import vn.chambai.feature.omr.opencv.HeaderOcr
import vn.chambai.feature.omr.opencv.OmrPipeline
import vn.chambai.feature.omr.opencv.OpenCvLoader
import vn.chambai.feature.omr.opencv.SheetTemplate
import vn.chambai.feature.phieu.data.CustomPhieuRepository
import vn.chambai.feature.phieu.engine.PhieuPdfGenerator
import vn.chambai.feature.phieu.model.PhieuLibrary
import vn.chambai.feature.phieu.model.PhieuTemplate

/**
 * Top-level ViewModel for the OMR scan flow:
 *   1. Teacher picks an existing AnswerKey from the saved list.
 *   2. Camera captures a bitmap.
 *   3. We run the pipeline + grade against the picked key.
 *   4. Save the result to history.
 */
class OmrViewModel(app: Application) : AndroidViewModel(app) {

    private val repo = OmrRepository(app)
    private val customPhieuRepo = CustomPhieuRepository(app)
    private val headerOcr = HeaderOcr()

    val savedKeys: StateFlow<List<AnswerKeySummary>> =
        repo.observeAnswerKeys()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _selectedKeyId = MutableStateFlow<Long?>(null)
    val selectedKeyId: StateFlow<Long?> = _selectedKeyId.asStateFlow()

    /** Phiếu template chosen for the current scan — prefilled from the key, override-able. */
    private val _selectedTemplateId = MutableStateFlow<String?>(null)
    val selectedTemplateId: StateFlow<String?> = _selectedTemplateId.asStateFlow()

    /** Built-in + custom templates the teacher can pick from. */
    val phieuTemplates: List<PhieuTemplate>
        get() = PhieuLibrary.all + customPhieuRepo.items.value

    private val _state = MutableStateFlow<OmrUiState>(OmrUiState.Idle)
    val state: StateFlow<OmrUiState> = _state.asStateFlow()

    /** Typed snapshot of the selected key — drives compatibility checks. */
    private val _typedKey = MutableStateFlow<TypedAnswerKey?>(null)

    /**
     * Live mismatch report for (selected key × selected template). Null when
     * either side is missing or the report would be empty.
     */
    val currentReport: StateFlow<PhieuMatchReport?> =
        combine(_typedKey, _selectedTemplateId) { tk, tid ->
            if (tk == null || tid == null) null
            else phieuTemplates.firstOrNull { it.id == tid }
                ?.let { PhieuMatcher.check(it, tk.questionCount, tk.answers) }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /**
     * Synchronous check for a candidate template against the currently loaded
     * key — used by the picker dialog to badge each row.
     */
    fun checkTemplate(templateId: String): PhieuMatchReport? {
        val tk = _typedKey.value ?: return null
        val tpl = phieuTemplates.firstOrNull { it.id == templateId } ?: return null
        return PhieuMatcher.check(tpl, tk.questionCount, tk.answers)
    }

    /**
     * Capture is disabled when there's no key/template or when the current
     * selection has ERROR-level mismatch issues. WARNING-level still allows.
     */
    val canCapture: StateFlow<Boolean> = combine(
        _selectedKeyId, _selectedTemplateId, currentReport
    ) { k, t, r -> k != null && t != null && r?.hasError != true }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    fun selectKey(id: Long?) {
        _selectedKeyId.value = id
        viewModelScope.launch {
            // Pre-fill template from the key's stored link (user can still override below).
            val linkedId = id?.let { repo.getPhieuTemplateId(it) }
            if (linkedId != null) _selectedTemplateId.value = linkedId
            // Load typed answers for compatibility checks.
            _typedKey.value = id?.let { repo.getAnswerKeyTyped(it) }
        }
    }

    fun selectTemplate(id: String?) { _selectedTemplateId.value = id }

    /**
     * Consecutive pipeline failures since the last success. The user stays on
     * the camera screen with a banner until this hits [MAX_TRANSIENT_FAILURES],
     * after which they get the full Error screen and the count resets.
     */
    private var failureStreak = 0
    private val MAX_TRANSIENT_FAILURES = 3

    fun processImage(bitmap: Bitmap) {
        val keyId = _selectedKeyId.value
        if (keyId == null) {
            _state.value = OmrUiState.Error("Vui lòng chọn đáp án trước khi chấm")
            return
        }
        val templateId = _selectedTemplateId.value
        if (templateId == null) {
            _state.value = OmrUiState.Error("Vui lòng chọn loại phiếu in trước khi chấm")
            return
        }
        viewModelScope.launch {
            _state.value = OmrUiState.Processing

            val ocr = runCatching { headerOcr.read(bitmap) }.getOrNull()

            val outcome = withContext(Dispatchers.Default) {
                runCatching {
                    if (!OpenCvLoader.ensureInitialized()) {
                        return@runCatching OmrUiState.Error("Không thể khởi tạo OpenCV")
                    }
                    val key = repo.getAnswerKey(keyId)
                        ?: return@runCatching OmrUiState.Error("Đáp án không còn tồn tại")

                    // Resolve descriptor from the picked template; this gives the
                    // scanner the bubble coordinates for any custom or built-in phiếu.
                    val descriptor = resolveDescriptor(templateId)
                        ?: return@runCatching OmrUiState.Error(
                            "Không đọc được layout phiếu — chọn lại loại phiếu khác"
                        )
                    val sheetTemplate = SheetTemplate.FromDescriptor(descriptor)
                    val pipeline = OmrPipeline(sheetTemplate)

                    val pipelineOutcome = pipeline.process(bitmap)
                    val bubbles = when (pipelineOutcome) {
                        is vn.chambai.feature.omr.opencv.PipelineResult.Success ->
                            pipelineOutcome.bubbles
                        is vn.chambai.feature.omr.opencv.PipelineResult.Failed -> {
                            val msg = when (pipelineOutcome.reason) {
                                vn.chambai.feature.omr.opencv.FailureReason.SheetNotFound ->
                                    "Không nhận diện được phiếu — hãy giữ máy yên với 4 góc rõ"
                                vn.chambai.feature.omr.opencv.FailureReason.AnchorMarkersMissing ->
                                    "Phiếu nghiêng hoặc cắt thiếu — căn lại 4 góc đen"
                            }
                            failureStreak++
                            return@runCatching if (failureStreak >= MAX_TRANSIENT_FAILURES) {
                                val finalMsg = msg + ". Đã thử $failureStreak lần — kiểm tra lại phiếu và ánh sáng."
                                failureStreak = 0
                                OmrUiState.Error(finalMsg)
                            } else {
                                OmrUiState.TransientFailure(msg, failureStreak)
                            }
                        }
                    }
                    val ocrCode = ocr?.examCode?.takeIf { it.isNotBlank() }
                    if (ocrCode == null) {
                        // OCR couldn't read mã đề — pause and ask user.
                        return@runCatching OmrUiState.NeedManualExamCode(
                            pendingBubbles = bubbles,
                            studentId = ocr?.studentId.orEmpty(),
                            suggestedCode = key.examCode
                        )
                    }
                    val student = Grader.extractAnswers(
                        bubbles,
                        examCode = ocrCode,
                        studentId = ocr?.studentId.orEmpty()
                    )
                    val result = Grader.grade(student, key)
                    failureStreak = 0

                    repo.saveGrading(
                        answerKeyId = keyId,
                        studentId = student.studentId,
                        result = result,
                        examCode = student.examCode
                    )

                    OmrUiState.Done(result)
                }.getOrElse { OmrUiState.Error(it.message ?: "Lỗi không xác định") }
            }
            _state.value = outcome
        }
    }

    /**
     * Continue grading after the teacher manually enters the mã đề. Called
     * from the [OmrUiState.NeedManualExamCode] dialog.
     */
    fun provideManualExamCode(examCode: String) {
        val pending = _state.value as? OmrUiState.NeedManualExamCode ?: return
        val keyId = _selectedKeyId.value ?: return
        viewModelScope.launch {
            _state.value = OmrUiState.Processing
            val key = repo.getAnswerKey(keyId) ?: run {
                _state.value = OmrUiState.Error("Đáp án không còn tồn tại")
                return@launch
            }
            val student = Grader.extractAnswers(
                pending.pendingBubbles,
                examCode = examCode,
                studentId = pending.studentId
            )
            val result = Grader.grade(student, key)
            repo.saveGrading(
                answerKeyId = keyId,
                studentId = student.studentId,
                result = result,
                examCode = student.examCode
            )
            _state.value = OmrUiState.Done(result)
        }
    }

    /**
     * Resolve a phiếu template id to its [PhieuDescriptor]. Tries the sidecar
     * JSON cache first (cheap), then falls back to regenerating via
     * [PhieuPdfGenerator] which guarantees descriptor and PDF stay in sync.
     */
    private fun resolveDescriptor(templateId: String): PhieuDescriptor? {
        val template = (PhieuLibrary.all + customPhieuRepo.items.value)
            .firstOrNull { it.id == templateId } ?: return null

        // Sidecar JSON written by PdfPreviewScreen when phiếu is first generated.
        val sidecar = java.io.File(
            getApplication<Application>().cacheDir, "${template.id}.descriptor.json"
        )
        if (sidecar.exists()) {
            runCatching { return PhieuDescriptor.fromJson(sidecar.readText()) }
        }
        // Regenerate on demand — bonus: produces a fresh PDF in the cache too.
        return runCatching {
            PhieuPdfGenerator.generateWithDescriptor(getApplication(), template).descriptor.also {
                sidecar.writeText(it.toJson())
            }
        }.getOrNull()
    }

    override fun onCleared() {
        super.onCleared()
        headerOcr.close()
    }

    fun reset() {
        _state.value = OmrUiState.Idle
        failureStreak = 0
    }
}

sealed class OmrUiState {
    data object Idle : OmrUiState()
    data object Processing : OmrUiState()
    data class Done(val result: GradingResult) : OmrUiState()
    data class Error(val message: String) : OmrUiState()

    /**
     * Pipeline failed but the user can retry. Camera stays open with a yellow
     * banner showing the reason and which attempt we're on (e.g. 2/3).
     */
    data class TransientFailure(val message: String, val attempt: Int) : OmrUiState()

    /**
     * Scanner read everything except the mã đề (OCR returned empty, no
     * confident bubble reading). UI prompts the teacher to type it manually;
     * grading continues from [pendingBubbles].
     */
    data class NeedManualExamCode(
        val pendingBubbles: List<vn.chambai.feature.omr.model.DetectedBubble>,
        val studentId: String,
        val suggestedCode: String   // typically the answer key's examCode
    ) : OmrUiState()
}
