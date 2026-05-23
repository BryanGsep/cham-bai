package vn.chambai.feature.pdf.engine

import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.StringReader

/**
 * Converts an Office Math Markup Language (OMML) fragment into a LaTeX
 * expression suitable for rendering with JLatexMath.
 *
 * Covers the constructs Vietnamese teachers usually produce in Word's
 * "Insert → Equation" editor: fractions, sub/superscripts, radicals, n-ary
 * operators (∫ ∑ ∏), delimiters, common functions. Unicode math symbols
 * embedded in `<m:t>` text are mapped to LaTeX commands.
 *
 * Unknown elements are traversed silently — their text content is preserved
 * even when the structural meaning is lost, so a partially-rendered formula
 * beats dropping the whole thing.
 *
 * Returns "" on parse failure so the caller can substitute a placeholder.
 *
 * Implementation note: we track element nesting with a counter rather than
 * relying on `XmlPullParser.depth`. kxml2 (Android's bundled parser)
 * decrements depth *before* reporting END_TAG, which makes naive
 * `depth == captured` checks always false on the closing event.
 */
object OmmlToLatex {

    fun convert(ommlXml: String): String = try {
        val parser = XmlPullParserFactory.newInstance().apply {
            isNamespaceAware = false
        }.newPullParser()
        parser.setInput(StringReader(ommlXml))
        while (parser.eventType != XmlPullParser.START_TAG &&
            parser.eventType != XmlPullParser.END_DOCUMENT
        ) parser.next()
        if (parser.eventType == XmlPullParser.END_DOCUMENT) ""
        else readElement(parser).trim()
    } catch (e: Exception) {
        ""
    }

    /**
     * Convert from a parser already positioned at the START_TAG of an OMML
     * element (typically `m:oMath`). After this call the parser will be
     * positioned at the matching END_TAG.
     */
    fun convertFrom(parser: XmlPullParser): String = try {
        readElement(parser).trim()
    } catch (e: Exception) {
        ""
    }

    /**
     * Reads the element parser is positioned at (START_TAG) and returns
     * its LaTeX. After this call the parser is at the matching END_TAG.
     */
    private fun readElement(parser: XmlPullParser): String = when (parser.name) {
        "m:t"        -> readText(parser)
        "m:f"        -> readFraction(parser)
        "m:sSup"     -> readSubSup(parser, sub = false, sup = true)
        "m:sSub"     -> readSubSup(parser, sub = true,  sup = false)
        "m:sSubSup"  -> readSubSup(parser, sub = true,  sup = true)
        "m:rad"      -> readRadical(parser)
        "m:nary"     -> readNary(parser)
        "m:d"        -> readDelimiter(parser)
        "m:func"     -> readFunc(parser)
        // Wrappers — descend and concatenate children
        "m:oMath", "m:oMathPara", "m:r", "m:e", "m:num", "m:den",
        "m:sub", "m:sup", "m:deg", "m:fName", "m:limLow",
        "m:limUpp", "m:box", "m:groupChr" -> readChildren(parser)
        // Anything else (property containers, unknown ops): skip silently
        else -> { skip(parser); "" }
    }

    // ---- Element readers ----

    /** m:t is a leaf: TEXT content only, no element children. */
    private fun readText(parser: XmlPullParser): String {
        val sb = StringBuilder()
        while (true) {
            val event = parser.next()
            if (event == XmlPullParser.END_DOCUMENT) break
            if (event == XmlPullParser.END_TAG) break
            if (event == XmlPullParser.TEXT) sb.append(unicodeToLatex(parser.text))
        }
        return sb.toString()
    }

    /**
     * Loop over the children of the current element. Each START_TAG of a
     * child is handled via recursive [readElement] (which advances the
     * parser through that child's END_TAG). The first END_TAG we then see
     * is our own.
     */
    private fun readChildren(parser: XmlPullParser): String {
        val sb = StringBuilder()
        while (true) {
            val event = parser.next()
            if (event == XmlPullParser.END_DOCUMENT) break
            if (event == XmlPullParser.END_TAG) break
            if (event == XmlPullParser.START_TAG) sb.append(readElement(parser))
        }
        return sb.toString()
    }

