package vn.chambai.feature.pdf.engine

import vn.chambai.core.data.QuestionEntity

/**
 * Shared row-schema for spreadsheet imports (.csv, .xlsx, .tsv).
 *
 * The actual cell readers differ per format but everything downstream
 * — header detection, column mapping, validation, building entities —
 * lives here so CSV and XLSX behave identically from the user's
 * perspective.
 */
object TableSchema {

    /** Build an [ImportPreview] from rows. First row is candidate header. */
    fun extract(
        rows: List<List<String>>,
        source: SourceType,
        defaultSubject: String = "Khác"
    ): ImportPreview {
        if (rows.isEmpty()) {
            return ImportPreview(
                questions = emptyList(),
                skipped = 0,
                errors = listOf("File rỗng — không có dòng nào."),
                source = source,
                headerDetected = false
            )
        }
        val (columnMap, headerDetected, dataStart) = detectColumns(rows)
        val errors = mutableListOf<String>()
        val out = mutableListOf<QuestionEntity>()
        for (i in dataStart until rows.size) {
            val row = rows[i]
            // Allow shorter rows — missing trailing cells become blank.
            fun cell(idx: Int): String =
                if (idx >= 0 && idx < row.size) row[idx].trim() else ""

            val content = cell(columnMap.content)
            val optA = cell(columnMap.optionA)
            val optB = cell(columnMap.optionB)
            val optC = cell(columnMap.optionC)
            val optD = cell(columnMap.optionD)
            val answer = cell(columnMap.answer).uppercase()
            val subject = columnMap.subject?.let { cell(it) }.takeUnless { it.isNullOrBlank() }
                ?: defaultSubject
            val tags = columnMap.tags?.let { cell(it) } ?: ""
            val difficulty = columnMap.difficulty?.let { cell(it) }
                ?.toIntOrNull()?.coerceIn(1, 5)
                ?: 3

            val problems = mutableListOf<String>()
            if (content.isBlank()) problems += "thiếu nội dung"
            if (optA.isBlank() || optB.isBlank() || optC.isBlank() || optD.isBlank()) {
                problems += "thiếu phương án"
            }
            val correctIdx = "ABCD".indexOf(answer.firstOrNull() ?: ' ')
            if (correctIdx == -1) problems += "đáp án không hợp lệ ('$answer')"

            if (problems.isNotEmpty()) {
                errors += "Dòng ${i + 1}: ${problems.joinToString(", ")}"
                continue
            }
            out += QuestionEntity.singleChoice(
                subject = subject,
                content = content,
                options = listOf(optA, optB, optC, optD),
                correctIndex = correctIdx,
                difficulty = difficulty,
                tags = tags
            )
        }
        return ImportPreview(
            questions = out,
            skipped = errors.size,
            errors = errors,
            source = source,
            headerDetected = headerDetected
        )
    }

    /**
     * Try to read column meaning from the first row. If recognized synonyms
     * cover at least the 6 required fields (content + 4 options + answer),
     * the header row is consumed; otherwise we fall back to fixed positions.
     *
     * Matching rule: exact match first (covers single-letter "A"/"B" headers),
     * then substring match against multi-character synonyms sorted longest
     * first (so "Đáp án dung" beats "Đáp án" beats "đáp án A" — the latter
     * would otherwise match Answer when the user typed "đáp án A").
     */
    private fun detectColumns(rows: List<List<String>>): Triple<ColumnMap, Boolean, Int> {
        val header = rows.first().map { it.trim().lowercase().removeAccents() }
        val mapping = HashMap<ColumnRole, Int>()
        header.forEachIndexed { idx, h ->
            matchRole(h)?.let { role ->
                if (role !in mapping) mapping[role] = idx
            }
        }
        val required = listOf(
            ColumnRole.Content, ColumnRole.A, ColumnRole.B,
            ColumnRole.C, ColumnRole.D, ColumnRole.Answer
        )
        val gotAll = required.all { it in mapping }
        return if (gotAll) {
            val cm = ColumnMap(
                content = mapping[ColumnRole.Content]!!,
                optionA = mapping[ColumnRole.A]!!,
                optionB = mapping[ColumnRole.B]!!,
                optionC = mapping[ColumnRole.C]!!,
                optionD = mapping[ColumnRole.D]!!,
                answer = mapping[ColumnRole.Answer]!!,
                subject = mapping[ColumnRole.Subject],
                tags = mapping[ColumnRole.Tags],
                difficulty = mapping[ColumnRole.Difficulty]
            )
            Triple(cm, true, 1)
        } else {
            Triple(ColumnMap.fixedFallback, false, 0)
        }
    }

