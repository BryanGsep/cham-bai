package vn.chambai.feature.pdf.engine

import org.dhatim.fastexcel.Workbook
import java.io.ByteArrayOutputStream

/**
 * Generates downloadable sample files (one per supported import format)
 * so teachers see exactly what schema/layout the app expects.
 *
 * The same three questions appear in every format — Toán (with x² OMML
 * in the DOCX), Sử (plain text), Lý (plain text). The Toán question is
 * what proves to the user "công thức Toán cũng nhập được khi dùng .docx".
 *
 * Used by `ImportTemplatesScreen` via "Tải mẫu" / "Chia sẻ mẫu" buttons.
 */
object ImportTemplates {

    private const val Q1_CONTENT = "Tìm đạo hàm của hàm số y = x² + 2x + 3 tại x = 1."
    private const val Q1_OPT_A = "4"
    private const val Q1_OPT_B = "5"
    private const val Q1_OPT_C = "2x + 2"
    private const val Q1_OPT_D = "2"
    private const val Q1_ANSWER = "A"

    private const val Q2_CONTENT = "Thủ đô đầu tiên của nước Việt Nam dân chủ cộng hoà là?"
    private const val Q2_OPT_A = "Sài Gòn"
    private const val Q2_OPT_B = "Hà Nội"
    private const val Q2_OPT_C = "Huế"
    private const val Q2_OPT_D = "Hải Phòng"
    private const val Q2_ANSWER = "B"

    private const val Q3_CONTENT = "Đơn vị đo lực trong hệ SI là?"
    private const val Q3_OPT_A = "Joule"
    private const val Q3_OPT_B = "Watt"
    private const val Q3_OPT_C = "Newton"
    private const val Q3_OPT_D = "Pascal"
    private const val Q3_ANSWER = "C"

    /**
     * DOCX template — câu 1 dùng OMML inline cho `x²` để giáo viên mở file
     * trong Word thấy ngay đây là format chuẩn cho công thức Toán.
     */
    fun docx(): ByteArray = DocxBuilder.docx(
        // Q1 với OMML cho `x²`
        DocxBuilder.paraWithMath(
            before = "Câu 1: Tìm đạo hàm của hàm số y = ",
            omml = DocxBuilder.ommlSup(base = "x", exponent = "2"),
            after = " + 2x + 3 tại x = 1."
        ),
        DocxBuilder.para("A. $Q1_OPT_A"),
        DocxBuilder.para("B. $Q1_OPT_B"),
        DocxBuilder.para("C. $Q1_OPT_C"),
        DocxBuilder.para("D. $Q1_OPT_D"),
        DocxBuilder.para("Đáp án: $Q1_ANSWER"),
        DocxBuilder.para(""),

        DocxBuilder.para("Câu 2: $Q2_CONTENT"),
        DocxBuilder.para("A. $Q2_OPT_A"),
        DocxBuilder.para("B. $Q2_OPT_B"),
        DocxBuilder.para("C. $Q2_OPT_C"),
        DocxBuilder.para("D. $Q2_OPT_D"),
        DocxBuilder.para("Đáp án: $Q2_ANSWER"),
        DocxBuilder.para(""),

        DocxBuilder.para("Câu 3: $Q3_CONTENT"),
        DocxBuilder.para("A. $Q3_OPT_A"),
        DocxBuilder.para("B. $Q3_OPT_B"),
        DocxBuilder.para("C. $Q3_OPT_C"),
        DocxBuilder.para("D. $Q3_OPT_D"),
        DocxBuilder.para("Đáp án: $Q3_ANSWER")
    )

    /** TXT template — plain text using `Câu N:` + `A.` + `Đáp án:` convention. */
    fun txt(): String = """
        Câu 1: $Q1_CONTENT
        A. $Q1_OPT_A
        B. $Q1_OPT_B
        C. $Q1_OPT_C
        D. $Q1_OPT_D
        Đáp án: $Q1_ANSWER

        Câu 2: $Q2_CONTENT
        A. $Q2_OPT_A
        B. $Q2_OPT_B
        C. $Q2_OPT_C
        D. $Q2_OPT_D
        Đáp án: $Q2_ANSWER

        Câu 3: $Q3_CONTENT
        A. $Q3_OPT_A
        B. $Q3_OPT_B
        C. $Q3_OPT_C
        D. $Q3_OPT_D
        Đáp án: $Q3_ANSWER
    """.trimIndent() + "\n"

