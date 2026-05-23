package vn.chambai.feature.communitybank.ui

import android.app.Application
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import vn.chambai.feature.communitybank.data.CommunityBankRepository
import vn.chambai.feature.communitybank.data.PackEntry
import vn.chambai.feature.communitybank.data.PackIndex
import vn.chambai.feature.communitybank.data.RegistryConfig

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PackListScreen(
    onBack: () -> Unit,
    onPickPack: (packId: String) -> Unit,
    onContribute: () -> Unit,
    viewModel: PackListViewModel = viewModel()
) {
    val state by viewModel.state.collectAsState()
    val importedIds by viewModel.importedIds.collectAsState()
    val rootUrl by viewModel.rootUrl.collectAsState()
    var subjectFilter by remember { mutableStateOf<String?>(null) }
    var settingsOpen by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { viewModel.refresh() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Cộng đồng") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Quay lại")
                    }
                },
                actions = {
                    IconButton(onClick = onContribute) {
                        Icon(Icons.Default.AddCircle, "Đóng góp")
                    }
                    IconButton(onClick = { viewModel.refresh() }) {
                        Icon(Icons.Default.Refresh, "Làm mới")
                    }
                    IconButton(onClick = { settingsOpen = true }) {
                        Icon(Icons.Default.Settings, "Cài đặt nguồn")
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
        Box(Modifier.padding(padding).fillMaxSize()) {
            when (val s = state) {
                ListState.Loading -> Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    CircularProgressIndicator()
                    Spacer(Modifier.height(8.dp))
                    Text("Đang tải mục lục…")
                }
                is ListState.Error -> ErrorCard(s.message, onRetry = { viewModel.refresh() })
                is ListState.Done -> Content(
                    index = s.index,
                    importedIds = importedIds,
                    subjectFilter = subjectFilter,
                    onSelectSubject = { subjectFilter = if (subjectFilter == it) null else it },
                    onPickPack = onPickPack
                )
            }

            if (settingsOpen) {
                RegistryUrlDialog(
                    current = rootUrl,
                    default = RegistryConfig.DEFAULT_ROOT_URL,
                    onDismiss = { settingsOpen = false },
                    onSave = { v ->
                        settingsOpen = false
                        viewModel.setRootUrl(v)
                        viewModel.refresh()
                    },
                    onReset = {
                        settingsOpen = false
                        viewModel.resetRootUrl()
                        viewModel.refresh()
                    }
                )
            }
        }
    }
}

@Composable
private fun Content(
    index: PackIndex,
    importedIds: Set<String>,
    subjectFilter: String?,
    onSelectSubject: (String) -> Unit,
    onPickPack: (String) -> Unit
) {
    val subjects = remember(index) { index.packs.map { it.subject }.distinct().sorted() }
    val visible = if (subjectFilter == null) index.packs
                  else index.packs.filter { it.subject == subjectFilter }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(subjects) { sub ->
                    FilterChip(
                        selected = subjectFilter == sub,
                        onClick = { onSelectSubject(sub) },
                        label = { Text(sub) }
                    )
                }
            }
        }
        items(visible, key = { it.id }) { entry ->
            PackRow(
                entry = entry,
                imported = entry.id in importedIds,
                onClick = { onPickPack(entry.id) }
            )
        }
        if (visible.isEmpty()) {
            item { Text("Không có pack nào khớp bộ lọc.", Modifier.padding(top = 16.dp)) }
        }
    }
}

@Composable
private fun PackRow(entry: PackEntry, imported: Boolean, onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(entry.title, fontWeight = FontWeight.SemiBold)
                Text(
                    "${entry.subject}${entry.grade?.let { " · Lớp $it" } ?: ""} · ${entry.questionCount} câu",
                    style = MaterialTheme.typography.bodySmall
                )
                if (entry.author.isNotBlank()) {
                    Text(
                        "Tác giả: ${entry.author} · ${entry.license}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                    )
                }
            }
            if (imported) {
                Icon(
                    Icons.Default.CheckCircle,
                    contentDescription = "Đã import",
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
private fun ErrorCard(message: String, onRetry: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            "Không tải được mục lục",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.error
        )
        Spacer(Modifier.height(8.dp))
        Text(message, style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(16.dp))
        Text(
            "Có thể URL nguồn chưa public hoặc bạn đang offline. " +
                "Bấm ⚙ để đổi URL về repo của bạn.",
            style = MaterialTheme.typography.bodySmall
        )
        Spacer(Modifier.height(16.dp))
        Button(onClick = onRetry) { Text("Thử lại") }
    }
}

@Composable
private fun RegistryUrlDialog(
    current: String,
    default: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
    onReset: () -> Unit
) {
    var input by remember { mutableStateOf(current) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Nguồn ngân hàng cộng đồng") },
        text = {
            Column {
                Text(
                    "Trỏ tới raw URL của repo GitHub chứa index.json. " +
                        "Mặc định: $default",
                    style = MaterialTheme.typography.bodySmall
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    label = { Text("URL gốc") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = { TextButton(onClick = { onSave(input) }) { Text("Lưu") } },
        dismissButton = {
            Row {
                TextButton(onClick = onReset) { Text("Mặc định") }
                Spacer(Modifier.width(4.dp))
                TextButton(onClick = onDismiss) { Text("Huỷ") }
            }
        }
    )
}

class PackListViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = CommunityBankRepository(app)

    private val _state = MutableStateFlow<ListState>(ListState.Loading)
    val state: StateFlow<ListState> = _state.asStateFlow()

    val importedIds: StateFlow<Set<String>> =
        repo.observeImportedIds()
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    val rootUrl: StateFlow<String> =
        repo.observeRootUrl()
            .stateIn(viewModelScope, SharingStarted.Eagerly, RegistryConfig.DEFAULT_ROOT_URL)

    fun refresh() {
        viewModelScope.launch {
            _state.value = ListState.Loading
            _state.value = repo.fetchIndex().fold(
                onSuccess = { ListState.Done(it) },
                onFailure = { ListState.Error(it.message ?: "Lỗi không xác định") }
            )
        }
    }

    fun setRootUrl(v: String) { viewModelScope.launch { repo.setRootUrl(v) } }
    fun resetRootUrl() { viewModelScope.launch { repo.resetRootUrl() } }
}

sealed class ListState {
    data object Loading : ListState()
    data class Error(val message: String) : ListState()
    data class Done(val index: PackIndex) : ListState()
}
