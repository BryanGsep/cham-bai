package vn.chambai.feature.pdf.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.LibraryBooks
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.KeyboardOptions
import androidx.lifecycle.viewmodel.compose.viewModel
import vn.chambai.core.data.AnswerKeyEntity
import vn.chambai.core.ui.components.dismissKeyboardOnTap
import vn.chambai.feature.pdf.engine.DifficultyMatrix
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PdfGeneratorScreen(
    onBack: () -> Unit,
    onManageBank: () -> Unit = {},
    onExamCreated: (Long) -> Unit = {},
    viewModel: PdfGeneratorViewModel = viewModel()
) {
    val context = LocalContext.current
    val config by viewModel.config.collectAsState()
    val count by viewModel.questionCount.collectAsState()
    val state by viewModel.state.collectAsState()
    val mode by viewModel.mode.collectAsState()
    val matrix by viewModel.matrix.collectAsState()
    val needsReviewWarning by viewModel.needsReviewWarning.collectAsState()
    val recentExams by viewModel.recentExams.collectAsState()
    val folders by viewModel.folders.collectAsState()
    val selectedFolders by viewModel.selectedFolders.collectAsState()
    val poolCount by viewModel.poolCount.collectAsState()
    val targetCount by viewModel.targetCount.collectAsState()
    val examTitle by viewModel.examTitle.collectAsState()
    val examSubject by viewModel.examSubject.collectAsState()
    val phieuTemplateId by viewModel.phieuTemplateId.collectAsState()
    val createdExamId by viewModel.createdExamId.collectAsState()
    val cartIds by viewModel.cartIds.collectAsState()
    var showCartPicker by remember { mutableStateOf(false) }
    val snack = remember { SnackbarHostState() }

    LaunchedEffect(Unit) { viewModel.events.collect { snack.showSnackbar(it) } }
    LaunchedEffect(createdExamId) {
        createdExamId?.let {
            onExamCreated(it)
            viewModel.consumeCreatedExamId()
        }
    }

    if (showCartPicker) {
        QuestionCartPicker(
            initialSelection = cartIds,
            onConfirm = { ids ->
                viewModel.setCartIds(ids)
                showCartPicker = false
            },
            onCancel = { showCartPicker = false }
        )
        return
    }

    needsReviewWarning?.let { count ->
        AlertDialog(
            onDismissRequest = { viewModel.dismissNeedsReviewWarning() },
            title = { Text("Đáp án chưa hoàn thiện") },
            text = {
                Text(
                    "$count câu trong ngân hàng chưa có đáp án xác định — " +
                        "đáp án tạm là A. Đề vẫn tạo được nhưng bạn cần " +
                        "kiểm tra trang \"ĐÁP ÁN\" cuối mỗi file PDF trước " +
                        "khi chấm (các câu này được đánh dấu *)."
                )
            },
            confirmButton = {
                TextButton(onClick = { viewModel.confirmGenerateDespiteReview() }) {
                    Text("Vẫn tạo")
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissNeedsReviewWarning() }) {
                    Text("Huỷ — kiểm tra trước")
                }
            }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Trộn đề") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Quay lại")
                    }
                },
                actions = {
                    IconButton(onClick = onManageBank) {
                        Icon(Icons.Default.LibraryBooks, "Ngân hàng câu hỏi")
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
        snackbarHost = { SnackbarHost(snack) }
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .dismissKeyboardOnTap()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Exam metadata (title, subject, phiếu)
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Thông tin đề", fontWeight = FontWeight.SemiBold)
                    OutlinedTextField(
                        value = examTitle,
                        onValueChange = viewModel::setExamTitle,
                        label = { Text("Tên đề (vd: Toán THPT QG 2026)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = examSubject,
                        onValueChange = viewModel::setExamSubject,
                        label = { Text("Môn") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    BuilderPhieuPicker(
                        selectedId = phieuTemplateId,
                        onSelect = viewModel::setPhieuTemplate
                    )
                }
            }

            // Mode picker
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = mode == PdfGeneratorViewModel.Mode.Uniform,
                    onClick = { viewModel.setMode(PdfGeneratorViewModel.Mode.Uniform) },
                    shape = SegmentedButtonDefaults.itemShape(0, 2)
                ) { Text("Trộn đều") }
                SegmentedButton(
                    selected = mode == PdfGeneratorViewModel.Mode.Matrix,
                    onClick = { viewModel.setMode(PdfGeneratorViewModel.Mode.Matrix) },
                    shape = SegmentedButtonDefaults.itemShape(1, 2)
                ) { Text("Theo ma trận") }
            }

            // Common config
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Cấu hình chung", fontWeight = FontWeight.SemiBold)
                    OutlinedTextField(
                        value = config.variantCount.toString(),
                        onValueChange = { v -> viewModel.setVariantCount(v.toIntOrNull() ?: 1) },
                        label = { Text("Số mã đề") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Trộn thứ tự câu hỏi", Modifier.weight(1f))
                        Switch(checked = config.shuffleQuestions, onCheckedChange = viewModel::setShuffleQuestions)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Trộn đáp án (A/B/C/D)", Modifier.weight(1f))
                        Switch(checked = config.shuffleOptions, onCheckedChange = viewModel::setShuffleOptions)
                    }
                }
            }

            // Matrix-specific UI
            if (mode == PdfGeneratorViewModel.Mode.Matrix) {
                MatrixCard(
                    matrix = matrix,
                    onLevelCount = viewModel::setMatrixLevel,
                    onPreset = viewModel::applyPreset
                )
            }

            // Bank info
            Card(Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Ngân hàng câu hỏi", fontWeight = FontWeight.SemiBold)
                        Text(
                            "Đang có $count câu",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                        )
                    }
                    OutlinedButton(onClick = onManageBank) { Text("Quản lý") }
                }
            }

            // Cart-style explicit question selection
            CartCard(
                cartSize = cartIds.size,
                onOpenPicker = { showCartPicker = true }
            )

            // Result panel
            ResultCard(
                state,
                onView = { file -> viewModel.view(context, file) },
                onShare = { files -> viewModel.share(context, files) }
            )

            var editingLink by remember { mutableStateOf<AnswerKeyEntity?>(null) }
            val linkPicker = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocument()
            ) { uri ->
                val target = editingLink
                if (uri != null && target != null) {
                    viewModel.linkExternalPdf(context, target, uri)
                    editingLink = null
                }
            }
            RecentExamsCard(
                items = recentExams,
                onOpenExam = { viewModel.openExam(context, it) },
                onOpenAnswerKey = { viewModel.openAnswerKey(context, it) },
                onEditLink = { editingLink = it },
                onDelete = { viewModel.deleteRecent(it) }
            )
            editingLink?.let { entity ->
                EditExamLinkDialog(
                    entity = entity,
                    onUpdateMeta = { code, title ->
                        viewModel.updateRecentMetadata(entity, code, title)
                    },
                    onPickPdf = { linkPicker.launch(arrayOf("application/pdf")) },
                    onUnlink = { viewModel.unlinkPdf(entity); editingLink = null },
                    onDismiss = { editingLink = null }
                )
            }

            Spacer(Modifier.height(8.dp))

            Button(
                onClick = { viewModel.generate() },
                enabled = count > 0 && state !is GenState.Working,
                modifier = Modifier.fillMaxWidth().height(56.dp)
            ) {
                Icon(Icons.Default.PictureAsPdf, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                val perVariant = when {
                    mode == PdfGeneratorViewModel.Mode.Matrix -> matrix.totalQuestions
                    targetCount in 1..poolCount -> targetCount
                    else -> poolCount
                }
                Text(
                    if (count == 0) "Cần thêm câu hỏi vào ngân hàng"
                    else "Tạo ${config.variantCount} mã đề × $perVariant câu"
                )
            }
        }
    }
}

