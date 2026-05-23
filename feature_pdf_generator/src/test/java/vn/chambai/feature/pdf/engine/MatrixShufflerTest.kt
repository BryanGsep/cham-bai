package vn.chambai.feature.pdf.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.chambai.feature.pdf.model.Question
import vn.chambai.feature.pdf.model.ShuffleConfig

class MatrixShufflerTest {

    private fun bank(perLevel: Map<Int, Int>): List<Question> = buildList {
        var id = 1
        for ((level, count) in perLevel) {
            repeat(count) {
                add(
                    Question(
                        id = id++,
                        content = "Q level $level #$it",
                        options = listOf("a", "b", "c", "d"),
                        correctIndex = it % 4,
                        difficulty = level
                    )
                )
            }
        }
    }

    @Test
    fun `success when bank matches matrix`() {
        val matrix = DifficultyMatrix(mapOf(1 to 2, 3 to 3, 5 to 1))
        val bank = bank(mapOf(1 to 5, 3 to 5, 5 to 5))

        val r = MatrixShuffler.build(
            bank, matrix, ShuffleConfig(variantCount = 3, seed = 42L)
        )
        assertTrue(r is BuildResult.Success)
        val variants = (r as BuildResult.Success).variants
        assertEquals(3, variants.size)
        variants.forEach { v ->
            assertEquals(matrix.totalQuestions, v.questionOrder.size)
        }
    }

    @Test
    fun `insufficient reports missing per level`() {
        val matrix = DifficultyMatrix(mapOf(1 to 5, 5 to 3))
        val bank = bank(mapOf(1 to 2, 5 to 1))  // missing 3 + 2

        val r = MatrixShuffler.build(bank, matrix, ShuffleConfig())
        assertTrue(r is BuildResult.Insufficient)
        val missing = (r as BuildResult.Insufficient).missing
        assertEquals(3, missing[1])
        assertEquals(2, missing[5])
    }

    @Test
    fun `every variant has the requested distribution`() {
        val matrix = DifficultyMatrix(mapOf(1 to 4, 2 to 6, 3 to 5))
        val bank = bank(mapOf(1 to 8, 2 to 8, 3 to 8))
        val r = MatrixShuffler.build(
            bank, matrix, ShuffleConfig(variantCount = 5, seed = 7L)
        ) as BuildResult.Success

        for (v in r.variants) {
            val counts = v.questionOrder.groupingBy { qid ->
                bank.first { it.id == qid }.difficulty
            }.eachCount()
            assertEquals("Variant ${v.code} level 1 count", 4, counts[1])
            assertEquals("Variant ${v.code} level 2 count", 6, counts[2])
            assertEquals("Variant ${v.code} level 3 count", 5, counts[3])
        }
    }

    @Test
    fun `same seed yields identical variants`() {
        val matrix = DifficultyMatrix(mapOf(1 to 3, 3 to 3))
        val bank = bank(mapOf(1 to 5, 3 to 5))
        val cfg = ShuffleConfig(variantCount = 2, seed = 1234L)

        val r1 = MatrixShuffler.build(bank, matrix, cfg) as BuildResult.Success
        val r2 = MatrixShuffler.build(bank, matrix, cfg) as BuildResult.Success
        r1.variants.zip(r2.variants).forEach { (a, b) ->
            assertEquals(a.code, b.code)
            assertEquals(a.questionOrder, b.questionOrder)
        }
    }
}
