package vn.chambai.feature.pdf.engine

import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/**
 * Diagnostic-only test: reads a specific user-provided PDF from
 * `~/Downloads` and prints what iText extracts. Skipped if the file
 * isn't present. Keep it in the suite while debugging real-world files.
 */
class PdfFixtureSanityTest {

    private val path = "/Users/dungbeoooiuuuthocuteephomaique/Downloads/" +
        "de-khao-sat-tot-nghiep-thpt-2026-mon-toan-lan-2-so-gddt-hai-phong.pdf"

    @Test fun extract_real_pdf() {
        val f = File(path)
        assumeTrue("Fixture not present, skipping", f.exists())

        println("Size: ${f.length()} bytes")
        val result = PdfTextLayerExtractor.extract(f.inputStream())
        println("Result type: ${result.javaClass.simpleName}")
        when (result) {
            is PdfTextLayerExtractor.Result.Success -> {
                println("Pages: ${result.pageCount}")
                println("Char count: ${result.text.length}")
                println("--- First 800 chars ---")
                println(result.text.take(800))
                println("--- Last 400 chars ---")
                println(result.text.takeLast(400))

                // Now run through QuestionExtractor
                val parsed = QuestionExtractor.extract(result.text.lines())
                val needsReview = parsed.imported.count { QuestionExtractor.NEEDS_REVIEW_TAG in it.tags }
                println("Imported questions: ${parsed.imported.size}")
                println("Needs review (no answer found): $needsReview")
                println("Skipped: ${parsed.skipped}")
                println("Errors (first 5):")
                parsed.errors.take(5).forEach { println("  $it") }
                parsed.imported.take(3).forEachIndexed { i, q ->
                    println("[$i] ${q.content.take(120)}")
                    println("    A. ${q.optionA.take(60)}")
                    println("    B. ${q.optionB.take(60)}")
                    println("    C. ${q.optionC.take(60)}")
                    println("    D. ${q.optionD.take(60)}")
                    println("    Đáp án: ${"ABCD"[q.correctIndex]}")
                }
            }
            is PdfTextLayerExtractor.Result.Empty -> {
                println("Pages: ${result.pageCount} but text < threshold — would fall to OCR")
            }
            is PdfTextLayerExtractor.Result.Failure -> {
                println("Failed: ${result.message}")
            }
        }
    }
}
