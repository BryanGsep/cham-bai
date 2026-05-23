package vn.chambai.feature.copydetect.algo

import vn.chambai.core.data.QuestionResultDto

/**
 * Builds the class-wide answer distribution per question from a session
 * of grading histories.
 *
 * For question Q, returns the relative frequency of each option among
 * students who answered (blanks excluded). [PairIndex] uses these
 * frequencies to compute the expected match probability under
 * independence.
 *
 * If a session is small (< 5 students) the empirical distribution is
 * unreliable; we fall back to a uniform 0.25 prior.
 */
object DistractorAnalyzer {

    fun build(allStudentsAnswers: List<List<QuestionResultDto>>): Map<Int, Map<Char, Double>> {
        if (allStudentsAnswers.size < 5) return emptyMap()

        val byQuestion = mutableMapOf<Int, MutableMap<Char, Int>>()
        for (student in allStudentsAnswers) {
            for (q in student) {
                val choice = q.student ?: continue
                byQuestion.getOrPut(q.q) { mutableMapOf() }
                    .merge(choice, 1) { a, b -> a + b }
            }
        }

        return byQuestion.mapValues { (_, counts) ->
            val total = counts.values.sum().toDouble()
            counts.mapValues { (_, c) -> c / total }
        }
    }
}
