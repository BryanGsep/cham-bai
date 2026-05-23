package vn.chambai.feature.communitybank.data

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Lock down the on-the-wire JSON shape so a future schema change doesn't
 * silently break older app versions.
 *
 * If you intentionally bump the schema, copy the old JSON literal into a
 * snapshot test rather than editing these — they're meant to fail loudly
 * when the contract drifts.
 */
class PackParseTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `parses a typical index json`() {
        val raw = """
        {
          "schemaVersion": 1,
          "updatedAt": "2026-05-10",
          "packs": [
            {
              "id": "p1",
              "title": "Pack 1",
              "subject": "Toán",
              "grade": 12,
              "questionCount": 10,
              "author": "alice",
              "license": "CC-BY-SA-4.0",
              "tags": ["thpt"],
              "pathRelativeToRoot": "packs/toan/p1.json"
            }
          ]
        }
        """.trimIndent()
        val index = json.decodeFromString(PackIndex.serializer(), raw)
        assertEquals(1, index.schemaVersion)
        assertEquals(1, index.packs.size)
        val first = index.packs.first()
        assertEquals("p1", first.id)
        assertEquals("Toán", first.subject)
        assertEquals(12, first.grade)
        assertEquals("packs/toan/p1.json", first.pathRelativeToRoot)
    }

    @Test
    fun `parses a pack with diacritics intact`() {
        val raw = """
        {
          "id": "demo",
          "title": "Đề Toán THPT 2026 — phiên bản tiếng Việt",
          "subject": "Toán",
          "questions": [
            {
              "content": "Đạo hàm của hàm số f(x) = x^3 là?",
              "options": ["3x^2", "x^2", "3x", "x^3"],
              "correctIndex": 0,
              "tags": "lop12,đạo-hàm"
            }
          ]
        }
        """.trimIndent()
        val pack = json.decodeFromString(PackContent.serializer(), raw)
        assertEquals("demo", pack.id)
        assertEquals(1, pack.questions.size)
        val q = pack.questions.first()
        assertTrue("diacritics preserved", "Đạo hàm" in q.content)
        assertEquals(0, q.correctIndex)
    }

    @Test
    fun `tolerates missing optional fields`() {
        val raw = """
        {
          "id": "minimal",
          "title": "Minimal",
          "subject": "Toán",
          "questionCount": 0,
          "pathRelativeToRoot": "packs/x.json"
        }
        """.trimIndent()
        val entry = json.decodeFromString(PackEntry.serializer(), raw)
        assertEquals("CC-BY-SA-4.0", entry.license)
        assertEquals("", entry.author)
        assertEquals(null, entry.grade)
    }

    @Test
    fun `defaults difficulty when not provided`() {
        val raw = """
        {
          "content": "Câu hỏi",
          "options": ["A", "B", "C", "D"],
          "correctIndex": 0
        }
        """.trimIndent()
        val q = json.decodeFromString(PackQuestion.serializer(), raw)
        assertEquals(3, q.difficulty)
    }

    @Test
    fun `serialises round-trip without losing UTF-8`() {
        val pack = PackContent(
            id = "rt",
            title = "Văn — bài 1",
            subject = "Văn",
            questions = listOf(
                PackQuestion(
                    content = "Tác giả của \"Vợ Nhặt\" là ai?",
                    options = listOf("Kim Lân", "Nam Cao", "Nguyễn Tuân", "Vũ Trọng Phụng"),
                    correctIndex = 0
                )
            )
        )
        val text = json.encodeToString(PackContent.serializer(), pack)
        val decoded = json.decodeFromString(PackContent.serializer(), text)
        assertEquals(pack, decoded)
    }
}
