package vn.chambai.feature.communitybank.data

import kotlinx.serialization.Serializable

/**
 * Top-level index hosted at the registry root. Lists every available
 * pack with enough metadata to decide whether to download it without
 * pulling the full payload.
 *
 * Format is intentionally tiny — the index for several hundred packs
 * comes in well under 100 KB so the cold-fetch is fast even on slow
 * Vietnamese mobile networks.
 *
 * Schema versioning: [schemaVersion] is the integer the app checks to
 * decide whether it can parse this index. Bumping it forces older app
 * versions to ignore packs they can't render. Stay backwards-compatible
 * for at least one major version.
 */
@Serializable
data class PackIndex(
    val schemaVersion: Int = 1,
    val updatedAt: String = "",          // ISO-8601 — purely informational
    val packs: List<PackEntry> = emptyList()
)

/** One item in the registry list. */
@Serializable
data class PackEntry(
    val id: String,                      // unique slug, e.g. "toan-thpt-2026-de1"
    val title: String,                   // human-friendly title (Vietnamese OK)
    val subject: String,                 // "Toán", "Văn", "Tiếng Anh", ...
    val grade: Int? = null,              // 1..12 or null for mixed/general
    val questionCount: Int,
    val author: String = "",             // GitHub handle / display name
    val license: String = "CC-BY-SA-4.0",
    val description: String = "",
    val tags: List<String> = emptyList(),
    val pathRelativeToRoot: String       // e.g. "packs/toan/thpt-2026-de1.json"
)

/**
 * Full pack content downloaded only when the user opens detail or imports.
 * Note: the question array structure matches what
 * [vn.chambai.feature.pdf.data.QuestionBankRepository.importFromJson]
 * already accepts, so import is a one-liner.
 */
@Serializable
data class PackContent(
    val id: String,
    val title: String,
    val subject: String,
    val author: String = "",
    val license: String = "CC-BY-SA-4.0",
    val updatedAt: String = "",
    val questions: List<PackQuestion> = emptyList()
)

@Serializable
data class PackQuestion(
    val content: String,
    val options: List<String>,
    val correctIndex: Int,
    val difficulty: Int = 3,
    val tags: String = ""
)
