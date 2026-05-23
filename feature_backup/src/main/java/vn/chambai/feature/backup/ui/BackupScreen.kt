package vn.chambai.feature.backup.ui

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import vn.chambai.feature.backup.data.BackupArchiver
import vn.chambai.feature.backup.data.ExportResult
import vn.chambai.feature.backup.data.RestoreResult

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackupScreen(
    onBack: () -> Unit,
    viewModel: BackupViewModel = viewModel()
) {
    val context = LocalContext.current
    val snack = remember { SnackbarHostState() }

    var confirmRestore by remember { mutableStateOf<Uri?>(null) }

    LaunchedEffect(Unit) { viewModel.events.collect { snack.showSnackbar(it) } }

    val createBackupFile = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip")
    ) { uri: Uri? ->
        if (uri != null) viewModel.export(context, uri)
    }

    val pickBackupFile = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) confirmRestore = uri
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Sao lưu & khôi phục") },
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
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                Column(Modifier.padding(16.dp)) {
                    Text(
                        "Sao lưu cách an toàn",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "ChấmBài dùng Storage Access Framework — bạn lưu vào bất kỳ đâu: Google Drive, OneDrive, Dropbox, hay bộ nhớ máy. Không cần đăng nhập tài khoản nào cả.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Tất cả dữ liệu (đáp án, lịch sử chấm bài, ngân hàng câu hỏi, lịch luyện tập) gói thành 1 file ZIP duy nhất.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }

            Button(
                onClick = { createBackupFile.launch(BackupArchiver.timestampedFilename()) },
                modifier = Modifier.fillMaxWidth().height(56.dp)
            ) {
                Icon(Icons.Default.CloudUpload, contentDescription = null)
                Spacer(Modifier.height(0.dp))
                Text("  Sao lưu (chọn nơi lưu)")
            }

            Button(
                onClick = {
                    pickBackupFile.launch(arrayOf("application/zip", "*/*"))
                },
                modifier = Modifier.fillMaxWidth().height(56.dp)
            ) {
                Icon(Icons.Default.CloudDownload, contentDescription = null)
                Spacer(Modifier.height(0.dp))
                Text("  Khôi phục từ file backup")
            }

            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                Column(Modifier.padding(16.dp)) {
                    Text(
                        "💡 Mẹo",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "• Cài app Google Drive / OneDrive trước khi sao lưu để chọn được đường dẫn vào cloud.\n" +
                            "• Tên file mặc định có timestamp để dễ tra lịch sử.\n" +
                            "• File backup an toàn — chỉ có DB của bạn, không có thông tin cá nhân nào.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }

        confirmRestore?.let { uri ->
            AlertDialog(
                onDismissRequest = { confirmRestore = null },
                title = { Text("Khôi phục dữ liệu?") },
                text = {
                    Text(
                        "Toàn bộ dữ liệu hiện tại sẽ bị thay thế bằng nội dung backup. " +
                            "Hành động này không thể hoàn tác — đảm bảo bạn đã sao lưu lần cuối nếu cần."
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        confirmRestore = null
                        viewModel.restore(context, uri)
                    }) { Text("Khôi phục", color = MaterialTheme.colorScheme.error) }
                },
                dismissButton = {
                    TextButton(onClick = { confirmRestore = null }) { Text("Huỷ") }
                }
            )
        }
    }
}

class BackupViewModel(app: Application) : AndroidViewModel(app) {
    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val events = _events.asSharedFlow()

    fun export(context: Context, uri: Uri) {
        viewModelScope.launch {
            val r = withContext(Dispatchers.IO) { BackupArchiver.export(context, uri) }
            _events.emit(
                when (r) {
                    is ExportResult.Success ->
                        "✓ Đã sao lưu ${r.fileCount} file (${humanBytes(r.totalBytes)})"
                    is ExportResult.Failed -> "Lỗi: ${r.message}"
                }
            )
        }
    }

    fun restore(context: Context, uri: Uri) {
        viewModelScope.launch {
            val r = withContext(Dispatchers.IO) { BackupArchiver.restore(context, uri) }
            _events.emit(
                when (r) {
                    is RestoreResult.Success ->
                        "✓ Đã khôi phục ${r.fileCount} file. Hãy tắt và mở lại app."
                    is RestoreResult.Failed -> "Lỗi: ${r.message}"
                }
            )
        }
    }

    private fun humanBytes(b: Long): String = when {
        b > 1_048_576 -> "%.1f MB".format(b / 1_048_576.0)
        b > 1_024 -> "%.1f KB".format(b / 1_024.0)
        else -> "$b B"
    }
}
