package vn.chambai.feature.communitybank.ui

import android.app.Application
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import vn.chambai.feature.communitybank.data.CommunityBankRepository
import vn.chambai.feature.communitybank.data.PackContent
import vn.chambai.feature.communitybank.data.PackEntry

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PackDetailScreen(
    packId: String,
    onBack: () -> Unit,
    viewModel: PackDetailViewModel = viewModel()
) {
    val state by viewModel.state.collectAsState()
    val snack = remember { SnackbarHostState() }

    LaunchedEffect(packId) { viewModel.load(packId) }
    LaunchedEffect(Unit) { viewModel.events.collect { snack.showSnackbar(it) } }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Chi tiết pack") },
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
        },
        snackbarHost = { SnackbarHost(snack) }
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            when (val s = state) {
                DetailState.Loading -> Box(Modifier.fillMaxSize(), Alignment.Center) {
                    CircularProgressIndicator()
                }
                is DetailState.Error -> Column(
                    Modifier.fillMaxSize().padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("Không tải được pack: ${s.message}")
                }
                is DetailState.Done -> Body(
                    pack = s.pack,
                    importing = s.importing,
                    onImport = { viewModel.import() }
                )
            }
        }
    }
}

@Composable
private fun Body(pack: PackContent, importing: Boolean, onImport: () -> Unit) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                Column(Modifier.padding(16.dp)) {
                    Text(pack.title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold))
                    Text(
                        "${pack.subject} · ${pack.questions.size} câu",
                        style = MaterialTheme.typography.bodySmall
                    )
                    if (pack.author.isNotBlank()) {
                        Text(
                            "Tác giả: ${pack.author} · ${pack.license}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                        )
                    }
                }
            }
        }
        item {
            Button(
                onClick = onImport,
                enabled = !importing,
                modifier = Modifier.fillMaxWidth().height(56.dp)
            ) {
                if (importing) {
                    CircularProgressIndicator(modifier = Modifier.height(20.dp))
                    Spacer(Modifier.height(0.dp))
                    Text("  Đang import…")
                } else {
                    Icon(Icons.Default.Download, contentDescription = null)
                    Spacer(Modifier.height(0.dp))
                    Text("  Import vào ngân hàng câu hỏi")
                }
            }
        }
        item {
            Text(
                "Xem trước (${pack.questions.size} câu):",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                modifier = Modifier.padding(top = 8.dp)
            )
        }
        items(pack.questions.take(20)) { q ->
            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(8.dp)) {
                Column(Modifier.padding(12.dp)) {
                    Text(q.content, style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(4.dp))
                    q.options.forEachIndexed { idx, opt ->
                        val correct = idx == q.correctIndex
                        Text(
                            "${"ABCD"[idx]}. $opt",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (correct) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f),
                            fontWeight = if (correct) FontWeight.SemiBold else FontWeight.Normal
                        )
                    }
                }
            }
        }
        if (pack.questions.size > 20) {
            item {
                Text(
                    "+ ${pack.questions.size - 20} câu nữa khi import.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}

class PackDetailViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = CommunityBankRepository(app)

    private val _state = MutableStateFlow<DetailState>(DetailState.Loading)
    val state: StateFlow<DetailState> = _state.asStateFlow()

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val events = _events.asSharedFlow()

    private var loadedPack: PackContent? = null

    fun load(packId: String) {
        viewModelScope.launch {
            _state.value = DetailState.Loading
            val indexResult = repo.fetchIndex()
            val entry = indexResult.getOrNull()?.packs?.firstOrNull { it.id == packId }
            if (entry == null) {
                _state.value = DetailState.Error("Không tìm thấy pack '$packId' trong mục lục")
                return@launch
            }
            val packResult = repo.fetchPack(entry)
            _state.value = packResult.fold(
                onSuccess = {
                    loadedPack = it
                    DetailState.Done(it, importing = false)
                },
                onFailure = { DetailState.Error(it.message ?: "Lỗi không xác định") }
            )
        }
    }

    fun import() {
        val pack = loadedPack ?: return
        viewModelScope.launch {
            _state.value = DetailState.Done(pack, importing = true)
            val result = repo.importPack(pack)
            _state.value = DetailState.Done(pack, importing = false)
            val msg = buildString {
                append("Đã import ${result.imported} câu")
                if (result.skipped > 0) append(", bỏ qua ${result.skipped} câu lỗi")
            }
            _events.emit(msg)
        }
    }
}

sealed class DetailState {
    data object Loading : DetailState()
    data class Error(val message: String) : DetailState()
    data class Done(val pack: PackContent, val importing: Boolean) : DetailState()
}

// Dummy entry param required for the Android version of importedIds — kept
// for parity with the public model even when unused in this screen.
@Suppress("unused")
private val ignoredEntry = PackEntry(
    id = "", title = "", subject = "", questionCount = 0, pathRelativeToRoot = ""
)
