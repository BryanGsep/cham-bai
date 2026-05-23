package vn.chambai.feature.phieu.ui.match

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import vn.chambai.feature.phieu.matcher.PhieuMatchReport
import vn.chambai.feature.phieu.matcher.PhieuMatchSeverity
import vn.chambai.feature.phieu.model.PhieuTemplate

/**
 * Small severity icon shown beside a phiếu item or its title.
 * Returns an empty Spacer when [report] is null or clean.
 */
@Composable
fun PhieuMismatchBadge(
    report: PhieuMatchReport?,
    modifier: Modifier = Modifier
) {
    if (report == null || report.isClean) {
        Spacer(modifier.size(0.dp))
        return
    }
    if (report.hasError) {
        Icon(
            Icons.Default.ErrorOutline,
            contentDescription = "Phiếu không phù hợp",
            tint = MaterialTheme.colorScheme.error,
            modifier = modifier.size(20.dp)
        )
    } else {
        Icon(
            Icons.Default.WarningAmber,
            contentDescription = "Có cảnh báo về phiếu",
            tint = Color(0xFFE6A700),
            modifier = modifier.size(20.dp)
        )
    }
}

/**
 * Confirm dialog shown when a teacher taps a template whose [report] has errors.
 * Lists up to 5 issues; remaining count summarised at the bottom.
 */
@Composable
fun PhieuMismatchConfirmDialog(
    template: PhieuTemplate,
    report: PhieuMatchReport,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val topIssues = report.issues.take(5)
    val remaining = report.issues.size - topIssues.size

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    if (report.hasError) Icons.Default.ErrorOutline else Icons.Default.WarningAmber,
                    contentDescription = null,
                    tint = if (report.hasError) MaterialTheme.colorScheme.error else Color(0xFFE6A700)
                )
                Spacer(Modifier.size(8.dp))
                Text(if (report.hasError) "Phiếu chưa phù hợp" else "Có cảnh báo")
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    "Phiếu '${template.title}' có vấn đề với đáp án hiện tại:",
                    style = MaterialTheme.typography.bodyMedium
                )
                topIssues.forEach { issue ->
                    Text(
                        "• " + issue.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (issue.severity == PhieuMatchSeverity.ERROR)
                            MaterialTheme.colorScheme.error
                        else Color(0xFFB37800)
                    )
                }
                if (remaining > 0) {
                    Text(
                        "…và $remaining vấn đề khác.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text("Vẫn chọn") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Đổi phiếu khác") }
        }
    )
}

/**
 * Banner card shown below the phiếu picker when the current selection has issues.
 * Collapsed by default; tap to expand the full list.
 */
@Composable
fun PhieuMismatchReportCard(
    report: PhieuMatchReport,
    modifier: Modifier = Modifier
) {
    if (report.isClean) return
    var expanded by remember(report.templateId) { mutableStateOf(false) }
    val isError = report.hasError
    val container = if (isError) MaterialTheme.colorScheme.errorContainer
    else MaterialTheme.colorScheme.tertiaryContainer
    val onContainer = if (isError) MaterialTheme.colorScheme.onErrorContainer
    else MaterialTheme.colorScheme.onTertiaryContainer

    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable { expanded = !expanded },
        colors = CardDefaults.cardColors(containerColor = container),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    if (isError) Icons.Default.ErrorOutline else Icons.Default.WarningAmber,
                    contentDescription = null,
                    tint = onContainer,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.size(8.dp))
                Text(
                    buildSummary(report),
                    color = onContainer,
                    fontWeight = FontWeight.SemiBold,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = if (expanded) "Thu gọn" else "Mở rộng",
                    tint = onContainer
                )
            }
            if (expanded) {
                LazyColumn(
                    modifier = Modifier.heightIn(max = 300.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(report.issues) { issue ->
                        Text(
                            "• " + issue.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = onContainer
                        )
                    }
                }
            } else if (isError) {
                Text(
                    "Bấm để xem chi tiết. Không thể chấm với phiếu này — đổi phiếu phù hợp.",
                    style = MaterialTheme.typography.bodySmall,
                    color = onContainer
                )
            } else {
                Text(
                    "Bấm để xem chi tiết. Có thể tiếp tục, nhưng vài câu sẽ không thể chấm.",
                    style = MaterialTheme.typography.bodySmall,
                    color = onContainer
                )
            }
        }
    }
}

private fun buildSummary(r: PhieuMatchReport): String {
    val parts = mutableListOf<String>()
    if (r.errorCount > 0) parts += "${r.errorCount} lỗi"
    if (r.warningCount > 0) parts += "${r.warningCount} cảnh báo"
    return "Phiếu không khớp: " + parts.joinToString(" · ")
}
