package vn.chambai.feature.pdf.engine

/**
 * Best-effort decoder for MathType "Equation Native" OLE binary streams
 * embedded in legacy .docx files via `<w:object>` → `<o:OLEObject>`.
 *
 * A MathType OLE blob is an OLE Compound File (CFB) container whose
 * `Equation Native` stream holds the MTEF (MathType Equation Format)
 * binary records. Full structural MTEF decoding is genuinely complex
 * (~50 record types, custom font tables, nested templates) and not
 * something we should ship half-finished.
 *
 * V1 contract:
 *  - [looksLikeMathType] returns true if the bytes are a CFB container
 *    that advertises a MathType / Equation ProgID. Used by [DocxParser]
 *    to count MathType formulas separately from generic embedded images.
 *  - [tryDecode] is reserved for future MTEF decoding; currently always
 *    returns "" so the caller falls back to a "needs review" placeholder.
 *    The architecture is here; an implementation can land later without
 *    changing any caller.
 *
 * Returning a placeholder is the honest behaviour: silently producing
 * wrong LaTeX from a half-decoded blob would be worse than telling the
 * teacher "this formula came in as a legacy image — please save the
 * source file in Word with modern equations and re-import".
 */
object MathTypeBinaryParser {

    /** Whether `bytes` is a CFB container with a MathType signature. */
    fun looksLikeMathType(bytes: ByteArray): Boolean {
        if (!isCompoundFileBinary(bytes)) return false
        // ProgID strings ("Equation.3", "Equation.DSMT4", "MathType")
        // live inside the CompObj stream of the CFB. We don't fully parse
        // the CFB here — those bytes are reliably present somewhere in
        // the first few KB so a substring scan suffices.
        val sniff = bytes.copyOfRange(0, bytes.size.coerceAtMost(8192))
            .toString(Charsets.ISO_8859_1)
        return "Equation" in sniff || "MathType" in sniff || "DSMT" in sniff
    }

    /**
     * Decode the bytes to a LaTeX expression. Currently always returns
     * "" — see object KDoc. Reserved for a future MTEF v5 decoder.
     */
    fun tryDecode(@Suppress("UNUSED_PARAMETER") bytes: ByteArray): String = ""

    /** OLE Compound File Binary header magic. */
    private fun isCompoundFileBinary(bytes: ByteArray): Boolean {
        if (bytes.size < 8) return false
        return bytes[0] == 0xD0.toByte() && bytes[1] == 0xCF.toByte() &&
            bytes[2] == 0x11.toByte() && bytes[3] == 0xE0.toByte() &&
            bytes[4] == 0xA1.toByte() && bytes[5] == 0xB1.toByte() &&
            bytes[6] == 0x1A.toByte() && bytes[7] == 0xE1.toByte()
    }
}
