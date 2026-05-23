package vn.chambai.feature.copydetect.ui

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import vn.chambai.feature.copydetect.algo.SuspicionLevel
import vn.chambai.feature.copydetect.data.CopyDetectRepository
import vn.chambai.feature.copydetect.data.PairResult
import vn.chambai.feature.copydetect.data.SessionAnalysis

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SuspiciousPairsScreen(
    examCode: String,
    onBack: () -> Unit,
    onPickPair: (historyA: Long, historyB: Long) -> Unit,
    viewModel: SuspiciousPairsViewModel = viewModel()
) {
    val state by viewModel.state.collectAsState()

    LaunchedEffect(examCode) { viewModel.analyse(examCode) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Mã đề $examCode") },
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
        Box(Modifier.padding(padding).fillMaxSize()) {
            when (val s = state) {
                AnalyseState.Loading -> Box(Modifier.fillMaxSize(), Alignment.Center) {
                    CircularProgressIndicator()
                }
                is AnalyseState.Done -> ResultList(s.session, onPickPair)
            }
        }
    }
}

@Composable
private fun ResultList(session: SessionAnalysis, onPickPair: (Long, Long) -> Unit) {
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Card(
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(16.dp)) {
                Text(
                    "${session.totalStudents} HS đã chấm",
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    "${session.suspiciousPairs.size} cặp có dấu hiệu bất thường",
                    style = MaterialTheme.typography.bodySmall
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "⚠️ Đây là tín hiệu thống kê, không phải kết luận. " +
                        "Hãy xem chi tiết và cân nhắc bối cảnh chỗ ngồi/giám thị.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        if (session.suspiciousPairs.isEmpty()) {
            Box(Modifier.fillMaxSize(), Alignment.Center) {
                Text(
                    "✓ Không có cặp HS nào đáng ngờ.",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.primary
                )
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(session.suspiciousPairs) { pair ->
                    SuspiciousPairCard(pair, onClick = { onPickPair(pair.a.id, pair.b.id) })
                }
            }
        }
    }
}

@Composable
private fun SuspiciousPairCard(pair: PairResult, onClick: () -> Unit) {
    val (color, icon) = when (pair.analysis.suspicionLevel) {
        SuspicionLevel.VeryHigh -> Color(0xFFDC2626) to "🚨"
        SuspicionLevel.High -> Color(0xFFEF4444) to "⚠️"
        SuspicionLevel.Medium -> Color(0xFFF59E0B) to "⚠"
        SuspicionLevel.Low -> Color(0xFF06B6D4) to "ⓘ"
        SuspicionLevel.Normal -> Color.Gray to "•"
    }
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = color.copy(alpha = 0.08f))
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(icon, style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(0.dp))
                Text(
                    "  ${labelFor(pair.a)} ↔ ${labelFor(pair.b)}",
                    fontWeight = FontWeight.SemiBold,
                    color = color
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                "Match ${pair.analysis.matches}/${pair.analysis.totalCompared} " +
                    "· Sai trùng ${pair.analysis.matchingWrongs} " +
                    "· p = ${"%.4f".format(pair.analysis.pValue)}",
                style = MaterialTheme.typography.bodySmall
            )
            if (pair.analysis.reasons.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                pair.analysis.reasons.forEach {
                    Text("• $it", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

private fun labelFor(e: vn.chambai.core.data.GradingHistoryEntity): String =
    if (e.studentId.isNotBlank()) "SBD ${e.studentId}" else "ID ${e.id}"

class SuspiciousPairsViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = CopyDetectRepository(app)

    private val _state = MutableStateFlow<AnalyseState>(AnalyseState.Loading)
    val state: StateFlow<AnalyseState> = _state.asStateFlow()

    fun analyse(examCode: String) {
        viewModelScope.launch {
            _state.value = AnalyseState.Loading
            _state.value = AnalyseState.Done(repo.analyseSession(examCode))
        }
    }
}

sealed class AnalyseState {
    data object Loading : AnalyseState()
    data class Done(val session: SessionAnalysis) : AnalyseState()
}
