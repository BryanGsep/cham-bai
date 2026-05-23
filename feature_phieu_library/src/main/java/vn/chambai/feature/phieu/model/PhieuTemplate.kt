package vn.chambai.feature.phieu.model

/**
 * One BGD answer sheet template the user can download/print.
 * The actual PDF lives in src/main/assets/templates/.
 *
 * [assetPath] is relative to assets/, e.g. "templates/2026/A4-50-cau.pdf".
 * Bundling them inside the APK keeps this feature 100% offline.
 */
/**
 * Built-in catalogue template. [structure] picks the layout family the
 * generator should use: SimpleChoice for one-section A/B/C/D, or
 * ThpThreeSection for the 2025/2026 graduation 3-section format.
 */
data class PhieuTemplate(
    val id: String,
    val title: String,
    val description: String,
    val year: Int,
    val format: String,        // "A4", "A5", etc.
    val questionCount: Int,
    val assetPath: String,
    val sourceCircular: String,
    val structure: PhieuTemplateStructure = PhieuTemplateStructure.SimpleChoice(questionCount, 4)
)

/** Hint to the generator about which layout family to render. */
sealed class PhieuTemplateStructure {
    /** Single-section A/B/C/D sheet. */
    data class SimpleChoice(val questionCount: Int, val optionCount: Int = 4) : PhieuTemplateStructure()

    /** THPT 2025/2026 three-section format. */
    data class ThpThreeSection(
        val mcCount: Int,
        val mcOptionCount: Int = 4,
        val tfCount: Int = 4,
        val tfSubCount: Int = 4,
        val numericCount: Int = 6,
        val numericDigitCount: Int = 4
    ) : PhieuTemplateStructure()

    /** Hybrid: trắc nghiệm + tự luận lined area. */
    data class TrueAndEssay(val mcCount: Int, val mcOptionCount: Int = 4, val essayCount: Int = 3) : PhieuTemplateStructure()
}

object PhieuLibrary {
    /**
     * Catalogue of bundled templates. Add entries here as new official
     * forms are published — the UI picks them up automatically.
     */
    val all: List<PhieuTemplate> = listOf(
        // 2026 templates (Công văn 1257)
        PhieuTemplate(
            id = "bgd-2026-thpt-3p",
            title = "Phiếu BGD 2026 — THPT 3 phần (Toán)",
            description = "Mẫu THPT 2026: Phần I TN, Phần II Đúng/Sai, Phần III Trả lời ngắn",
            year = 2026,
            format = "A4",
            questionCount = 22,
            assetPath = "templates/2026/bgd-thpt-3p.pdf",
            sourceCircular = "Công văn 1257/BGDĐT-QLCL",
            structure = PhieuTemplateStructure.ThpThreeSection(
                mcCount = 12, tfCount = 4, numericCount = 6
            )
        ),
        PhieuTemplate(
            id = "bgd-2026-a4-50",
            title = "Phiếu BGD 2026 — A4, 50 câu",
            description = "Mẫu chuẩn cho kỳ thi tốt nghiệp THPT 2026, mã đề 4 số, SBD 8 số",
            year = 2026,
            format = "A4",
            questionCount = 50,
            assetPath = "templates/2026/bgd-a4-50.pdf",
            sourceCircular = "Công văn 1257/BGDĐT-QLCL"
        ),
        PhieuTemplate(
            id = "bgd-2026-a4-120",
            title = "Phiếu BGD 2026 — A4, 120 câu",
            description = "Dành cho đề thi gộp Khoa học Tự nhiên / Xã hội",
            year = 2026,
            format = "A4",
            questionCount = 120,
            assetPath = "templates/2026/bgd-a4-120.pdf",
            sourceCircular = "Công văn 1257/BGDĐT-QLCL"
        ),
        PhieuTemplate(
            id = "bgd-2026-a5-50",
            title = "Phiếu BGD 2026 — A5, 50 câu",
            description = "Tiết kiệm giấy: 2 phiếu trên 1 trang A4",
            year = 2026,
            format = "A5",
            questionCount = 50,
            assetPath = "templates/2026/bgd-a5-50.pdf",
            sourceCircular = "Công văn 1257/BGDĐT-QLCL"
        ),

        // 2025 templates (Công văn 1239)
        PhieuTemplate(
            id = "bgd-2025-a4-50",
            title = "Phiếu BGD 2025 — A4, 50 câu",
            description = "Mẫu cho kỳ thi tốt nghiệp THPT 2025",
            year = 2025,
            format = "A4",
            questionCount = 50,
            assetPath = "templates/2025/bgd-a4-50.pdf",
            sourceCircular = "Công văn 1239/BGDĐT-QLCL"
        ),
        PhieuTemplate(
            id = "bgd-2025-a4-tncl",
            title = "Phiếu BGD 2025 — Trắc nghiệm + Tự luận",
            description = "Phiếu kết hợp 30 câu trắc nghiệm và phần tự luận",
            year = 2025,
            format = "A4",
            questionCount = 30,
            assetPath = "templates/2025/bgd-a4-trac-tu-luan.pdf",
            sourceCircular = "Công văn 1239/BGDĐT-QLCL",
            structure = PhieuTemplateStructure.TrueAndEssay(mcCount = 30, essayCount = 3)
        )
    )

    fun byYear(year: Int): List<PhieuTemplate> = all.filter { it.year == year }

    fun yearsAvailable(): List<Int> = all.map { it.year }.distinct().sortedDescending()
}
