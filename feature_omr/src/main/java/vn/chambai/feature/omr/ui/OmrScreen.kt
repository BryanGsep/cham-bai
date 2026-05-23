package vn.chambai.feature.omr.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.ui.text.input.KeyboardType
import vn.chambai.feature.omr.data.AnswerKeySummary
import vn.chambai.feature.omr.model.GradingResult
import vn.chambai.feature.phieu.matcher.PhieuMatchReport
import vn.chambai.feature.phieu.model.PhieuTemplate
import vn.chambai.feature.phieu.ui.match.PhieuMismatchBadge
import vn.chambai.feature.phieu.ui.match.PhieuMismatchConfirmDialog
import vn.chambai.feature.phieu.ui.match.PhieuMismatchReportCard

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OmrScreen(
    onBack: () -> Unit,
    onManageKeys: () -> Unit,
    onShowHistory: () -> Unit,
    viewModel: OmrViewModel = viewModel()
) {
    val context = LocalContext.current
    val state by viewModel.state.collectAsState()
    val savedKeys by viewModel.savedKeys.collectAsState()
    val selectedKeyId by viewModel.selectedKeyId.collectAsState()
    val selectedTemplateId by viewModel.selectedTemplateId.collectAsState()
    val currentReport by viewModel.currentReport.collectAsState()
    val phieuTemplates = remember { viewModel.phieuTemplates }
    val snackHost = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA)
                == PackageManager.PERMISSION_GRANTED
        )
    }
    var showCamera by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { granted ->
            hasCameraPermission = granted
            if (granted) showCamera = true
        }
    )

    // Hide camera when we land on a terminal state. Processing + TransientFailure
    // keep the camera up so the user can retake without an extra navigation.
    LaunchedEffect(state) {
        when (state) {
            is OmrUiState.Done,
            is OmrUiState.Error,
            is OmrUiState.NeedManualExamCode -> showCamera = false
            else -> { /* keep camera visible */ }
        }
    }
    val transientBanner = (state as? OmrUiState.TransientFailure)?.let {
        "${it.message} (${it.attempt}/3)"
    }

    if (showCamera && hasCameraPermission && selectedKeyId != null && selectedTemplateId != null) {
        CameraScreen(
            onClose = {
                showCamera = false
                viewModel.reset()
            },
            onCaptured = { bitmap -> viewModel.processImage(bitmap) },
            transientFailure = transientBanner
        )
        return
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Chấm trắc nghiệm") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Quay lại")
                    }
                },
                actions = {
                    IconButton(onClick = onShowHistory) {
                        Icon(Icons.Default.History, "Lịch sử")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    titleContentColor = MaterialTheme.colorScheme.onPrimary,
                    navigationIconContentColor = MaterialTheme.colorScheme.onPrimary,
                    actionIconContentColor = MaterialTheme.colorScheme.onPrimary
                )
            )
        },
        snackbarHost = { SnackbarHost(snackHost) }
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            when (val s = state) {
                is OmrUiState.Idle -> IdleContent(
                    hasCameraPermission = hasCameraPermission,
                    savedKeys = savedKeys,
                    selectedKeyId = selectedKeyId,
                    phieuTemplates = phieuTemplates,
                    selectedTemplateId = selectedTemplateId,
                    currentReport = currentReport,
                    templateReportFor = viewModel::checkTemplate,
                    onSelectKey = viewModel::selectKey,
                    onSelectTemplate = viewModel::selectTemplate,
                    onManageKeys = onManageKeys,
                    onRequestPermission = {
                        permissionLauncher.launch(Manifest.permission.CAMERA)
                    },
                    onCapture = {
                        when {
                            selectedKeyId == null -> scope.launch {
                                snackHost.showSnackbar("Chọn đáp án trước")
                            }
                            selectedTemplateId == null -> scope.launch {
                                snackHost.showSnackbar("Chọn loại phiếu trước")
                            }
                            currentReport?.hasError == true -> scope.launch {
                                snackHost.showSnackbar(
                                    "Phiếu không phù hợp — đổi phiếu khác để chấm"
                                )
                            }
                            else -> showCamera = true
                        }
                    }
                )

                OmrUiState.Processing -> ProcessingContent()

                is OmrUiState.Done -> ResultContent(
                    result = s.result,
                    onScanAgain = {
                        viewModel.reset()
                        showCamera = true
                    }
                )

                is OmrUiState.Error -> ErrorContent(
                    message = s.message,
                    onRetry = {
                        viewModel.reset()
                        showCamera = hasCameraPermission && selectedKeyId != null
                    }
                )

                is OmrUiState.NeedManualExamCode -> ManualExamCodeDialog(
                    suggested = s.suggestedCode,
                    onConfirm = viewModel::provideManualExamCode,
                    onCancel = { viewModel.reset() }
                )

                is OmrUiState.TransientFailure -> {
                    // Camera is the surface for retry — this branch never
                    // renders because the early-return above takes precedence.
                    ProcessingContent()
                }
            }
        }
    }
}

