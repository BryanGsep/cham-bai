package vn.chambai.feature.pdf.engine

import java.io.InputStream

/**
 * Imports questions from a plain `.txt` file. Same line-stream contract
 * as the .docx body but without any OMML / image handling. Useful for
 * exams pasted from web pages or shared via Zalo.
 *
 * Math support: any `$…$` literal in the file is preserved verbatim,
 * matching the convention used by the JSON pack format.
 */
object TxtParser {
    fun parse(stream: InputStream): ParseResult {
        val text = stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        return QuestionExtractor.extract(text.lines())
    }
}
