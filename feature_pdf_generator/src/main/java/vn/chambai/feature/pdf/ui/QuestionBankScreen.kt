package vn.chambai.feature.pdf.ui

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DriveFileMove
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import vn.chambai.core.data.FolderCount
import vn.chambai.core.data.QuestionEntity
import vn.chambai.core.data.QuestionFolderEntity
import vn.chambai.core.ui.components.dismissKeyboardOnTap
import vn.chambai.feature.pdf.data.QuestionBankRepository
import vn.chambai.feature.pdf.engine.ImportPreview
import vn.chambai.feature.pdf.engine.QuestionExtractor
import vn.chambai.feature.pdf.engine.SourceType
import kotlinx.coroutines.flow.combine

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuestionBankScreen(
    onBack: () -> Unit,
    onOpenTemplates: () -> Unit = {},
    viewModel: QuestionBankViewModel = viewModel()
) {
    val context = LocalContext.current
    val items by viewModel.items.collectAsState()
    val snackHost = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        viewModel.events.collect { msg -> snackHost.showSnackbar(msg) }
    }

    val pickFile = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
        onResult = { uri: Uri? -> if (uri != null) viewModel.importFile(context, uri) }
    )

    val pendingPreview by viewModel.pendingPreview.collectAsState()
    val previewQuestions by viewModel.previewQuestions.collectAsState()
    val editing by viewModel.editing.collectAsState()
    val showMathTypeDialog by viewModel.showMathTypeDialog.collectAsState()
    val folders by viewModel.folders.collectAsState()
    val folderCounts by viewModel.folderCounts.collectAsState()
    val filterFolderId by viewModel.filterFolderId.collectAsState()
    val selectedIds by viewModel.selectedIds.collectAsState()

    var confirmClear by remember { mutableStateOf(false) }
    var showCreateFolder by remember { mutableStateOf(false) }
    var folderToRename by remember { mutableStateOf<QuestionFolderEntity?>(null) }
    var folderToDelete by remember { mutableStateOf<QuestionFolderEntity?>(null) }
    var pickFolderFor by remember { mutableStateOf<FolderPickMode?>(null) }
    val selectionMode = selectedIds.isNotEmpty()

    Scaffold(
        topBar = {
            if (selectionMode) {
                SelectionTopBar(
                    count = selectedIds.size,
                    onClose = viewModel::clearSelection,
                    onSelectAll = viewModel::selectAllVisible,
                    onCopy = { pickFolderFor = FolderPickMode.Copy },
                    onMove = { pickFolderFor = FolderPickMode.Move },
                    onDelete = viewModel::deleteSelected
                )
            } else {
                TopAppBar(
                    title = { Text("Ngân hàng câu hỏi") },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, "Quay lại")
                        }
                    },
                    actions = {
                        IconButton(onClick = { viewModel.startNew() }) {
                            Icon(Icons.Default.Add, "Thêm câu hỏi")
                        }
                        IconButton(onClick = onOpenTemplates) {
                            Icon(Icons.Default.Info, "Mẫu & Hướng dẫn")
                        }
                        IconButton(onClick = { pickFile.launch(IMPORT_MIME_TYPES) }) {
                            Icon(Icons.Default.Upload, "Import file")
                        }
                        if (items.isNotEmpty()) {
                            IconButton(onClick = { confirmClear = true }) {
                                Icon(Icons.Default.Delete, "Xoá tất cả")
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        titleContentColor = MaterialTheme.colorScheme.onPrimary,
                        navigationIconContentColor = MaterialTheme.colorScheme.onPrimary,
                        actionIconContentColor = MaterialTheme.colorScheme.onPrimary
                    )
                )
            }
        },
        snackbarHost = { SnackbarHost(snackHost) }
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            Column(Modifier.fillMaxSize()) {
                FolderChipRow(
                    folders = folders,
                    counts = folderCounts,
                    selected = filterFolderId,
                    allSentinel = viewModel.allFoldersSentinel,
                    onSelect = viewModel::setFilter,
                    onCreate = { showCreateFolder = true },
                    onRename = { folderToRename = it },
                    onDelete = { folderToDelete = it }
                )

                if (items.isEmpty()) {
                    EmptyState(
                        onImport = { pickFile.launch(IMPORT_MIME_TYPES) },
                        onOpenTemplates = onOpenTemplates,
                        onAddNew = { viewModel.startNew() }
                    )
                } else {
                    val needsReviewCount = items.count { QuestionExtractor.NEEDS_REVIEW_TAG in it.tags }
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        item {
                            Column {
                                Text(
                                    "${items.size} câu hỏi",
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.SemiBold
                                    )
                                )
                                if (needsReviewCount > 0) {
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        "$needsReviewCount câu cần kiểm tra đáp án",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = WarningColor
                                    )
                                }
                            }
                        }
                        items(items, key = { it.id }) { q ->
                            QuestionRow(
                                q,
                                isSelected = q.id in selectedIds,
                                selectionMode = selectionMode,
                                onTap = {
                                    if (selectionMode) viewModel.toggleSelection(q.id)
                                    else viewModel.startEditing(q)
                                },
                                onLongPress = { viewModel.toggleSelection(q.id) },
                                onDelete = { viewModel.delete(q) }
                            )
                        }
                        item { Spacer(Modifier.height(80.dp)) }
                    }
                }
            }

            if (confirmClear) {
                AlertDialog(
                    onDismissRequest = { confirmClear = false },
                    title = { Text("Xoá toàn bộ ngân hàng câu hỏi?") },
                    text = { Text("${items.size} câu hỏi sẽ bị xoá. Hành động này không thể hoàn tác.") },
                    confirmButton = {
                        TextButton(onClick = {
                            confirmClear = false
                            viewModel.clearAll()
                        }) { Text("Xoá hết", color = MaterialTheme.colorScheme.error) }
                    },
                    dismissButton = {
                        TextButton(onClick = { confirmClear = false }) { Text("Huỷ") }
                    }
                )
            }

            pendingPreview?.let { snap ->
                ImportPreviewDialog(
                    metadata = snap,
                    questions = previewQuestions,
                    onAnswerChange = viewModel::editPreviewAnswer,
                    onConfirm = viewModel::commitPendingPreview,
                    onCancel = viewModel::cancelPendingPreview
                )
            }

            editing?.let { q ->
                QuestionEditDialog(
                    question = q,
                    onSave = viewModel::saveEdit,
                    onCancel = viewModel::cancelEdit
                )
            }

            if (showMathTypeDialog) {
                MathTypeLegacyDialog(onDismiss = viewModel::dismissMathTypeDialog)
            }

            if (showCreateFolder) {
                FolderNameDialog(
                    title = "Tạo nhóm mới",
                    initial = "",
                    onConfirm = { name ->
                        viewModel.createFolder(name)
                        showCreateFolder = false
                    },
                    onDismiss = { showCreateFolder = false }
                )
            }

            folderToRename?.let { folder ->
                FolderNameDialog(
                    title = "Đổi tên nhóm",
                    initial = folder.name,
                    onConfirm = { name ->
                        viewModel.renameFolder(folder, name)
                        folderToRename = null
                    },
                    onDismiss = { folderToRename = null }
                )
            }

            folderToDelete?.let { folder ->
                AlertDialog(
                    onDismissRequest = { folderToDelete = null },
                    title = { Text("Xoá nhóm \"${folder.name}\"?") },
                    text = { Text("Các câu hỏi trong nhóm sẽ chuyển về \"Chưa phân loại\". Câu hỏi không bị xoá.") },
                    confirmButton = {
                        TextButton(onClick = {
                            viewModel.deleteFolder(folder)
                            folderToDelete = null
                        }) { Text("Xoá nhóm", color = MaterialTheme.colorScheme.error) }
                    },
                    dismissButton = {
                        TextButton(onClick = { folderToDelete = null }) { Text("Huỷ") }
                    }
                )
            }

            pickFolderFor?.let { mode ->
                PickFolderDialog(
                    mode = mode,
                    count = selectedIds.size,
                    folders = folders,
                    onPick = { folderId ->
                        when (mode) {
                            FolderPickMode.Copy -> viewModel.copySelectedTo(folderId)
                            FolderPickMode.Move -> viewModel.moveSelectedTo(folderId)
                        }
                        pickFolderFor = null
                    },
                    onDismiss = { pickFolderFor = null }
                )
            }
        }
    }
}

