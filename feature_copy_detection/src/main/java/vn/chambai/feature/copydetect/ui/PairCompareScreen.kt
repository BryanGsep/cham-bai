package vn.chambai.feature.copydetect.ui

import android.app.Application
import androidx.compose.foundation.background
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
import vn.chambai.feature.copydetect.algo.QPair
import vn.chambai.feature.copydetect.data.CopyDetectRepository
import vn.chambai.feature.copydetect.data.PairResult

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PairCompareScreen(
    historyA: Long,
    historyB: Long,
    onBack: () -> Unit,
    viewModel: PairCompareViewModel = viewModel()
) {
    val state by viewModel.state.collectAsState()

    LaunchedEffect(historyA, historyB) { viewModel.load(historyA, historyB) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("So sánh chi tiết") },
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
                CompareState.Loading -> Box(Modifier.fillMaxSize(), Alignment.Center) {
                    CircularProgressIndicator()
                }
                CompareState.NotFound -> Box(Modifier.fillMaxSize(), Alignment.Center) {
                    Text("Không tìm thấy dữ liệu so sánh")
                }
                is CompareState.Done -> CompareBody(s.pair)
            }
        }
    }
}

@Composable
private fun CompareBody(pair: PairResult) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text("Tổng quan", fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(4.dp))
                    Stat("Tổng câu so sánh", "${pair.analysis.totalCompared}")
                    Stat("Câu trùng đáp án", "${pair.analysis.matches}")
                    Stat("Trùng đáp án SAI", "${pair.analysis.matchingWrongs}")
                    Stat("Trùng kỳ vọng (ngẫu nhiên)", "%.1f".format(pair.analysis.expectedMatches))
                    Stat("p-value", "%.6f".format(pair.analysis.pValue))
                    if (pair.analysis.reasons.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Text("Lý do:", fontWeight = FontWeight.SemiBold,
                            style = MaterialTheme.typography.bodySmall)
                        pair.analysis.reasons.forEach {
                            Text("• $it", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }

        item {
            Spacer(Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
                Text("Câu",
                    modifier = Modifier.width(48.dp),
                    fontWeight = FontWeight.SemiBold)
                Text(labelOf(pair.a),
                    modifier = Modifier.weight(1f),
                    fontWeight = FontWeight.SemiBold)
                Text(labelOf(pair.b),
                    modifier = Modifier.weight(1f),
                    fontWeight = FontWeight.SemiBold)
                Text("Đúng",
                    modifier = Modifier.width(48.dp),
                    fontWeight = FontWeight.SemiBold)
            }
        }

        items(pair.analysis.pairs, key = { it.q }) { qPair ->
            QuestionRow(qPair)
        }
    }
}

@Composable
private fun QuestionRow(qp: QPair) {
    val match = qp.a.student == qp.b.student
    val bothWrongMatch = match && !qp.a.isCorrect
    val bg = when {
        bothWrongMatch -> Color(0xFFEF4444).copy(alpha = 0.18f)
        match -> Color(0xFF06B6D4).copy(alpha = 0.10f)
        else -> Color.Transparent
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(bg)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("Câu ${qp.q}", modifier = Modifier.width(48.dp))
        Text(qp.a.student?.toString() ?: "—", modifier = Modifier.weight(1f))
        Text(qp.b.student?.toString() ?: "—", modifier = Modifier.weight(1f))
        Text(qp.a.correct.toString(), modifier = Modifier.width(48.dp),
            color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun Stat(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium)
        Text(value, fontWeight = FontWeight.SemiBold,
            style = MaterialTheme.typography.bodyMedium)
    }
}

private fun labelOf(e: vn.chambai.core.data.GradingHistoryEntity): String =
    if (e.studentId.isNotBlank()) "HS ${e.studentId.takeLast(4)}" else "HS ${e.id}"

class PairCompareViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = CopyDetectRepository(app)

    private val _state = MutableStateFlow<CompareState>(CompareState.Loading)
    val state: StateFlow<CompareState> = _state.asStateFlow()

    fun load(a: Long, b: Long) {
        viewModelScope.launch {
            val pair = repo.loadPair(a, b)
            _state.value = pair?.let { CompareState.Done(it) } ?: CompareState.NotFound
        }
    }
}

sealed class CompareState {
    data object Loading : CompareState()
    data object NotFound : CompareState()
    data class Done(val pair: PairResult) : CompareState()
}
