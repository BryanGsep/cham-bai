package vn.chambai.feature.pdf.ui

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.LibraryBooks
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.Description
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import vn.chambai.core.data.ChamBaiDatabase
import vn.chambai.feature.pdf.data.QuestionBankRepository

/**
 * Landing screen for the "Quản lý đề thi" section. Three cards:
 *   1. Bộ câu hỏi    — manage source questions
 *   2. Đề thi         — list created exams (multi mã-đề)
 *   3. Tạo đề mới     — wizard to generate a new exam
 *
 * Read-only counters are pulled directly from Room flows.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExamHubScreen(
    onBack: () -> Unit,
    onOpenBank: () -> Unit,
    onOpenExams: () -> Unit,
    onCreateExam: () -> Unit
) {
    val context = LocalContext.current
    val bankRepo = remember { QuestionBankRepository(context) }
    val db = remember { ChamBaiDatabase.get(context) }

    val questionCount by bankRepo.observeCount().collectAsState(initial = 0)
    val exams by db.examPaperDao().observeAll().collectAsState(initial = emptyList())
    val variants by db.answerKeyDao().observeAll().collectAsState(initial = emptyList())

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Quản lý đề thi") },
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
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            HubCard(
                title = "Bộ câu hỏi",
                subtitle = "$questionCount câu trong ngân hàng",
                detail = "Thêm, sửa, nhập, phân loại câu hỏi",
                icon = Icons.AutoMirrored.Filled.LibraryBooks,
                onClick = onOpenBank
            )
            HubCard(
                title = "Đề thi",
                subtitle = "${exams.size} đề · ${variants.size} mã đề",
                detail = "Mỗi đề có nhiều mã đề, chọn phiếu, xuất PDF",
                icon = Icons.Default.Description,
                onClick = onOpenExams
            )
            HubCard(
                title = "Tạo đề mới",
                subtitle = "Trộn mã đề từ bộ câu hỏi",
                detail = "Chọn câu hỏi, số mã đề, phiếu in",
                icon = Icons.Default.AddCircleOutline,
                accent = true,
                onClick = onCreateExam
            )
        }
    }
}

@Composable
private fun HubCard(
    title: String,
    subtitle: String,
    detail: String,
    icon: ImageVector,
    accent: Boolean = false,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        colors = CardDefaults.cardColors(
            containerColor = if (accent) MaterialTheme.colorScheme.primaryContainer
            else MaterialTheme.colorScheme.surface
        ),
        shape = RoundedCornerShape(16.dp)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = if (accent) MaterialTheme.colorScheme.onPrimaryContainer
                else MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(40.dp)
            )
            Spacer(Modifier.size(16.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold)
                Text(subtitle, style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.height(2.dp))
                Text(detail, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
            }
        }
    }
}
