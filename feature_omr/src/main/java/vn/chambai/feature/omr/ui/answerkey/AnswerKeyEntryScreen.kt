package vn.chambai.feature.omr.ui.answerkey

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import vn.chambai.core.ui.components.dismissKeyboardOnTap
import vn.chambai.feature.phieu.matcher.PhieuMatchReport
import vn.chambai.feature.phieu.ui.match.PhieuMismatchBadge
import vn.chambai.feature.phieu.ui.match.PhieuMismatchConfirmDialog
import vn.chambai.feature.phieu.ui.match.PhieuMismatchReportCard

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnswerKeyEntryScreen(
    editingId: Long? = null,
    onBack: () -> Unit,
    onSaved: (Long) -> Unit,
    viewModel: AnswerKeyEntryViewModel = viewModel()
) {
    val state by viewModel.state.collectAsState()
    val currentReport by viewModel.currentReport.collectAsState()
    val canSave by viewModel.canSave.collectAsState()
    val snackHost = remember { SnackbarHostState() }
    val focusManager = LocalFocusManager.current

    LaunchedEffect(editingId) { viewModel.loadFor(editingId) }
    LaunchedEffect(state.error) {
        state.error?.let { snackHost.showSnackbar(it) }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(if (state.editingId != null) "Sửa đáp án" else "Tạo đáp án mới")
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Quay lại")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    titleContentColor = MaterialTheme.colorScheme.onPrimary,
                    navigationIconContentColor = MaterialTheme.colorScheme.onPrimary
                )
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { viewModel.save(onSaved) },
                containerColor = if (canSave)
                    MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.outline
            ) {
                Icon(Icons.Default.Save, "Lưu")
            }
        },
        snackbarHost = { SnackbarHost(snackHost) }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .dismissKeyboardOnTap(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Thông tin đề", fontWeight = FontWeight.SemiBold)
                        OutlinedTextField(
                            value = state.title,
                            onValueChange = viewModel::setTitle,
                            label = { Text("Tên đề (vd: Toán THPT QG 2026 - Đề 1)") },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = state.subject,
                                onValueChange = viewModel::setSubject,
                                label = { Text("Môn") },
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = state.examCode,
                                onValueChange = viewModel::setExamCode,
                                label = { Text("Mã đề (4 số)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(1f)
                            )
                        }
                        OutlinedTextField(
                            value = state.questionCount.toString(),
                            onValueChange = { v ->
                                viewModel.setQuestionCount(v.toIntOrNull() ?: state.questionCount)
                            },
                            label = { Text("Số câu hỏi") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.fillMaxWidth()
                        )
                        PhieuTemplatePicker(
                            templates = viewModel.phieuTemplates,
                            selectedId = state.phieuTemplateId,
                            onSelect = viewModel::setPhieuTemplate,
                            templateReportFor = viewModel::checkTemplate
                        )
                        currentReport?.takeIf { !it.isClean }?.let { rpt ->
                            Spacer(Modifier.height(4.dp))
                            PhieuMismatchReportCard(report = rpt)
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Đáp án (${state.answers.size}/${state.questionCount})",
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        "Xoá hết",
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.clickable { viewModel.clearAll() }
                    )
                }
            }

            items((1..state.questionCount).toList(), key = { it }) { q ->
                QuestionRow(
                    questionNumber = q,
                    selected = state.answers[q],
                    onSelect = { opt ->
                        focusManager.clearFocus()
                        viewModel.setAnswer(q, opt)
                    }
                )
            }

            item { Spacer(Modifier.height(80.dp)) } // FAB clearance
        }
    }
}

@Composable
private fun QuestionRow(
    questionNumber: Int,
    selected: Char?,
    onSelect: (Char?) -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "Câu $questionNumber",
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.width(64.dp)
            )
            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf('A', 'B', 'C', 'D').forEach { opt ->
                    OptionBubble(
                        letter = opt,
                        selected = selected == opt,
                        onClick = {
                            onSelect(if (selected == opt) null else opt)
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun PhieuTemplatePicker(
    templates: List<vn.chambai.feature.phieu.model.PhieuTemplate>,
    selectedId: String?,
    onSelect: (String?) -> Unit,
    templateReportFor: (String) -> PhieuMatchReport?
) {
    var showPicker by remember { mutableStateOf(false) }
    var pendingConfirm by remember {
        mutableStateOf<vn.chambai.feature.phieu.model.PhieuTemplate?>(null)
    }
    val current = templates.firstOrNull { it.id == selectedId }
    Card(
        modifier = Modifier.fillMaxWidth().clickable { showPicker = true },
        shape = RoundedCornerShape(8.dp)
    ) {
        Column(Modifier.padding(12.dp)) {
            Text(
                "Loại phiếu in",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
            )
            Text(
                current?.title ?: "Bấm để chọn (${templates.size} mẫu) — bỏ qua nếu chấm sẽ hỏi",
                fontWeight = FontWeight.SemiBold
            )
        }
    }
    if (showPicker) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showPicker = false },
            title = { Text("Chọn mẫu phiếu (${templates.size})") },
            text = {
                LazyColumn(
                    modifier = Modifier.heightIn(max = 480.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth().clickable {
                                onSelect(null); showPicker = false
                            }
                        ) {
                            Text(
                                "(Bỏ chọn — chấm sẽ hỏi)",
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                    items(templates, key = { it.id }) { t ->
                        val report = templateReportFor(t.id)
                        Card(
                            modifier = Modifier.fillMaxWidth().clickable {
                                if (report != null && report.hasError) {
                                    pendingConfirm = t
                                } else {
                                    onSelect(t.id); showPicker = false
                                }
                            }
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(t.title, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        "${t.format} · ${t.questionCount} câu",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                                    )
                                }
                                PhieuMismatchBadge(report = report)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                androidx.compose.material3.TextButton(
                    onClick = { showPicker = false }
                ) { Text("Đóng") }
            }
        )
    }
    pendingConfirm?.let { t ->
        val report = templateReportFor(t.id) ?: return@let
        PhieuMismatchConfirmDialog(
            template = t,
            report = report,
            onConfirm = {
                onSelect(t.id)
                pendingConfirm = null
                showPicker = false
            },
            onDismiss = { pendingConfirm = null }
        )
    }
}

@Composable
private fun OptionBubble(letter: Char, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(CircleShape)
            .background(
                if (selected) MaterialTheme.colorScheme.primary
                else Color.Transparent
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            letter.toString(),
            color = if (selected) MaterialTheme.colorScheme.onPrimary
                    else MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.Bold
        )
    }
}
