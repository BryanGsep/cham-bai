package vn.chambai.feature.pdf.ui

import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import vn.chambai.feature.pdf.engine.ImportTemplates
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImportTemplatesScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Mẫu & Hướng dẫn") },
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
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item { Intro() }
            items(TEMPLATES, key = { it.id }) { t ->
                TemplateCard(
                    info = t,
                    onDownload = { saveAndOpen(context, t) },
                    onShare = { share(context, t) }
                )
            }
            item { PdfComingSoonBanner() }
        }
    }
}

@Composable
private fun Intro() {
    Card(shape = RoundedCornerShape(12.dp)) {
        Column(Modifier.padding(16.dp)) {
            Text(
                "Hướng dẫn nhập câu hỏi",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "Tải mẫu cho định dạng phù hợp với cách bạn soạn đề. " +
                    "Mỗi mẫu chứa sẵn 3 câu (Toán + Sử + Lý) — chỉnh sửa rồi import lại vào ChấmBài.",
                style = MaterialTheme.typography.bodyMedium
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "Để giữ công thức Toán đúng đẹp: soạn trong Word, dùng " +
                    "Insert → Equation hoặc MathType, xuất .docx.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
            )
        }
    }
}

@Composable
private fun TemplateCard(
    info: TemplateInfo,
    onDownload: () -> Unit,
    onShare: () -> Unit
) {
    Card(shape = RoundedCornerShape(12.dp)) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(info.title, fontWeight = FontWeight.SemiBold,
                    style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.fillMaxWidth().weight(1f))
                Text(info.extension,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary)
            }
            Spacer(Modifier.height(4.dp))
            Text(info.description, style = MaterialTheme.typography.bodySmall)
            if (info.preview.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant
                    ),
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        info.preview,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(8.dp),
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f)
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onDownload, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.Download, null,
                        modifier = Modifier.height(16.dp))
                    Spacer(Modifier.height(0.dp))
                    Text("  Tải mẫu")
                }
                OutlinedButton(onClick = onShare, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.Share, null,
                        modifier = Modifier.height(16.dp))
                    Spacer(Modifier.height(0.dp))
                    Text("  Chia sẻ")
                }
            }
        }
    }
}

@Composable
private fun PdfComingSoonBanner() {
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = WarningBg)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Default.Warning, null, tint = WarningFg)
            Spacer(Modifier.height(0.dp))
            Column(modifier = Modifier.padding(start = 12.dp)) {
                Text(
                    "Import PDF — sắp ra mắt",
                    fontWeight = FontWeight.SemiBold,
                    color = WarningFg
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    "Đang chờ tích hợp AI để đọc công thức Toán/Lý/Hoá trong PDF chính xác. " +
                        "Trong lúc chờ, hãy dùng .docx (Word + MathType) để có chất lượng tốt nhất.",
                    style = MaterialTheme.typography.bodySmall,
                    color = WarningFg
                )
            }
        }
    }
}

// ---- Download / share via FileProvider ----

private fun saveAndOpen(context: Context, info: TemplateInfo) {
    val file = writeTemplate(context, info)
    val uri = FileProvider.getUriForFile(
        context, "${context.packageName}.fileprovider", file
    )
    val intent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, info.mimeType)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    val chooser = Intent.createChooser(intent, "Mở mẫu bằng…").apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(chooser) }
}

private fun share(context: Context, info: TemplateInfo) {
    val file = writeTemplate(context, info)
    val uri = FileProvider.getUriForFile(
        context, "${context.packageName}.fileprovider", file
    )
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = info.mimeType
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_SUBJECT, info.filename)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    val chooser = Intent.createChooser(intent, "Chia sẻ mẫu").apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(chooser) }
}

private fun writeTemplate(context: Context, info: TemplateInfo): File {
    val dir = File(context.cacheDir, "templates").apply { mkdirs() }
    val file = File(dir, info.filename)
    when (info.id) {
        "docx" -> file.writeBytes(ImportTemplates.docx())
        "xlsx" -> file.writeBytes(ImportTemplates.xlsx())
        "csv" -> file.writeText(ImportTemplates.csv(), Charsets.UTF_8)
        "txt" -> file.writeText(ImportTemplates.txt(), Charsets.UTF_8)
        "json" -> file.writeText(ImportTemplates.json(), Charsets.UTF_8)
    }
    return file
}

// ---- Data ----

private data class TemplateInfo(
    val id: String,
    val title: String,
    val extension: String,
    val filename: String,
    val mimeType: String,
    val description: String,
    val preview: String
)

private val TEMPLATES = listOf(
    TemplateInfo(
        id = "docx",
        title = "Word — đầy đủ công thức Toán",
        extension = ".docx",
        filename = "chambai_mau_cau_hoi.docx",
        mimeType = "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
        description = "Định dạng đề nghị. Soạn trong Word với Insert → Equation hoặc " +
            "MathType. ChấmBài giữ nguyên công thức inline trong câu hỏi và đáp án.",
        preview = ""
    ),
    TemplateInfo(
        id = "xlsx",
        title = "Excel — bảng tính",
        extension = ".xlsx",
        filename = "chambai_mau_cau_hoi.xlsx",
        mimeType = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
        description = "Mỗi hàng = 1 câu. Cột: Câu hỏi / A / B / C / D / Đáp án / Môn / Tags. " +
            "Tiêu đề cột được tự động nhận diện.",
        preview = ""
    ),
    TemplateInfo(
        id = "csv",
        title = "CSV / TSV",
        extension = ".csv",
        filename = "chambai_mau_cau_hoi.csv",
        mimeType = "text/csv",
        description = "Cùng schema với Excel nhưng dấu phẩy/tab phân cách. UTF-8 BOM " +
            "có sẵn để Excel mở đúng tiếng Việt.",
        preview = "Câu hỏi,A,B,C,D,Đáp án,Môn,Tags\n" +
            "Thủ đô VN?,Hà Nội,TP HCM,Đà Nẵng,Hải Phòng,A,Sử,vn"
    ),
    TemplateInfo(
        id = "txt",
        title = "Văn bản thuần",
        extension = ".txt",
        filename = "chambai_mau_cau_hoi.txt",
        mimeType = "text/plain",
        description = "Định dạng đơn giản nhất: `Câu N:` + 4 dòng A/B/C/D + `Đáp án:`. " +
            "Cho phép paste từ Zalo hoặc email.",
        preview = "Câu 1: Đơn vị đo lực?\nA. Joule\nB. Watt\nC. Newton\nD. Pascal\nĐáp án: C"
    ),
    TemplateInfo(
        id = "json",
        title = "JSON — schema gốc",
        extension = ".json",
        filename = "chambai_mau_cau_hoi.json",
        mimeType = "application/json",
        description = "Dành cho user kỹ thuật hoặc community pack. Mỗi câu là 1 object " +
            "với content, options[4], correctIndex, subject, tags.",
        preview = "[\n  {\n    \"content\": \"…\",\n    \"options\": [\"A\",\"B\",\"C\",\"D\"],\n    \"correctIndex\": 0\n  }\n]"
    )
)

private val WarningFg = Color(0xFFD97706)
private val WarningBg = Color(0xFFFEF3C7)
