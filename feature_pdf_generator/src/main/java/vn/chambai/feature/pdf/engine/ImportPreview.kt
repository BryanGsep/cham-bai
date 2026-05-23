package vn.chambai.feature.pdf.engine

import vn.chambai.core.data.QuestionEntity

/**
 * Unified preview output for ALL question-bank imports — text-stream
 * (.docx/.txt/.pdf) AND tabular (.csv/.xlsx).
 *
 * The UI uses one dialog to render this; format-specific information
 * (table header detection, PDF page count, math statistics) lives in
 * optional fields so the dialog can show a single source-aware tagline
 * without each parser inventing its own preview type.
 *
 * Editing on the preview: the questions list is immutable inside this
 * data class — the dialog wraps it in `mutableStateListOf` to apply
 * user edits, then [QuestionBankRepository.commitPreview] receives the
 * final edited list at confirm-time.
 */
data class ImportPreview(
    val questions: List<QuestionEntity>,
    val skipped: Int,
    val errors: List<String>,
    val source: SourceType,
    val headerDetected: Boolean = false,    // .csv / .xlsx only
    val pdfPages: Int = 0,                  // .pdf only
    val pdfOcrPages: Int = 0,               // .pdf only — pages that went through OCR
    val mathStats: MathStatsSnapshot = MathStatsSnapshot.EMPTY // .docx only
) {
    val needsReviewCount: Int
        get() = questions.count { QuestionExtractor.NEEDS_REVIEW_TAG in it.tags }
}

enum class SourceType { Docx, Txt, Pdf, Csv, Xlsx, Json }