    private fun matchRole(h: String): ColumnRole? {
        if (h.isBlank()) return null
        EXACT.get(h)?.let { return it }
        for ((syn, role) in CONTAINS) {
            if (syn in h) return role
        }
        return null
    }

    private fun String.removeAccents(): String = this
        .replace(Regex("[àáạảãâầấậẩẫăằắặẳẵ]"), "a")
        .replace(Regex("[èéẹẻẽêềếệểễ]"), "e")
        .replace(Regex("[ìíịỉĩ]"), "i")
        .replace(Regex("[òóọỏõôồốộổỗơờớợởỡ]"), "o")
        .replace(Regex("[ùúụủũưừứựửữ]"), "u")
        .replace(Regex("[ỳýỵỷỹ]"), "y")
        .replace(Regex("[đ]"), "d")

    /** Headers that must match exactly (so "A" doesn't substring-match "đáp án"). */
    private val EXACT: Map<String, ColumnRole> = mapOf(
        "a" to ColumnRole.A,
        "b" to ColumnRole.B,
        "c" to ColumnRole.C,
        "d" to ColumnRole.D,
        "cau" to ColumnRole.Content
    )

    /**
     * Substring synonyms — listed longest-first so e.g. "dap an a" wins
     * over "dap an" when scanning header "Đáp án A".
     */
    private val CONTAINS: List<Pair<String, ColumnRole>> = listOf(
        "dap an dung" to ColumnRole.Answer,
        "phuong an a" to ColumnRole.A,
        "phuong an b" to ColumnRole.B,
        "phuong an c" to ColumnRole.C,
        "phuong an d" to ColumnRole.D,
        "dap an a" to ColumnRole.A,
        "dap an b" to ColumnRole.B,
        "dap an c" to ColumnRole.C,
        "dap an d" to ColumnRole.D,
        "option a" to ColumnRole.A,
        "option b" to ColumnRole.B,
        "option c" to ColumnRole.C,
        "option d" to ColumnRole.D,
        "cau hoi" to ColumnRole.Content,
        "noi dung" to ColumnRole.Content,
        "de bai" to ColumnRole.Content,
        "question" to ColumnRole.Content,
        "content" to ColumnRole.Content,
        "dap an" to ColumnRole.Answer,
        "answer" to ColumnRole.Answer,
        "correct" to ColumnRole.Answer,
        "key" to ColumnRole.Answer,
        "subject" to ColumnRole.Subject,
        "mon" to ColumnRole.Subject,
        "chu de" to ColumnRole.Subject,
        "tag" to ColumnRole.Tags,
        "nhan" to ColumnRole.Tags,
        "chuong" to ColumnRole.Tags,
        "do kho" to ColumnRole.Difficulty,
        "difficulty" to ColumnRole.Difficulty,
        "muc do" to ColumnRole.Difficulty,
        "level" to ColumnRole.Difficulty
    )
}

private enum class ColumnRole { Content, A, B, C, D, Answer, Subject, Tags, Difficulty }

internal data class ColumnMap(
    val content: Int,
    val optionA: Int,
    val optionB: Int,
    val optionC: Int,
    val optionD: Int,
    val answer: Int,
    val subject: Int? = null,
    val tags: Int? = null,
    val difficulty: Int? = null
) {
    companion object {
        /** Convention when no header found: col 0=content, 1-4=A/B/C/D, 5=answer. */
        val fixedFallback = ColumnMap(
            content = 0, optionA = 1, optionB = 2, optionC = 3, optionD = 4,
            answer = 5, subject = 6, tags = 7
        )
    }
}
