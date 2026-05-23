package vn.chambai.feature.pdf.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import vn.chambai.core.data.ChamBaiDatabase
import vn.chambai.core.data.QuestionEntity
import vn.chambai.core.data.QuestionFolderEntity

/**
 * Full-screen multi-select picker: teacher ticks individual questions from the
 * bank to build an exam cart. Supports folder filter + free-text search.
 *
 * Returns the final selected ids via [onConfirm]. [initialSelection] preloads
 * the cart so the dialog can be reopened to edit an existing exam.
 */
@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun QuestionCartPicker(
    initialSelection: Set<Long>,
    onConfirm: (Set<Long>) -> Unit,
    onCancel: () -> Unit
) {
    val context = LocalContext.current
    val db = remember { ChamBaiDatabase.get(context) }
    val allQuestions by db.questionDao().observeAll().collectAsState(initial = emptyList())
    val folders by db.questionFolderDao().observeAll().collectAsState(initial = emptyList())

    var selected by remember { mutableStateOf(initialSelection) }
    var query by remember { mutableStateOf("") }
    // null = no folder filter; -1L sentinel = "Chưa phân loại"
    var folderFilter by remember { mutableStateOf<Long?>(null) }

    val filtered = remember(allQuestions, query, folderFilter) {
        allQuestions.filter { q ->
            val matchesFolder = when (folderFilter) {
                null -> true
                -1L -> q.folderId == null
                else -> q.folderId == folderFilter
            }
            val matchesQuery = query.isBlank() ||
                q.content.contains(query, ignoreCase = true) ||
                q.subject.contains(query, ignoreCase = true)
            matchesFolder && matchesQuery
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Giỏ câu hỏi (${selected.size})") },
                navigationIcon = {
                    IconButton(onClick = onCancel) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Huỷ")
                    }
                },
                actions = {
                    IconButton(onClick = { onConfirm(selected) }, enabled = selected.isNotEmpty()) {
                        Icon(Icons.Default.Check, "Xong")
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
        Column(
            modifier = Modifier.padding(padding).fillMaxSize()
        ) {
            // Search bar
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text("Tìm câu hỏi") },
                leadingIcon = { Icon(Icons.Default.Search, null) },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
            )

            // Folder chips
            LazyColumn(
                modifier = Modifier.padding(horizontal = 16.dp),
                contentPadding = PaddingValues(bottom = 4.dp)
            ) {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = folderFilter == null,
                            onClick = { folderFilter = null },
                            label = { Text("Tất cả (${allQuestions.size})") }
                        )
                        FilterChip(
                            selected = folderFilter == -1L,
                            onClick = { folderFilter = if (folderFilter == -1L) null else -1L },
                            label = {
                                val cnt = allQuestions.count { it.folderId == null }
                                Text("Chưa phân loại ($cnt)")
                            }
                        )
                    }
                }
                item { Spacer(Modifier.height(4.dp)) }
                if (folders.isNotEmpty()) {
                    item {
                        androidx.compose.foundation.layout.FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            folders.forEach { folder ->
                                val cnt = allQuestions.count { it.folderId == folder.id }
                                FilterChip(
                                    selected = folderFilter == folder.id,
                                    onClick = {
                                        folderFilter = if (folderFilter == folder.id) null else folder.id
                                    },
                                    label = { Text("${folder.name} ($cnt)") }
                                )
                            }
                        }
                    }
                }
            }

            // Bulk action row: select-all / clear-all in current filter
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Hiển thị: ${filtered.size} câu",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = {
                    selected = selected + filtered.map { it.id }
                }) { Text("Chọn hết") }
                TextButton(onClick = {
                    val ids = filtered.map { it.id }.toSet()
                    selected = selected - ids
                }) { Text("Bỏ chọn") }
            }

            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                items(filtered, key = { it.id }) { q ->
                    QuestionPickRow(
                        question = q,
                        checked = q.id in selected,
                        onToggle = { add ->
                            selected = if (add) selected + q.id else selected - q.id
                        }
                    )
                }
                if (filtered.isEmpty()) {
                    item {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                if (allQuestions.isEmpty()) "Ngân hàng chưa có câu nào."
                                else "Không có câu hỏi nào khớp bộ lọc.",
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuestionPickRow(
    question: QuestionEntity,
    checked: Boolean,
    onToggle: (Boolean) -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable { onToggle(!checked) },
        colors = CardDefaults.cardColors(
            containerColor = if (checked)
                MaterialTheme.colorScheme.primaryContainer
            else MaterialTheme.colorScheme.surface
        ),
        shape = RoundedCornerShape(8.dp)
    ) {
        Row(
            modifier = Modifier.padding(8.dp),
            verticalAlignment = Alignment.Top
        ) {
            Checkbox(checked = checked, onCheckedChange = onToggle)
            Column(Modifier.weight(1f)) {
                Text(
                    question.content.lineSequence().firstOrNull().orEmpty(),
                    maxLines = 2,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    "${question.subject} · ${labelForType(question.questionType)} · độ khó ${question.difficulty}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                )
            }
        }
    }
}

private fun labelForType(code: String): String = when (code) {
    "single" -> "Chọn một"
    "multi" -> "Chọn nhiều"
    "tf_group" -> "Đ/S"
    "numeric" -> "Số ngắn"
    "alpha" -> "Chữ ngắn"
    "essay" -> "Tự luận"
    "matching" -> "Ghép đôi"
    "ordering" -> "Sắp xếp"
    else -> code
}
