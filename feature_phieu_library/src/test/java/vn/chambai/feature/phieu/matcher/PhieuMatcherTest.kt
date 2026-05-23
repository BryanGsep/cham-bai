package vn.chambai.feature.phieu.matcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.chambai.core.data.QuestionAnswer
import vn.chambai.feature.phieu.model.PhieuTemplate
import vn.chambai.feature.phieu.model.PhieuTemplateStructure

class PhieuMatcherTest {

    private fun simpleTpl(count: Int = 50, options: Int = 4) = PhieuTemplate(
        id = "simple-test",
        title = "Test Simple",
        description = "",
        year = 2026,
        format = "A4",
        questionCount = count,
        assetPath = "",
        sourceCircular = "",
        structure = PhieuTemplateStructure.SimpleChoice(count, options)
    )

    private fun thpTpl() = PhieuTemplate(
        id = "thp-test",
        title = "Test THP",
        description = "",
        year = 2026,
        format = "A4",
        questionCount = 22,
        assetPath = "",
        sourceCircular = "",
        structure = PhieuTemplateStructure.ThpThreeSection(
            mcCount = 12, mcOptionCount = 4,
            tfCount = 4, tfSubCount = 4,
            numericCount = 6, numericDigitCount = 4
        )
    )

    private fun tnclTpl() = PhieuTemplate(
        id = "tncl-test",
        title = "Test TNCL",
        description = "",
        year = 2025,
        format = "A4",
        questionCount = 30,
        assetPath = "",
        sourceCircular = "",
        structure = PhieuTemplateStructure.TrueAndEssay(mcCount = 30, essayCount = 3)
    )

    @Test
    fun simpleChoice_happyPath() {
        val ans = (1..50).associateWith { QuestionAnswer.SingleIndex(it % 4) }
        val r = PhieuMatcher.check(simpleTpl(), 50, ans)
        assertTrue(r.issues.toString(), r.isClean)
    }

    @Test
    fun simpleChoice_withTfAnswer_isError() {
        val ans = mapOf<Int, QuestionAnswer>(
            1 to QuestionAnswer.SingleIndex(0),
            2 to QuestionAnswer.TrueFalseList(listOf(true, false, true, false))
        )
        val r = PhieuMatcher.check(simpleTpl(), 2, ans)
        assertTrue(r.hasError)
        assertTrue(r.issues.any { it.message.contains("Đúng/Sai") })
    }

    @Test
    fun simpleChoice_indexOverOptionCount_isError() {
        val ans = mapOf<Int, QuestionAnswer>(
            1 to QuestionAnswer.SingleIndex(4) // E on a 4-option sheet
        )
        val r = PhieuMatcher.check(simpleTpl(options = 4), 1, ans)
        assertTrue(r.hasError)
    }

    @Test
    fun simpleChoice_multiSelect_isWarningNotError() {
        val ans = mapOf<Int, QuestionAnswer>(
            1 to QuestionAnswer.MultiIndex(setOf(0, 1))
        )
        val r = PhieuMatcher.check(simpleTpl(), 1, ans)
        assertTrue(r.hasWarning)
        assertFalse(r.hasError)
    }

    @Test
    fun thp_happy_12mc_4tf_6num() {
        val ans = mutableMapOf<Int, QuestionAnswer>()
        for (i in 1..12) ans[i] = QuestionAnswer.SingleIndex(i % 4)
        for (i in 13..16) ans[i] = QuestionAnswer.TrueFalseList(listOf(true, false, true, false))
        for (i in 17..22) ans[i] = QuestionAnswer.NumericValue("12")
        val r = PhieuMatcher.check(thpTpl(), 22, ans)
        assertTrue(r.issues.toString(), r.isClean)
    }

    @Test
    fun thp_tooManyTf_isError() {
        val ans = mutableMapOf<Int, QuestionAnswer>()
        for (i in 1..5) ans[i] = QuestionAnswer.TrueFalseList(listOf(true, false, true, false))
        val r = PhieuMatcher.check(thpTpl(), 5, ans)
        assertTrue(r.hasError)
        assertTrue(r.issues.any { it.message.contains("Phần II") })
    }

    @Test
    fun thp_tfSubOverflow_isError() {
        val ans = mapOf<Int, QuestionAnswer>(
            1 to QuestionAnswer.TrueFalseList(listOf(true, false, true, false, true))
        )
        val r = PhieuMatcher.check(thpTpl(), 1, ans)
        assertTrue(r.hasError)
        assertTrue(r.issues.any { it.message.contains("mệnh đề") })
    }

    @Test
    fun thp_numericTooLong_isError() {
        val ans = mapOf<Int, QuestionAnswer>(
            1 to QuestionAnswer.NumericValue("12345")
        )
        val r = PhieuMatcher.check(thpTpl(), 1, ans)
        assertTrue(r.hasError)
    }

    @Test
    fun thp_negativeNumericAllowed() {
        val ans = mapOf<Int, QuestionAnswer>(
            1 to QuestionAnswer.NumericValue("-1234")
        )
        val r = PhieuMatcher.check(thpTpl(), 1, ans)
        // length after trimStart('-') == 4 == digitCap → OK
        assertFalse(r.issues.toString(), r.hasError)
    }

    @Test
    fun trueAndEssay_withNumeric_isError() {
        val ans = mapOf<Int, QuestionAnswer>(
            1 to QuestionAnswer.SingleIndex(0),
            2 to QuestionAnswer.NumericValue("5")
        )
        val r = PhieuMatcher.check(tnclTpl(), 2, ans)
        assertTrue(r.hasError)
    }

    @Test
    fun totalCount_overflow_isError() {
        val ans = (1..50).associateWith<Int, QuestionAnswer> { QuestionAnswer.SingleIndex(0) }
        val r = PhieuMatcher.check(thpTpl(), 50, ans)
        assertTrue(r.hasError)
        assertTrue(r.issues.any { it.message.contains("22 câu") })
    }

    @Test
    fun checkChars_delegatesCorrectly() {
        val r = PhieuMatcher.checkChars(simpleTpl(), 1, mapOf(1 to 'C'))
        assertTrue(r.isClean)
        // 'E' (index 4) on a 4-option sheet should error
        val rBad = PhieuMatcher.checkChars(simpleTpl(options = 4), 1, mapOf(1 to 'E'))
        assertTrue(rBad.hasError)
    }
}
