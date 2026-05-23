package vn.chambai.feature.communitybank.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContributeScreen(onBack: () -> Unit) {
    val context = LocalContext.current

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Đóng góp") },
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
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                "Cách đóng góp pack câu hỏi",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
            )

            Step(
                "1. Fork repository chính",
                "Vào https://github.com/chambai-vn/community-bank và bấm Fork."
            )
            Step(
                "2. Tạo file pack JSON",
                "Đặt vào thư mục packs/<môn>/<id>.json. Format:"
            )

            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(8.dp)) {
                Text(
                    """{
  "id": "toan-thpt-2026-de1",
  "title": "Toán THPT QG 2026 — Đề luyện 1",
  "subject": "Toán",
  "author": "tên_github",
  "license": "CC-BY-SA-4.0",
  "questions": [
    {
      "content": "Đạo hàm của f(x) = x^3 là?",
      "options": ["3x^2", "x^2", "3x", "x^3"],
      "correctIndex": 0,
      "difficulty": 2,
      "tags": "lop12,dao-ham"
    }
  ]
}""",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(12.dp)
                )
            }

            Step(
                "3. Thêm entry vào index.json",
                "Bổ sung vào mảng \"packs\" với đường dẫn tương đối tới file vừa tạo."
            )
            Step(
                "4. Mở Pull Request",
                "Mô tả ngắn gọn pack: môn, lớp, nguồn, license. Chúng tôi review trong vòng 1 tuần."
            )

            Card(
                Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text("Quy tắc nội dung", fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(4.dp))
                    Text("• Câu hỏi phải có 4 phương án A/B/C/D\n" +
                        "• Đáp án (correctIndex) trong 0..3\n" +
                        "• Không vi phạm bản quyền — dùng đề Bộ GD công bố hoặc tự soạn\n" +
                        "• License mặc định CC-BY-SA-4.0\n" +
                        "• Vietnamese unicode UTF-8\n" +
                        "• Không nội dung phản cảm, không quảng cáo")
                }
            }

            Spacer(Modifier.height(8.dp))

            Button(
                onClick = {
                    val intent = Intent(Intent.ACTION_VIEW,
                        Uri.parse("https://github.com/chambai-vn/community-bank")).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(intent)
                },
                modifier = Modifier.fillMaxWidth().height(56.dp)
            ) {
                Icon(Icons.Default.OpenInNew, contentDescription = null)
                Spacer(Modifier.height(0.dp))
                Text("  Mở GitHub repository")
            }
        }
    }
}

@Composable
private fun Step(title: String, body: String) {
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(8.dp)) {
        Column(Modifier.padding(12.dp)) {
            Text(title, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(2.dp))
            Text(body, style = MaterialTheme.typography.bodySmall)
        }
    }
}
