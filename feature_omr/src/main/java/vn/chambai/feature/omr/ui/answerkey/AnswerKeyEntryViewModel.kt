package vn.chambai.feature.omr.ui.answerkey

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import vn.chambai.feature.omr.data.OmrRepository
import vn.chambai.feature.phieu.data.CustomPhieuRepository
import vn.chambai.feature.phieu.matcher.PhieuMatchReport
import vn.chambai.feature.phieu.matcher.PhieuMatcher
import vn.chambai.feature.phieu.model.PhieuLibrary
import vn.chambai.feature.phieu.model.PhieuTemplate

/**
 * Holds the in-progress answer key being edited. The UI is mostly a 50-row
 * list of A/B/C/D radio groups, so we store the partial map and let the
 * teacher fill it in any order.
 */
class AnswerKeyEntryViewModel(app: Application) : AndroidViewModel(app) {

    private val repo = OmrRepository(app)
    private val customPhieuRepo = CustomPhieuRepository(app)

    private val _state = MutableStateFlow(EntryState())
    val state: StateFlow<EntryState> = _state.asStateFlow()

    /** Built-in + user-custom phiếu templates, for the picker dropdown. */
    val phieuTemplates: List<PhieuTemplate>
        get() = PhieuLibrary.all + customPhieuRepo.items.value

    fun loadFor(id: Long?) {
        if (id == null || id == 0L) {
            _state.value = EntryState()
            return
        }
        viewModelScope.launch {
            val key = repo.getAnswerKey(id) ?: return@launch
            // Bring along the entity for title/subject — repo returns AnswerKey only,
            // so we pull the entity directly via Dao through ChamBaiDatabase.
            val entity = vn.chambai.core.data.ChamBaiDatabase
                .get(getApplication()).answerKeyDao().byId(id) ?: return@launch
            _state.update {
                EntryState(
                    editingId = id,
                    title = entity.examTitle,
                    subject = entity.subject,
                    examCode = key.examCode,
                    answers = key.correctAnswers,
                    questionCount = entity.questionCount,
                    phieuTemplateId = entity.phieuTemplateId
                )
            }
        }
    }

    fun setTitle(v: String) = _state.update { it.copy(title = v) }
    fun setSubject(v: String) = _state.update { it.copy(subject = v) }
    fun setExamCode(v: String) = _state.update {
        it.copy(examCode = v.filter { c -> c.isDigit() }.take(4))
    }
    fun setQuestionCount(n: Int) = _state.update { it.copy(questionCount = n.coerceIn(1, 200)) }

    fun setPhieuTemplate(id: String?) = _state.update { it.copy(phieuTemplateId = id) }

    fun setAnswer(question: Int, option: Char?) {
        _state.update { st ->
            val newMap = st.answers.toMutableMap()
            if (option == null) newMap.remove(question) else newMap[question] = option
            st.copy(answers = newMap)
        }
    }

    fun clearAll() = _state.update { it.copy(answers = emptyMap()) }

    /** Synchronous check used by the picker dialog to badge each row. */
    fun checkTemplate(templateId: String?): PhieuMatchReport? {
        val tid = templateId ?: return null
        val tpl = phieuTemplates.firstOrNull { it.id == tid } ?: return null
        val st = _state.value
        return PhieuMatcher.checkChars(tpl, st.questionCount, st.answers)
    }

    /** Live report for whatever template is currently selected. */
    val currentReport: StateFlow<PhieuMatchReport?> = state
        .map { st -> checkTemplate(st.phieuTemplateId) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Save is blocked when the chosen phiếu has any ERROR-level issue. */
    val canSave: StateFlow<Boolean> = currentReport
        .map { it?.hasError != true }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    fun save(onSaved: (id: Long) -> Unit) {
        val s = _state.value
        if (s.title.isBlank() || s.examCode.length != 4) {
            _state.update { it.copy(error = "Tên đề và mã đề (4 số) không được để trống") }
            return
        }
        // Block save when the currently picked phiếu is incompatible.
        if (currentReport.value?.hasError == true) {
            _state.update { it.copy(error = "Phiếu chọn không phù hợp với đáp án. Đổi phiếu khác hoặc bỏ chọn.") }
            return
        }
        viewModelScope.launch {
            val id = if (s.editingId != null) {
                repo.updateAnswerKey(
                    s.editingId, s.title, s.subject, s.examCode, s.answers, s.phieuTemplateId
                )
                s.editingId
            } else {
                repo.saveAnswerKey(
                    s.title, s.subject, s.examCode, s.answers, s.phieuTemplateId
                )
            }
            onSaved(id)
        }
    }

    data class EntryState(
        val editingId: Long? = null,
        val title: String = "",
        val subject: String = "Toán",
        val examCode: String = "",
        val questionCount: Int = 50,
        val answers: Map<Int, Char> = emptyMap(),
        val error: String? = null,
        /** Id of the phiếu template paired with this key (built-in or custom). */
        val phieuTemplateId: String? = null
    )
}
