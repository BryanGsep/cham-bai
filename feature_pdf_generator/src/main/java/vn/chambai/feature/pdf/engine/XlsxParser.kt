package vn.chambai.feature.pdf.engine

import org.dhatim.fastexcel.reader.ReadableWorkbook
import java.io.InputStream

/**
 * Parses `.xlsx` question banks via [fastexcel-reader] (~250 KB,
 * streaming SAX, no Apache POI).
 *
 * Reads only the first sheet — teachers rarely split a single exam
 * across multiple sheets, and the first-sheet convention matches what
 * other VN exam tools (Azota, TestCenter) do.
 *
 * Cell values are converted to text via [org.dhatim.fastexcel.reader.Cell.getText],
 * which preserves whatever the user typed (numbers as "1", "1.5", text
 * as-is). Empty cells become empty strings rather than nulls so the
 * downstream schema doesn't have to special-case nullability.
 */
object XlsxParser {
    fun parse(stream: InputStream): ImportPreview {
        return ReadableWorkbook(stream).use { wb ->
            val sheet = wb.firstSheet
            val rows = mutableListOf<List<String>>()
            sheet.openStream().use { rowStream ->
                rowStream.forEach { row ->
                    val cells = (0 until row.cellCount).map { idx ->
                        val cell = row.getCell(idx)
                        cell?.text?.trim() ?: ""
                    }
                    // Drop fully-empty rows (sparse Excel sheets are common)
                    if (cells.any { it.isNotEmpty() }) {
                        rows += cells
                    }
                }
            }
            TableSchema.extract(rows, SourceType.Xlsx)
        }
    }
}
