package vn.chambai.feature.pdf

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import vn.chambai.feature.pdf.data.QuestionBankRepository
import vn.chambai.feature.pdf.engine.PdfWriter
import vn.chambai.feature.pdf.engine.Shuffler
import vn.chambai.feature.pdf.engine.DocxBuilder
import vn.chambai.feature.pdf.engine.DocxBuilder.ommlFrac
import vn.chambai.feature.pdf.engine.DocxBuilder.ommlSqrt
import vn.chambai.feature.pdf.engine.DocxBuilder.ommlSup
import vn.chambai.feature.pdf.engine.DocxBuilder.para
import vn.chambai.feature.pdf.engine.DocxBuilder.paraWithDrawing
import vn.chambai.feature.pdf.engine.DocxBuilder.paraWithMath
import vn.chambai.feature.pdf.model.Question
import vn.chambai.feature.pdf.model.ShuffleConfig
import java.io.ByteArrayInputStream

/**
 * End-to-end test for the .docx → Question bank → PDF pipeline.
 *
 * Runs on a real Android runtime (emulator or device) so it exercises:
 *   - The real Android XmlPullParser (kxml2)
 *   - The real Room DB on the device
 *   - JLatexMath's font init when PDF is rendered
 *
 * Strategy: build minimal but valid .docx files in memory, push them
 * through [QuestionBankRepository.importFromDocx], and assert on both
 * the resulting QuestionEntity rows and the per-import math statistics
 * shown to the user.
 *
 * Run via:
 *   ./gradlew :feature_pdf_generator:connectedDebugAndroidTest
 */
@RunWith(AndroidJUnit4::class)
class DocxImportE2ETest {

    private lateinit var repo: QuestionBankRepository

    @Before
    fun setUp() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        repo = QuestionBankRepository(ctx)
        runBlocking { repo.clearAll() }
    }

    @After
    fun tearDown() {
        runBlocking { repo.clearAll() }
    }

    @Test
    fun import_omml_superscript_round_trips_to_latex() = runBlocking<Unit> {
        val docx = DocxBuilder.docx(
            paraWithMath(
                before = "Câu 1: Đạo hàm của hàm số y = ",
                omml = ommlSup(base = "x", exponent = "2"),
                after = " tại x = 1 là?"
            ),
            para("A. 2x"),
            para("B. x"),
            para("C. 2"),
            para("D. 1"),
            para("Đáp án: A")
        )

        val result = repo.importFromDocx(ByteArrayInputStream(docx))

        assertEquals("imported count", 1, result.imported)
        assertEquals("skipped count", 0, result.skipped)
        assertEquals("ommlCount", 1, result.mathStats.ommlCount)
        assertEquals("mathTypeCount", 0, result.mathStats.mathTypeCount)
        assertEquals("placeholderCount", 0, result.mathStats.placeholderCount)

        val saved = repo.observeAll().first()
        assertEquals(1, saved.size)
        val content = saved[0].content
        assertTrue(
            "Expected LaTeX math marker in content: $content",
            "\$x^{2}\$" in content
        )
        // Surrounding text preserved on both sides
        assertTrue("Vietnamese before-math preserved: $content", content.contains("Đạo hàm"))
        assertTrue("Vietnamese after-math preserved: $content", content.contains("tại x"))
    }

    @Test
    fun import_omml_fraction_and_sqrt_in_options() = runBlocking<Unit> {
        // Math can appear inside options too. Verify they survive.
        val docx = DocxBuilder.docx(
            para("Câu 1: Tính giá trị biểu thức."),
            paraWithMath("A. ", ommlFrac(num = "1", den = "2")),
            paraWithMath("B. ", ommlSqrt(radicand = "2")),
            para("C. 0.5"),
            para("D. 1"),
            para("Đáp án: A")
        )

        val result = repo.importFromDocx(ByteArrayInputStream(docx))
        assertEquals(1, result.imported)
        assertEquals(2, result.mathStats.ommlCount)

        val q = repo.observeAll().first()[0]
        assertTrue("Option A should contain \\frac: ${q.optionA}", "\\frac{1}{2}" in q.optionA)
        assertTrue("Option B should contain \\sqrt: ${q.optionB}", "\\sqrt{2}" in q.optionB)
    }

    @Test
    fun import_plain_text_only_no_math_stats_clean() = runBlocking<Unit> {
        val docx = DocxBuilder.docx(
            para("Câu 1: Thủ đô của Việt Nam là?"),
            para("A. Hà Nội"),
            para("B. TP.HCM"),
            para("C. Đà Nẵng"),
            para("D. Hải Phòng"),
            para("Đáp án: A")
        )

        val result = repo.importFromDocx(ByteArrayInputStream(docx))
        assertEquals(1, result.imported)
        assertEquals(0, result.mathStats.total)

        val q = repo.observeAll().first()[0]
        assertFalse("Plain-text question should not contain \$: ${q.content}", '$' in q.content)
        assertEquals("Hà Nội", q.optionA)
    }

    @Test
    fun import_drawing_image_emits_placeholder() = runBlocking<Unit> {
        val docx = DocxBuilder.docx(
            paraWithDrawing(
                before = "Câu 1: Tính diện tích hình ",
                after = " sau đây?"
            ),
            para("A. 4"),
            para("B. 8"),
            para("C. 12"),
            para("D. 16"),
            para("Đáp án: A")
        )

        val result = repo.importFromDocx(ByteArrayInputStream(docx))
        assertEquals(1, result.imported)
        assertEquals(0, result.mathStats.ommlCount)
        assertEquals(0, result.mathStats.mathTypeCount)
        assertEquals(1, result.mathStats.placeholderCount)

        val q = repo.observeAll().first()[0]
        assertTrue("Expected image placeholder text: ${q.content}", "[công thức ảnh]" in q.content)
    }

    @Test
    fun import_invalid_bytes_fails_gracefully() = runBlocking<Unit> {
        val notADocx = "this is not a zip at all".toByteArray()
        val result = repo.importFromDocx(ByteArrayInputStream(notADocx))

        assertEquals(0, result.imported)
        assertTrue("Should report at least one error", result.errors.isNotEmpty())
    }

    @Test
    fun imported_questions_generate_a_pdf_with_math() = runBlocking<Unit> {
        // Round-trip: import OMML-math docx, shuffle, render PDF, verify
        // the file exists and has reasonable size.
        val docx = DocxBuilder.docx(
            paraWithMath("Câu 1: Tính ", ommlSup("x", "2"), " khi x = 3"),
            para("A. 9"),
            para("B. 6"),
            para("C. 3"),
            para("D. 1"),
            para("Đáp án: A")
        )

        repo.importFromDocx(ByteArrayInputStream(docx))
        val saved = repo.observeAll().first()
        val questions = listOf(
            Question(
                id = 1,
                content = saved[0].content,
                options = listOf(saved[0].optionA, saved[0].optionB, saved[0].optionC, saved[0].optionD),
                correctIndex = saved[0].correctIndex
            )
        )

        val variants = Shuffler.generate(
            questions = questions,
            config = ShuffleConfig(variantCount = 1, shuffleQuestions = false, shuffleOptions = false)
        )
        assertEquals(1, variants.size)

        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val pdf = PdfWriter(ctx).write(variants[0], questions, title = "E2E test")

        assertTrue("PDF must exist: ${pdf.absolutePath}", pdf.exists())
        assertTrue("PDF should be non-trivially sized (got ${pdf.length()} bytes)", pdf.length() > 1_000)

        // Cleanup
        pdf.delete()
    }
}
