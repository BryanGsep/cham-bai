package vn.chambai.feature.pdf.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TableSchemaTest {

    @Test fun vn_header_autodetect() {
        val rows = listOf(
            listOf("Câu hỏi", "A", "B", "C", "D", "Đáp án"),
            listOf("Thủ đô VN?", "Hà Nội", "TP HCM", "Đà Nẵng", "Hải Phòng", "A"),
            listOf("Nước là?", "H2O", "CO2", "O2", "N2", "A")
        )
        val r = TableSchema.extract(rows, vn.chambai.feature.pdf.engine.SourceType.Csv)
        assertTrue("Should detect VN header", r.headerDetected)
        assertEquals(2, r.questions.size)
        assertEquals("Hà Nội", r.questions[0].optionA)
    }

    @Test fun en_header_autodetect() {
        val rows = listOf(
            listOf("Question", "Option A", "Option B", "Option C", "Option D", "Answer"),
            listOf("Capital of VN?", "Hanoi", "HCMC", "DN", "HP", "A")
        )
        val r = TableSchema.extract(rows, vn.chambai.feature.pdf.engine.SourceType.Csv)
        assertTrue(r.headerDetected)
        assertEquals(1, r.questions.size)
    }

    @Test fun no_header_falls_back_to_fixed_positions() {
        // No recognizable header — first row is data
        val rows = listOf(
            listOf("Thủ đô VN?", "Hà Nội", "TP HCM", "Đà Nẵng", "Hải Phòng", "A"),
            listOf("Nước là?", "H2O", "CO2", "O2", "N2", "A")
        )
        val r = TableSchema.extract(rows, vn.chambai.feature.pdf.engine.SourceType.Csv)
        assertFalse("Should not detect header", r.headerDetected)
        assertEquals(2, r.questions.size)
        assertEquals("Thủ đô VN?", r.questions[0].content)
    }

    @Test fun header_with_subject_and_tags_extra_columns() {
        val rows = listOf(
            listOf("Câu hỏi", "A", "B", "C", "D", "Đáp án", "Môn", "Tags"),
            listOf("Q1", "a", "b", "c", "d", "A", "Toán", "lop12,daoham"),
            listOf("Q2", "a", "b", "c", "d", "B", "Lý", "")
        )
        val r = TableSchema.extract(rows, vn.chambai.feature.pdf.engine.SourceType.Csv)
        assertTrue(r.headerDetected)
        assertEquals(2, r.questions.size)
        assertEquals("Toán", r.questions[0].subject)
        assertEquals("lop12,daoham", r.questions[0].tags)
        assertEquals("Lý", r.questions[1].subject)
    }

    @Test fun invalid_answer_letter_reported_as_error() {
        val rows = listOf(
            listOf("Câu hỏi", "A", "B", "C", "D", "Đáp án"),
            listOf("Q1", "a", "b", "c", "d", "Z")  // Z is invalid
        )
        val r = TableSchema.extract(rows, vn.chambai.feature.pdf.engine.SourceType.Csv)
        assertEquals(0, r.questions.size)
        assertEquals(1, r.skipped)
        assertTrue("Should mention invalid answer: ${r.errors}",
            r.errors.any { "đáp án" in it.lowercase() })
    }
}
