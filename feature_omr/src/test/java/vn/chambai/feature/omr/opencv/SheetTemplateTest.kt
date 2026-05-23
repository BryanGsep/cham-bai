package vn.chambai.feature.omr.opencv

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The bubble grid coordinates are the contract between the printed sheet
 * and the vision pipeline. If they drift, every scan grades wrong.
 *
 * These tests don't open OpenCV — they just lock the geometry numbers.
 * Update them deliberately if you re-tune the layout against a new printer.
 */
class SheetTemplateTest {

    private val template = SheetTemplate.BgdA4_50

    @Test
    fun `template covers all 50 questions in two columns`() {
        // Q25 is the last question of column 1
        val (x25, _) = template.bubbleCenter(25, 'A')
        // Q26 is the first of column 2
        val (x26, _) = template.bubbleCenter(26, 'A')
        assertTrue("Column 2 must start to the right of column 1", x26 > x25)
    }

    @Test
    fun `column 1 questions share the same x for option A`() {
        val xs = (1..25).map { template.bubbleCenter(it, 'A').first }.toSet()
        assertEquals("Column 1 must be vertically aligned", 1, xs.size)
    }

    @Test
    fun `option spacing is consistent within a row`() {
        val (xA, _) = template.bubbleCenter(1, 'A')
        val (xB, _) = template.bubbleCenter(1, 'B')
        val (xC, _) = template.bubbleCenter(1, 'C')
        val (xD, _) = template.bubbleCenter(1, 'D')

        val gap1 = xB - xA
        val gap2 = xC - xB
        val gap3 = xD - xC

        assertEquals("A→B gap mismatch", gap1, gap2)
        assertEquals("B→C gap mismatch", gap2, gap3)
    }

    @Test
    fun `row spacing is consistent within a column`() {
        val (_, y1) = template.bubbleCenter(1, 'A')
        val (_, y2) = template.bubbleCenter(2, 'A')
        val (_, y3) = template.bubbleCenter(3, 'A')

        assertEquals("Row 1→2 gap differs from 2→3", y2 - y1, y3 - y2)
    }

    @Test
    fun `bubble centres stay inside canonical canvas`() {
        for (q in 1..template.questionCount) {
            for (opt in template.options) {
                val (x, y) = template.bubbleCenter(q, opt)
                val r = template.bubbleRadius
                assertTrue("Bubble Q$q/$opt extends past left edge",
                    x - r >= 0)
                assertTrue("Bubble Q$q/$opt extends past right edge ($x + $r vs ${template.canonicalWidth})",
                    x + r <= template.canonicalWidth)
                assertTrue("Bubble Q$q/$opt extends past top edge",
                    y - r >= 0)
                assertTrue("Bubble Q$q/$opt extends past bottom edge ($y + $r vs ${template.canonicalHeight})",
                    y + r <= template.canonicalHeight)
            }
        }
    }
}