private enum class FolderPickMode { Copy, Move }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SelectionTopBar(
    count: Int,
    onClose: () -> Unit,
    onSelectAll: () -> Unit,
    onCopy: () -> Unit,
    onMove: () -> Unit,
    onDelete: () -> Unit
) {
    var confirmDelete by remember { mutableStateOf(false) }
    TopAppBar(
        title = { Text("$count đã chọn") },
        navigationIcon = {
            IconButton(onClick = onClose) {
                Icon(Icons.Default.Close, "Bỏ chọn")
            }
        },
        actions = {
            IconButton(onClick = onSelectAll) {
                Icon(Icons.Default.Check, "Chọn tất cả")
            }
            IconButton(onClick = onCopy) {
                Icon(Icons.Default.ContentCopy, "Sao chép vào nhóm…")
            }
            IconButton(onClick = onMove) {
                Icon(Icons.Default.DriveFileMove, "Di chuyển vào nhóm…")
            }
            IconButton(onClick = { confirmDelete = true }) {
                Icon(Icons.Default.Delete, "Xoá")
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            titleContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            navigationIconContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            actionIconContentColor = MaterialTheme.colorScheme.onSecondaryContainer
        )
    )
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Xoá $count câu đã chọn?") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    onDelete()
                }) { Text("Xoá", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Huỷ") } }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FolderChipRow(
    folders: List<QuestionFolderEntity>,
    counts: List<FolderCount>,
    selected: Long?,
    allSentinel: Long,
    onSelect: (Long?) -> Unit,
    onCreate: () -> Unit,
    onRename: (QuestionFolderEntity) -> Unit,
    onDelete: (QuestionFolderEntity) -> Unit
) {
    val totalAll = counts.sumOf { it.cnt }
    val uncategorisedCount = counts.firstOrNull { it.folderId == null }?.cnt ?: 0
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FilterChip(
                selected = selected == allSentinel,
                onClick = { onSelect(allSentinel) },
                label = { Text("Tất cả ($totalAll)") }
            )
            FilterChip(
                selected = selected == null,
                onClick = { onSelect(null) },
                label = { Text("Chưa phân loại ($uncategorisedCount)") },
                leadingIcon = if (selected == null) {
                    { Icon(Icons.Default.FolderOpen, null, modifier = Modifier.height(16.dp)) }
                } else null
            )
            folders.forEach { f ->
                val cnt = counts.firstOrNull { it.folderId == f.id }?.cnt ?: 0
                var menu by remember(f.id) { mutableStateOf(false) }
                Box {
                    FilterChip(
                        selected = selected == f.id,
                        onClick = { onSelect(f.id) },
                        label = { Text("${f.name} ($cnt)") },
                        leadingIcon = {
                            Icon(
                                Icons.Default.Folder, null,
                                modifier = Modifier.height(16.dp)
                            )
                        },
                        trailingIcon = {
                            IconButton(
                                onClick = { menu = true },
                                modifier = Modifier.height(20.dp)
                            ) {
                                Icon(
                                    Icons.Default.MoreVert, "Tuỳ chọn nhóm",
                                    modifier = Modifier.height(14.dp)
                                )
                            }
                        }
                    )
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(
                            text = { Text("Đổi tên") },
                            onClick = { menu = false; onRename(f) },
                            leadingIcon = { Icon(Icons.Default.Edit, null) }
                        )
                        DropdownMenuItem(
                            text = { Text("Xoá nhóm") },
                            onClick = { menu = false; onDelete(f) },
                            leadingIcon = {
                                Icon(Icons.Default.Delete, null, tint = MaterialTheme.colorScheme.error)
                            }
                        )
                    }
                }
            }
            AssistChip(
                onClick = onCreate,
                label = { Text("Tạo nhóm") },
                leadingIcon = {
                    Icon(Icons.Default.CreateNewFolder, null, modifier = Modifier.height(16.dp))
                }
            )
        }
    }
}

