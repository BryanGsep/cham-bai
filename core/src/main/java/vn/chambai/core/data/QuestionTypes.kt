package vn.chambai.core.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.modules.SerializersModule
import kotlinx.serialization.modules.polymorphic
import kotlinx.serialization.modules.subclass

/**
 * Type catalogue covering Tier 1+2 question shapes used across the app.
 *
 * Design: each question carries a [QuestionStructure] describing how it
 * looks (options/sub-statements/digits), and a [QuestionAnswer] describing
 * the correct response. Both are stored as polymorphic JSON in
 * [QuestionEntity] so adding a new type later doesn't require a schema
 * migration.
 *
 * Every feature (import → edit → trộn đề → phiếu → chấm bài) goes through
 * these two abstractions; no code path may special-case "A/B/C/D" outside
 * of [QuestionStructure.SingleChoice].
 */
@Serializable
sealed class QuestionStructure {

    /** Single-answer multiple choice. 2–6 options (default 4 for A/B/C/D). */
    @Serializable
    @SerialName("single")
    data class SingleChoice(val options: List<String>) : QuestionStructure() {
        init { require(options.size in 2..6) { "SingleChoice needs 2..6 options" } }
    }

    /** Multi-answer multiple choice. Student fills >= [minSelect] bubbles. */
    @Serializable
    @SerialName("multi")
    data class MultiSelect(
        val options: List<String>,
        val minSelect: Int = 1
    ) : QuestionStructure() {
        init { require(options.size in 2..6) { "MultiSelect needs 2..6 options" } }
    }

    /**
     * THPT Phần II style: one question carries [subStatements] (typically 4
     * sub-clauses a/b/c/d), each marked independently as Đúng or Sai.
     */
    @Serializable
    @SerialName("tf_group")
    data class TrueFalseGroup(val subStatements: List<String>) : QuestionStructure() {
        init { require(subStatements.size in 2..6) { "TF group needs 2..6 sub-statements" } }
    }

    /**
     * THPT Phần III style: student writes a number, fills [digitCount] digit
     * columns (each column = 10 bubbles 0–9), optional sign column.
     */
    @Serializable
    @SerialName("numeric")
    data class ShortNumeric(
        val digitCount: Int = 4,
        val allowNegative: Boolean = true
    ) : QuestionStructure() {
        init { require(digitCount in 1..8) { "Numeric digitCount must be 1..8" } }
    }

    /** Like [ShortNumeric] but each column is A–Z (e.g. vocabulary fill-in). */
    @Serializable
    @SerialName("alpha")
    data class ShortAlpha(val charCount: Int = 4) : QuestionStructure() {
        init { require(charCount in 1..8) { "Alpha charCount must be 1..8" } }
    }

    /** Free-form essay: just lined area on the sheet, never OMR-scanned. */
    @Serializable
    @SerialName("essay")
    data class Essay(val lineCount: Int = 6) : QuestionStructure() {
        init { require(lineCount in 1..30) { "Essay lineCount must be 1..30" } }
    }

    /**
     * Match each item in [leftItems] with one in [rightItems]. Typically 1:1
     * so [rightItems].size == [leftItems].size, but the schema doesn't force
     * it (rightItems may be longer for distractor sets). Hand-graded; no OMR.
     */
    @Serializable
    @SerialName("matching")
    data class Matching(
        val leftItems: List<String>,
        val rightItems: List<String>
    ) : QuestionStructure() {
        init {
            require(leftItems.size in 2..6) { "Matching leftItems needs 2..6 entries" }
            require(rightItems.size in 2..6) { "Matching rightItems needs 2..6 entries" }
        }
    }

    /**
     * Put [items] into the correct order. The student receives the items in
     * some printed order; the answer is the sequence of original indices in
     * the correct order. Hand-graded; no OMR.
     */
    @Serializable
    @SerialName("ordering")
    data class Ordering(val items: List<String>) : QuestionStructure() {
        init { require(items.size in 2..8) { "Ordering items needs 2..8 entries" } }
    }
}

/**
 * Correct answer payload paired with a [QuestionStructure].
 *
 * Strict pairing rule: SingleChoice ↔ SingleIndex, MultiSelect ↔ MultiIndex,
 * TrueFalseGroup ↔ TrueFalseList, ShortNumeric ↔ NumericValue, etc.
 * The pair is validated by [QuestionStructure.validate].
 */
@Serializable
sealed class QuestionAnswer {

    @Serializable
    @SerialName("single")
    data class SingleIndex(val index: Int) : QuestionAnswer()

    @Serializable
    @SerialName("multi")
    data class MultiIndex(val indices: Set<Int>) : QuestionAnswer()

    /** One Boolean per sub-statement; same length as the structure's list. */
    @Serializable
    @SerialName("tf")
    data class TrueFalseList(val truthValues: List<Boolean>) : QuestionAnswer()

    /** String representation to preserve leading zeros + optional minus sign. */
    @Serializable
    @SerialName("numeric")
    data class NumericValue(val value: String) : QuestionAnswer()

