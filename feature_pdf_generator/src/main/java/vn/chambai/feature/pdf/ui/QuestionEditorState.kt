package vn.chambai.feature.pdf.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import vn.chambai.core.data.QuestionAnswer
import vn.chambai.core.data.QuestionStructure

/**
 * Holds the editable fields for every supported question type. The active
 * type is implicit — whichever fields the UI binds get read at build time.
 *
 * Compose-aware (uses [mutableStateListOf] / [mutableStateMapOf]) so cell
 * edits trigger recomposition without each callsite needing remember{}.
 */
class QuestionEditorState {

    // SingleChoice / MultiSelect
    val options = mutableStateListOf<String>()
    var singleCorrect by mutableStateOf(0)
    val multiCorrect = mutableStateListOf<Int>()

    // TrueFalseGroup
    val statements = mutableStateListOf<String>()
    val truthValues = mutableStateListOf<Boolean>()

    // ShortNumeric
    var digitCount by mutableStateOf(4)
    var allowNegative by mutableStateOf(true)
    var numericValue by mutableStateOf("")

    // ShortAlpha
    var charCount by mutableStateOf(4)
    var alphaValue by mutableStateOf("")

    // Essay
    var lineCount by mutableStateOf(6)

    // Matching
    val leftItems = mutableStateListOf<String>()
    val rightItems = mutableStateListOf<String>()
    /** leftIdx → rightIdx */
    val matchingPairs = mutableStateMapOf<Int, Int>()

    // Ordering
    val orderingItems = mutableStateListOf<String>()
    val correctSequence = mutableStateListOf<Int>()

    /** Tracks the currently active type code (set when user switches). */
    var typeCode: String = "single"
        private set

    /** Last-resort error to display to the user when build() fails. */
    var lastError: String? = null
        private set

    fun switchType(code: String) {
        typeCode = code
        when (code) {
            "single", "multi" -> if (options.isEmpty()) {
                options.addAll(listOf("", "", "", ""))
            }
            "tf_group" -> if (statements.isEmpty()) {
                statements.addAll(List(4) { "" })
                truthValues.addAll(List(4) { false })
            }
            "matching" -> {
                if (leftItems.isEmpty()) leftItems.addAll(List(3) { "" })
                if (rightItems.isEmpty()) rightItems.addAll(List(3) { "" })
            }
            "ordering" -> {
                if (orderingItems.isEmpty()) orderingItems.addAll(List(4) { "" })
                if (correctSequence.isEmpty()) correctSequence.addAll(orderingItems.indices.toList())
            }
        }
    }

    // ----- Choice helpers -----
    fun updateOption(idx: Int, v: String) { options[idx] = v }
    fun addOption() { options.add(""); }
    fun removeOption(idx: Int) {
        options.removeAt(idx)
        multiCorrect.removeAll { it == idx }
        // shift indices above the removed one
        val shifted = multiCorrect.map { if (it > idx) it - 1 else it }
        multiCorrect.clear(); multiCorrect.addAll(shifted)
        if (singleCorrect >= options.size) singleCorrect = (options.size - 1).coerceAtLeast(0)
    }
    fun toggleMultiCorrect(idx: Int) {
        if (idx in multiCorrect) multiCorrect.remove(idx) else multiCorrect.add(idx)
    }

    // ----- TF helpers -----
    fun updateStatement(idx: Int, v: String) { statements[idx] = v }
    fun setTruth(idx: Int, v: Boolean) { truthValues[idx] = v }
    fun addStatement() {
        statements.add("")
        truthValues.add(false)
    }
    fun removeStatement(idx: Int) {
        statements.removeAt(idx)
        truthValues.removeAt(idx)
    }