@Composable
private fun FolderNameDialog(
    title: String,
    initial: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by rememberSaveable(initial) { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Tên nhóm") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(name.trim()) },
                enabled = name.trim().isNotEmpty()
            ) { Text("Lưu") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Huỷ") } }
    )
}

@Composable
private fun PickFolderDialog(
    mode: FolderPickMode,
    count: Int,
    folders: List<QuestionFolderEntity>,
    onPick: (Long?) -> Unit,
    onDismiss: () -> Unit
) {
    val verb = when (mode) {
        FolderPickMode.Copy -> "Sao chép"
        FolderPickMode.Move -> "Di chuyển"
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("$verb $count câu vào nhóm…") },
        text = {
            LazyColumn(
                modifier = Modifier.heightIn(max = 320.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                item {
                    ListItem(
                        headlineContent = { Text("Chưa phân loại") },
                        leadingContent = { Icon(Icons.Default.FolderOpen, null) },
                        modifier = Modifier.clickable { onPick(null) }
                    )
                }
                items(folders, key = { it.id }) { f ->
                    ListItem(
                        headlineContent = { Text(f.name) },
                        leadingContent = { Icon(Icons.Default.Folder, null) },
                        modifier = Modifier.clickable { onPick(f.id) }
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Huỷ") } }
    )
}

/**
 * One-time educational dialog shown when an import contains MathType
 * legacy formulas. Teachers usually don't know the file has stale OLE
 * objects until they see "[công thức MathType cũ]" — this dialog
 * explains the one-click fix in Word.
 */
@Composable
private fun MathTypeLegacyDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("File có công thức MathType cũ") },
        text = {
            Column {
                Text(
                    "Một số câu trong file dùng MathType phiên bản cũ " +
                        "(OLE binary). ChấmBài đang giữ chúng dưới dạng " +
                        "ảnh tạm — chưa hiển thị được trên nhiều thiết bị.",
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    "Để công thức hiển thị đúng và có thể chỉnh sửa:",
                    fontWeight = FontWeight.SemiBold,
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "1. Mở file trong Word (2016+)\n" +
                        "2. Chọn từng công thức MathType cũ\n" +
                        "3. Vào tab Equation Tools → Convert → Current\n" +
                        "4. Save lại file → import lại vào ChấmBài",
                    style = MaterialTheme.typography.bodySmall
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "Nếu file chỉ có 1-2 công thức, tự gõ lại trong câu " +
                        "hỏi sẽ nhanh hơn.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Đã hiểu") }
        }
    )
}

// ---- Preview dialog (with inline answer editor) ----

/**
 * Confirmation dialog for ALL import sources. Shows a scrollable list of
 * parsed questions with a radio-button answer editor per row, so the user
 * can fix `needs-review` questions before committing.
 *
 * Edits propagate via [onAnswerChange] → the ViewModel updates its
 * `previewQuestions` flow and the dialog re-renders.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ImportPreviewDialog(
    metadata: ImportPreview,
    questions: List<QuestionEntity>,
    onAnswerChange: (index: Int, newCorrectIndex: Int) -> Unit,
    onConfirm: () -> Unit,
    onCancel: () -> Unit
) {
    val needsReview = questions.count { QuestionExtractor.NEEDS_REVIEW_TAG in it.tags }
    AlertDialog(
        onDismissRequest = onCancel,
        title = {
            Text(
                when (metadata.source) {
                    SourceType.Csv, SourceType.Xlsx ->
                        if (metadata.headerDetected) "Đã nhận diện bảng"
                        else "Không thấy tiêu đề cột — dùng vị trí mặc định"
                    SourceType.Pdf -> "Import từ PDF (${metadata.pdfPages} trang)"
                    SourceType.Docx -> "Import từ Word"
                    SourceType.Txt -> "Import từ văn bản"
                    SourceType.Json -> "Import từ JSON"
                }
            )
        },
        text = {
            Column {
                SourceSummary(metadata, questions.size, needsReview)
                Spacer(Modifier.height(12.dp))
                if (questions.isEmpty()) {
                    Text(
                        "Không trích được câu hỏi nào.",
                        color = MaterialTheme.colorScheme.error
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 380.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(questions.size, key = { it }) { i ->
                            PreviewQuestionRow(
                                index = i + 1,
                                question = questions[i],
                                onAnswerChange = { letter -> onAnswerChange(i, letter) }
                            )
                        }
                    }
                }
                if (metadata.errors.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "${metadata.errors.size} dòng lỗi (3 dòng đầu):",
                        fontWeight = FontWeight.SemiBold,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                    metadata.errors.take(3).forEach { e ->
                        Text(
                            "• $e",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = questions.isNotEmpty()) {
                Text("Lưu ${questions.size} câu")
            }
        },
        dismissButton = {
            TextButton(onClick = onCancel) { Text("Huỷ") }
        }
    )
}

@Composable
private fun SourceSummary(metadata: ImportPreview, importedCount: Int, needsReview: Int) {
    Column {
        Text(
            "$importedCount câu" +
                if (metadata.skipped > 0) " · ${metadata.skipped} dòng lỗi" else "",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold
        )
        if (needsReview > 0) {
            Spacer(Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Default.Warning, null,
                    tint = WarningColor,
                    modifier = Modifier.height(16.dp)
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "  $needsReview câu thiếu đáp án — chọn lại bên dưới hoặc lưu rồi sửa sau",
                    style = MaterialTheme.typography.bodySmall,
                    color = WarningColor
                )
            }
        }
        when (metadata.source) {
            SourceType.Pdf -> if (metadata.pdfOcrPages > 0) {
                Spacer(Modifier.height(2.dp))
                Text(
                    "OCR trên ${metadata.pdfOcrPages} trang scan — chất lượng có thể kém",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                )
            }
            SourceType.Csv, SourceType.Xlsx -> if (!metadata.headerDetected) {
                Spacer(Modifier.height(2.dp))
                Text(
                    "Đang dùng: cột 1=câu, 2-5=A/B/C/D, 6=đáp án.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                )
            }
            SourceType.Docx -> {
                val s = metadata.mathStats
                if (s.total > 0) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        "Math: ${s.ommlCount} OMML, ${s.mathTypeCount} MathType cũ, ${s.placeholderCount} ảnh",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                    )
                }
            }
            else -> Unit
        }
    }
}

@Composable
private fun PreviewQuestionRow(
    index: Int,
    question: QuestionEntity,
    onAnswerChange: (Int) -> Unit
) {
    val needsReview = QuestionExtractor.NEEDS_REVIEW_TAG in question.tags
    Card(
        shape = RoundedCornerShape(8.dp),
        colors = if (needsReview) CardDefaults.cardColors(
            containerColor = WarningBgColor
        ) else CardDefaults.cardColors()
    ) {
        Column(Modifier.padding(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("$index.", fontWeight = FontWeight.SemiBold,
                    style = MaterialTheme.typography.bodySmall)
                if (needsReview) {
                    Spacer(Modifier.height(0.dp))
                    Text(
                        "  ⚠ cần đáp án",
                        style = MaterialTheme.typography.bodySmall,
                        color = WarningColor,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
            Text(
                question.content.take(150) + if (question.content.length > 150) "…" else "",
                style = MaterialTheme.typography.bodySmall
            )
            Spacer(Modifier.height(4.dp))
            // Preview only shows the answer editor for SingleChoice (4-MC),
            // which is what all parsers currently produce. Non-Single types
            // get a read-only "đáp án phức tạp" hint.
            val structure = runCatching { question.decodeStructure() }.getOrNull()
            val singleAns = runCatching {
                (question.decodeAnswer() as? vn.chambai.core.data.QuestionAnswer.SingleIndex)?.index
            }.getOrNull()
            if (structure is vn.chambai.core.data.QuestionStructure.SingleChoice && singleAns != null) {
                AnswerRadioRow(
                    selected = singleAns,
                    onSelected = onAnswerChange
                )
            } else {
                Text(
                    "(Loại câu khác — sửa trong ngân hàng)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                )
            }
        }
    }
}

@Composable
private fun AnswerRadioRow(selected: Int, onSelected: (Int) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        listOf('A', 'B', 'C', 'D').forEachIndexed { idx, letter ->
            FilterChip(
                selected = selected == idx,
                onClick = { onSelected(idx) },
                label = { Text(letter.toString()) }
            )
        }
    }
}

/** Difficulty levels — matches Bộ Giáo Dục's 4-tier rubric (1-4) with 5 for advanced. */
private val DIFFICULTY_LABELS = listOf(
    1 to "Nhận biết",
    2 to "Thông hiểu",
    3 to "Vận dụng",
    4 to "VD cao",
    5 to "Nâng cao"
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DifficultyChipRow(selected: Int, onSelected: (Int) -> Unit) {
    // 5 chips with full Vietnamese labels overflow a single row on
    // typical phone widths — wrap onto multiple rows.
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        DIFFICULTY_LABELS.forEach { (level, label) ->
            FilterChip(
                selected = selected == level,
                onClick = { onSelected(level) },
                label = {
                    Text(
                        "$level $label",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            )
        }
    }
}

/** Compact chip showing a question's difficulty in list view. */
@Composable
private fun DifficultyBadge(level: Int) {
    val label = DIFFICULTY_LABELS.firstOrNull { it.first == level }?.second ?: "—"
    val (bg, fg) = when (level) {
        1 -> Color(0xFFDCFCE7) to Color(0xFF15803D)  // green
        2 -> Color(0xFFD1FAE5) to Color(0xFF047857)
        3 -> Color(0xFFFEF9C3) to Color(0xFF854D0E)  // yellow
        4 -> Color(0xFFFEE2E2) to Color(0xFFB91C1C)  // red-ish
        5 -> Color(0xFFFCE7F3) to Color(0xFF9D174D)  // pink
        else -> Color(0xFFF3F4F6) to Color(0xFF374151)
    }
    Box(
        modifier = Modifier
            .background(bg, RoundedCornerShape(6.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        Text(
            "M$level $label",
            style = MaterialTheme.typography.bodySmall,
            color = fg,
            fontWeight = FontWeight.SemiBold
        )
    }
}

// (EditQuestionDialog removed — replaced by QuestionEditDialog in QuestionEditDialog.kt)

/**
 * Type-aware preview of a question's body shown in the list. SingleChoice
 * shows options A/B/C/D with the correct one highlighted; non-Single types
 * get a short text summary.
 */
@Composable
private fun QuestionBodyPreview(q: QuestionEntity, needsReview: Boolean) {
    val structure = runCatching { q.decodeStructure() }.getOrNull()
    val answer = runCatching { q.decodeAnswer() }.getOrNull()
    when (structure) {
        is vn.chambai.core.data.QuestionStructure.SingleChoice -> {
            val correctIdx = (answer as? vn.chambai.core.data.QuestionAnswer.SingleIndex)?.index ?: -1
            structure.options.forEachIndexed { idx, text ->
                val letter = "ABCDEF"[idx]
                val highlight = idx == correctIdx && !needsReview
                LatexText(
                    text = "$letter. $text",
                    fontSize = MaterialTheme.typography.bodySmall.fontSize,
                    color = if (highlight) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f),
                    bold = highlight
                )
            }
        }
        is vn.chambai.core.data.QuestionStructure.MultiSelect -> {
            val correct = (answer as? vn.chambai.core.data.QuestionAnswer.MultiIndex)?.indices.orEmpty()
            structure.options.forEachIndexed { idx, text ->
                val letter = "ABCDEF"[idx]
                val highlight = idx in correct && !needsReview
                LatexText(
                    text = "$letter. $text",
                    fontSize = MaterialTheme.typography.bodySmall.fontSize,
                    color = if (highlight) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f),
                    bold = highlight
                )
            }
            Text(
                "(Chọn nhiều đáp án)",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
            )
        }
        is vn.chambai.core.data.QuestionStructure.TrueFalseGroup -> {
            val truth = (answer as? vn.chambai.core.data.QuestionAnswer.TrueFalseList)?.truthValues.orEmpty()
            structure.subStatements.forEachIndexed { idx, text ->
                val letter = "abcdef"[idx]
                val marker = truth.getOrNull(idx)?.let { if (it) " (Đ)" else " (S)" } ?: ""
                LatexText(
                    text = "$letter) $text$marker",
                    fontSize = MaterialTheme.typography.bodySmall.fontSize,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f)
                )
            }
        }
        is vn.chambai.core.data.QuestionStructure.ShortNumeric -> {
            val v = (answer as? vn.chambai.core.data.QuestionAnswer.NumericValue)?.value ?: ""
            Text(
                "Trả lời số (${structure.digitCount} chữ số): $v",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary
            )
        }
        is vn.chambai.core.data.QuestionStructure.ShortAlpha -> {
            val v = (answer as? vn.chambai.core.data.QuestionAnswer.AlphaValue)?.value ?: ""
            Text(
                "Trả lời chữ (${structure.charCount} ký tự): $v",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary
            )
        }
        is vn.chambai.core.data.QuestionStructure.Essay -> {
            Text(
                "Tự luận (${structure.lineCount} dòng)",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
            )
        }
        is vn.chambai.core.data.QuestionStructure.Matching -> {
            val pairs = (answer as? vn.chambai.core.data.QuestionAnswer.PairsAnswer)?.pairs.orEmpty()
            structure.leftItems.forEachIndexed { i, left ->
                val rightIdx = pairs[i]
                val rightText = rightIdx?.let { structure.rightItems.getOrNull(it) } ?: "?"
                val letter = rightIdx?.let { "abcdef".getOrNull(it) } ?: '?'
                LatexText(
                    text = "${i + 1}. $left  →  $letter) $rightText",
                    fontSize = MaterialTheme.typography.bodySmall.fontSize,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f)
                )
            }
            Text(
                "(Ghép đôi — chấm thủ công)",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
            )
        }
        is vn.chambai.core.data.QuestionStructure.Ordering -> {
            val order = (answer as? vn.chambai.core.data.QuestionAnswer.SequenceAnswer)?.order
                ?: structure.items.indices.toList()
            structure.items.forEachIndexed { i, text ->
                val letter = "abcdef".getOrNull(i) ?: '?'
                LatexText(
                    text = "$letter) $text",
                    fontSize = MaterialTheme.typography.bodySmall.fontSize,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f)
                )
            }
            val seqText = order.joinToString(" → ") { "abcdef".getOrNull(it)?.toString() ?: "?" }
            Text(
                "Thứ tự đúng: $seqText",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary
            )
        }
        null -> Text(
            "(Không đọc được cấu trúc câu hỏi)",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error
        )
    }
}

