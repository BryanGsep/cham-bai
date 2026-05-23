package vn.chambai.feature.pdf.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Locks down the permissive ("lỏng") line-pattern recognition for VN
 * exam documents. If a real `.docx` ever comes back with zero
 * questions extracted, the failing fixture goes here first.
 */
class QuestionExtractorTest {

    @Test fun standard_pattern() {
        val r = QuestionExtractor.extract(listOf(
            "Câu 1: Thủ đô của Việt Nam là?",
            "A. Hà Nội",
            "B. TP.HCM",
            "C. Đà Nẵng",
            "D. Hải Phòng",
            "Đáp án: A"
        ))
        assertEquals(1, r.imported.size)
        assertEquals("Hà Nội", r.imported[0].optionA)
        assertEquals(0, r.imported[0].correctIndex)
    }

    @Test fun loose_question_marker_without_cau_prefix() {
        // "1." with no "Câu" prefix — should still match
        val r = QuestionExtractor.extract(listOf(
            "1. Thủ đô của Việt Nam là?",
            "A. Hà Nội",
            "B. TP.HCM",
            "C. Đà Nẵng",
            "D. Hải Phòng",
            "Đáp án: A"
        ))
        assertEquals(1, r.imported.size)
    }

    @Test fun option_paren_form() {
        val r = QuestionExtractor.extract(listOf(
            "Câu 1: Test",
            "(A) one",
            "(B) two",
            "(C) three",
            "(D) four",
            "Đáp án: B"
        ))
        assertEquals(1, r.imported.size)
        assertEquals("one", r.imported[0].optionA)
        assertEquals("two", r.imported[0].optionB)
        assertEquals(1, r.imported[0].correctIndex)
    }

    @Test fun multi_option_per_line() {
        val r = QuestionExtractor.extract(listOf(
            "Câu 1: Test",
            "A. Hà Nội   B. TP.HCM   C. Đà Nẵng   D. Hải Phòng",
            "Đáp án: C"
        ))
        assertEquals(1, r.imported.size)
        assertEquals("Hà Nội", r.imported[0].optionA)
        assertEquals("TP.HCM", r.imported[0].optionB)
        assertEquals("Đà Nẵng", r.imported[0].optionC)
        assertEquals("Hải Phòng", r.imported[0].optionD)
        assertEquals(2, r.imported[0].correctIndex)
    }

    @Test fun trailing_answer_key_block_numbered() {
        // Questions don't have per-question Đáp án — instead a block at end.
        val r = QuestionExtractor.extract(listOf(
            "Câu 1: Question one",
            "A. one", "B. two", "C. three", "D. four",
            "Câu 2: Question two",
            "A. one", "B. two", "C. three", "D. four",
            "",
            "ĐÁP ÁN",
            "Câu 1: A   Câu 2: D"
        ))
        assertEquals(2, r.imported.size)
        assertEquals(0, r.imported[0].correctIndex)
        assertEquals(3, r.imported[1].correctIndex)
    }

    @Test fun trailing_answer_key_compact_string() {
        // Block at end is just "ABC" — must be anchored by "ĐÁP ÁN" header
        // otherwise we'd silently fabricate answers from incidental math.
        val r = QuestionExtractor.extract(listOf(
            "Câu 1: Q1", "A. a", "B. b", "C. c", "D. d",
            "Câu 2: Q2", "A. a", "B. b", "C. c", "D. d",
            "Câu 3: Q3", "A. a", "B. b", "C. c", "D. d",
            "",
            "ĐÁP ÁN",
            "ABC"
        ))
        assertEquals(3, r.imported.size)
        assertEquals(0, r.imported[0].correctIndex)
        assertEquals(1, r.imported[1].correctIndex)
        assertEquals(2, r.imported[2].correctIndex)
    }

    @Test fun no_answer_key_header_means_question_imported_as_needs_review() {
        // Real PDFs often contain "Câu 5. ... 1. A" inside math expressions.
        // Without an explicit ĐÁP ÁN header, we must NOT mistake those for
        // answer keys — but we still want to import the question so the
        // teacher can pick an answer in the preview dialog or bank list.
        val r = QuestionExtractor.extract(listOf(
            "Câu 1: x bằng?", "A. y = 2x + 1.", "B. y = x + 1.", "C. y = 3x.", "D. y = 5x."
            // No "Đáp án:" line, no "ĐÁP ÁN" block
        ))
        assertEquals(1, r.imported.size)
        val q = r.imported[0]
        assertEquals("default placeholder answer", 0, q.correctIndex)
        assertTrue(
            "Must be tagged needs-review so the UI shows a warning: ${q.tags}",
            QuestionExtractor.NEEDS_REVIEW_TAG in q.tags
        )
    }

    @Test fun header_footer_lines_rejected() {
        // Cover-page lines must not be parsed as content/questions
        val r = QuestionExtractor.extract(listOf(
            "ĐỀ THI HỌC KỲ I",
            "Mã đề: 123",
            "Họ tên: Nguyễn Văn A",
            "SBD: 12345",
            "Trang 1",
            "Câu 1: Real question",
            "A. one", "B. two", "C. three", "D. four",
            "Đáp án: A"
        ))
        assertEquals("Cover-page noise should not produce extra questions",
            1, r.imported.size)
        assertTrue("Content should be the real question, not the header",
            "Real question" in r.imported[0].content)
    }

    @Test fun multi_line_content_continuation() {
        val r = QuestionExtractor.extract(listOf(
            "Câu 1: Đây là câu hỏi rất dài",
            "tiếp tục trên dòng thứ hai",
            "và dòng thứ ba.",
            "A. one", "B. two", "C. three", "D. four",
            "Đáp án: B"
        ))
        assertEquals(1, r.imported.size)
        assertTrue("Continuation lines should be joined: ${r.imported[0].content}",
            r.imported[0].content.contains("tiếp tục") &&
                r.imported[0].content.contains("dòng thứ ba"))
    }
}