    private fun readFraction(parser: XmlPullParser): String {
        val parts = readNamedChildren(parser).named
        val num = parts["m:num"].orEmpty()
        val den = parts["m:den"].orEmpty()
        return "\\frac{$num}{$den}"
    }

    private fun readSubSup(parser: XmlPullParser, sub: Boolean, sup: Boolean): String {
        val parts = readNamedChildren(parser).named
        val base = parts["m:e"].orEmpty()
        return buildString {
            append(if (base.length > 1) "{$base}" else base)
            if (sub) parts["m:sub"]?.let { append("_{").append(it).append("}") }
            if (sup) parts["m:sup"]?.let { append("^{").append(it).append("}") }
        }
    }

    private fun readRadical(parser: XmlPullParser): String {
        val parts = readNamedChildren(parser).named
        val radicand = parts["m:e"].orEmpty()
        val degree = parts["m:deg"]
        return if (degree.isNullOrBlank()) "\\sqrt{$radicand}"
        else "\\sqrt[$degree]{$radicand}"
    }

    private fun readNary(parser: XmlPullParser): String {
        val r = readNamedChildren(parser)
        val chrUnicode = r.props["m:chr"] ?: "∫"
        val cmd = naryCommand(chrUnicode)
        val base = r.named["m:e"].orEmpty()
        val sub = r.named["m:sub"]
        val sup = r.named["m:sup"]
        return buildString {
            append(cmd)
            sub?.let { append("_{").append(it).append("}") }
            sup?.let { append("^{").append(it).append("}") }
            if (base.isNotBlank()) append(' ').append(base)
        }
    }

    private fun readDelimiter(parser: XmlPullParser): String {
        val r = readNamedChildren(parser)
        val left = r.props["m:begChr"] ?: "("
        val right = r.props["m:endChr"] ?: ")"
        val body = r.named["m:e"].orEmpty()
        return "\\left${escapeDelim(left)}$body\\right${escapeDelim(right)}"
    }

    private fun readFunc(parser: XmlPullParser): String {
        val parts = readNamedChildren(parser).named
        val name = parts["m:fName"].orEmpty()
        val arg = parts["m:e"].orEmpty()
        return "$name $arg"
    }

    // ---- Helpers ----

    private data class NamedAndProps(
        val named: Map<String, String>,
        val props: Map<String, String>
    )

    /**
     * Read children of the current element into:
     *   - `named` — element-name → its LaTeX (for m:num, m:e, m:sub, …)
     *   - `props` — for property containers (m:fPr, m:naryPr, m:dPr…),
     *               extract `m:chr / m:begChr / m:endChr` @m:val attributes
     */
    private fun readNamedChildren(parser: XmlPullParser): NamedAndProps {
        val named = mutableMapOf<String, String>()
        val props = mutableMapOf<String, String>()
        while (true) {
            val event = parser.next()
            if (event == XmlPullParser.END_DOCUMENT) break
            if (event == XmlPullParser.END_TAG) break
            if (event == XmlPullParser.START_TAG) {
                val name = parser.name
                if (name.endsWith("Pr")) {
                    readPropContainer(parser, props)
                } else {
                    val rendered = readElement(parser)
                    if (rendered.isNotEmpty()) named[name] = rendered
                }
            }
        }
        return NamedAndProps(named, props)
    }

    private fun readPropContainer(parser: XmlPullParser, props: MutableMap<String, String>) {
        while (true) {
            val event = parser.next()
            if (event == XmlPullParser.END_DOCUMENT) break
            if (event == XmlPullParser.END_TAG) break
            if (event == XmlPullParser.START_TAG) {
                val v = parser.getAttributeValue(null, "m:val")
                    ?: parser.getAttributeValue(null, "val")
                if (v != null) props[parser.name] = v
                skip(parser)
            }
        }
    }