    // ----- Matching helpers -----
    fun updateLeft(idx: Int, v: String) { leftItems[idx] = v }
    fun updateRight(idx: Int, v: String) { rightItems[idx] = v }
    fun addLeft() { leftItems.add("") }
    fun addRight() { rightItems.add("") }
    fun removeLeft(idx: Int) {
        leftItems.removeAt(idx)
        matchingPairs.remove(idx)
        // re-key pairs above this idx
        val shifted = matchingPairs.toMap().mapKeys { (k, _) -> if (k > idx) k - 1 else k }
        matchingPairs.clear(); matchingPairs.putAll(shifted)
    }
    fun removeRight(idx: Int) {
        rightItems.removeAt(idx)
        val cleaned = matchingPairs.toMap().mapNotNull { (k, v) ->
            when {
                v == idx -> null
                v > idx -> k to (v - 1)
                else -> k to v
            }
        }.toMap()
        matchingPairs.clear(); matchingPairs.putAll(cleaned)
    }
    fun setPair(leftIdx: Int, rightIdx: Int) { matchingPairs[leftIdx] = rightIdx }

    // ----- Ordering helpers -----
    fun updateOrderingItem(idx: Int, v: String) { orderingItems[idx] = v }
    fun addOrderingItem() {
        orderingItems.add("")
        correctSequence.add(orderingItems.lastIndex)
    }
    fun removeOrderingItem(idx: Int) {
        orderingItems.removeAt(idx)
        val cleaned = correctSequence.mapNotNull { canonical ->
            when {
                canonical == idx -> null
                canonical > idx -> canonical - 1
                else -> canonical
            }
        }
        correctSequence.clear(); correctSequence.addAll(cleaned)
        // ensure length matches items
        while (correctSequence.size > orderingItems.size) correctSequence.removeAt(correctSequence.size - 1)
    }
    fun setSequenceAt(pos: Int, canonicalIdx: Int) {
        // swap so the sequence stays a permutation
        val existingPos = correctSequence.indexOf(canonicalIdx)
        if (existingPos >= 0 && existingPos != pos) {
            val replaced = correctSequence[pos]
            correctSequence[pos] = canonicalIdx
            correctSequence[existingPos] = replaced
        } else {
            correctSequence[pos] = canonicalIdx
        }
    }

    /**
     * Build a [QuestionStructure] + [QuestionAnswer] pair from the current
     * fields. Returns null on validation failure; check [lastError] for the
     * user-visible message.
     */
    fun build(): Pair<QuestionStructure, QuestionAnswer>? {
        lastError = null
        return runCatching {
            when (typeCode) {
                "single" -> {
                    val cleaned = options.map { it.trim() }
                    require(cleaned.size in 2..6) { "Cần 2..6 phương án" }
                    require(cleaned.all { it.isNotBlank() }) { "Phương án không được để trống" }
                    QuestionStructure.SingleChoice(cleaned) to
                        QuestionAnswer.SingleIndex(singleCorrect.coerceIn(0, cleaned.lastIndex))
                }
                "multi" -> {
                    val cleaned = options.map { it.trim() }
                    require(cleaned.size in 2..6) { "Cần 2..6 phương án" }
                    require(cleaned.all { it.isNotBlank() }) { "Phương án không được để trống" }
                    require(multiCorrect.isNotEmpty()) { "Cần ít nhất 1 phương án đúng" }
                    QuestionStructure.MultiSelect(cleaned) to
                        QuestionAnswer.MultiIndex(multiCorrect.filter { it in cleaned.indices }.toSet())
                }
                "tf_group" -> {
                    val cleaned = statements.map { it.trim() }
                    require(cleaned.size in 2..6) { "Cần 2..6 mệnh đề" }
                    require(cleaned.all { it.isNotBlank() }) { "Mệnh đề không được để trống" }
                    QuestionStructure.TrueFalseGroup(cleaned) to
                        QuestionAnswer.TrueFalseList(truthValues.take(cleaned.size))
                }
                "numeric" -> {
                    require(numericValue.isNotBlank()) { "Đáp án không được để trống" }
                    require(numericValue.trimStart('-').length <= digitCount) {
                        "Đáp án dài hơn số chữ số đã đặt"
                    }
                    QuestionStructure.ShortNumeric(digitCount, allowNegative) to
                        QuestionAnswer.NumericValue(numericValue.trim())
                }
                "alpha" -> {
                    require(alphaValue.isNotBlank()) { "Đáp án không được để trống" }
                    require(alphaValue.length <= charCount) { "Đáp án dài hơn số ký tự đã đặt" }
                    QuestionStructure.ShortAlpha(charCount) to
                        QuestionAnswer.AlphaValue(alphaValue.trim())
                }
                "essay" -> {
                    QuestionStructure.Essay(lineCount) to QuestionAnswer.NoAnswer
                }
                "matching" -> {
                    val left = leftItems.map { it.trim() }
                    val right = rightItems.map { it.trim() }
                    require(left.size in 2..6 && right.size in 2..6) { "Cần 2..6 mục mỗi cột" }
                    require(left.all { it.isNotBlank() } && right.all { it.isNotBlank() }) {
                        "Tất cả mục phải có nội dung"
                    }
                    require(matchingPairs.keys.containsAll(left.indices.toList())) {
                        "Cần chọn cặp ghép cho mọi mục bên trái"
                    }
                    QuestionStructure.Matching(left, right) to
                        QuestionAnswer.PairsAnswer(matchingPairs.toMap())
                }
                "ordering" -> {
                    val items = orderingItems.map { it.trim() }
                    require(items.size in 2..8) { "Cần 2..8 mục" }
                    require(items.all { it.isNotBlank() }) { "Tất cả mục phải có nội dung" }
                    require(correctSequence.size == items.size) {
                        "Phải xác định đủ thứ tự cho tất cả mục"
                    }
                    require(correctSequence.toSet() == items.indices.toSet()) {
                        "Thứ tự đúng phải là hoán vị của các mục"
                    }
                    QuestionStructure.Ordering(items) to
                        QuestionAnswer.SequenceAnswer(correctSequence.toList())
                }
                else -> error("Loại câu hỏi không xác định")
            }
        }.onFailure { lastError = it.message }.getOrNull()
    }

