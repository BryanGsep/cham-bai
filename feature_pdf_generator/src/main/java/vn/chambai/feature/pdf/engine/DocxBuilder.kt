package vn.chambai.feature.pdf.engine

import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Programmatic builder for `.docx` files.
 *
 * Word's real exports are bulky but the bits that matter for our parser
 * are tiny: a content-types manifest, a relationship pointing at the
 * body, and the body itself in `word/document.xml`. Each paragraph is
 * either plain text or plain text with an inline `<m:oMath>` zone.
 *
 * Originally lived in `src/androidTest/.../fixture/DocxFixtureBuilder`;
 * promoted to main source so [ImportTemplates] can ship a teacher-facing
 * sample DOCX with real OMML math.
 *
 * The XML is intentionally namespace-loaded with `xmlns:m`, `xmlns:r`,
 * `xmlns:o`, `xmlns:v` declarations on the root so the parser and Word
 * itself accept the output without complaint.
 */
object DocxBuilder {

    /** Builds a complete `.docx` ByteArray from a list of paragraph XML strings. */
    fun docx(vararg paragraphs: String): ByteArray {
        val body = paragraphs.joinToString("\n")
        val documentXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:document
    xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"
    xmlns:m="http://schemas.openxmlformats.org/officeDocument/2006/math"
    xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"
    xmlns:o="urn:schemas-microsoft-com:office:office"
    xmlns:v="urn:schemas-microsoft-com:vml">
  <w:body>
$body
  </w:body>
</w:document>"""

        return ByteArrayOutputStream().use { baos ->
            ZipOutputStream(baos).use { zip ->
                zip.write("[Content_Types].xml", CONTENT_TYPES)
                zip.write("_rels/.rels", PACKAGE_RELS)
                zip.write("word/document.xml", documentXml)
                zip.write("word/_rels/document.xml.rels", DOC_RELS)
            }
            baos.toByteArray()
        }
    }

    /** A plain text paragraph: `<w:p><w:r><w:t>text</w:t></w:r></w:p>`. */
    fun para(text: String): String =
        """<w:p><w:r><w:t xml:space="preserve">${escape(text)}</w:t></w:r></w:p>"""

    /**
     * A paragraph mixing leading text + inline OMML math + trailing text.
     * Useful for round-trip tests and for the downloadable Toán template.
     */
    fun paraWithMath(before: String, omml: String, after: String = ""): String = buildString {
        append("<w:p>")
        if (before.isNotEmpty()) {
            append("""<w:r><w:t xml:space="preserve">${escape(before)}</w:t></w:r>""")
        }
        append(omml)
        if (after.isNotEmpty()) {
            append("""<w:r><w:t xml:space="preserve">${escape(after)}</w:t></w:r>""")
        }
        append("</w:p>")
    }

    /** A paragraph that contains a `<w:drawing>` image stub — generates a placeholder. */
    fun paraWithDrawing(before: String, after: String = ""): String = """
        <w:p>
          <w:r><w:t xml:space="preserve">${escape(before)}</w:t></w:r>
          <w:drawing>
            <wp:inline xmlns:wp="http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing">
              <wp:extent cx="100" cy="100"/>
              <wp:docPr id="1" name="Picture 1"/>
            </wp:inline>
          </w:drawing>
          <w:r><w:t xml:space="preserve">${escape(after)}</w:t></w:r>
        </w:p>
    """.trimIndent()

    // ---- OMML building blocks ----

    /** OMML for `base^exponent` — e.g. `x^2`. */
    fun ommlSup(base: String, exponent: String): String = """
        <m:oMath>
          <m:sSup>
            <m:e><m:r><m:t>$base</m:t></m:r></m:e>
            <m:sup><m:r><m:t>$exponent</m:t></m:r></m:sup>
          </m:sSup>
        </m:oMath>
    """.trimIndent()

    /** OMML for `\frac{num}{den}` — e.g. `dy/dx`. */
    fun ommlFrac(num: String, den: String): String = """
        <m:oMath>
          <m:f>
            <m:num><m:r><m:t>$num</m:t></m:r></m:num>
            <m:den><m:r><m:t>$den</m:t></m:r></m:den>
          </m:f>
        </m:oMath>
    """.trimIndent()

    /** OMML for `\sqrt{x}`. */
    fun ommlSqrt(radicand: String): String = """
        <m:oMath>
          <m:rad>
            <m:radPr><m:degHide m:val="1"/></m:radPr>
            <m:deg/>
            <m:e><m:r><m:t>$radicand</m:t></m:r></m:e>
          </m:rad>
        </m:oMath>
    """.trimIndent()

    // ---- helpers ----

    private fun ZipOutputStream.write(path: String, content: String) {
        putNextEntry(ZipEntry(path))
        write(content.toByteArray(Charsets.UTF_8))
        closeEntry()
    }

    private fun escape(s: String): String = s
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")

    private val CONTENT_TYPES = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/word/document.xml"
            ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
</Types>
"""

    private val PACKAGE_RELS = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1"
                Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument"
                Target="word/document.xml"/>
</Relationships>
"""

    private val DOC_RELS = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
</Relationships>
"""
}
