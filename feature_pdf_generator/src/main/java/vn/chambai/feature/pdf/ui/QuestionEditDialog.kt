package vn.chambai.feature.pdf.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import vn.chambai.core.data.QuestionAnswer
import vn.chambai.core.data.QuestionEntity
import vn.chambai.core.data.QuestionJson
import vn.chambai.core.data.QuestionStructure
import vn.chambai.core.data.QuestionTypeCode
import vn.chambai.feature.pdf.engine.QuestionExtractor

/**
 * Form-driven editor that supports all 8 question types. Renders a dropdown
 * for the type then dispatches to a sub-form whose fields are bound to local
 * state. On Lưu, builds a [QuestionStructure] + [QuestionAnswer] pair,
 * validates via [QuestionJson.validate], and writes a fresh [QuestionEntity].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuestionEditDialog(
    question: QuestionEntity,
    onSave: (QuestionEntity) -> Unit,
    onCancel: () -> Unit
) {
    val isNew = question.id == 0L
    val initialStructure = remember(question.id) {
        runCatching { question.decodeStructure() }.getOrNull()
            ?: QuestionStructure.SingleChoice(listOf("", "", "", ""))
    }
    val initialAnswer = remember(question.id) {
        runCatching { question.decodeAnswer() }.getOrNull() ?: QuestionAnswer.SingleIndex(0)
    }

    var content by remember(question.id) { mutableStateOf(question.content) }
    var difficulty by remember(question.id) { mutableStateOf(question.difficulty) }
    var typeCode by remember(question.id) {
        mutableStateOf(QuestionTypeCode.forStructure(initialStructure))
    }
    val editor = remember(question.id) {
        QuestionEditorState.from(initialStructure, initialAnswer)
    }
    var error by remember(question.id) { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(if (isNew) "Thêm câu hỏi" else "Sửa câu hỏi") },
        text = {
            LazyColumn(
                modifier = Modifier.heightIn(max = 520.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    TypeDropdown(
                        selected = typeCode,
                        onSelected = { code ->
                            typeCode = code
                            editor.switchType(code)
                            error = null
                        }
                    )
                }
                item {
                    OutlinedTextField(
                        value = content,
                        onValueChange = { content = it },
                        label = { Text("Nội dung câu hỏi") },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 2
                    )
                }
                item { TypeSpecificBody(typeCode = typeCode, state = editor) }
                item {
                    Text("Độ khó:", style = MaterialTheme.typography.bodyMedium)
                    DifficultyRow(
                        selected = difficulty,
                        onSelected = { difficulty = it }
                    )
                }
                error?.let { msg ->
                    item {
                        Text(
                            msg,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val built = editor.build()
                if (built == null) {
                    error = editor.lastError ?: "Câu hỏi chưa hợp lệ"
                    return@TextButton
                }
                val (structure, answer) = built
                if (!QuestionJson.validate(structure, answer)) {
                    error = "Đáp án không khớp với cấu trúc câu hỏi"
                    return@TextButton
                }
                val updated = question.copy(
                    content = content.trim(),
                    questionType = QuestionTypeCode.forStructure(structure),
                    structureJson = QuestionJson.encodeStructure(structure),
                    answerJson = QuestionJson.encodeAnswer(answer),
                    difficulty = difficulty.coerceIn(1, 5),
                    tags = question.tags
                        .replace(QuestionExtractor.NEEDS_REVIEW_TAG, "")
                        .trim().trimStart(',').trimEnd(',').trim()
                )
                onSave(updated)
            }) { Text("Lưu") }
        },
        dismissButton = { TextButton(onClick = onCancel) { Text("Huỷ") } }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TypeDropdown(selected: String, onSelected: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Card(
        modifier = Modifier.fillMaxWidth().clickable { expanded = true },
        shape = RoundedCornerShape(8.dp)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text("Loại câu hỏi", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                Text(typeLabel(selected), fontWeight = FontWeight.SemiBold)
            }
            Icon(Icons.Default.ArrowDropDown, contentDescription = null)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            QuestionTypeChoices.forEach { code ->
                DropdownMenuItem(
                    text = { Text(typeLabel(code)) },
                    onClick = {
                        onSelected(code)
                        expanded = false
                    }
                )
            }
        }
    }
}

private val QuestionTypeChoices = listOf(
    QuestionTypeCode.SINGLE,
    QuestionTypeCode.MULTI,
    QuestionTypeCode.TF_GROUP,
    QuestionTypeCode.NUMERIC,
    QuestionTypeCode.ALPHA,
    QuestionTypeCode.ESSAY,
    QuestionTypeCode.MATCHING,
    QuestionTypeCode.ORDERING
)

private fun typeLabel(code: String): String = when (code) {
    QuestionTypeCode.SINGLE -> "Trắc nghiệm chọn một (A/B/C/D)"
    QuestionTypeCode.MULTI -> "Trắc nghiệm chọn nhiều"
    QuestionTypeCode.TF_GROUP -> "Đúng/Sai mệnh đề (THPT Phần II)"
    QuestionTypeCode.NUMERIC -> "Trả lời ngắn — số"
    QuestionTypeCode.ALPHA -> "Trả lời ngắn — chữ"
    QuestionTypeCode.ESSAY -> "Tự luận"
    QuestionTypeCode.MATCHING -> "Ghép đôi"
    QuestionTypeCode.ORDERING -> "Sắp xếp thứ tự"
    else -> code
}

@Composable
private fun TypeSpecificBody(typeCode: String, state: QuestionEditorState) {
    when (typeCode) {
        QuestionTypeCode.SINGLE, QuestionTypeCode.MULTI -> ChoiceForm(state, multi = typeCode == QuestionTypeCode.MULTI)
        QuestionTypeCode.TF_GROUP -> TrueFalseForm(state)
        QuestionTypeCode.NUMERIC -> NumericForm(state)
        QuestionTypeCode.ALPHA -> AlphaForm(state)
        QuestionTypeCode.ESSAY -> EssayForm(state)
        QuestionTypeCode.MATCHING -> MatchingForm(state)
        QuestionTypeCode.ORDERING -> OrderingForm(state)
    }
}

@Composable
private fun ChoiceForm(state: QuestionEditorState, multi: Boolean) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        state.options.forEachIndexed { idx, value ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (multi) {
                    Checkbox(
                        checked = idx in state.multiCorrect,
                        onCheckedChange = { state.toggleMultiCorrect(idx) }
                    )
                } else {
                    RadioButton(
                        selected = state.singleCorrect == idx,
                        onClick = { state.singleCorrect = idx }
                    )
                }
                OutlinedTextField(
                    value = value,
                    onValueChange = { state.updateOption(idx, it) },
                    label = { Text("Phương án ${"ABCDEF"[idx]}") },
                    modifier = Modifier.weight(1f)
                )
                if (state.options.size > 2) {
                    IconButton(onClick = { state.removeOption(idx) }) {
                        Icon(Icons.Default.Close, "Xoá")
                    }
                }
            }
        }
        if (state.options.size < 6) {
            TextButton(onClick = { state.addOption() }) {
                Icon(Icons.Default.Add, null); Spacer(Modifier.size(4.dp))
                Text("Thêm phương án")
            }
        }
    }
}

@Composable
private fun TrueFalseForm(state: QuestionEditorState) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        state.statements.forEachIndexed { idx, text ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${"abcdef"[idx]})", modifier = Modifier.padding(end = 4.dp))
                OutlinedTextField(
                    value = text,
                    onValueChange = { state.updateStatement(idx, it) },
                    label = { Text("Mệnh đề") },
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.size(8.dp))
                Text(if (state.truthValues[idx]) "Đ" else "S",
                    fontWeight = FontWeight.Bold,
                    color = if (state.truthValues[idx])
                        MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.error)
                Switch(
                    checked = state.truthValues[idx],
                    onCheckedChange = { state.setTruth(idx, it) }
                )
                if (state.statements.size > 2) {
                    IconButton(onClick = { state.removeStatement(idx) }) {
                        Icon(Icons.Default.Close, "Xoá")
                    }
                }
            }
        }
        if (state.statements.size < 6) {
            TextButton(onClick = { state.addStatement() }) {
                Icon(Icons.Default.Add, null); Spacer(Modifier.size(4.dp))
                Text("Thêm mệnh đề")
            }
        }
    }
}

@Composable
private fun NumericForm(state: QuestionEditorState) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Số chữ số: ${state.digitCount}")
            Spacer(Modifier.weight(1f))
            IconButton(onClick = { state.digitCount = (state.digitCount - 1).coerceAtLeast(1) }) {
                Text("−", fontWeight = FontWeight.Bold)
            }
            IconButton(onClick = { state.digitCount = (state.digitCount + 1).coerceAtMost(8) }) {
                Icon(Icons.Default.Add, "Tăng")
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Cho phép số âm")
            Spacer(Modifier.weight(1f))
            Switch(
                checked = state.allowNegative,
                onCheckedChange = { state.allowNegative = it }
            )
        }
        OutlinedTextField(
            value = state.numericValue,
            onValueChange = { state.numericValue = it.filter { c -> c.isDigit() || c == '-' } },
            label = { Text("Đáp án (vd: 1234 hoặc -12)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun AlphaForm(state: QuestionEditorState) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Số ký tự: ${state.charCount}")
            Spacer(Modifier.weight(1f))
            IconButton(onClick = { state.charCount = (state.charCount - 1).coerceAtLeast(1) }) {
                Text("−", fontWeight = FontWeight.Bold)
            }
            IconButton(onClick = { state.charCount = (state.charCount + 1).coerceAtMost(8) }) {
                Icon(Icons.Default.Add, "Tăng")
            }
        }
        OutlinedTextField(
            value = state.alphaValue,
            onValueChange = { v ->
                state.alphaValue = v.uppercase().filter { it in 'A'..'Z' }.take(state.charCount)
            },
            label = { Text("Đáp án (vd: ABCD)") },
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun EssayForm(state: QuestionEditorState) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Số dòng kẻ: ${state.lineCount}")
        Spacer(Modifier.weight(1f))
        IconButton(onClick = { state.lineCount = (state.lineCount - 1).coerceAtLeast(1) }) {
            Text("−", fontWeight = FontWeight.Bold)
        }
        IconButton(onClick = { state.lineCount = (state.lineCount + 1).coerceAtMost(30) }) {
            Icon(Icons.Default.Add, "Tăng")
        }
    }
}

@Composable
private fun MatchingForm(state: QuestionEditorState) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Cột trái:", fontWeight = FontWeight.SemiBold)
        state.leftItems.forEachIndexed { idx, value ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${idx + 1}.", modifier = Modifier.padding(end = 4.dp))
                OutlinedTextField(
                    value = value,
                    onValueChange = { state.updateLeft(idx, it) },
                    label = { Text("Mục") },
                    modifier = Modifier.weight(1f)
                )
                if (state.leftItems.size > 2) {
                    IconButton(onClick = { state.removeLeft(idx) }) {
                        Icon(Icons.Default.Close, "Xoá")
                    }
                }
            }
        }
        if (state.leftItems.size < 6) {
            TextButton(onClick = { state.addLeft() }) {
                Icon(Icons.Default.Add, null); Spacer(Modifier.size(4.dp))
                Text("Thêm mục cột trái")
            }
        }
        Spacer(Modifier.height(4.dp))
        Text("Cột phải:", fontWeight = FontWeight.SemiBold)
        state.rightItems.forEachIndexed { idx, value ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${"abcdef"[idx]})", modifier = Modifier.padding(end = 4.dp))
                OutlinedTextField(
                    value = value,
                    onValueChange = { state.updateRight(idx, it) },
                    label = { Text("Mục") },
                    modifier = Modifier.weight(1f)
                )
                if (state.rightItems.size > 2) {
                    IconButton(onClick = { state.removeRight(idx) }) {
                        Icon(Icons.Default.Close, "Xoá")
                    }
                }
            }
        }
        if (state.rightItems.size < 6) {
            TextButton(onClick = { state.addRight() }) {
                Icon(Icons.Default.Add, null); Spacer(Modifier.size(4.dp))
                Text("Thêm mục cột phải")
            }
        }
        Spacer(Modifier.height(8.dp))
        Text("Đáp án ghép đôi:", fontWeight = FontWeight.SemiBold)
        state.leftItems.forEachIndexed { leftIdx, leftText ->
            var expanded by remember(leftIdx) { mutableStateOf(false) }
            val pairedRight = state.matchingPairs[leftIdx]
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${leftIdx + 1}. ${leftText.take(20)}", modifier = Modifier.weight(1f))
                Text("→")
                Box {
                    TextButton(onClick = { expanded = true }) {
                        Text(pairedRight?.let { "${"abcdef"[it]})" } ?: "Chọn")
                    }
                    DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                        state.rightItems.forEachIndexed { rightIdx, rightText ->
                            DropdownMenuItem(
                                text = { Text("${"abcdef"[rightIdx]}) ${rightText.take(30)}") },
                                onClick = {
                                    state.setPair(leftIdx, rightIdx)
                                    expanded = false
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OrderingForm(state: QuestionEditorState) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Các mục (theo thứ tự hiển thị):", fontWeight = FontWeight.SemiBold)
        state.orderingItems.forEachIndexed { idx, value ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${"abcdef"[idx]})", modifier = Modifier.padding(end = 4.dp))
                OutlinedTextField(
                    value = value,
                    onValueChange = { state.updateOrderingItem(idx, it) },
                    label = { Text("Mục") },
                    modifier = Modifier.weight(1f)
                )
                if (state.orderingItems.size > 2) {
                    IconButton(onClick = { state.removeOrderingItem(idx) }) {
                        Icon(Icons.Default.Close, "Xoá")
                    }
                }
            }
        }
        if (state.orderingItems.size < 8) {
            TextButton(onClick = { state.addOrderingItem() }) {
                Icon(Icons.Default.Add, null); Spacer(Modifier.size(4.dp))
                Text("Thêm mục")
            }
        }
        Spacer(Modifier.height(8.dp))
        Text("Thứ tự đúng (chọn từng vị trí):", fontWeight = FontWeight.SemiBold)
        state.correctSequence.forEachIndexed { pos, originalIdx ->
            var expanded by remember(pos) { mutableStateOf(false) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Vị trí ${pos + 1}:", modifier = Modifier.weight(1f))
                Box {
                    TextButton(onClick = { expanded = true }) {
                        Text("${"abcdef"[originalIdx]})")
                    }
                    DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                        state.orderingItems.indices.forEach { canonicalIdx ->
                            DropdownMenuItem(
                                text = { Text("${"abcdef"[canonicalIdx]}) ${state.orderingItems[canonicalIdx].take(30)}") },
                                onClick = {
                                    state.setSequenceAt(pos, canonicalIdx)
                                    expanded = false
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DifficultyRow(selected: Int, onSelected: (Int) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        (1..5).forEach { level ->
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(
                        if (level == selected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.surfaceVariant
                    )
                    .clickable { onSelected(level) },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    level.toString(),
                    color = if (level == selected) MaterialTheme.colorScheme.onPrimary
                    else MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}