    companion object {
        fun from(structure: QuestionStructure, answer: QuestionAnswer): QuestionEditorState =
            QuestionEditorState().apply {
                typeCode = when (structure) {
                    is QuestionStructure.SingleChoice -> "single"
                    is QuestionStructure.MultiSelect -> "multi"
                    is QuestionStructure.TrueFalseGroup -> "tf_group"
                    is QuestionStructure.ShortNumeric -> "numeric"
                    is QuestionStructure.ShortAlpha -> "alpha"
                    is QuestionStructure.Essay -> "essay"
                    is QuestionStructure.Matching -> "matching"
                    is QuestionStructure.Ordering -> "ordering"
                }
                when (structure) {
                    is QuestionStructure.SingleChoice -> {
                        options.addAll(structure.options)
                        singleCorrect = (answer as? QuestionAnswer.SingleIndex)?.index ?: 0
                    }
                    is QuestionStructure.MultiSelect -> {
                        options.addAll(structure.options)
                        multiCorrect.addAll((answer as? QuestionAnswer.MultiIndex)?.indices.orEmpty())
                    }
                    is QuestionStructure.TrueFalseGroup -> {
                        statements.addAll(structure.subStatements)
                        truthValues.addAll(
                            (answer as? QuestionAnswer.TrueFalseList)?.truthValues
                                ?: List(structure.subStatements.size) { false }
                        )
                    }
                    is QuestionStructure.ShortNumeric -> {
                        digitCount = structure.digitCount
                        allowNegative = structure.allowNegative
                        numericValue = (answer as? QuestionAnswer.NumericValue)?.value.orEmpty()
                    }
                    is QuestionStructure.ShortAlpha -> {
                        charCount = structure.charCount
                        alphaValue = (answer as? QuestionAnswer.AlphaValue)?.value.orEmpty()
                    }
                    is QuestionStructure.Essay -> {
                        lineCount = structure.lineCount
                    }
                    is QuestionStructure.Matching -> {
                        leftItems.addAll(structure.leftItems)
                        rightItems.addAll(structure.rightItems)
                        matchingPairs.putAll((answer as? QuestionAnswer.PairsAnswer)?.pairs.orEmpty())
                    }
                    is QuestionStructure.Ordering -> {
                        orderingItems.addAll(structure.items)
                        correctSequence.addAll(
                            (answer as? QuestionAnswer.SequenceAnswer)?.order
                                ?: structure.items.indices.toList()
                        )
                    }
                }
            }
    }
}
