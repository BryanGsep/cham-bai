package vn.chambai.feature.phieu.matcher

import vn.chambai.core.data.QuestionAnswer
import vn.chambai.feature.phieu.model.PhieuTemplate
import vn.chambai.feature.phieu.model.PhieuTemplateStructure

enum class PhieuMatchSeverity { ERROR, WARNING }

data class PhieuMatchIssue(
    val severity: PhieuMatchSeverity,
    val message: String,
    val questionNumber: Int? = null
)

data class PhieuMatchReport(
    val templateId: String,
    val issues: List<PhieuMatchIssue>
) {
    val hasError: Boolean get() = issues.any { it.severity == PhieuMatchSeverity.ERROR }
    val hasWarning: Boolean get() = issues.any { it.severity == PhieuMatchSeverity.WARNING }
    val isClean: Boolean get() = issues.isEmpty()
    val errorCount: Int get() = issues.count { it.severity == PhieuMatchSeverity.ERROR }
    val warningCount: Int get() = issues.count { it.severity == PhieuMatchSeverity.WARNING }
}

object PhieuMatcher {

    fun check(
        template: PhieuTemplate,
        questionCount: Int,
        answers: Map<Int, QuestionAnswer>
    ): PhieuMatchReport {
        val issues = mutableListOf<PhieuMatchIssue>()

        if (questionCount > template.questionCount) {
            issues += PhieuMatchIssue(
                PhieuMatchSeverity.ERROR,
                "Phiếu '${template.title}' chỉ chứa ${template.questionCount} câu, đáp án có $questionCount câu."
            )
        }

        when (val s = template.structure) {
            is PhieuTemplateStructure.SimpleChoice -> checkSimple(s, answers, issues)
            is PhieuTemplateStructure.ThpThreeSection -> checkThp(s, answers, issues)
            is PhieuTemplateStructure.TrueAndEssay -> checkTrueEssay(s, answers, issues)
        }

        return PhieuMatchReport(template.id, issues)
    }

    fun checkChars(
        template: PhieuTemplate,
        questionCount: Int,
        answers: Map<Int, Char>
    ): PhieuMatchReport = check(
        template,
        questionCount,
        answers.mapValues { (_, c) ->
            val idx = "ABCDEF".indexOf(c.uppercaseChar()).coerceAtLeast(0)
            QuestionAnswer.SingleIndex(idx)
        }
    )

    private fun checkSimple(
        s: PhieuTemplateStructure.SimpleChoice,
        ans: Map<Int, QuestionAnswer>,
        out: MutableList<PhieuMatchIssue>
    ) {
        val choiceCount = ans.count { it.value is QuestionAnswer.SingleIndex || it.value is QuestionAnswer.MultiIndex }
        if (choiceCount > s.questionCount) {
            out += PhieuMatchIssue(
                PhieuMatchSeverity.ERROR,
                "Phiếu chỉ có ${s.questionCount} ô trắc nghiệm, đáp án có $choiceCount."
            )
        }
        ans.forEach { (q, a) ->
            when (a) {
                is QuestionAnswer.SingleIndex -> {
                    if (a.index >= s.optionCount) {
                        out += PhieuMatchIssue(
                            PhieuMatchSeverity.ERROR,
                            "Câu $q: đáp án vượt ${s.optionCount} phương án của phiếu.",
                            q
                        )
                    }
                }
                is QuestionAnswer.MultiIndex -> {
                    out += PhieuMatchIssue(
                        PhieuMatchSeverity.WARNING,
                        "Câu $q: đáp án chọn nhiều — phiếu này thiết kế cho chọn một.",
                        q
                    )
                    val maxIdx = a.indices.maxOrNull() ?: -1
                    if (maxIdx >= s.optionCount) {
                        out += PhieuMatchIssue(
                            PhieuMatchSeverity.ERROR,
                            "Câu $q: lựa chọn ${maxIdx + 1} vượt ${s.optionCount} phương án phiếu.",
                            q
                        )
                    }
                }
                is QuestionAnswer.TrueFalseList -> out += PhieuMatchIssue(
                    PhieuMatchSeverity.ERROR,
                    "Câu $q: câu Đúng/Sai không có vùng trên phiếu trắc nghiệm đơn giản.",
                    q
                )
                is QuestionAnswer.NumericValue -> out += PhieuMatchIssue(
                    PhieuMatchSeverity.ERROR,
                    "Câu $q: câu trả lời ngắn (số) không có vùng trên phiếu này.",
                    q
                )
                is QuestionAnswer.AlphaValue -> out += PhieuMatchIssue(
                    PhieuMatchSeverity.ERROR,
                    "Câu $q: câu trả lời ngắn (chữ) không có vùng trên phiếu này.",
                    q
                )
                QuestionAnswer.NoAnswer -> out += PhieuMatchIssue(
                    PhieuMatchSeverity.WARNING,
                    "Câu $q: câu tự luận — phiếu trắc nghiệm đơn giản không có vùng ghi.",
                    q
                )
                is QuestionAnswer.PairsAnswer -> out += PhieuMatchIssue(
                    PhieuMatchSeverity.ERROR,
                    "Câu $q: ghép đôi không có vùng OMR — chấm thủ công, không in trên phiếu BGD.",
                    q
                )
                is QuestionAnswer.SequenceAnswer -> out += PhieuMatchIssue(
                    PhieuMatchSeverity.ERROR,
                    "Câu $q: sắp xếp thứ tự không có vùng OMR — chấm thủ công, không in trên phiếu BGD.",
                    q
                )
            }
        }
    }