@Composable
private fun MatrixCard(
    matrix: DifficultyMatrix,
    onLevelCount: (level: Int, count: Int) -> Unit,
    onPreset: (DifficultyMatrix) -> Unit
) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                "Ma trận độ khó",
                fontWeight = FontWeight.SemiBold,
                style = MaterialTheme.typography.titleMedium
            )
            Text(
                "Tổng: ${matrix.totalQuestions} câu",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = false,
                    onClick = { onPreset(DifficultyMatrix.BALANCED_50) },
                    label = { Text("BALANCED 50") }
                )
                FilterChip(
                    selected = false,
                    onClick = { onPreset(DifficultyMatrix.EASY_40) },
                    label = { Text("EASY 40") }
                )
            }

            (1..5).forEach { level ->
                val current = matrix.perLevel[level] ?: 0
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Mức $level ${descriptionFor(level)}",
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = current.toString(),
                        onValueChange = { onLevelCount(level, it.toIntOrNull() ?: 0) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.width(96.dp),
                        singleLine = true
                    )
                }
            }
        }
    }
}

/**
 * Cart-style summary: shows how many questions the teacher has added so far,
 * with a button to open the full picker.
 */
@Composable
private fun CartCard(
    cartSize: Int,
    onOpenPicker: () -> Unit
) {
    Card(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text("Giỏ câu hỏi", fontWeight = FontWeight.SemiBold)
                Text(
                    if (cartSize == 0)
                        "Chưa chọn câu nào. Bấm 'Chọn câu hỏi' để thêm."
                    else "Đã chọn $cartSize câu",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (cartSize == 0) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.primary
                )
            }
            OutlinedButton(onClick = onOpenPicker) {
                Text(if (cartSize == 0) "Chọn câu hỏi" else "Sửa giỏ")
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PoolCard(
    folders: List<vn.chambai.core.data.QuestionFolderEntity>,
    selected: Set<Long?>,
    poolCount: Int,
    targetCount: Int,
    onToggleFolder: (Long?) -> Unit,
    onClear: () -> Unit,
    onTargetChange: (Int) -> Unit
) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Pool câu hỏi", fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                if (selected.isNotEmpty()) {
                    TextButton(onClick = onClear) { Text("Toàn bộ") }
                }
            }
            Text(
                if (selected.isEmpty()) "Đang chọn: toàn bộ ngân hàng ($poolCount câu)"
                else "Đã chọn ${selected.size} nhóm · tổng $poolCount câu",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(
                    selected = null in selected,
                    onClick = { onToggleFolder(null) },
                    label = { Text("Chưa phân loại") }
                )
                folders.forEach { f ->
                    FilterChip(
                        selected = f.id in selected,
                        onClick = { onToggleFolder(f.id) },
                        label = { Text(f.name) }
                    )
                }
            }
            OutlinedTextField(
                value = if (targetCount == 0) "" else targetCount.toString(),
                onValueChange = { v -> onTargetChange(v.toIntOrNull() ?: 0) },
                label = { Text("Số câu mỗi mã đề (để trống = dùng hết pool)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                supportingText = {
                    if (targetCount > 0 && targetCount > poolCount) {
                        Text(
                            "Pool chỉ có $poolCount câu — sẽ dùng hết, không lấy được $targetCount",
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    } else if (targetCount in 1..poolCount) {
                        Text(
                            "Sẽ chọn ngẫu nhiên $targetCount / $poolCount câu",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            )
        }
    }
}

@Composable
private fun RecentExamsCard(
    items: List<AnswerKeyEntity>,
    onOpenExam: (AnswerKeyEntity) -> Unit,
    onOpenAnswerKey: (AnswerKeyEntity) -> Unit,
    onEditLink: (AnswerKeyEntity) -> Unit,
    onDelete: (AnswerKeyEntity) -> Unit
) {
    if (items.isEmpty()) return
    val fmt = remember { SimpleDateFormat("HH:mm dd/MM", Locale.getDefault()) }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                "Đề đã tạo (${items.size})",
                fontWeight = FontWeight.SemiBold,
                style = MaterialTheme.typography.titleMedium
            )
            Spacer(Modifier.height(4.dp))
            items.forEach { entity ->
                Column(Modifier.padding(vertical = 6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            val needs = entity.decodeNeedsReview()
                            val suffix = if (needs.isNotEmpty()) " · ${needs.size} câu cần xem lại" else ""
                            Text(
                                "Mã đề ${entity.examCode}",
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                "${fmt.format(Date(entity.createdAt))} · ${entity.questionCount} câu$suffix",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                            )
                            if (entity.examPdfPath == null) {
                                Text(
                                    "⚠ Chưa có file đề liên kết",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                        IconButton(onClick = { onEditLink(entity) }) {
                            Icon(Icons.Default.Edit, contentDescription = "Sửa liên kết")
                        }
                        IconButton(onClick = { onDelete(entity) }) {
                            Icon(
                                Icons.Default.Delete,
                                contentDescription = "Xoá",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onOpenExam(entity) },
                            enabled = entity.examPdfPath != null,
                            modifier = Modifier.weight(1f),
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                                horizontal = 8.dp, vertical = 4.dp
                            )
                        ) {
                            Icon(Icons.Default.PictureAsPdf, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text("Xem đề", style = MaterialTheme.typography.bodySmall)
                        }
                        OutlinedButton(
                            onClick = { onOpenAnswerKey(entity) },
                            modifier = Modifier.weight(1f),
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                                horizontal = 8.dp, vertical = 4.dp
                            )
                        ) {
                            Icon(Icons.Default.FactCheck, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text("Đáp án", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }
}

/**
 * Dialog for editing mã đề ↔ đáp án linkage. Lets the teacher:
 *   - Rename mã đề / tiêu đề
 *   - Attach an external PDF (file picker) when the answer key is orphan
 *   - Replace the attached PDF
 *   - Remove the linked PDF (the answer key keeps living)
 */
@Composable
private fun EditExamLinkDialog(
    entity: AnswerKeyEntity,
    onUpdateMeta: (code: String, title: String) -> Unit,
    onPickPdf: () -> Unit,
    onUnlink: () -> Unit,
    onDismiss: () -> Unit
) {
    var code by rememberSaveable(entity.id) { mutableStateOf(entity.examCode) }
    var title by rememberSaveable(entity.id) { mutableStateOf(entity.examTitle) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Liên kết mã đề & đáp án") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it },
                    label = { Text("Mã đề") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Tiêu đề") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    if (entity.examPdfPath != null) "✓ Đã liên kết với 1 file PDF"
                    else "Chưa có file đề. Liên kết thêm để mở từ \"Xem đề\".",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (entity.examPdfPath != null)
                        MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.error
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = onPickPdf,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Link, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text(
                            if (entity.examPdfPath == null) "Liên kết PDF" else "Thay PDF",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    if (entity.examPdfPath != null) {
                        OutlinedButton(
                            onClick = onUnlink,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.LinkOff, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text("Gỡ", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onUpdateMeta(code, title)
                onDismiss()
            }) { Text("Lưu") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Đóng") }
        }
    )
}

private fun descriptionFor(level: Int): String = when (level) {
    1 -> "(nhận biết)"
    2 -> "(thông hiểu)"
    3 -> "(vận dụng)"
    4 -> "(vận dụng cao)"
    5 -> "(nâng cao)"
    else -> ""
}

@Composable
private fun ResultCard(
    state: GenState,
    onView: (java.io.File) -> Unit,
    onShare: (List<java.io.File>) -> Unit
) {
    when (val s = state) {
        GenState.Idle -> Unit
        GenState.Working -> Card(Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CircularProgressIndicator(modifier = Modifier.height(20.dp))
                Spacer(Modifier.width(12.dp))
                Text("Đang tạo đề và xuất PDF…")
            }
        }
        is GenState.Done -> Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Text(
                    "✓ Đã tạo ${s.files.size} mã đề",
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.height(8.dp))
                s.files.forEach { f ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "• ${f.name}",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedButton(
                            onClick = { onView(f) },
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                                horizontal = 12.dp, vertical = 4.dp
                            )
                        ) {
                            Text("Xem", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = { onShare(s.files) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Share, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Chia sẻ tất cả")
                }
            }
        }
        is GenState.Error -> Card(Modifier.fillMaxWidth()) {
            Text(
                s.message,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(16.dp)
            )
        }
        is GenState.Insufficient -> Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Text(
                    "Ngân hàng chưa đủ câu hỏi cho ma trận này:",
                    color = MaterialTheme.colorScheme.error,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(4.dp))
                s.missing.forEach { (level, missing) ->
                    Text("• Mức $level: thiếu $missing câu")
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "Hãy thêm câu hỏi (set độ khó tương ứng) hoặc giảm số lượng trong ma trận.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}

/**
 * Phiếu picker for ExamBuilder — Card + AlertDialog + LazyColumn. Mirrors the
 * pattern in [vn.chambai.feature.omr.ui.OmrScreen.PhieuPickerInline].
 */
@Composable
private fun BuilderPhieuPicker(
    selectedId: String?,
    onSelect: (String?) -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val customRepo = remember { vn.chambai.feature.phieu.data.CustomPhieuRepository(context) }
    val templates = remember {
        customRepo.items.value.sortedByDescending { it.id } +
            vn.chambai.feature.phieu.model.PhieuLibrary.all
    }
    var showPicker by remember { mutableStateOf(false) }
    val current = templates.firstOrNull { it.id == selectedId }
    Card(
        modifier = Modifier.fillMaxWidth()
            .clickable { showPicker = true }
    ) {
        Column(Modifier.padding(12.dp)) {
            Text(
                "Loại phiếu in", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
            )
            Text(
                current?.title ?: "(Chưa chọn — bấm để chọn ${templates.size} mẫu)",
                fontWeight = FontWeight.SemiBold
            )
            current?.let {
                Text(
                    "${it.format} · ${it.questionCount} câu",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
    if (showPicker) {
        AlertDialog(
            onDismissRequest = { showPicker = false },
            title = { Text("Chọn phiếu (${templates.size})") },
            text = {
                LazyColumn(
                    modifier = Modifier.heightIn(max = 480.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    item {
                        Card(modifier = Modifier.fillMaxWidth().clickable {
                            onSelect(null); showPicker = false
                        }) {
                            Text("(Bỏ chọn)", modifier = Modifier.padding(12.dp))
                        }
                    }
                    items(
                        items = templates,
                        key = { item: vn.chambai.feature.phieu.model.PhieuTemplate -> item.id }
                    ) { t ->
                        Card(modifier = Modifier.fillMaxWidth().clickable {
                            onSelect(t.id); showPicker = false
                        }) {
                            Column(Modifier.padding(12.dp)) {
                                Text(t.title, fontWeight = FontWeight.SemiBold)
                                Text(
                                    "${t.format} · ${t.questionCount} câu",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                                )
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
}
