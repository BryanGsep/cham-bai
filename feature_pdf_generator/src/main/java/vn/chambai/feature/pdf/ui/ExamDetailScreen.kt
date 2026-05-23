package vn.chambai.feature.pdf.ui

import android.content.Context
import android.content.Intent
import android.graphics.pdf.PdfDocument
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.IosShare
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import vn.chambai.core.data.AnswerKeyEntity
import vn.chambai.core.data.ChamBaiDatabase
import vn.chambai.feature.pdf.data.ExamRepository
import vn.chambai.feature.phieu.data.CustomPhieuRepository
import vn.chambai.feature.phieu.matcher.PhieuMatcher
import vn.chambai.feature.phieu.model.PhieuLibrary
import vn.chambai.feature.phieu.model.PhieuTemplate
import vn.chambai.feature.phieu.ui.match.PhieuMismatchBadge
import vn.chambai.feature.phieu.ui.match.PhieuMismatchConfirmDialog
import vn.chambai.feature.phieu.ui.match.PhieuMismatchReportCard
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExamDetailScreen(
    examId: Long,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val repo = remember { ExamRepository(context) }
    val customPhieuRepo = remember { CustomPhieuRepository(context) }
    val scope = rememberCoroutineScope()
    val snackHost = remember { SnackbarHostState() }

    val exam by repo.observeExam(examId).collectAsState(initial = null)
    val variants by repo.observeVariants(examId).collectAsState(initial = emptyList())

    var showExportDialog by remember { mutableStateOf(false) }
    var showPhieuPicker by remember { mutableStateOf(false) }
    var pendingPhieuConfirm by remember { mutableStateOf<PhieuTemplate?>(null) }
    var showEditDialog by remember { mutableStateOf(false) }
    var showAddDialog by remember { mutableStateOf(false) }
    var showRegenerateConfirm by remember { mutableStateOf(false) }
    var showCartPicker by remember { mutableStateOf(false) }
    var working by remember { mutableStateOf(false) }
    val cartIds = remember(exam) { exam?.questionIdsJson?.let { repo.decodeQuestionIds(it) }.orEmpty() }

    val allTemplates = remember {
        // CustomPhieuRepository.items is a StateFlow — read snapshot is fine at compose time.
        customPhieuRepo.items.value.sortedByDescending { it.id } + PhieuLibrary.all
    }

    val currentTemplate = remember(exam) {
        exam?.phieuTemplateId?.let { tid -> allTemplates.firstOrNull { it.id == tid } }
    }
    val typedAnswers = remember(variants) {
        variants.firstOrNull()?.let { v ->
            v.questionCount to v.decodeAnswers()
        }
    }
    val currentReport = remember(currentTemplate, typedAnswers) {
        val (count, answers) = typedAnswers ?: return@remember null
        val t = currentTemplate ?: return@remember null
        PhieuMatcher.check(t, count, answers)
    }

    if (showCartPicker) {
        QuestionCartPicker(
            initialSelection = cartIds.toSet(),
            onConfirm = { ids ->
                scope.launch {
                    repo.setExamQuestions(examId, ids.toList())
                    snackHost.showSnackbar("Đã cập nhật giỏ — bấm 'Tạo lại' để áp dụng")
                }
                showCartPicker = false
            },
            onCancel = { showCartPicker = false }
        )
        return
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(exam?.title ?: "Đề thi") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Quay lại")
                    }
                },
                actions = {
                    IconButton(onClick = { showEditDialog = true }) {
                        Icon(Icons.Default.Edit, "Sửa")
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
        val ex = exam ?: return@Scaffold
        LazyColumn(
            modifier = Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                    Column(Modifier.padding(16.dp)) {
                        Text(ex.title, style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold)
                        Text("${ex.subject} · ${ex.questionCount} câu", color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
            item {
                Card(
                    modifier = Modifier.fillMaxWidth().clickable { showCartPicker = true },
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("Giỏ câu hỏi", style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                            Text(
                                if (cartIds.isEmpty()) "Dùng folder pool (legacy) — bấm để chuyển sang giỏ"
                                else "${cartIds.size} câu trong giỏ",
                                fontWeight = FontWeight.SemiBold,
                                color = if (cartIds.isEmpty())
                                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                                else MaterialTheme.colorScheme.primary
                            )
                        }
                        Text("Sửa giỏ", color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
            item {
                Card(
                    modifier = Modifier.fillMaxWidth().clickable { showPhieuPicker = true },
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("Loại phiếu in", style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                            Text(currentTemplate?.title ?: "(Chưa chọn — bấm để chọn)",
                                fontWeight = FontWeight.SemiBold)
                        }
                        PhieuMismatchBadge(report = currentReport)
                    }
                }
            }
            currentReport?.takeIf { !it.isClean }?.let { rpt ->
                item { PhieuMismatchReportCard(report = rpt) }
            }
            item {
                Text("Mã đề (${variants.size})", style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(top = 8.dp, bottom = 4.dp))
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    androidx.compose.material3.OutlinedButton(
                        onClick = { showAddDialog = true },
                        enabled = !working,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Add, null)
                        Spacer(Modifier.width(4.dp))
                        Text("Tạo thêm")
                    }
                    androidx.compose.material3.OutlinedButton(
                        onClick = { showRegenerateConfirm = true },
                        enabled = !working && variants.isNotEmpty(),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Refresh, null)
                        Spacer(Modifier.width(4.dp))
                        Text("Tạo lại")
                    }
                }
                if (working) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("Đang tạo mã đề…", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            if (variants.isEmpty()) {
                item {
                    Text(
                        "Chưa có mã đề nào. Quay lại 'Tạo đề mới' để generate.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                    )
                }
            } else {
                items(variants, key = { it.id }) { v ->
                    VariantRow(
                        variant = v,
                        onOpen = { openVariantPdf(context, v) }
                    )
                }
            }
            item {
                Spacer(Modifier.height(8.dp))
                Card(
                    modifier = Modifier.fillMaxWidth().clickable(enabled = variants.isNotEmpty()) {
                        if (currentReport?.hasError == true) {
                            scope.launch { snackHost.showSnackbar("Phiếu không phù hợp — đổi phiếu để xuất") }
                        } else {
                            showExportDialog = true
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (variants.isEmpty() || currentReport?.hasError == true)
                            MaterialTheme.colorScheme.surfaceVariant
                        else MaterialTheme.colorScheme.primaryContainer
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.IosShare, contentDescription = null)
                        Spacer(Modifier.width(12.dp))
                        Text("Xuất PDF tất cả mã đề", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }

    if (showPhieuPicker) {
        AlertDialog(
            onDismissRequest = { showPhieuPicker = false },
            title = { Text("Chọn phiếu cho đề (${allTemplates.size})") },
            text = {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth().clickable {
                                scope.launch { repo.setPhieuTemplate(examId, null) }
                                showPhieuPicker = false
                            }
                        ) {
                            Text("(Bỏ chọn phiếu)", modifier = Modifier.padding(12.dp))
                        }
                    }
                    items(allTemplates, key = { it.id }) { t ->
                        val report = typedAnswers?.let { (cnt, ans) -> PhieuMatcher.check(t, cnt, ans) }
                        Card(
                            modifier = Modifier.fillMaxWidth().clickable {
                                if (report != null && report.hasError) {
                                    pendingPhieuConfirm = t
                                } else {
                                    scope.launch { repo.setPhieuTemplate(examId, t.id) }
                                    showPhieuPicker = false
                                }
                            }
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(t.title, fontWeight = FontWeight.SemiBold)
                                    Text("${t.format} · ${t.questionCount} câu",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
                                }
                                PhieuMismatchBadge(report = report)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showPhieuPicker = false }) { Text("Đóng") }
            }
        )
    }

    pendingPhieuConfirm?.let { t ->
        val report = typedAnswers?.let { (cnt, ans) -> PhieuMatcher.check(t, cnt, ans) } ?: return@let
        PhieuMismatchConfirmDialog(
            template = t,
            report = report,
            onConfirm = {
                scope.launch { repo.setPhieuTemplate(examId, t.id) }
                pendingPhieuConfirm = null
                showPhieuPicker = false
            },
            onDismiss = { pendingPhieuConfirm = null }
        )
    }

    if (showExportDialog) {
        AlertDialog(
            onDismissRequest = { showExportDialog = false },
            title = { Text("Xuất PDF") },
            text = { Text("Chọn cách xuất ${variants.size} mã đề:") },
            confirmButton = {
                TextButton(onClick = {
                    showExportDialog = false
                    scope.launch {
                        val file = withContext(Dispatchers.IO) {
                            mergeVariantsPdf(context, exam?.title.orEmpty(), variants)
                        }
                        file?.let { shareFile(context, it, "application/pdf") }
                            ?: snackHost.showSnackbar("Không có PDF nào để gộp")
                    }
                }) { Text("Gộp 1 file") }
            },
            dismissButton = {
                TextButton(onClick = {
                    showExportDialog = false
                    scope.launch {
                        val file = withContext(Dispatchers.IO) {
                            zipVariants(context, exam?.title.orEmpty(), variants)
                        }
                        file?.let { shareFile(context, it, "application/zip") }
                            ?: snackHost.showSnackbar("Không có file nào để gói")
                    }
                }) { Text("ZIP nhiều file") }
            }
        )
    }

    if (showEditDialog && exam != null) {
        EditExamDialog(
            exam = exam!!,
            currentVariantCount = variants.size,
            onSave = { newTitle, newSubject, newQuestionCount, newVariantCount, shuffleQ, shuffleO ->
                scope.launch {
                    repo.updateExam(
                        examId = examId,
                        title = newTitle,
                        subject = newSubject,
                        questionCount = newQuestionCount,
                        variantCount = newVariantCount,
                        shuffleQuestions = shuffleQ,
                        shuffleOptions = shuffleO
                    )
                    snackHost.showSnackbar("Đã lưu thay đổi. Bấm 'Tạo lại' để áp dụng cho mã đề.")
                }
                showEditDialog = false
            },
            onDismiss = { showEditDialog = false }
        )
    }

    if (showAddDialog) {
        AddMoreCodesDialog(
            onConfirm = { addCount ->
                showAddDialog = false
                scope.launch {
                    working = true
                    val r = repo.regenerateForExam(
                        examId = examId,
                        append = true,
                        variantCountOverride = addCount
                    )
                    working = false
                    when (r) {
                        is ExamRepository.GenerationOutcome.Success ->
                            snackHost.showSnackbar("Đã thêm ${r.inserted} mã đề")
                        is ExamRepository.GenerationOutcome.Error ->
                            snackHost.showSnackbar(r.message)
                        is ExamRepository.GenerationOutcome.Insufficient ->
                            snackHost.showSnackbar("Ngân hàng không đủ câu hỏi cho ma trận")
                    }
                }
            },
            onDismiss = { showAddDialog = false }
        )
    }

    if (showRegenerateConfirm) {
        AlertDialog(
            onDismissRequest = { showRegenerateConfirm = false },
            title = { Text("Tạo lại toàn bộ mã đề?") },
            text = {
                Text(
                    "${variants.size} mã đề hiện tại sẽ bị xoá và thay bằng các mã đề mới. " +
                        "Lịch sử chấm bài giữ nguyên (mồ côi)."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showRegenerateConfirm = false
                    scope.launch {
                        working = true
                        val r = repo.regenerateForExam(examId = examId, append = false)
                        working = false
                        when (r) {
                            is ExamRepository.GenerationOutcome.Success ->
                                snackHost.showSnackbar("Đã tạo lại ${r.inserted} mã đề")
                            is ExamRepository.GenerationOutcome.Error ->
                                snackHost.showSnackbar(r.message)
                            is ExamRepository.GenerationOutcome.Insufficient ->
                                snackHost.showSnackbar("Ngân hàng không đủ câu hỏi")
                        }
                    }
                }) { Text("Tạo lại", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { showRegenerateConfirm = false }) { Text("Huỷ") }
            }
        )
    }
}

@Composable
private fun EditExamDialog(
    exam: vn.chambai.core.data.ExamPaperEntity,
    currentVariantCount: Int,
    onSave: (title: String, subject: String, questionCount: Int, variantCount: Int, shuffleQ: Boolean, shuffleO: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val repo = ExamRepository(androidx.compose.ui.platform.LocalContext.current)
    val cfg = remember(exam.id) { repo.decodeShuffleConfig(exam.shuffleConfigJson) }
    var title by remember { mutableStateOf(exam.title) }
    var subject by remember { mutableStateOf(exam.subject) }
    var questionCount by remember { mutableStateOf(exam.questionCount.toString()) }
    var variantCount by remember { mutableStateOf((cfg?.variantCount ?: currentVariantCount).toString()) }
    var shuffleQ by remember { mutableStateOf(cfg?.shuffleQuestions ?: true) }
    var shuffleO by remember { mutableStateOf(cfg?.shuffleOptions ?: true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Sửa thông tin đề") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = title, onValueChange = { title = it },
                    label = { Text("Tên đề") }, modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = subject, onValueChange = { subject = it },
                    label = { Text("Môn") }, modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = questionCount,
                    onValueChange = { questionCount = it.filter { c -> c.isDigit() }.take(3) },
                    label = { Text("Số câu / mã đề") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = variantCount,
                    onValueChange = { variantCount = it.filter { c -> c.isDigit() }.take(2) },
                    label = { Text("Số mã đề (khi tạo lại)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Text("Trộn thứ tự câu hỏi", Modifier.weight(1f))
                    Switch(checked = shuffleQ, onCheckedChange = { shuffleQ = it })
                }
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Text("Trộn thứ tự đáp án", Modifier.weight(1f))
                    Switch(checked = shuffleO, onCheckedChange = { shuffleO = it })
                }
                Text(
                    "Lưu ý: thay đổi số câu / shuffle config chỉ áp dụng khi bạn bấm 'Tạo lại'.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSave(
                    title.trim(),
                    subject.trim().ifEmpty { "Khác" },
                    questionCount.toIntOrNull()?.coerceIn(1, 200) ?: exam.questionCount,
                    variantCount.toIntOrNull()?.coerceIn(1, 99) ?: (cfg?.variantCount ?: 1),
                    shuffleQ,
                    shuffleO
                )
            }) { Text("Lưu") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Huỷ") } }
    )
}

@Composable
private fun AddMoreCodesDialog(
    onConfirm: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    var count by remember { mutableStateOf("1") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Tạo thêm mã đề") },
        text = {
            OutlinedTextField(
                value = count,
                onValueChange = { count = it.filter { c -> c.isDigit() }.take(2) },
                label = { Text("Số mã đề muốn thêm") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(onClick = {
                val n = count.toIntOrNull()?.coerceIn(1, 99) ?: 1
                onConfirm(n)
            }) { Text("Tạo") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Huỷ") } }
    )
}

@Composable
private fun VariantRow(variant: AnswerKeyEntity, onOpen: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onOpen),
        shape = RoundedCornerShape(8.dp)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
        ) {
            Icon(Icons.Default.Description, null,
                tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text("Mã đề ${variant.examCode}", fontWeight = FontWeight.SemiBold)
                Text("${variant.questionCount} câu", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
            }
            if (variant.examPdfPath != null) {
                Text("Mở PDF", color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

private fun openVariantPdf(context: Context, variant: AnswerKeyEntity) {
    val path = variant.examPdfPath ?: return
    val file = File(path)
    if (!file.exists()) return
    shareFile(context, file, "application/pdf", view = true)
}

private fun shareFile(
    context: Context,
    file: File,
    mime: String,
    view: Boolean = false
) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val intent = if (view) Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, mime)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    } else Intent(Intent.ACTION_SEND).apply {
        type = mime
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, if (view) "Mở PDF" else "Chia sẻ"))
}

private fun mergeVariantsPdf(
    context: Context,
    examTitle: String,
    variants: List<AnswerKeyEntity>
): File? {
    val pdfFiles = variants.mapNotNull { it.examPdfPath?.let(::File)?.takeIf { f -> f.exists() } }
    if (pdfFiles.isEmpty()) return null
    val outFile = File(context.cacheDir, "exam_${examTitle.take(20).replace(" ", "_")}_${System.currentTimeMillis()}.pdf")
    val merged = PdfDocument()
    try {
        var pageNum = 0
        pdfFiles.forEach { f ->
            val pfd = android.os.ParcelFileDescriptor.open(f, android.os.ParcelFileDescriptor.MODE_READ_ONLY)
            val renderer = android.graphics.pdf.PdfRenderer(pfd)
            for (i in 0 until renderer.pageCount) {
                val page = renderer.openPage(i)
                val bmp = android.graphics.Bitmap.createBitmap(page.width, page.height, android.graphics.Bitmap.Config.ARGB_8888)
                page.render(bmp, null, null, android.graphics.pdf.PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                page.close()
                val info = PdfDocument.PageInfo.Builder(page.width, page.height, ++pageNum).create()
                val outPage = merged.startPage(info)
                outPage.canvas.drawBitmap(bmp, 0f, 0f, null)
                merged.finishPage(outPage)
                bmp.recycle()
            }
            renderer.close()
            pfd.close()
        }
        FileOutputStream(outFile).use { merged.writeTo(it) }
    } finally {
        merged.close()
    }
    return outFile
}

private fun zipVariants(
    context: Context,
    examTitle: String,
    variants: List<AnswerKeyEntity>
): File? {
    val pdfFiles = variants.mapNotNull { v ->
        v.examPdfPath?.let(::File)?.takeIf { it.exists() }?.let { v.examCode to it }
    }
    if (pdfFiles.isEmpty()) return null
    val outFile = File(context.cacheDir, "exam_${examTitle.take(20).replace(" ", "_")}_${System.currentTimeMillis()}.zip")
    ZipOutputStream(FileOutputStream(outFile)).use { zip ->
        pdfFiles.forEach { (code, f) ->
            zip.putNextEntry(ZipEntry("ma_de_$code.pdf"))
            f.inputStream().use { it.copyTo(zip) }
            zip.closeEntry()
        }
    }
    return outFile
}

