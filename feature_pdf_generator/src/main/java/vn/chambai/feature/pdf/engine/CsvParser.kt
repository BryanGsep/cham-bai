package vn.chambai.feature.pdf.engine

import java.io.InputStream

/**
 * Parses CSV / TSV question banks. Delegates row → entity mapping to
 * [TableSchema] so XLSX and CSV behave identically downstream.
 *
 * Handles:
 *  - UTF-8 BOM at file start (Excel-on-Windows convention)
 *  - Quoted fields with embedded delimiters (`"a, b"` → `a, b`)
 *  - Escaped double quotes (`""` → `"`)
 *  - Auto-detect delimiter: tab if first non-blank line has more tabs
 *    than commas, otherwise comma. Lock for the rest of the file.
 *
 * Limitation: doesn't support newlines INSIDE quoted fields (rare in
 * teacher-authored exports). If we see one in the wild, switch to a
 * char-by-char state machine over the whole stream.
 */
object CsvParser {
    fun parse(stream: InputStream): ImportPreview {
        val text = stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            .removePrefix("﻿")            // strip UTF-8 BOM
        val lines = text.lines().filter { it.isNotBlank() }
        if (lines.isEmpty()) {
            return ImportPreview(
                questions = emptyList(),
                skipped = 0,
                errors = listOf("File rỗng."),
                source = SourceType.Csv
            )
        }
        val delim = detectDelimiter(lines.first())
        val rows = lines.map { parseLine(it, delim) }
        return TableSchema.extract(rows, SourceType.Csv)
    }

    private fun detectDelimiter(firstLine: String): Char {
        val tabs = firstLine.count { it == '\t' }
        val commas = firstLine.count { it == ',' }
        return if (tabs > commas) '\t' else ','
    }

    private fun parseLine(line: String, delim: Char): List<String> {
        val out = mutableListOf<String>()
        val cur = StringBuilder()
        var inQuote = false
        var i = 0
        while (i < line.length) {
            val c = line[i]
            when {
                inQuote && c == '"' && i + 1 < line.length && line[i + 1] == '"' -> {
                    cur.append('"')
                    i++
                }
                c == '"' -> inQuote = !inQuote
                !inQuote && c == delim -> {
                    out += cur.toString()
                    cur.clear()
                }
                else -> cur.append(c)
            }
            i++
        }
        out += cur.toString()
        return out
    }
}
