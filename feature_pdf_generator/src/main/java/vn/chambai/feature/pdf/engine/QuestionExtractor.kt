package vn.chambai.feature.pdf.engine

import vn.chambai.core.data.QuestionEntity

/**
 * Extracts multiple-choice questions from a stream of plain-text lines.
 *
 * Shared backend for [DocxParser] and [TxtParser]: both produce a line
 * stream after their format-specific decoding, then hand off to here.
 *
 * Permissive scope (user requested "lỏng"):
 *   - Question marker: any of `Câu N`, `Bài N`, or a bare number at line
 *     start `N.`, `N)`, `N -` followed by non-trivial content.
 *   - Option marker: `A.`, `A)`, `A:`, `A/`, `(A)`, lowercase variants.
 *   - Multi-option-per-line ("A. … B. … C. … D. …") is split before
 *     entering the state machine.
 *   - Answer key can be either after each question (`Đáp án: A`) OR a
 *     trailing block at the end of the document (`Câu 1: A`, `1-A`, or
 *     a contiguous `ABCDA` string sized to the question count).
 *
 * Noise rejection: lines matching obvious header/footer patterns
 * (`Trang N`, `Mã đề: 123`, `Họ tên: ...`, `SBD: ...`) are ignored so
 * the loose patterns don't generate ghost questions from a cover page.
 */
object QuestionExtractor {

    /** Tag value attached to questions whose answer couldn't be determined. */
    const val NEEDS_REVIEW_TAG = "needs-review"

    fun extract(lines: List<String>, mathStats: MathStatsSnapshot = MathStatsSnapshot.EMPTY): ParseResult {
        val cleaned = lines
            .map { it.trim() }
            .filter { it.isNotBlank() && !looksLikeHeaderFooter(it) }

        // First pass: extract question shells + any inline answers
        val shells = mutableListOf<QuestionShell>()
        val errors = mutableListOf<String>()
        var current: QuestionShell? = null

        for (raw in cleaned) {
            // Multi-option-on-one-line: try to split before checking patterns
            val expanded = splitMultiOptions(raw)
            for (line in expanded) {
                val q = questionStart.find(line)
                if (q != null) {
                    current?.let { shells += it }
                    current = QuestionShell(
                        number = q.groupValues[1].toIntOrNull() ?: 0,
                        content = q.groupValues[2].trim()
                    )
                    continue
                }
                val o = optionStart.find(line)
                if (o != null && current != null) {
                    val letter = o.groupValues[1].uppercase()[0]
                    val idx = "ABCD".indexOf(letter)
                    if (idx in 0..3 && current!!.options[idx] == null) {
                        current!!.options[idx] = o.groupValues[2].trim()
                        current!!.optionsFilled++
                    }
                    continue
                }
                val a = answerLine.matchEntire(line)
                if (a != null && current != null) {
                    current!!.answer = a.groupValues[1].uppercase()[0]
                    continue
                }
                // Continuation of question text (only before any option seen)
                if (current != null && current!!.optionsFilled == 0) {
                    current!!.content = "${current!!.content} $line"
                }
            }
        }
        current?.let { shells += it }

        // Second pass: if some questions are missing answers, look for a
        // trailing answer-key block.
        val missingAnswers = shells.count { it.answer == null }
        if (missingAnswers > 0) {
            applyTrailingAnswerKey(shells, cleaned)
        }

        // Build entities. We KEEP questions that only lack an answer —
        // they ride along tagged `needs-review` with a default answer of A,
        // and the import-preview UI surfaces a warning + lets the teacher
        // pick the real answer before commit. Questions still get dropped
        // if they're missing options (too broken to be salvageable).
        val out = mutableListOf<QuestionEntity>()
        for (s in shells) {
            if (s.optionsFilled != 4) {
                errors += "Câu ${s.number}: thiếu phương án"
                continue
            }
            val correctIdx = s.answer?.let { "ABCD".indexOf(it.uppercaseChar()) }
            val finalIdx: Int
            val tag: String
            when {
                correctIdx == null -> {
                    finalIdx = 0
                    tag = NEEDS_REVIEW_TAG
                }
                correctIdx == -1 -> {
                    errors += "Câu ${s.number}: đáp án không hợp lệ"
                    continue
                }
                else -> {
                    finalIdx = correctIdx
                    tag = ""
                }
            }
            out += QuestionEntity.singleChoice(
                subject = "Khác",
                content = s.content,
                options = listOf(s.options[0]!!, s.options[1]!!, s.options[2]!!, s.options[3]!!),
                correctIndex = finalIdx,
                tags = tag
            )
        }

        return ParseResult(
            imported = out,
            skipped = errors.size,
            errors = errors,
            mathStats = mathStats
        )
    }

    // ---- Helpers ----

    private class QuestionShell(
        var number: Int,
        var content: String,
        val options: Array<String?> = arrayOfNulls(4),
        var optionsFilled: Int = 0,
        var answer: Char? = null
    )

    /**
     * Split a line like `A. foo   B. bar   C. baz   D. qux` into 4 lines.
     * Returns the original line unchanged if no split is found.
     */
    private fun splitMultiOptions(line: String): List<String> {
        // Need at least 2 markers to consider this multi-option.
        val markers = multiOptionMarker.findAll(line).toList()
        if (markers.size < 2) return listOf(line)
        // Only split if markers appear in A→B→C→D order (no duplicates)
        val letters = markers.map { it.groupValues[1].uppercase()[0] }
        if (letters.toSet().size != letters.size) return listOf(line)

        val parts = mutableListOf<String>()
        for (i in markers.indices) {
            val start = markers[i].range.first
            val end = if (i + 1 < markers.size) markers[i + 1].range.first else line.length
            parts += line.substring(start, end).trim()
        }
        return parts
    }