    /** Advances past the current element's contents to its matching END_TAG. */
    private fun skip(parser: XmlPullParser) {
        var nesting = 1
        while (nesting > 0) {
            val event = parser.next()
            when (event) {
                XmlPullParser.END_DOCUMENT -> return
                XmlPullParser.START_TAG -> nesting++
                XmlPullParser.END_TAG -> nesting--
            }
        }
    }

    private fun naryCommand(chr: String): String = when (chr.firstOrNull()) {
        '∫' -> "\\int"
        '∬' -> "\\iint"
        '∭' -> "\\iiint"
        '∑' -> "\\sum"
        '∏' -> "\\prod"
        '∐' -> "\\coprod"
        '⋂' -> "\\bigcap"
        '⋃' -> "\\bigcup"
        else -> "\\int"
    }

    private fun escapeDelim(d: String): String = when (d) {
        "{", "}" -> "\\$d"
        ""       -> "."
        else     -> d
    }

    // ---- Unicode → LaTeX symbol map ----

    private fun unicodeToLatex(s: String): String {
        val out = StringBuilder()
        for (c in s) {
            val tex = SYMBOLS[c]
            if (tex != null) out.append(tex) else out.append(c)
        }
        return out.toString()
    }

    private val SYMBOLS: Map<Char, String> = buildMap {
        // Lowercase Greek
        put('α', "\\alpha "); put('β', "\\beta "); put('γ', "\\gamma ")
        put('δ', "\\delta "); put('ε', "\\varepsilon "); put('ζ', "\\zeta ")
        put('η', "\\eta "); put('θ', "\\theta "); put('ι', "\\iota ")
        put('κ', "\\kappa "); put('λ', "\\lambda "); put('μ', "\\mu ")
        put('ν', "\\nu "); put('ξ', "\\xi "); put('π', "\\pi ")
        put('ρ', "\\rho "); put('σ', "\\sigma "); put('τ', "\\tau ")
        put('υ', "\\upsilon "); put('φ', "\\varphi "); put('χ', "\\chi ")
        put('ψ', "\\psi "); put('ω', "\\omega ")
        // Uppercase Greek
        put('Γ', "\\Gamma "); put('Δ', "\\Delta "); put('Θ', "\\Theta ")
        put('Λ', "\\Lambda "); put('Ξ', "\\Xi "); put('Π', "\\Pi ")
        put('Σ', "\\Sigma "); put('Φ', "\\Phi "); put('Ψ', "\\Psi ")
        put('Ω', "\\Omega ")
        // Comparison / arithmetic
        put('∞', "\\infty "); put('≤', "\\le "); put('≥', "\\ge ")
        put('≠', "\\neq "); put('≈', "\\approx "); put('±', "\\pm ")
        put('∓', "\\mp "); put('×', "\\times "); put('÷', "\\div ")
        put('·', "\\cdot "); put('∂', "\\partial "); put('∇', "\\nabla ")
        // Sets
        put('∈', "\\in "); put('∉', "\\notin "); put('⊂', "\\subset ")
        put('⊃', "\\supset "); put('∪', "\\cup "); put('∩', "\\cap ")
        put('∅', "\\emptyset "); put('∀', "\\forall "); put('∃', "\\exists ")
        // Arrows
        put('→', "\\to "); put('←', "\\leftarrow "); put('↔', "\\leftrightarrow ")
        put('⇒', "\\Rightarrow "); put('⇔', "\\Leftrightarrow ")
        // Big operators (when typed directly in text rather than via m:nary)
        put('√', "\\sqrt "); put('∫', "\\int "); put('∑', "\\sum ")
        put('∏', "\\prod ")
        // Common pasted superscripts
        put('²', "^2"); put('³', "^3"); put('⁰', "^0"); put('¹', "^1")
        put('⁴', "^4"); put('⁵', "^5"); put('⁶', "^6"); put('⁷', "^7")
        put('⁸', "^8"); put('⁹', "^9")
    }
}
