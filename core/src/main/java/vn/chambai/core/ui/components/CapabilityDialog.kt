package vn.chambai.core.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import vn.chambai.core.capability.MissingCapability

/**
 * Shown when a user taps an unavailable feature. Lists the requirements
 * that are not satisfied, side by side with what their device actually has.
 *
 * Tone: never blame the user, never push upgrade — just inform clearly.
 */
@Composable
fun CapabilityRequirementDialog(
    featureTitle: String,
    missing: List<MissingCapability>,
    onDismiss: () -> Unit,
    onUseFallback: (() -> Unit)? = null,
    fallbackLabel: String = "Dùng phiên bản online"
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Tính năng \"$featureTitle\" chưa khả dụng",
                style = MaterialTheme.typography.titleMedium
            )
        },
        text = {
            Column(Modifier.padding(top = 8.dp)) {
                Text(
                    "Thiết bị của bạn chưa đáp ứng đủ yêu cầu:",
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(Modifier.height(12.dp))
                missing.forEach { m ->
                    Text(
                        text = "• Cần: ${m.required}",
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontWeight = FontWeight.Medium
                        )
                    )
                    Text(
                        text = "  Hiện tại: ${m.actual}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                    )
                    Spacer(Modifier.height(8.dp))
                }
                if (onUseFallback != null) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "💡 Bạn vẫn có thể dùng phiên bản online (cần Internet).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        },
        confirmButton = {
            if (onUseFallback != null) {
                TextButton(onClick = {
                    onDismiss()
                    onUseFallback()
                }) { Text(fallbackLabel) }
            } else {
                TextButton(onClick = onDismiss) { Text("Đóng") }
            }
        },
        dismissButton = if (onUseFallback != null) {
            { TextButton(onClick = onDismiss) { Text("Đóng") } }
        } else null
    )
}