    /**
     * Scan the tail of the doc for an answer-key block and back-fill
     * question shells that lack an answer.
     *
     * **Conservative**: only activates when the doc has an explicit
     * "ĐÁP ÁN" / "Answer Key" header. Without that anchor, patterns
     * like `1. B` collide with math expressions inside option content
     * (e.g. `y = x^2 + 2x + 1. B.`) and produce fabricated answers,
     * which is worse than leaving the answer null.
     *
     * Recognised forms (after the header):
     *   - "Câu 1: A    Câu 2: B"  (numbered, possibly multi-per-line)
     *   - "1-A 2-B 3-C"
     *   - "1A 2B 3C"
     *   - "ABCDA" (a contiguous string sized to question count)
     */
    private fun applyTrailingAnswerKey(shells: MutableList<QuestionShell>, lines: List<String>) {
        val headerIdx = lines.indexOfFirst { answerKeyHeader.containsMatchIn(it) }
        if (headerIdx < 0) return // no explicit header — refuse to guess
        val tail = lines.subList(headerIdx + 1, lines.size)

        val numbered = numberedAnswerMatcher.findAll(tail.joinToString(" "))
            .associate { it.groupValues[1].toInt() to it.groupValues[2].uppercase()[0] }
        if (numbered.isNotEmpty()) {
            shells.forEach { s ->
                if (s.answer == null) numbered[s.number]?.let { s.answer = it }
            }
            return
        }

        // Fallback: contiguous ABCD string of right length on a single line
        for (line in tail) {
            val compact = line.filter { it in 'A'..'D' || it in 'a'..'d' }
            if (compact.length == shells.size) {
                shells.forEachIndexed { idx, s ->
                    if (s.answer == null) s.answer = compact[idx].uppercaseChar()
                }
                return
            }
        }
    }

    /**
     * Detect obvious header/footer lines so loose patterns don't ghost-match them.
     *
     * Note: an all-caps heuristic was tried first but rejected because options
     * like "B. TP.HCM" or "C. USA" are legitimately all-uppercase. Instead we
     * rely on the explicit `headerFooter` regex of known cover-page keywords,
     * plus the fact that pure title lines (e.g. "ĐỀ THI HỌC KỲ I") don't have
     * a question/option marker and are silently ignored downstream.
     */
    private fun looksLikeHeaderFooter(line: String): Boolean {
        if (line.length < 3) return true
        return headerFooter.containsMatchIn(line)
    }

    // ---- Patterns (deliberately permissive) ----

    /**
     * Question line: `Câu 1: ...`, `Câu 1.`, `Bài 1)`, `1.`, `1)`, `1 -`.
     * Content is `(.+)` — any non-empty trailing text. We DON'T enforce a
     * minimum length because real exam files use short stubs like
     * `Câu 1: Q1` in answer-key blocks, and the loose mode the user asked
     * for prefers occasional false-positive cleanup over missed questions.
     */
    private val questionStart = Regex(
        """^(?:C[âÂ]u|B[àÀ]i|Question|Q)?\s*(\d{1,3})\s*[\.\):\-]\s*(.+)$""",
        RegexOption.IGNORE_CASE
    )

    /**
     * Option line: `A.`, `A)`, `(A) text`, `A:`, `A/`, lowercase ok.
     * The closer is either `)` (when wrapped in parens) or any of `.):-/`.
     */
    private val optionStart = Regex(
        """^[\(\[]?\s*([ABCDabcd])\s*(?:\)|[\.\):\-/])\s*(.+)$"""
    )

    /** Multi-option separator within one line. */
    private val multiOptionMarker = Regex(
        """[\(\[]?\s*([ABCDabcd])\s*(?:\)|[\.\):\-/])\s"""
    )

    /** Answer-key line: `Đáp án: A`, `Answer: A`, optionally numbered. */
    private val answerLine = Regex(
        """^\s*(?:[ĐD][áÁa]p\s*[áÁa]n|Answer)\s*(?:c[âÂ]u\s*\d+)?\s*[:\-]?\s*([ABCDabcd]).*$""",
        RegexOption.IGNORE_CASE
    )

    /** Numbered answer in a trailing key block: `1: A`, `1-A`, `1.A`, `1)A`. */
    private val numberedAnswerMatcher = Regex(
        """(?:C[âÂ]u\s*)?(\d{1,3})\s*[\.\):\-]\s*([ABCDabcd])\b""",
        RegexOption.IGNORE_CASE
    )

    /** Recognises the "ĐÁP ÁN" / "Answer key" section header that anchors trailing-block parsing. */
    private val answerKeyHeader = Regex(
        """^\s*(?:Đ[áÁ]P\s*[ÁÀA]N|Answer\s*Key|Đ\.A\.|ĐA)\b""",
        RegexOption.IGNORE_CASE
    )

    /** Lines that are obviously NOT exam content (cover-page metadata). */
    private val headerFooter = Regex(
        """^(?:Trang\s+\d+|Page\s+\d+|Mã\s*đề|SBD|H[oọ]\s*(v[àa]\s*)?t[eê]n|Lớp|Trường|Th[uờ]i\s*gian|Môn|Subject|Họ\s*tên)\s*[:\.]""",
        RegexOption.IGNORE_CASE
    )
}
