package vn.chambai.feature.phieu.ui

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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import vn.chambai.feature.phieu.data.CustomPhieuRepository
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import vn.chambai.core.ui.components.dismissKeyboardOnTap
import vn.chambai.feature.phieu.R
import vn.chambai.feature.phieu.model.PhieuLibrary
import vn.chambai.feature.phieu.model.PhieuTemplate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PhieuLibraryScreen(
    onBack: () -> Unit,
    onPickTemplate: (id: String) -> Unit = {},
    onCreateCustom: () -> Unit = {},
    onEditCustom: (id: String) -> Unit = {}
) {
    val context = LocalContext.current
    val customRepo = remember { CustomPhieuRepository(context) }
    val customTemplates by customRepo.items.collectAsState()

    var query by remember { mutableStateOf("") }
    var yearFilter by remember { mutableStateOf<Int?>(null) }
    var formatFilter by remember { mutableStateOf<String?>(null) }

    val years = remember { PhieuLibrary.yearsAvailable() }
    val formats = remember { PhieuLibrary.all.map { it.format }.distinct().sorted() }

    // Custom-first order: teacher's own templates on top (most-recent at the top
    // of the custom list), official BGD mẫu at the bottom.
    val combined = remember(customTemplates) {
        customTemplates.sortedByDescending { it.id } + PhieuLibrary.all
    }
    val filtered = remember(query, yearFilter, formatFilter, customTemplates) {
        combined.filter { t ->
            (yearFilter == null || t.year == yearFilter) &&
                (formatFilter == null || t.format == formatFilter) &&
                (query.isBlank() ||
                    t.title.contains(query, ignoreCase = true) ||
                    t.description.contains(query, ignoreCase = true))
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.phieu_screen_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Quay lại")
                    }
                },
                actions = {
                    IconButton(onClick = onCreateCustom) {
                        Icon(Icons.Default.Add, "Tạo phiếu tuỳ chỉnh")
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
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(padding).fillMaxSize().dismissKeyboardOnTap()
        ) {
            item {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text("Tìm kiếm phiếu") },
                    leadingIcon = { Icon(Icons.Default.Search, null) },
                    modifier = Modifier.fillMaxWidth()
                )
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = yearFilter == null && formatFilter == null,
                        onClick = { yearFilter = null; formatFilter = null },
                        label = { Text("Tất cả") }
                    )
                    years.forEach { y ->
                        FilterChip(
                            selected = yearFilter == y,
                            onClick = { yearFilter = if (yearFilter == y) null else y },
                            label = { Text(y.toString()) }
                        )
                    }
                    formats.forEach { f ->
                        FilterChip(
                            selected = formatFilter == f,
                            onClick = { formatFilter = if (formatFilter == f) null else f },
                            label = { Text(f) }
                        )
                    }
                }
            }
            item { Spacer(Modifier.height(8.dp)) }
            if (filtered.isEmpty()) {
                item {
                    Text(
                        "Không có phiếu nào khớp bộ lọc.",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(vertical = 16.dp)
                    )
                }
            } else {
                items(filtered, key = { it.id }) { t ->
                    val isCustom = t.id.startsWith("custom-")
                    PhieuRow(
                        template = t,
                        isCustom = isCustom,
                        onClick = { onPickTemplate(t.id) },
                        onDelete = if (isCustom) {
                            { customRepo.delete(t.id) }
                        } else null
                    )
                }
            }
        }
    }
}

@Composable
private fun PhieuRow(
    template: PhieuTemplate,
    isCustom: Boolean,
    onClick: () -> Unit,
    onDelete: (() -> Unit)?
) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp)
    ) {
        androidx.compose.foundation.layout.Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = androidx.compose.ui.Alignment.Top
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = template.title +
                        if (isCustom) " · Tuỳ chỉnh" else "",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = template.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "${template.format} · ${template.questionCount} câu · ${template.sourceCircular}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            if (onDelete != null) {
                IconButton(onClick = onDelete) {
                    Icon(Icons.Default.Delete, "Xoá mẫu", tint = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}
