package vn.chambai.feature.phieu.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import vn.chambai.feature.phieu.model.PhieuTemplate
import vn.chambai.feature.phieu.model.PhieuTemplateStructure

/**
 * Teacher-saved custom phiếu templates. Stored as JSON in SharedPrefs so
 * we don't bump the Room schema for what is effectively a small user list.
 *
 * Each entry serialises [PhieuTemplate.structure] into a sealed-type-aware
 * record so the same generator code can produce both built-in and custom
 * phiếu without branching.
 */
class CustomPhieuRepository(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences("chambai_custom_phieu", Context.MODE_PRIVATE)
    private val keyList = "templates"

    private val json = Json { ignoreUnknownKeys = true; classDiscriminator = "kind" }

    private val _items = MutableStateFlow(load())
    val items: StateFlow<List<PhieuTemplate>> = _items.asStateFlow()

    fun save(template: PhieuTemplate) {
        val current = _items.value.filter { it.id != template.id } + template
        persist(current)
    }

    fun delete(id: String) {
        persist(_items.value.filter { it.id != id })
    }

    private fun persist(list: List<PhieuTemplate>) {
        val records = list.map { it.toRecord() }
        val text = json.encodeToString(ListSerializer(CustomRecord.serializer()), records)
        prefs.edit().putString(keyList, text).apply()
        _items.value = list
    }

    private fun load(): List<PhieuTemplate> {
        val text = prefs.getString(keyList, null) ?: return emptyList()
        return runCatching {
            json.decodeFromString(ListSerializer(CustomRecord.serializer()), text)
                .map { it.toTemplate() }
        }.getOrDefault(emptyList())
    }

    @Serializable
    private data class CustomRecord(
        val id: String,
        val title: String,
        val description: String,
        val format: String,
        val questionCount: Int,
        val sourceCircular: String,
        val structure: StructureRecord
    )

    @Serializable
    private sealed class StructureRecord {
        @Serializable @SerialName("simple")
        data class Simple(val questionCount: Int, val optionCount: Int) : StructureRecord()

        @Serializable @SerialName("three")
        data class Three(
            val mcCount: Int, val mcOptionCount: Int,
            val tfCount: Int, val tfSubCount: Int,
            val numericCount: Int, val numericDigitCount: Int
        ) : StructureRecord()

        @Serializable @SerialName("tncl")
        data class Tncl(val mcCount: Int, val mcOptionCount: Int, val essayCount: Int) : StructureRecord()
    }

    private fun PhieuTemplate.toRecord(): CustomRecord = CustomRecord(
        id = id, title = title, description = description, format = format,
        questionCount = questionCount, sourceCircular = sourceCircular,
        structure = when (val s = structure) {
            is PhieuTemplateStructure.SimpleChoice ->
                StructureRecord.Simple(s.questionCount, s.optionCount)
            is PhieuTemplateStructure.ThpThreeSection ->
                StructureRecord.Three(s.mcCount, s.mcOptionCount, s.tfCount, s.tfSubCount, s.numericCount, s.numericDigitCount)
            is PhieuTemplateStructure.TrueAndEssay ->
                StructureRecord.Tncl(s.mcCount, s.mcOptionCount, s.essayCount)
        }
    )

    private fun CustomRecord.toTemplate(): PhieuTemplate = PhieuTemplate(
        id = id, title = title, description = description,
        year = 0, format = format, questionCount = questionCount,
        assetPath = "custom/$id.pdf",
        sourceCircular = sourceCircular,
        structure = when (val s = structure) {
            is StructureRecord.Simple -> PhieuTemplateStructure.SimpleChoice(s.questionCount, s.optionCount)
            is StructureRecord.Three -> PhieuTemplateStructure.ThpThreeSection(
                s.mcCount, s.mcOptionCount, s.tfCount, s.tfSubCount, s.numericCount, s.numericDigitCount
            )
            is StructureRecord.Tncl -> PhieuTemplateStructure.TrueAndEssay(s.mcCount, s.mcOptionCount, s.essayCount)
        }
    )
}
