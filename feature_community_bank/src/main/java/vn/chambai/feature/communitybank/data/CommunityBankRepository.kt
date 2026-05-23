package vn.chambai.feature.communitybank.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import vn.chambai.feature.pdf.data.QuestionBankRepository
import java.util.concurrent.TimeUnit

/**
 * Pulls the pack registry from a GitHub-hosted JSON tree and imports
 * selected packs into the local question bank.
 *
 * URL conventions (from [RegistryConfig.DEFAULT_ROOT_URL]):
 *   - Index:   {root}/index.json
 *   - Pack:    {root}/{pathRelativeToRoot}
 *
 * Both are plain JSON; we don't hit any GitHub API surface so there's no
 * rate limit and no auth required for public repos.
 *
 * Caching: HTTP responses are not cached on disk by us — OkHttp's default
 * connection-level caching is plenty since the registry root is small.
 * Imported pack IDs are persisted in DataStore so the UI can mark
 * already-imported packs and avoid duplicates.
 */
class CommunityBankRepository(context: Context) {

    private val config = RegistryConfig(context)
    private val localBank = QuestionBankRepository(context)

    private val client = OkHttpClient.Builder()
        .callTimeout(30, TimeUnit.SECONDS)
        .build()

    private val json = Json { ignoreUnknownKeys = true }

    suspend fun fetchIndex(): Result<PackIndex> = withContext(Dispatchers.IO) {
        runCatching {
            val root = config.rootUrlFlow.first().trimEnd('/')
            val req = Request.Builder().url("$root/index.json").get().build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw IllegalStateException("HTTP ${resp.code}")
                }
                val body = resp.body?.string()
                    ?: throw IllegalStateException("Phản hồi trống")
                json.decodeFromString(PackIndex.serializer(), body)
            }
        }
    }

    suspend fun fetchPack(entry: PackEntry): Result<PackContent> = withContext(Dispatchers.IO) {
        runCatching {
            val root = config.rootUrlFlow.first().trimEnd('/')
            val path = entry.pathRelativeToRoot.trimStart('/')
            val req = Request.Builder().url("$root/$path").get().build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw IllegalStateException("HTTP ${resp.code}")
                }
                val body = resp.body?.string()
                    ?: throw IllegalStateException("Phản hồi trống")
                json.decodeFromString(PackContent.serializer(), body)
            }
        }
    }

    /**
     * Import a downloaded pack into the local question bank by serialising
     * it back into the simple JSON shape the existing bank importer
     * already understands. This keeps the two import paths consistent —
     * a manual JSON file import and a community pack import end up at the
     * same Room rows.
     */
    /**
     * Reuses the local bank's JSON preview pipeline: serialise the pack
     * → preview → commit straight away (community packs are pre-validated
     * so we skip the user-facing preview dialog).
     */
    suspend fun importPack(pack: PackContent): PackImportResult = withContext(Dispatchers.IO) {
        val payload = json.encodeToString(
            kotlinx.serialization.builtins.ListSerializer(SimpleQuestionDto.serializer()),
            pack.questions.map {
                SimpleQuestionDto(
                    content = it.content,
                    options = it.options,
                    correctIndex = it.correctIndex,
                    subject = pack.subject,
                    tags = it.tags
                )
            }
        )
        val preview = localBank.previewJson(payload)
        val saved = if (preview.questions.isNotEmpty()) {
            localBank.commitPreview(preview.questions, defaultSubject = pack.subject)
        } else 0
        if (saved > 0) config.markImported(pack.id)
        PackImportResult(imported = saved, skipped = preview.skipped, errors = preview.errors)
    }

    /** Compact result for the community-bank UI — independent of the local bank's types. */
    data class PackImportResult(
        val imported: Int,
        val skipped: Int,
        val errors: List<String>
    )

    fun observeRootUrl() = config.rootUrlFlow
    fun observeImportedIds() = config.importedPackIdsFlow

    suspend fun setRootUrl(url: String) = config.setRootUrl(url)
    suspend fun resetRootUrl() = config.resetRootUrl()

    /**
     * Local-only DTO matching the shape that
     * [QuestionBankRepository.importFromJson] expects. We can't reach into
     * its private `ImportDto` so we duplicate the four-field schema here.
     */
    @kotlinx.serialization.Serializable
    private data class SimpleQuestionDto(
        val content: String,
        val options: List<String>,
        val correctIndex: Int,
        val subject: String,
        val tags: String = ""
    )
}
