package vn.chambai.feature.omr.ui.batch

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import vn.chambai.feature.omr.ui.CameraScreen

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BatchScanScreen(
    onBack: () -> Unit,
    viewModel: BatchScanViewModel = viewModel()
) {
    val context = LocalContext.current
    val state by viewModel.state.collectAsState()
    val results by viewModel.results.collectAsState()
    val keys by viewModel.savedKeys.collectAsState()
    val selectedKeyId by viewModel.selectedKeyId.collectAsState()

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA)
                == PackageManager.PERMISSION_GRANTED
        )
    }
    var showCamera by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { granted ->
            hasCameraPermission = granted
            if (granted && selectedKeyId != null) showCamera = true
        }
    )

    if (showCamera && hasCameraPermission) {
        CameraScreen(
            onClose = { showCamera = false },
            onCaptured = { bitmap ->
                viewModel.processSheet(bitmap)
                // Camera stays open — user keeps scanning until they back out.
            }
        )
        return
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Quét nhiều phiếu") },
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
        floatingActionButton = {
            if (selectedKeyId != null && results.isNotEmpty()) {
                FloatingActionButton(onClick = { viewModel.finish() }) {
                    Icon(Icons.Default.Check, "Kết thúc")
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier.padding(padding).fillMaxSize().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (selectedKeyId == null) {
                // Step 1: pick the answer key
                Text("Chọn đáp án để chấm cả lớp:", fontWeight = FontWeight.SemiBold)
                if (keys.isEmpty()) {
                    Text(
                        "Chưa có đáp án nào. Tạo đáp án từ màn hình Chấm trắc nghiệm trước.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                    )
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(keys, key = { it.id }) { k ->
                            Card(
                                modifier = Modifier.fillMaxWidth().clickable {
                                    viewModel.selectKey(k.id)
                                },
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Column(Modifier.padding(16.dp)) {
                                    Text(k.title, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        "Mã ${k.examCode} · ${k.subject} · ${k.questionCount} câu",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                // Step 2: scanning loop
                Text(
                    "Đã chấm: ${results.size} bài",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                )

                if (results.isEmpty()) {
                    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                        Column(Modifier.padding(16.dp)) {
                            Text("Bấm \"Chụp phiếu\" để bắt đầu chấm.", fontWeight = FontWeight.Medium)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "Camera mở liên tục — chụp xong phiếu này thì lật phiếu kế tiếp và chụp tiếp. Khi xong nhấn dấu ✓ ở góc dưới phải để kết thúc.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                            )
                        }
                    }
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(results) { entry -> EntryRow(entry) }
                    }
                }

                Spacer(Modifier.weight(1f))

                if (!hasCameraPermission) {
                    Button(
                        onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                        modifier = Modifier.fillMaxWidth().height(56.dp)
                    ) { Text("Cấp quyền camera") }
                } else {
                    Button(
                        onClick = { showCamera = true },
                        modifier = Modifier.fillMaxWidth().height(56.dp)
                    ) {
                        Icon(Icons.Default.PhotoCamera, contentDescription = null)
                        Spacer(Modifier.height(0.dp))
                        Text("  Chụp phiếu")
                    }
                }
            }
        }

        if (state is BatchState.Done) {
            val done = state as BatchState.Done
            android.widget.Toast.makeText(
                context,
                "Hoàn thành. ${done.results.count { it is BatchEntry.Success }} thành công.",
                android.widget.Toast.LENGTH_LONG
            ).show()
        }
    }
}

@Composable
private fun EntryRow(entry: BatchEntry) {
    val color = if (entry is BatchEntry.Success) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.error
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = color.copy(alpha = 0.08f))
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            when (entry) {
                is BatchEntry.Success -> {
                    Column(Modifier.weight(1f)) {
                        Text(
                            "%.1f / 10  ·  Đúng ${entry.correctCount}".format(entry.score),
                            fontWeight = FontWeight.SemiBold,
                            color = color
                        )
                        if (entry.studentId.isNotBlank()) {
                            Text(
                                "SBD ${entry.studentId} · Mã đề ${entry.examCode}",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
                is BatchEntry.Failed -> Text(
                    "Lỗi: ${entry.message}",
                    color = color
                )
            }
        }
    }
}