@Composable
private fun ManualExamCodeDialog(
    suggested: String,
    onConfirm: (String) -> Unit,
    onCancel: () -> Unit
) {
    var code by remember { mutableStateOf(suggested) }
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text("Không đọc được mã đề") },
        text = {
            Column {
                Text(
                    "Scanner không tìm được mã đề trên phiếu (học sinh có thể chưa tô hoặc tô mờ). " +
                        "Nhập mã đề bằng tay để tiếp tục chấm.",
                    style = MaterialTheme.typography.bodySmall
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = code,
                    onValueChange = { v -> code = v.filter { it.isDigit() }.take(6) },
                    label = { Text("Mã đề") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(code) },
                enabled = code.isNotBlank()
            ) { Text("Chấm tiếp") }
        },
        dismissButton = {
            TextButton(onClick = onCancel) { Text("Huỷ") }
        }
    )
}

@Composable
private fun IdleContent(
    hasCameraPermission: Boolean,
    savedKeys: List<AnswerKeySummary>,
    selectedKeyId: Long?,
    phieuTemplates: List<PhieuTemplate>,
    selectedTemplateId: String?,
    currentReport: PhieuMatchReport?,
    templateReportFor: (String) -> PhieuMatchReport?,
    onSelectKey: (Long?) -> Unit,
    onSelectTemplate: (String?) -> Unit,
    onManageKeys: () -> Unit,
    onRequestPermission: () -> Unit,
    onCapture: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Step 1: pick or create an answer key
        Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
            Column(Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "1. Chọn đáp án",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.SemiBold
                        ),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedButton(onClick = onManageKeys) {
                        Icon(Icons.Default.Add, contentDescription = null)
                        Spacer(Modifier.height(0.dp))
                        Text("Quản lý")
                    }
                }
                Spacer(Modifier.height(8.dp))
                if (savedKeys.isEmpty()) {
                    Text(
                        "Chưa có đáp án nào. Bấm \"Quản lý\" để tạo đáp án đầu tiên.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                    )
                } else {
                    savedKeys.forEach { k ->
                        KeyPickerRow(
                            summary = k,
                            selected = k.id == selectedKeyId,
                            onClick = { onSelectKey(k.id) }
                        )
                    }
                }
            }
        }

        // Step 2: pick which phiếu was printed
        Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
            Column(Modifier.padding(16.dp)) {
                Text(
                    "2. Chọn loại phiếu",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.SemiBold
                    )
                )
                Spacer(Modifier.height(8.dp))
                PhieuPickerInline(
                    templates = phieuTemplates,
                    selectedId = selectedTemplateId,
                    onSelect = onSelectTemplate,
                    templateReportFor = templateReportFor
                )
                if (currentReport != null && !currentReport.isClean) {
                    Spacer(Modifier.height(8.dp))
                    PhieuMismatchReportCard(report = currentReport)
                }
            }
        }

        // Step 3: scan the sheet
        Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
            Column(Modifier.padding(16.dp)) {
                Text(
                    "3. Chụp phiếu",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.SemiBold
                    )
                )
                Spacer(Modifier.height(8.dp))
                Text("• Đặt phiếu trên mặt phẳng đủ sáng")
                Text("• Đảm bảo 4 góc phiếu hiện rõ trong khung hình")
                Text("• Bấm nút chụp")
            }
        }

        Spacer(Modifier.height(16.dp))

        if (!hasCameraPermission) {
            Button(
                onClick = onRequestPermission,
                modifier = Modifier.fillMaxWidth().height(56.dp)
            ) { Text("Cấp quyền camera", fontSize = 16.sp) }
        } else {
            val hasError = currentReport?.hasError == true
            Button(
                onClick = onCapture,
                // Keep clickable so disabled taps surface a snackbar explaining why.
                modifier = Modifier.fillMaxWidth().height(56.dp),
                colors = if (hasError)
                    androidx.compose.material3.ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.outline
                    )
                else androidx.compose.material3.ButtonDefaults.buttonColors()
            ) {
                Icon(Icons.Default.PhotoCamera, contentDescription = null)
                Spacer(Modifier.height(8.dp))
                Text(
                    when {
                        selectedKeyId == null -> "Chọn đáp án trước"
                        selectedTemplateId == null -> "Chọn loại phiếu trước"
                        hasError -> "Phiếu không phù hợp"
                        else -> "Chụp phiếu"
                    },
                    fontSize = 16.sp
                )
            }
        }
    }
}

