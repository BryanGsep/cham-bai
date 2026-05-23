package vn.chambai.feature.omr.ui.history

import android.app.Application
import android.content.Intent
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material3.Card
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import vn.chambai.core.data.GradingHistoryEntity
import vn.chambai.feature.omr.data.OmrRepository
import vn.chambai.feature.omr.report.HtmlReport
import java.io.File
import java.text.SimpleDateFormat
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    onBack: () -> Unit,
    viewModel: HistoryViewModel = viewModel()
) {
    val context = LocalContext.current
    val items by viewModel.history.collectAsState()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Lịch sử chấm bài") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Quay lại")
                    }
                },
                actions = {
                    if (items.isNotEmpty()) {
                        IconButton(onClick = { viewModel.exportCsv(context) }) {
                            Icon(Icons.Default.FileDownload, contentDescription = "Xuất CSV")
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
    ) { padding ->
        if (items.isEmpty()) {
            Column(
                modifier = Modifier.padding(padding).fillMaxSize().padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("Chưa có bài chấm nào")
                Spacer(Modifier.height(8.dp))
                Text(
                    "Quay lại Chấm trắc nghiệm để chấm phiếu đầu tiên.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.padding(padding).fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(items, key = { it.id }) { e ->
                    HistoryRow(
                        entry = e,
                        onDelete = { viewModel.delete(e.id) },
                        onShareReport = { HtmlReport.share(context, e, examTitle = null) }
                    )
                }
            }
        }
    }
}

@Composable
private fun HistoryRow(
    entry: GradingHistoryEntity,
    onDelete: () -> Unit,
    onShareReport: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    "%.1f / 10".format(entry.score),
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    "Đúng ${entry.correctCount} · Sai ${entry.wrongCount} · Trống ${entry.blankCount}",
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    "Mã đề ${entry.examCode} · ${formatDate(entry.gradedAt)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                )
                if (entry.studentId.isNotBlank()) {
                    Text(
                        "SBD ${entry.studentId}",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
            IconButton(onClick = onShareReport) {
                Icon(Icons.Default.Description, contentDescription = "Báo cáo HTML")
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Default.Delete, contentDescription = "Xoá",
                    tint = MaterialTheme.colorScheme.error)
            }
        }
    }
}

private fun formatDate(epochMillis: Long): String =
    SimpleDateFormat("dd/MM HH:mm", Locale("vi", "VN")).format(epochMillis)

class HistoryViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = OmrRepository(app)

    val history: StateFlow<List<GradingHistoryEntity>> =
        repo.observeHistory()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun delete(id: Long) {
        viewModelScope.launch { repo.deleteHistory(id) }
    }

    /**
     * Export history to CSV in Vietnamese-friendly format and offer it via share intent.
     * Uses BOM + UTF-8 so Excel opens diacritics correctly.
     */
    fun exportCsv(context: android.content.Context) {
        viewModelScope.launch {
            val rows = history.value
            val sb = StringBuilder()
            sb.append("﻿") // UTF-8 BOM for Excel
            sb.append("Thời gian,Mã đề,SBD,Tổng câu,Đúng,Sai,Trống,Điểm\n")
            for (e in rows) {
                sb.append("${formatDate(e.gradedAt)},")
                sb.append("${e.examCode},")
                sb.append("${e.studentId},")
                sb.append("${e.totalQuestions},")
                sb.append("${e.correctCount},")
                sb.append("${e.wrongCount},")
                sb.append("${e.blankCount},")
                sb.append("%.2f\n".format(e.score))
            }
            val file = File(context.cacheDir, "lich-su-cham-${System.currentTimeMillis()}.csv")
            file.writeText(sb.toString(), Charsets.UTF_8)

            val uri = FileProvider.getUriForFile(
                context, "${context.packageName}.fileprovider", file
            )
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/csv"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "Lịch sử chấm bài")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(
                Intent.createChooser(intent, "Chia sẻ CSV").apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
        }
    }
}
