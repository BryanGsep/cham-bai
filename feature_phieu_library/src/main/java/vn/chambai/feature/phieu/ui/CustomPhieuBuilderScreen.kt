package vn.chambai.feature.phieu.ui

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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import vn.chambai.core.ui.components.dismissKeyboardOnTap
import vn.chambai.feature.phieu.data.CustomPhieuRepository
import vn.chambai.feature.phieu.model.PhieuTemplate
import vn.chambai.feature.phieu.model.PhieuTemplateStructure
import java.util.UUID

/**
 * Form for teachers to define a custom answer sheet without writing code.
 * Choose one of three layout families (single-section / 3-phần / TN+TL),
 * fill in the counts, save → appears in the library with built-in mẫu.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomPhieuBuilderScreen(
    editingId: String? = null,
    onBack: () -> Unit,
    onSaved: () -> Unit = onBack
) {
    val context = LocalContext.current
    val repo = remember { CustomPhieuRepository(context) }

    // If editing, prefill from existing record
    val existing = remember(editingId) {
        editingId?.let { id -> repo.items.value.firstOrNull { it.id == id } }
    }

    var title by remember { mutableStateOf(existing?.title ?: "") }
    var format by remember { mutableStateOf(existing?.format ?: "A4") }
    var family by remember {
        mutableStateOf(
            when (existing?.structure) {
                is PhieuTemplateStructure.ThpThreeSection -> Family.Three
                is PhieuTemplateStructure.TrueAndEssay -> Family.Tncl
                else -> Family.Simple
            }
        )
    }
    var simpleCount by remember {
        mutableStateOf((existing?.structure as? PhieuTemplateStructure.SimpleChoice)?.questionCount?.toString() ?: "40")
    }
    var simpleOptions by remember {
        mutableStateOf((existing?.structure as? PhieuTemplateStructure.SimpleChoice)?.optionCount?.toString() ?: "4")
    }
    var threeMc by remember {
        mutableStateOf((existing?.structure as? PhieuTemplateStructure.ThpThreeSection)?.mcCount?.toString() ?: "12")
    }
    var threeTf by remember {
        mutableStateOf((existing?.structure as? PhieuTemplateStructure.ThpThreeSection)?.tfCount?.toString() ?: "4")
    }
    var threeNum by remember {
        mutableStateOf((existing?.structure as? PhieuTemplateStructure.ThpThreeSection)?.numericCount?.toString() ?: "6")
    }
    var tnclMc by remember {
        mutableStateOf((existing?.structure as? PhieuTemplateStructure.TrueAndEssay)?.mcCount?.toString() ?: "30")
    }
    var tnclEssay by remember {
        mutableStateOf((existing?.structure as? PhieuTemplateStructure.TrueAndEssay)?.essayCount?.toString() ?: "3")
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (editingId == null) "Tạo phiếu tuỳ chỉnh" else "Sửa phiếu") },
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
        LazyColumn(
            modifier = Modifier.padding(padding).fillMaxSize().dismissKeyboardOnTap(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                OutlinedTextField(
                    value = title, onValueChange = { title = it },
                    label = { Text("Tên phiếu") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            item {
                Text("Khổ giấy", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("A4", "A5").forEach { f ->
                        FilterChip(
                            selected = format == f,
                            onClick = { format = f },
                            label = { Text(f) }
                        )
                    }
                }
            }
            item {
                Text(
                    "Cấu trúc",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = family == Family.Simple,
                        onClick = { family = Family.Simple },
                        shape = SegmentedButtonDefaults.itemShape(0, 3)
                    ) { Text("TN") }
                    SegmentedButton(
                        selected = family == Family.Three,
                        onClick = { family = Family.Three },
                        shape = SegmentedButtonDefaults.itemShape(1, 3)
                    ) { Text("3 phần") }
                    SegmentedButton(
                        selected = family == Family.Tncl,
                        onClick = { family = Family.Tncl },
                        shape = SegmentedButtonDefaults.itemShape(2, 3)
                    ) { Text("TN+TL") }
                }
            }
            item {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        when (family) {
                            Family.Simple -> {
                                NumberField("Số câu trắc nghiệm", simpleCount) { simpleCount = it }
                                NumberField("Số lựa chọn (2–6)", simpleOptions) { simpleOptions = it }
                            }
                            Family.Three -> {
                                Text(
                                    "Phần I trắc nghiệm + Phần II Đúng/Sai + Phần III Trả lời ngắn",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                                )
                                NumberField("Phần I — số câu trắc nghiệm", threeMc) { threeMc = it }
                                NumberField("Phần II — số câu Đúng/Sai", threeTf) { threeTf = it }
                                NumberField("Phần III — số câu trả lời ngắn", threeNum) { threeNum = it }
                            }
                            Family.Tncl -> {
                                NumberField("Số câu trắc nghiệm (đầu phiếu)", tnclMc) { tnclMc = it }
                                NumberField("Số câu tự luận", tnclEssay) { tnclEssay = it }
                            }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(8.dp)) }
            item {
                Button(
                    onClick = {
                        val structure = when (family) {
                            Family.Simple -> PhieuTemplateStructure.SimpleChoice(
                                simpleCount.toIntOrNull() ?: 40,
                                simpleOptions.toIntOrNull()?.coerceIn(2, 6) ?: 4
                            )
                            Family.Three -> PhieuTemplateStructure.ThpThreeSection(
                                mcCount = threeMc.toIntOrNull() ?: 12,
                                tfCount = threeTf.toIntOrNull() ?: 4,
                                numericCount = threeNum.toIntOrNull() ?: 6
                            )
                            Family.Tncl -> PhieuTemplateStructure.TrueAndEssay(
                                mcCount = tnclMc.toIntOrNull() ?: 30,
                                essayCount = tnclEssay.toIntOrNull() ?: 3
                            )
                        }
                        val totalQ = when (val s = structure) {
                            is PhieuTemplateStructure.SimpleChoice -> s.questionCount
                            is PhieuTemplateStructure.ThpThreeSection ->
                                s.mcCount + s.tfCount + s.numericCount
                            is PhieuTemplateStructure.TrueAndEssay -> s.mcCount + s.essayCount
                        }
                        val id = editingId ?: "custom-${UUID.randomUUID()}"
                        repo.save(
                            PhieuTemplate(
                                id = id,
                                title = title.trim().ifBlank { "Phiếu tuỳ chỉnh" },
                                description = "Mẫu tuỳ chỉnh — $format · $totalQ câu",
                                year = 0,
                                format = format,
                                questionCount = totalQ,
                                assetPath = "custom/$id.pdf",
                                sourceCircular = "Tự thiết kế",
                                structure = structure
                            )
                        )
                        onSaved()
                    },
                    enabled = title.isNotBlank(),
                    modifier = Modifier.fillMaxWidth().height(52.dp)
                ) { Text("Lưu mẫu") }
            }
        }
    }
}

@Composable
private fun NumberField(label: String, value: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = { onChange(it.filter(Char::isDigit)) },
        label = { Text(label) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )
}

private enum class Family { Simple, Three, Tncl }