@Composable
private fun KeyPickerRow(
    summary: AnswerKeySummary,
    selected: Boolean,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(
            containerColor = if (selected)
                MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
            else
                MaterialTheme.colorScheme.surface
        )
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(summary.title, fontWeight = FontWeight.SemiBold)
                Text(
                    "Mã ${summary.examCode} · ${summary.subject} · ${summary.questionCount} câu",
                    style = MaterialTheme.typography.bodySmall
                )
            }
            if (selected) {
                Text(
                    "✓",
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleMedium
                )
            }
        }
    }
}

@Composable
private fun PhieuPickerInline(
    templates: List<PhieuTemplate>,
    selectedId: String?,
    onSelect: (String?) -> Unit,
    templateReportFor: (String) -> PhieuMatchReport?
) {
    var showPicker by remember { mutableStateOf(false) }
    var pendingConfirm by remember { mutableStateOf<PhieuTemplate?>(null) }
    val current = templates.firstOrNull { it.id == selectedId }
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { showPicker = true },
        shape = RoundedCornerShape(8.dp)
    ) {
        Column(Modifier.padding(12.dp)) {
            Text(
                if (current != null) "Mẫu đã chọn" else "Bấm để chọn mẫu (${templates.size} mẫu)",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
            )
            Spacer(Modifier.height(4.dp))
            Text(
                current?.title ?: "(Chưa chọn)",
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
            )
            current?.let {
                Text(
                    "${it.format} · ${it.questionCount} câu · ${it.sourceCircular}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
    if (showPicker) {
        AlertDialog(
            onDismissRequest = { showPicker = false },
            title = { Text("Chọn mẫu phiếu (${templates.size})") },
            text = {
                LazyColumn(
                    modifier = Modifier.heightIn(max = 480.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(
                        items = templates,
                        key = { item: PhieuTemplate -> item.id }
                    ) { t: PhieuTemplate ->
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
                TextButton(onClick = { showPicker = false }) { Text("Đóng") }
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
private fun ProcessingContent() {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        CircularProgressIndicator()
        Spacer(Modifier.height(16.dp))
        Text("Đang xử lý phiếu…")
    }
}

@Composable
private fun ResultContent(result: GradingResult, onScanAgain: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.primary
            )
        ) {
            Column(
                Modifier.fillMaxWidth().padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    "Điểm số",
                    color = MaterialTheme.colorScheme.onPrimary,
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "%.1f / 10".format(result.score),
                    color = MaterialTheme.colorScheme.onPrimary,
                    fontSize = 48.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Spacer(Modifier.height(16.dp))

        StatRow("Tổng câu", result.totalQuestions.toString())
        StatRow("Đúng", result.correctCount.toString(), MaterialTheme.colorScheme.primary)
        StatRow("Sai", result.wrongCount.toString(), MaterialTheme.colorScheme.error)
        StatRow("Để trống", result.blankCount.toString())

        Spacer(Modifier.weight(1f))

        Button(
            onClick = onScanAgain,
            modifier = Modifier.fillMaxWidth().height(56.dp)
        ) {
            Text("Chấm phiếu khác", fontSize = 16.sp)
        }
    }
}

@Composable
private fun StatRow(
    label: String,
    value: String,
    valueColor: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurface
) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(label, style = MaterialTheme.typography.bodySmall)
            Text(
                value,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = valueColor
            )
        }
    }
}

@Composable
private fun ErrorContent(message: String, onRetry: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            "Có lỗi xảy ra",
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.error
        )
        Spacer(Modifier.height(8.dp))
        Text(message)
        Spacer(Modifier.height(24.dp))
        Button(onClick = onRetry) { Text("Thử lại") }
    }
}
