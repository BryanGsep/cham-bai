package vn.chambai.feature.pdf.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream

class CsvParserTest {

    private fun csv(content: String) =
        CsvParser.parse(ByteArrayInputStream(content.toByteArray(Charsets.UTF_8)))

    @Test fun basic_comma_csv_with_header() {
        val r = csv(
            "Câu hỏi,A,B,C,D,Đáp án\n" +
            "Thủ đô VN?,Hà Nội,TP HCM,Đà Nẵng,Hải Phòng,A\n" +
            "Nước?,H2O,CO2,O2,N2,A\n"
        )
        assertEquals(2, r.questions.size)
        assertTrue(r.headerDetected)
    }

    @Test fun tab_delimited_autodetect() {
        val r = csv("Câu hỏi\tA\tB\tC\tD\tĐáp án\nQ1\ta\tb\tc\td\tA\n")
        assertEquals(1, r.questions.size)
        assertEquals("a", r.questions[0].optionA)
    }

    @Test fun quoted_field_with_comma_inside() {
        val r = csv(
            "Câu hỏi,A,B,C,D,Đáp án\n" +
            "\"Câu hỏi có, dấu phẩy\",one,two,three,four,A\n"
        )
        assertEquals(1, r.questions.size)
        assertEquals("Câu hỏi có, dấu phẩy", r.questions[0].content)
    }

    @Test fun escaped_double_quotes() {
        val r = csv(
            "Câu hỏi,A,B,C,D,Đáp án\n" +
            "\"Câu hỏi \"\"trong\"\" ngoặc\",a,b,c,d,A\n"
        )
        assertEquals(1, r.questions.size)
        assertEquals("Câu hỏi \"trong\" ngoặc", r.questions[0].content)
    }

    @Test fun utf8_bom_stripped() {
        // ﻿ is the BOM character (Excel-on-Windows adds this)
        val r = csv(
            "﻿Câu hỏi,A,B,C,D,Đáp án\n" +
            "Q1,a,b,c,d,A\n"
        )
        assertTrue("Should detect header despite BOM", r.headerDetected)
        assertEquals(1, r.questions.size)
    }
}
