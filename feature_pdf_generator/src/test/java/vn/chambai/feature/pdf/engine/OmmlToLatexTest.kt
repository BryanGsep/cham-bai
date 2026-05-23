package vn.chambai.feature.pdf.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Locks down OMML→LaTeX conversion against the structures Word emits for
 * the formulas Vietnamese teachers most often write. If a real-world
 * `.docx` someday produces gibberish, the failing test belongs here first.
 *
 * Each fixture is a trimmed `<m:oMath>` element copied from an actual
 * Word file. Whitespace inside Word's OMML output is irrelevant.
 */
@RunWith(RobolectricTestRunner::class)
class OmmlToLatexTest {

    /** "dy/dx" — most common fraction in Toán exam questions. */
    @Test fun fraction_simple() {
        val omml = """
            <m:oMath>
              <m:f>
                <m:num><m:r><m:t>dy</m:t></m:r></m:num>
                <m:den><m:r><m:t>dx</m:t></m:r></m:den>
              </m:f>
            </m:oMath>
        """.trimIndent()
        assertEquals("\\frac{dy}{dx}", OmmlToLatex.convert(omml))
    }

    /** "x²" — superscript. */
    @Test fun superscript() {
        val omml = """
            <m:oMath>
              <m:sSup>
                <m:e><m:r><m:t>x</m:t></m:r></m:e>
                <m:sup><m:r><m:t>2</m:t></m:r></m:sup>
              </m:sSup>
            </m:oMath>
        """.trimIndent()
        assertEquals("x^{2}", OmmlToLatex.convert(omml))
    }

    /** "a_n" — subscript. */
    @Test fun subscript() {
        val omml = """
            <m:oMath>
              <m:sSub>
                <m:e><m:r><m:t>a</m:t></m:r></m:e>
                <m:sub><m:r><m:t>n</m:t></m:r></m:sub>
              </m:sSub>
            </m:oMath>
        """.trimIndent()
        assertEquals("a_{n}", OmmlToLatex.convert(omml))
    }

    /** "√x" — square root. */
    @Test fun sqrt() {
        val omml = """
            <m:oMath>
              <m:rad>
                <m:radPr><m:degHide m:val="1"/></m:radPr>
                <m:deg/>
                <m:e><m:r><m:t>x</m:t></m:r></m:e>
              </m:rad>
            </m:oMath>
        """.trimIndent()
        assertEquals("\\sqrt{x}", OmmlToLatex.convert(omml))
    }

    /** "∫_0^1 x dx" — definite integral with limits. */
    @Test fun integral_with_limits() {
        val omml = """
            <m:oMath>
              <m:nary>
                <m:naryPr><m:chr m:val="∫"/></m:naryPr>
                <m:sub><m:r><m:t>0</m:t></m:r></m:sub>
                <m:sup><m:r><m:t>1</m:t></m:r></m:sup>
                <m:e><m:r><m:t>x dx</m:t></m:r></m:e>
              </m:nary>
            </m:oMath>
        """.trimIndent()
        val result = OmmlToLatex.convert(omml)
        assertTrue(
            "Expected integral with sub/sup, got: $result",
            result.startsWith("\\int") &&
                result.contains("_{0}") &&
                result.contains("^{1}") &&
                result.endsWith("x dx")
        )
    }

    /** "α + β" — Greek letters from Unicode. */
    @Test fun greek_unicode_mapped() {
        val omml = """
            <m:oMath>
              <m:r><m:t>α + β</m:t></m:r>
            </m:oMath>
        """.trimIndent()
        val result = OmmlToLatex.convert(omml)
        assertTrue(
            "Expected Greek mapped to LaTeX, got: $result",
            result.contains("\\alpha") && result.contains("\\beta")
        )
    }

    /** Mixed text + sub + superscript: "x²₁". */
    @Test fun subSup() {
        val omml = """
            <m:oMath>
              <m:sSubSup>
                <m:e><m:r><m:t>x</m:t></m:r></m:e>
                <m:sub><m:r><m:t>1</m:t></m:r></m:sub>
                <m:sup><m:r><m:t>2</m:t></m:r></m:sup>
              </m:sSubSup>
            </m:oMath>
        """.trimIndent()
        val result = OmmlToLatex.convert(omml)
        assertTrue(
            "Expected x with both sub and sup, got: $result",
            result.contains("_{1}") && result.contains("^{2}") && result.startsWith("x")
        )
    }

    /** Malformed input should not throw — return empty so caller falls back. */
    @Test fun malformed_returns_empty() {
        assertEquals("", OmmlToLatex.convert("<m:oMath><not closed"))
        assertEquals("", OmmlToLatex.convert(""))
    }
}