    private fun checkThp(
        s: PhieuTemplateStructure.ThpThreeSection,
        ans: Map<Int, QuestionAnswer>,
        out: MutableList<PhieuMatchIssue>
    ) {
        val singles = ans.filter { it.value is QuestionAnswer.SingleIndex }
        val tfs = ans.filter { it.value is QuestionAnswer.TrueFalseList }
        val nums = ans.filter { it.value is QuestionAnswer.NumericValue }

        if (singles.size > s.mcCount) {
            out += PhieuMatchIssue(
                PhieuMatchSeverity.ERROR,
                "Phần I chỉ có ${s.mcCount} câu trắc nghiệm, đáp án có ${singles.size}."
            )
        }
        singles.forEach { (q, a) ->
            val idx = (a as QuestionAnswer.SingleIndex).index
            if (idx >= s.mcOptionCount) {
                out += PhieuMatchIssue(
                    PhieuMatchSeverity.ERROR,
                    "Câu $q: phương án vượt ${s.mcOptionCount} bóng tròn của phần I.",
                    q
                )
            }
        }

        if (tfs.size > s.tfCount) {
            out += PhieuMatchIssue(
                PhieuMatchSeverity.ERROR,
                "Phần II chỉ có ${s.tfCount} câu Đúng/Sai, đáp án có ${tfs.size}."
            )
        }
        tfs.forEach { (q, a) ->
            val n = (a as QuestionAnswer.TrueFalseList).truthValues.size
            if (n > s.tfSubCount) {
                out += PhieuMatchIssue(
                    PhieuMatchSeverity.ERROR,
                    "Câu $q: có $n mệnh đề, phiếu chỉ chứa ${s.tfSubCount} dòng a/b/c/d.",
                    q
                )
            }
        }

        if (nums.size > s.numericCount) {
            out += PhieuMatchIssue(
                PhieuMatchSeverity.ERROR,
                "Phần III chỉ có ${s.numericCount} câu trả lời ngắn, đáp án có ${nums.size}."
            )
        }
        nums.forEach { (q, a) ->
            val v = (a as QuestionAnswer.NumericValue).value
            val len = v.trimStart('-').length
            if (len > s.numericDigitCount) {
                out += PhieuMatchIssue(
                    PhieuMatchSeverity.ERROR,
                    "Câu $q: giá trị '$v' dài $len ký tự, phiếu chỉ có ${s.numericDigitCount} cột.",
                    q
                )
            }
        }

        ans.forEach { (q, a) ->
            when (a) {
                is QuestionAnswer.MultiIndex -> out += PhieuMatchIssue(
                    PhieuMatchSeverity.ERROR,
                    "Câu $q: trắc nghiệm chọn nhiều không có trên phiếu THPT 3 phần.",
                    q
                )
                is QuestionAnswer.AlphaValue -> out += PhieuMatchIssue(
                    PhieuMatchSeverity.ERROR,
                    "Câu $q: trả lời ngắn (chữ) không có trên phiếu THPT 3 phần.",
                    q
                )
                QuestionAnswer.NoAnswer -> out += PhieuMatchIssue(
                    PhieuMatchSeverity.WARNING,
                    "Câu $q: câu tự luận — phiếu THPT 3 phần không có vùng ghi.",
                    q
                )
                is QuestionAnswer.PairsAnswer -> out += PhieuMatchIssue(
                    PhieuMatchSeverity.ERROR,
                    "Câu $q: ghép đôi không có trên phiếu THPT 3 phần — chấm thủ công.",
                    q
                )
                is QuestionAnswer.SequenceAnswer -> out += PhieuMatchIssue(
                    PhieuMatchSeverity.ERROR,
                    "Câu $q: sắp xếp thứ tự không có trên phiếu THPT 3 phần — chấm thủ công.",
                    q
                )
                else -> {}
            }
        }
    }

