package vn.chambai.feature.pdf.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.chambai.feature.pdf.model.Question
import vn.chambai.feature.pdf.model.ShuffleConfig

/**
 * The shuffler is the bedrock of the PDF feature: every variant must be
 * (a) deterministic from its seed and (b) carry an answer key that still
 * points at the originally-correct option after the shuffle.
 *
 * If either property breaks, teachers see wrong scores. So we lock both
 * down here.
 */
class ShufflerTest {

    private fun bank(size: Int = 10): List<Question> = (1..size).map { i ->
        Question(
            id = i,
            content = "Câu hỏi $i",
            options = listOf("Đáp án A$i", "Đáp án B$i", "Đáp án C$i", "Đáp án D$i"),
            correctIndex = i % 4
        )
    }

    @Test
    fun `same seed produces byte-identical variants`() {
        val q = bank()
        val cfg = ShuffleConfig(variantCount = 4, seed = 42L)

        val first = Shuffler.generate(q, cfg)
        val second = Shuffler.generate(q, cfg)

        assertEquals(first.size, second.size)
        first.zip(second).forEach { (a, b) ->
            assertEquals("variant code differs across runs", a.code, b.code)
            assertEquals("question order differs across runs", a.questionOrder, b.questionOrder)
            assertEquals("answer key differs across runs", a.answerKey, b.answerKey)
        }
    }

    @Test
    fun `different seeds produce different variants`() {
        val q = bank()
        val cfgA = ShuffleConfig(variantCount = 4, seed = 1L)
        val cfgB = ShuffleConfig(variantCount = 4, seed = 2L)

        val a = Shuffler.generate(q, cfgA)
        val b = Shuffler.generate(q, cfgB)

        // Codes should differ for at least most variants
        val sameCodes = a.zip(b).count { (x, y) -> x.code == y.code }
        assertTrue("Different seeds should mostly produce different codes, got $sameCodes collisions",
            sameCodes < a.size)
    }

    @Test
    fun `answer key correctly remaps after option shuffle`() {
        val q = bank(size = 20)
        val variants = Shuffler.generate(
            q,
            ShuffleConfig(variantCount = 5, shuffleQuestions = true, shuffleOptions = true, seed = 99L)
        )

        for (variant in variants) {
            variant.questionOrder.forEachIndexed { positionIdx, qid ->
                val original = q.first { it.id == qid }
                val perm = variant.optionOrder[qid]!!

                // The letter recorded as correct in the answer key must point
                // back at the originally correct option.
                val recordedLetter = variant.answerKey[positionIdx + 1]!!
                val recordedPosition = "ABCD".indexOf(recordedLetter)
                val originalIdxAtThatPosition = perm[recordedPosition]

                assertEquals(
                    "Variant ${variant.code} Q${positionIdx + 1}: answer key points at the wrong option",
                    original.correctIndex, originalIdxAtThatPosition
                )
            }
        }
    }

    @Test
    fun `shuffle questions off keeps original order`() {
        val q = bank(size = 8)
        val variants = Shuffler.generate(
            q,
            ShuffleConfig(variantCount = 3, shuffleQuestions = false, shuffleOptions = true, seed = 7L)
        )

        for (variant in variants) {
            assertEquals(q.map { it.id }, variant.questionOrder)
        }
    }

    @Test
    fun `shuffle options off uses identity permutation`() {
        val q = bank(size = 5)
        val variants = Shuffler.generate(
            q,
            ShuffleConfig(variantCount = 2, shuffleQuestions = true, shuffleOptions = false, seed = 7L)
        )

        for (variant in variants) {
            for ((qid, perm) in variant.optionOrder) {
                assertTrue("Identity permutation expected for Q$qid", perm.contentEquals(intArrayOf(0, 1, 2, 3)))
            }
        }
    }

    @Test
    fun `variant codes are 4 digit strings within batch`() {
        val q = bank()
        val variants = Shuffler.generate(q, ShuffleConfig(variantCount = 10, seed = 555L))

        variants.forEach { v ->
            assertEquals("Code length wrong: ${v.code}", 4, v.code.length)
            v.code.forEach { c ->
                assertTrue("Code must be digits only, got '${v.code}'", c.isDigit())
            }
        }
    }

    @Test(expected = IllegalArgumentException::class)
    fun `empty bank throws`() {
        Shuffler.generate(emptyList(), ShuffleConfig())
    }

    @Test(expected = IllegalArgumentException::class)
    fun `zero variants throws`() {
        Shuffler.generate(bank(), ShuffleConfig(variantCount = 0))
    }

    @Test
    fun `every question appears in every variant exactly once`() {
        val q = bank(size = 25)
        val variants = Shuffler.generate(q, ShuffleConfig(variantCount = 8, seed = 3L))

        for (variant in variants) {
            assertEquals(
                "Variant ${variant.code} has duplicate or missing questions",
                q.size, variant.questionOrder.toSet().size
            )
            assertEquals(
                "Variant ${variant.code} length wrong",
                q.size, variant.questionOrder.size
            )
        }
    }
}
