package vn.chambai.feature.omr.report

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import kotlinx.serialization.json.Json
import vn.chambai.core.data.GradingHistoryEntity
import vn.chambai.core.data.QuestionResultDto
import java.io.File
import java.text.SimpleDateFormat
import java.util.Locale

/**
 * Renders a [GradingHistoryEntity] as a self-contained HTML report.
 * No external CSS/JS — opens correctly when emailed, viewed on any device,
 * or printed straight from a browser. Vietnamese is preserved via UTF-8.
 *
 * Layout: header (score), summary stats, per-question table.
 *
 * Privacy: the function takes only the entity passed in; nothing else
 * leaves the device unless the caller chooses to share.
 */
object HtmlReport {

    /** Build the HTML and return the saved file in app cache. */
    fun build(context: Context, entry: GradingHistoryEntity, examTitle: String?): File {
        val perQ = decode(entry.perQuestionJson)
        val html = render(entry, perQ, examTitle)
        val outFile = File(context.cacheDir, "bao-cao-${entry.id}-${entry.gradedAt}.html")
        outFile.writeText(html, Charsets.UTF_8)
        return outFile
    }

    /** Build + open share sheet so the user picks Zalo / Email / Drive / etc. */
    fun share(context: Context, entry: GradingHistoryEntity, examTitle: String?) {
        val file = build(context, entry, examTitle)
        val uri = FileProvider.getUriForFile(
            context, "${context.packageName}.fileprovider", file
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/html"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "Báo cáo chấm bài")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(intent, "Chia sẻ báo cáo"))
    }

    private fun decode(json: String): List<QuestionResultDto> = try {
        Json.decodeFromString(json)
    } catch (_: Throwable) {
        emptyList()
    }

    private fun render(
        entry: GradingHistoryEntity,
        perQuestion: List<QuestionResultDto>,
        examTitle: String?
    ): String {
        val date = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale("vi", "VN"))
            .format(entry.gradedAt)
        val title = examTitle ?: "Báo cáo chấm bài"
        val rows = perQuestion.joinToString("\n") { q ->
            val cls = when {
                q.isBlank -> "blank"
                q.isCorrect -> "correct"
                else -> "wrong"
            }
            val statusText = when {
                q.isBlank -> "—"
                q.isCorrect -> "✓"
                else -> "✗"
            }
            """
            <tr class="$cls">
                <td>${q.q}</td>
                <td>${q.student ?: "—"}</td>
                <td>${q.correct}</td>
                <td>$statusText</td>
            </tr>
            """.trimIndent()
        }

        return """
<!DOCTYPE html>
<html lang="vi">
<head>
<meta charset="UTF-8" />
<meta name="viewport" content="width=device-width, initial-scale=1" />
<title>$title</title>
<style>
  :root {
    --primary: #0066CC;
    --correct: #16A34A;
    --wrong: #DC2626;
    --muted: #6B7280;
  }
  * { box-sizing: border-box; }
  body {
    margin: 0;
    font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif;
    background: #F7F9FC;
    color: #111827;
  }
  .wrap { max-width: 720px; margin: 0 auto; padding: 24px; }
  header {
    background: var(--primary);
    color: white;
    border-radius: 12px;
    padding: 24px;
    text-align: center;
    margin-bottom: 16px;
  }
  header h1 { margin: 0 0 8px; font-size: 18px; opacity: 0.85; font-weight: 500; }
  header .score { font-size: 64px; font-weight: 700; line-height: 1; }
  .meta {
    background: white;
    padding: 16px;
    border-radius: 12px;
    display: grid;
    grid-template-columns: repeat(auto-fit, minmax(140px, 1fr));
    gap: 12px;
    margin-bottom: 16px;
  }
  .meta div { font-size: 13px; }
  .meta strong { display: block; font-size: 22px; margin-top: 2px; }
  .meta .label { color: var(--muted); }
  .meta .ok strong { color: var(--correct); }
  .meta .err strong { color: var(--wrong); }
  table {
    width: 100%;
    border-collapse: collapse;
    background: white;
    border-radius: 12px;
    overflow: hidden;
    font-size: 14px;
  }
  th, td { padding: 10px 12px; text-align: left; border-bottom: 1px solid #E5E7EB; }
  th { background: #F1F5F9; font-weight: 600; }
  tr.correct td:last-child { color: var(--correct); font-weight: 700; }
  tr.wrong td:last-child { color: var(--wrong); font-weight: 700; }
  tr.blank td { color: var(--muted); }
  footer { text-align: center; color: var(--muted); font-size: 12px; margin-top: 24px; }
  @media print {
    body { background: white; }
    header { background: var(--primary) !important; -webkit-print-color-adjust: exact; }
  }
</style>
</head>
<body>
<div class="wrap">
  <header>
    <h1>$title</h1>
    <div class="score">${"%.1f".format(entry.score)} / 10</div>
  </header>
  <div class="meta">
    <div><span class="label">Tổng câu</span><strong>${entry.totalQuestions}</strong></div>
    <div class="ok"><span class="label">Đúng</span><strong>${entry.correctCount}</strong></div>
    <div class="err"><span class="label">Sai</span><strong>${entry.wrongCount}</strong></div>
    <div><span class="label">Để trống</span><strong>${entry.blankCount}</strong></div>
    <div><span class="label">Mã đề</span><strong>${entry.examCode}</strong></div>
    ${if (entry.studentId.isNotBlank()) "<div><span class='label'>SBD</span><strong>${entry.studentId}</strong></div>" else ""}
    <div><span class="label">Ngày chấm</span><strong style="font-size:14px">$date</strong></div>
  </div>
  <table>
    <thead><tr><th>Câu</th><th>HS chọn</th><th>Đáp án đúng</th><th>Kết quả</th></tr></thead>
    <tbody>
$rows
    </tbody>
  </table>
  <footer>Báo cáo tạo bởi ChấmBài · Dữ liệu lưu trên thiết bị của bạn</footer>
</div>
</body>
</html>
        """.trimIndent()
    }
}