    private fun checkTrueEssay(
        s: PhieuTemplateStructure.TrueAndEssay,
        ans: Map<Int, QuestionAnswer>,
        out: MutableList<PhieuMatchIssue>
    ) {
        val singles = ans.filter { it.value is QuestionAnswer.SingleIndex }
        val essays = ans.filter { it.value == QuestionAnswer.NoAnswer }
        if (singles.size > s.mcCount) {
            out += PhieuMatchIssue(
                PhieuMatchSeverity.ERROR,
                "Phiếu chỉ có ${s.mcCount} câu trắc nghiệm, đáp án có ${singles.size}."
            )
        }
        if (essays.size > s.essayCount) {
            out += PhieuMatchIssue(
                PhieuMatchSeverity.ERROR,
                "Phiếu chỉ có ${s.essayCount} vùng tự luận, đáp án có ${essays.size}."
            )
        }
        singles.forEach { (q, a) ->
            val idx = (a as QuestionAnswer.SingleIndex).index
            if (idx >= s.mcOptionCount) {
                out += PhieuMatchIssue(
                    PhieuMatchSeverity.ERROR,
                    "Câu $q: phương án vượt ${s.mcOptionCount} bóng tròn của phiếu.",
                    q
                )
            }
        }
        ans.forEach { (q, a) ->
            when (a) {
                is QuestionAnswer.TrueFalseList -> out += PhieuMatchIssue(
                    PhieuMatchSeverity.ERROR,
                    "Câu $q: câu Đúng/Sai không có trên phiếu trắc nghiệm + tự luận.",
                    q
                )
                is QuestionAnswer.NumericValue -> out += PhieuMatchIssue(
                    PhieuMatchSeverity.ERROR,
                    "Câu $q: câu trả lời ngắn (số) không có trên phiếu này.",
                    q
                )
                is QuestionAnswer.AlphaValue -> out += PhieuMatchIssue(
                    PhieuMatchSeverity.ERROR,
                    "Câu $q: câu trả lời ngắn (chữ) không có trên phiếu này.",
                    q
                )
                is QuestionAnswer.MultiIndex -> out += PhieuMatchIssue(
                    PhieuMatchSeverity.ERROR,
                    "Câu $q: chọn nhiều không có trên phiếu trắc nghiệm + tự luận.",
                    q
                )
                is QuestionAnswer.PairsAnswer -> out += PhieuMatchIssue(
                    PhieuMatchSeverity.ERROR,
                    "Câu $q: ghép đôi không có trên phiếu trắc nghiệm + tự luận — chấm thủ công.",
                    q
                )
                is QuestionAnswer.SequenceAnswer -> out += PhieuMatchIssue(
                    PhieuMatchSeverity.ERROR,
                    "Câu $q: sắp xếp thứ tự không có trên phiếu trắc nghiệm + tự luận — chấm thủ công.",
                    q
                )
                else -> {}
            }
        }
    }
}