    /**
     * CSV template — header row + 3 data rows. UTF-8 BOM prepended so
     * Excel-on-Windows opens it with Vietnamese diacritics intact.
     *
     * "Độ khó" column demonstrates the 1..5 rubric:
     *   1 = Nhận biết, 2 = Thông hiểu, 3 = Vận dụng, 4 = VD cao, 5 = Nâng cao
     */
    fun csv(): String {
        val bom = "﻿"
        val rows = listOf(
            listOf("Câu hỏi", "A", "B", "C", "D", "Đáp án", "Môn", "Tags", "Độ khó"),
            listOf(Q1_CONTENT, Q1_OPT_A, Q1_OPT_B, Q1_OPT_C, Q1_OPT_D, Q1_ANSWER, "Toán", "lop12,daoham", "2"),
            listOf(Q2_CONTENT, Q2_OPT_A, Q2_OPT_B, Q2_OPT_C, Q2_OPT_D, Q2_ANSWER, "Sử", "vn-1945", "1"),
            listOf(Q3_CONTENT, Q3_OPT_A, Q3_OPT_B, Q3_OPT_C, Q3_OPT_D, Q3_ANSWER, "Lý", "si-units", "4")
        )
        return bom + rows.joinToString("\n") { row ->
            row.joinToString(",") { cell ->
                if (',' in cell || '"' in cell || '\n' in cell)
                    "\"${cell.replace("\"", "\"\"")}\""
                else cell
            }
        } + "\n"
    }

    /** XLSX template — same schema as CSV, generated via fastexcel writer. */
    fun xlsx(): ByteArray = ByteArrayOutputStream().use { baos ->
        Workbook(baos, "ChấmBài", "1.0").use { wb ->
            val sheet = wb.newWorksheet("Câu hỏi")
            val header = arrayOf(
                "Câu hỏi", "A", "B", "C", "D", "Đáp án", "Môn", "Tags", "Độ khó"
            )
            header.forEachIndexed { col, label ->
                sheet.value(0, col, label)
                sheet.style(0, col).bold().set()
            }
            val rows = arrayOf(
                arrayOf<Any>(Q1_CONTENT, Q1_OPT_A, Q1_OPT_B, Q1_OPT_C, Q1_OPT_D, Q1_ANSWER, "Toán", "lop12,daoham", 2),
                arrayOf<Any>(Q2_CONTENT, Q2_OPT_A, Q2_OPT_B, Q2_OPT_C, Q2_OPT_D, Q2_ANSWER, "Sử", "vn-1945", 1),
                arrayOf<Any>(Q3_CONTENT, Q3_OPT_A, Q3_OPT_B, Q3_OPT_C, Q3_OPT_D, Q3_ANSWER, "Lý", "si-units", 4)
            )
            rows.forEachIndexed { rIdx, row ->
                row.forEachIndexed { cIdx, value ->
                    when (value) {
                        is Int -> sheet.value(rIdx + 1, cIdx, value)
                        is String -> sheet.value(rIdx + 1, cIdx, value)
                    }
                }
            }
            // Generous column widths so opening in Excel looks tidy
            sheet.width(0, 60.0)
            (1..4).forEach { sheet.width(it, 18.0) }
            sheet.width(5, 10.0)
            sheet.width(6, 12.0)
            sheet.width(7, 18.0)
            sheet.width(8, 10.0)
        }
        baos.toByteArray()
    }

    /** JSON template — matches the schema parsed by `QuestionBankRepository.previewJson`. */
    fun json(): String = """
        [
          {
            "content": "$Q1_CONTENT",
            "options": ["$Q1_OPT_A", "$Q1_OPT_B", "$Q1_OPT_C", "$Q1_OPT_D"],
            "correctIndex": ${"ABCD".indexOf(Q1_ANSWER)},
            "subject": "Toán",
            "tags": "lop12,daoham",
            "difficulty": 2
          },
          {
            "content": "$Q2_CONTENT",
            "options": ["$Q2_OPT_A", "$Q2_OPT_B", "$Q2_OPT_C", "$Q2_OPT_D"],
            "correctIndex": ${"ABCD".indexOf(Q2_ANSWER)},
            "subject": "Sử",
            "tags": "vn-1945",
            "difficulty": 1
          },
          {
            "content": "$Q3_CONTENT",
            "options": ["$Q3_OPT_A", "$Q3_OPT_B", "$Q3_OPT_C", "$Q3_OPT_D"],
            "correctIndex": ${"ABCD".indexOf(Q3_ANSWER)},
            "subject": "Lý",
            "tags": "si-units",
            "difficulty": 4
          }
        ]
    """.trimIndent() + "\n"
}