    @Serializable
    @SerialName("alpha")
    data class AlphaValue(val value: String) : QuestionAnswer()

    /** Essay questions carry no machine answer. */
    @Serializable
    @SerialName("none")
    data object NoAnswer : QuestionAnswer()

    /** Correct pairing for [QuestionStructure.Matching]: left index → right index. */
    @Serializable
    @SerialName("pairs")
    data class PairsAnswer(val pairs: Map<Int, Int>) : QuestionAnswer()

    /** Correct sequence for [QuestionStructure.Ordering]: original-item indices in order. */
    @Serializable
    @SerialName("sequence")
    data class SequenceAnswer(val order: List<Int>) : QuestionAnswer()
}

/** JSON encoder/decoder set up with the polymorphic hierarchy. */
object QuestionJson {

    private val module = SerializersModule {
        polymorphic(QuestionStructure::class) {
            subclass(QuestionStructure.SingleChoice::class)
            subclass(QuestionStructure.MultiSelect::class)
            subclass(QuestionStructure.TrueFalseGroup::class)
            subclass(QuestionStructure.ShortNumeric::class)
            subclass(QuestionStructure.ShortAlpha::class)
            subclass(QuestionStructure.Essay::class)
            subclass(QuestionStructure.Matching::class)
            subclass(QuestionStructure.Ordering::class)
        }
        polymorphic(QuestionAnswer::class) {
            subclass(QuestionAnswer.SingleIndex::class)
            subclass(QuestionAnswer.MultiIndex::class)
            subclass(QuestionAnswer.TrueFalseList::class)
            subclass(QuestionAnswer.NumericValue::class)
            subclass(QuestionAnswer.AlphaValue::class)
            subclass(QuestionAnswer.NoAnswer::class)
            subclass(QuestionAnswer.PairsAnswer::class)
            subclass(QuestionAnswer.SequenceAnswer::class)
        }
    }

    val instance = Json {
        serializersModule = module
        classDiscriminator = "kind"
        ignoreUnknownKeys = true
    }

    fun encodeStructure(s: QuestionStructure): String =
        instance.encodeToString(QuestionStructure.serializer(), s)

    fun decodeStructure(json: String): QuestionStructure =
        instance.decodeFromString(QuestionStructure.serializer(), json)

    fun encodeAnswer(a: QuestionAnswer): String =
        instance.encodeToString(QuestionAnswer.serializer(), a)

    fun decodeAnswer(json: String): QuestionAnswer =
        instance.decodeFromString(QuestionAnswer.serializer(), json)

    /** Validate structure/answer pairing — used at write boundaries. */
    fun validate(structure: QuestionStructure, answer: QuestionAnswer): Boolean = when (structure) {
        is QuestionStructure.SingleChoice ->
            answer is QuestionAnswer.SingleIndex && answer.index in structure.options.indices
        is QuestionStructure.MultiSelect ->
            answer is QuestionAnswer.MultiIndex &&
                answer.indices.all { it in structure.options.indices } &&
                answer.indices.size >= structure.minSelect
        is QuestionStructure.TrueFalseGroup ->
            answer is QuestionAnswer.TrueFalseList &&
                answer.truthValues.size == structure.subStatements.size
        is QuestionStructure.ShortNumeric ->
            answer is QuestionAnswer.NumericValue
        is QuestionStructure.ShortAlpha ->
            answer is QuestionAnswer.AlphaValue
        is QuestionStructure.Essay ->
            answer is QuestionAnswer.NoAnswer
        is QuestionStructure.Matching ->
            answer is QuestionAnswer.PairsAnswer &&
                answer.pairs.keys.all { it in structure.leftItems.indices } &&
                answer.pairs.values.all { it in structure.rightItems.indices } &&
                answer.pairs.size == structure.leftItems.size
        is QuestionStructure.Ordering ->
            answer is QuestionAnswer.SequenceAnswer &&
                answer.order.size == structure.items.size &&
                answer.order.toSet() == structure.items.indices.toSet()
    }
}

/**
 * Short type discriminator stored on [QuestionEntity.questionType] for
 * cheap Room-side filtering without parsing JSON.
 */
object QuestionTypeCode {
    const val SINGLE = "single"
    const val MULTI = "multi"
    const val TF_GROUP = "tf_group"
    const val NUMERIC = "numeric"
    const val ALPHA = "alpha"
    const val ESSAY = "essay"
    const val MATCHING = "matching"
    const val ORDERING = "ordering"

    fun forStructure(s: QuestionStructure): String = when (s) {
        is QuestionStructure.SingleChoice -> SINGLE
        is QuestionStructure.MultiSelect -> MULTI
        is QuestionStructure.TrueFalseGroup -> TF_GROUP
        is QuestionStructure.ShortNumeric -> NUMERIC
        is QuestionStructure.ShortAlpha -> ALPHA
        is QuestionStructure.Essay -> ESSAY
        is QuestionStructure.Matching -> MATCHING
        is QuestionStructure.Ordering -> ORDERING
    }
}
