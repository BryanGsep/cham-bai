package vn.chambai.feature.copydetect.data

import android.content.Context
import kotlinx.coroutines.flow.first
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import vn.chambai.core.data.ChamBaiDatabase
import vn.chambai.core.data.GradingHistoryEntity
import vn.chambai.core.data.QuestionResultDto
import vn.chambai.feature.copydetect.algo.DistractorAnalyzer
import vn.chambai.feature.copydetect.algo.PairAnalysis
import vn.chambai.feature.copydetect.algo.PairIndex

/**
 * Repository that pulls grading history grouped by exam code, runs
 * the copy-detection algorithm against every pair, and returns the
 * suspicious ones sorted by p-value.
 *
 * Heavy: O(n²) pairs for n students. For typical class sizes (30-50)
 * that's 1225 pair analyses — runs in well under a second.
 */
class CopyDetectRepository(context: Context) {

    private val historyDao = ChamBaiDatabase.get(context).gradingHistoryDao()

    suspend fun listSessions(): List<SessionSummary> {
        // Pull *all* history once — bounded by the user's grading volume
        // which never gets large enough to need pagination.
        val all = historyDao.observeAll().first()
        return all.groupBy { it.examCode }
            .map { (code, entries) ->
                SessionSummary(
                    examCode = code,
                    studentCount = entries.size,
                    earliestAt = entries.minOf { it.gradedAt },
                    latestAt = entries.maxOf { it.gradedAt }
                )
            }
            .sortedByDescending { it.latestAt }
    }

    /**
     * For [examCode], analyse every pair of students and return the ones
     * that look suspicious. Filters out pairs with too little data or
     * normal-looking patterns, so the UI list stays short and actionable.
     */
    suspend fun analyseSession(examCode: String): SessionAnalysis {
        val all = historyDao.observeAll().first()
        val sessionEntries = all.filter { it.examCode == examCode }
        if (sessionEntries.size < 2) return SessionAnalysis(examCode, emptyList(), 0)

        val decoded = sessionEntries.map { e ->
            e to (decode(e.perQuestionJson) ?: emptyList())
        }
        val classDistractor = DistractorAnalyzer.build(decoded.map { it.second })

        val results = mutableListOf<PairResult>()
        for (i in decoded.indices) {
            for (j in i + 1 until decoded.size) {
                val (entryA, ansA) = decoded[i]
                val (entryB, ansB) = decoded[j]
                val analysis = PairIndex.analyze(ansA, ansB, classDistractor)
                if (analysis.pValue >= 0.05) continue  // not suspicious enough
                results += PairResult(entryA, entryB, analysis)
            }
        }
        return SessionAnalysis(
            examCode = examCode,
            suspiciousPairs = results.sortedBy { it.analysis.pValue },
            totalStudents = sessionEntries.size
        )
    }

    suspend fun loadPair(historyIdA: Long, historyIdB: Long): PairResult? {
        val a = historyDao.byId(historyIdA) ?: return null
        val b = historyDao.byId(historyIdB) ?: return null
        if (a.examCode != b.examCode) return null

        val all = historyDao.observeAll().first()
            .filter { it.examCode == a.examCode }
        val classDistractor = DistractorAnalyzer.build(
            all.map { decode(it.perQuestionJson) ?: emptyList() }
        )
        val analysis = PairIndex.analyze(
            decode(a.perQuestionJson) ?: emptyList(),
            decode(b.perQuestionJson) ?: emptyList(),
            classDistractor
        )
        return PairResult(a, b, analysis)
    }

    private fun decode(json: String): List<QuestionResultDto>? = try {
        Json.decodeFromString(
            ListSerializer(QuestionResultDto.serializer()), json
        )
    } catch (_: Throwable) { null }
}

data class SessionSummary(
    val examCode: String,
    val studentCount: Int,
    val earliestAt: Long,
    val latestAt: Long
)

data class SessionAnalysis(
    val examCode: String,
    val suspiciousPairs: List<PairResult>,
    val totalStudents: Int
)

data class PairResult(
    val a: GradingHistoryEntity,
    val b: GradingHistoryEntity,
    val analysis: PairAnalysis
)