// ---- List row (tap to edit) ----

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun QuestionRow(
    q: QuestionEntity,
    isSelected: Boolean,
    selectionMode: Boolean,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
    onDelete: () -> Unit
) {
    val needsReview = QuestionExtractor.NEEDS_REVIEW_TAG in q.tags
    val cardColor = when {
        isSelected -> MaterialTheme.colorScheme.primaryContainer
        needsReview -> WarningBgColor
        else -> MaterialTheme.colorScheme.surface
    }
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onTap,
                onLongClick = onLongPress
            ),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = cardColor)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.Top
        ) {
            if (selectionMode) {
                Checkbox(
                    checked = isSelected,
                    onCheckedChange = { onTap() },
                    modifier = Modifier.padding(end = 4.dp)
                )
            }
            Column(Modifier.weight(1f)) {
                if (needsReview) {
                    AssistChip(
                        onClick = onTap,
                        label = { Text("Cần kiểm tra đáp án") },
                        leadingIcon = {
                            Icon(Icons.Default.Warning, null, modifier = Modifier.height(16.dp))
                        },
                        colors = AssistChipDefaults.assistChipColors(
                            labelColor = WarningColor,
                            leadingIconContentColor = WarningColor
                        )
                    )
                    Spacer(Modifier.height(4.dp))
                }
                LatexText(
                    text = q.content,
                    fontSize = MaterialTheme.typography.bodyMedium.fontSize,
                    bold = true
                )
                Spacer(Modifier.height(6.dp))
                QuestionBodyPreview(q, needsReview)
                Spacer(Modifier.height(6.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    DifficultyBadge(q.difficulty)
                    if (q.subject.isNotBlank() || q.tags.isNotBlank()) {
                        Text(
                            "${q.subject}${if (q.tags.isNotBlank()) " · ${q.tags}" else ""}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                        )
                    }
                }
            }
            if (!selectionMode) {
                IconButton(onClick = onTap) {
                    Icon(Icons.Default.Edit, "Sửa", tint = MaterialTheme.colorScheme.primary)
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Default.Delete, "Xoá", tint = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

@Composable
private fun EmptyState(
    onImport: () -> Unit,
    onOpenTemplates: () -> Unit,
    onAddNew: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            "Chưa có câu hỏi nào",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "Tải mẫu file để soạn nhanh hoặc chọn file đã có sẵn:",
            style = MaterialTheme.typography.bodyMedium
        )
        Spacer(Modifier.height(8.dp))
        Card {
            Text(
                """• .docx  Word — soạn câu hỏi + công thức Toán bằng MathType / Equation Editor (đẹp nhất)
• .xlsx  Excel — tiêu đề cột "Câu hỏi / A / B / C / D / Đáp án" tự động nhận
• .csv   Bảng tính dấu phẩy/tab — giống .xlsx
• .txt   Văn bản thuần với "Câu N:" + "A./B./C./D." + "Đáp án:"
• .json  Schema gốc của app

PDF sẽ được hỗ trợ trong bản cập nhật tiếp theo (cần AI để đọc công thức Toán).""",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(12.dp)
            )
        }
        Spacer(Modifier.height(24.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onAddNew) {
                Icon(Icons.Default.Add, contentDescription = null)
                Spacer(Modifier.height(0.dp))
                Text("  Thêm tay")
            }
            OutlinedButton(onClick = onImport) {
                Icon(Icons.Default.Upload, contentDescription = null)
                Spacer(Modifier.height(0.dp))
                Text("  Chọn file")
            }
        }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(onClick = onOpenTemplates) {
            Icon(Icons.Default.Info, contentDescription = null)
            Spacer(Modifier.height(0.dp))
            Text("  Xem mẫu & hướng dẫn")
        }
    }
}

private val WarningColor = Color(0xFFD97706)
private val WarningBgColor = Color(0xFFFEF3C7)

// MIME filter for the system file picker. `*/*` is the fallback because
// some pickers (e.g. Drive) don't honour every official MIME. PDF is
// intentionally absent — see Format.PdfDisabled.
private val IMPORT_MIME_TYPES = arrayOf(
    "application/json",
    "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
    "text/csv",
    "text/tab-separated-values",
    "text/plain",
    "*/*"
)

class QuestionBankViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = QuestionBankRepository(app)
    private val prefs = app.getSharedPreferences("chambai_question_bank", Context.MODE_PRIVATE)
    private val mathTypeDialogSeenKey = "mathtype_legacy_dialog_seen"

    /** Sentinel for "Tất cả" filter (no folder restriction). Real folder ids start at 1. */
    private val ALL_FOLDERS_SENTINEL = -2L

    /** Currently selected folder filter. `null` = uncategorised bucket; sentinel = show all. */
    private val _filterFolderId = MutableStateFlow<Long?>(ALL_FOLDERS_SENTINEL)
    val filterFolderId: StateFlow<Long?> = _filterFolderId.asStateFlow()

    val folders: StateFlow<List<QuestionFolderEntity>> =
        repo.observeFolders()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val folderCounts: StateFlow<List<FolderCount>> =
        repo.observeFolderCounts()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /**
     * Visible question list — switches between observeAll() and observeByFolder()
     * based on [filterFolderId]. We do this in the VM (not the screen) so the
     * StateFlow stays alive across recomposition.
     */
    val items: StateFlow<List<QuestionEntity>> =
        _filterFolderId
            .let { filterFlow ->
                combine(filterFlow, repo.observeAll()) { _, _ -> Unit }
                    .let { _ ->
                        // We re-derive on each filter change. Cheaper than nested flows.
                        kotlinx.coroutines.flow.flow {
                            filterFlow.collect { f ->
                                val source = when (f) {
                                    ALL_FOLDERS_SENTINEL -> repo.observeAll()
                                    else -> repo.observeByFolder(f)
                                }
                                source.collect { list -> emit(list) }
                            }
                        }
                    }
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Multi-select state — empty set means selection mode is off. */
    private val _selectedIds = MutableStateFlow<Set<Long>>(emptySet())
    val selectedIds: StateFlow<Set<Long>> = _selectedIds.asStateFlow()

    fun setFilter(folderId: Long?) {
        _filterFolderId.value = folderId
        _selectedIds.value = emptySet()  // exit selection mode on filter change
    }

    /** Caller passes the sentinel value when they mean "Tất cả". */
    val allFoldersSentinel: Long get() = ALL_FOLDERS_SENTINEL

    fun toggleSelection(id: Long) {
        val current = _selectedIds.value
        _selectedIds.value = if (id in current) current - id else current + id
    }

    fun clearSelection() { _selectedIds.value = emptySet() }

    fun selectAllVisible() {
        _selectedIds.value = items.value.map { it.id }.toSet()
    }

    fun deleteSelected() {
        val ids = _selectedIds.value.toList()
        _selectedIds.value = emptySet()
        viewModelScope.launch {
            repo.deleteQuestions(ids)
            _events.emit("Đã xoá ${ids.size} câu")
        }
    }

    fun moveSelectedTo(folderId: Long?) {
        val ids = _selectedIds.value.toList()
        _selectedIds.value = emptySet()
        viewModelScope.launch {
            repo.moveQuestionsToFolder(ids, folderId)
            _events.emit("Đã di chuyển ${ids.size} câu")
        }
    }

    fun copySelectedTo(folderId: Long?) {
        val ids = _selectedIds.value.toList()
        _selectedIds.value = emptySet()
        viewModelScope.launch {
            repo.copyQuestionsToFolder(ids, folderId)
            _events.emit("Đã sao chép ${ids.size} câu")
        }
    }

    fun createFolder(name: String) {
        if (name.isBlank()) return
        viewModelScope.launch {
            val id = repo.createFolder(name)
            _events.emit("Đã tạo nhóm \"$name\"")
            _filterFolderId.value = id
        }
    }

    fun renameFolder(folder: QuestionFolderEntity, newName: String) {
        if (newName.isBlank() || newName == folder.name) return
        viewModelScope.launch { repo.renameFolder(folder, newName) }
    }

    fun deleteFolder(folder: QuestionFolderEntity) {
        viewModelScope.launch {
            repo.deleteFolder(folder)
            if (_filterFolderId.value == folder.id) _filterFolderId.value = ALL_FOLDERS_SENTINEL
            _events.emit("Đã xoá nhóm — câu hỏi chuyển về Chưa phân loại")
        }
    }

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val events = _events.asSharedFlow()

    private val _pendingPreview = MutableStateFlow<ImportPreview?>(null)
    val pendingPreview: StateFlow<ImportPreview?> = _pendingPreview.asStateFlow()

    /** Editable copy of pendingPreview.questions — answer changes write here. */
    private val _previewQuestions = MutableStateFlow<List<QuestionEntity>>(emptyList())
    val previewQuestions: StateFlow<List<QuestionEntity>> = _previewQuestions.asStateFlow()

    private val _editing = MutableStateFlow<QuestionEntity?>(null)
    val editing: StateFlow<QuestionEntity?> = _editing.asStateFlow()

    /** One-shot trigger: a freshly-imported preview contains MathType-legacy markers. */
    private val _showMathTypeDialog = MutableStateFlow(false)
    val showMathTypeDialog: StateFlow<Boolean> = _showMathTypeDialog.asStateFlow()

    fun delete(q: QuestionEntity) {
        viewModelScope.launch { repo.delete(q) }
    }

    fun clearAll() {
        viewModelScope.launch {
            repo.clearAll()
            _events.emit("Đã xoá ngân hàng câu hỏi")
        }
    }

    fun importFile(context: Context, uri: Uri) {
        viewModelScope.launch {
            val mime = context.contentResolver.getType(uri).orEmpty().lowercase()
            val name = uri.lastPathSegment.orEmpty().lowercase()
            val format = detectFormat(name, mime)
            try {
                val preview = withContext(Dispatchers.IO) {
                    when (format) {
                        Format.Docx -> context.contentResolver.openInputStream(uri)!!.use {
                            repo.previewDocx(it)
                        }
                        Format.Txt -> context.contentResolver.openInputStream(uri)!!.use {
                            repo.previewTxt(it)
                        }
                        Format.Csv -> context.contentResolver.openInputStream(uri)!!.use {
                            repo.previewCsv(it)
                        }
                        Format.Xlsx -> context.contentResolver.openInputStream(uri)!!.use {
                            repo.previewXlsx(it)
                        }
                        Format.Json -> {
                            val text = context.contentResolver.openInputStream(uri)
                                ?.bufferedReader()?.use { it.readText() }
                            if (text == null) null else repo.previewJson(text)
                        }
                        Format.PdfDisabled, Format.Unknown -> null
                    }
                }
                if (format == Format.PdfDisabled) {
                    _events.emit(
                        "PDF tạm thời chưa hỗ trợ — sẽ tích hợp AI sớm. " +
                            "Dùng .docx (kèm MathType cho công thức) hoặc .xlsx/.csv để có kết quả tốt nhất."
                    )
                } else if (preview == null) {
                    _events.emit("Định dạng chưa hỗ trợ: $name")
                } else {
                    _pendingPreview.value = preview
                    _previewQuestions.value = preview.questions
                    maybeShowMathTypeDialog(preview.questions)
                }
            } catch (e: Throwable) {
                _events.emit("Lỗi đọc file: ${e.message ?: e.javaClass.simpleName}")
            }
        }
    }

    fun editPreviewAnswer(index: Int, newCorrectIndex: Int) {
        val current = _previewQuestions.value.toMutableList()
        if (index !in current.indices) return
        val q = current[index]
        // Only SingleChoice items can have their correct answer overridden
        // from this preview dialog — non-Single types are produced rarely
        // and must be edited in the main bank.
        val newAnswer = vn.chambai.core.data.QuestionAnswer.SingleIndex(newCorrectIndex.coerceIn(0, 3))
        current[index] = q.copy(
            answerJson = vn.chambai.core.data.QuestionJson.encodeAnswer(newAnswer),
            tags = q.tags
                .replace(QuestionExtractor.NEEDS_REVIEW_TAG, "")
                .trim().trimStart(',').trimEnd(',').trim()
        )
        _previewQuestions.value = current
    }

    fun commitPendingPreview() {
        val current = _previewQuestions.value
        if (current.isEmpty()) {
            cancelPendingPreview()
            return
        }
        // Inherit folder from current filter so imports stay where the user is browsing.
        val targetFolder = _filterFolderId.value.let { f ->
            if (f == ALL_FOLDERS_SENTINEL) null else f
        }
        val tagged = if (targetFolder == null) current else current.map { it.copy(folderId = targetFolder) }
        viewModelScope.launch {
            val saved = withContext(Dispatchers.IO) { repo.commitPreview(tagged) }
            val needsReview = current.count { QuestionExtractor.NEEDS_REVIEW_TAG in it.tags }
            _events.emit(
                buildString {
                    append("Đã lưu $saved câu")
                    if (needsReview > 0) append(" · $needsReview câu cần kiểm tra")
                }
            )
            _pendingPreview.value = null
            _previewQuestions.value = emptyList()
        }
    }

    fun cancelPendingPreview() {
        val abandoned = _previewQuestions.value
        _pendingPreview.value = null
        _previewQuestions.value = emptyList()
        if (abandoned.isNotEmpty()) {
            viewModelScope.launch(Dispatchers.IO) { repo.discardPreviewImages(abandoned) }
        }
    }

    fun dismissMathTypeDialog() {
        _showMathTypeDialog.value = false
        prefs.edit().putBoolean(mathTypeDialogSeenKey, true).apply()
    }

    private fun maybeShowMathTypeDialog(questions: List<QuestionEntity>) {
        if (prefs.getBoolean(mathTypeDialogSeenKey, false)) return
        val hasLegacy = questions.any { q ->
            if ("[MATHTYPE_LEGACY:" in q.content) return@any true
            val s = runCatching { q.decodeStructure() }.getOrNull() ?: return@any false
            val texts = when (s) {
                is vn.chambai.core.data.QuestionStructure.SingleChoice -> s.options
                is vn.chambai.core.data.QuestionStructure.MultiSelect -> s.options
                is vn.chambai.core.data.QuestionStructure.TrueFalseGroup -> s.subStatements
                else -> emptyList()
            }
            texts.any { "[MATHTYPE_LEGACY:" in it }
        }
        if (hasLegacy) _showMathTypeDialog.value = true
    }

    fun startEditing(q: QuestionEntity) { _editing.value = q }

    /** Open the edit dialog with a blank entity for adding a new question.
     * Pre-fills folderId from the current filter so the question lands where
     * the user is browsing. */
    fun startNew() {
        val preset = _filterFolderId.value.let { f ->
            if (f == ALL_FOLDERS_SENTINEL) null else f
        }
        _editing.value = QuestionEntity.singleChoice(
            subject = "Khác",
            content = "",
            options = listOf("", "", "", ""),
            correctIndex = 0,
            difficulty = 3,
            tags = "",
            folderId = preset
        )
    }

    fun cancelEdit() { _editing.value = null }

    fun saveEdit(updated: QuestionEntity) {
        _editing.value = null
        viewModelScope.launch {
            if (updated.id == 0L) {
                repo.insert(updated)
                _events.emit("Đã thêm câu hỏi")
            } else {
                repo.update(updated)
                _events.emit("Đã cập nhật câu hỏi")
            }
        }
    }

    private enum class Format { Docx, Txt, Json, Csv, Xlsx, PdfDisabled, Unknown }

    private fun detectFormat(name: String, mime: String): Format = when {
        name.endsWith(".docx") || "wordprocessingml" in mime -> Format.Docx
        name.endsWith(".xlsx") || "spreadsheetml" in mime -> Format.Xlsx
        name.endsWith(".csv") || name.endsWith(".tsv") ||
            mime == "text/csv" || mime == "text/tab-separated-values" -> Format.Csv
        name.endsWith(".json") || mime == "application/json" -> Format.Json
        // PDF intentionally disabled until AI-assisted parsing lands —
        // current offline math/figure extraction quality isn't good
        // enough to ship. PdfParser & friends stay in the codebase.
        name.endsWith(".pdf") || mime == "application/pdf" -> Format.PdfDisabled
        name.endsWith(".txt") || mime == "text/plain" -> Format.Txt
        else -> Format.Unknown
    }
}
