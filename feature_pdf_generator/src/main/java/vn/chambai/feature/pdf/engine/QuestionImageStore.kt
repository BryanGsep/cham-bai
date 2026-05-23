package vn.chambai.feature.pdf.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.File
import java.util.UUID

/**
 * Persistent storage for question-attached images (math/figure crops
 * from DOCX inline drawings or PDF page screenshots).
 *
 * Lives at `context.filesDir/question_images/<uuid>.png`. Image refs in
 * question content use the convention `[IMG:<uuid>]`, so a question's
 * content string is self-describing — no extra schema column.
 *
 * Lifecycle:
 *  - [saveBytes] / [saveBitmap] write a new image, return its uuid.
 *  - [resolve] gives back the absolute path of an existing image.
 *  - [delete] removes one image; [deleteOrphans] sweeps any not in use.
 */
class QuestionImageStore(context: Context) {

    private val dir: File = File(context.filesDir, "question_images").apply { mkdirs() }

    /**
     * Save raw image bytes (already in PNG/JPEG container form) and
     * return its uuid. If the bytes can't be decoded as a bitmap, the
     * file is still written so the caller can resolve it later.
     */
    fun saveBytes(bytes: ByteArray): String {
        val uuid = UUID.randomUUID().toString()
        val file = File(dir, "$uuid.png")
        file.writeBytes(bytes)
        return uuid
    }

    /** Save a freshly rendered bitmap as PNG, return its uuid. */
    fun saveBitmap(bmp: Bitmap, quality: Int = 90): String {
        val uuid = UUID.randomUUID().toString()
        val file = File(dir, "$uuid.png")
        file.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, quality, it) }
        return uuid
    }

    /** Decode the image with the given uuid back to a Bitmap, or null on failure. */
    fun loadBitmap(uuid: String): Bitmap? {
        val file = File(dir, "$uuid.png").takeIf { it.exists() } ?: return null
        return runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull()
    }

    /** Absolute path of the image file, or null when it's been deleted. */
    fun resolve(uuid: String): String? =
        File(dir, "$uuid.png").takeIf { it.exists() }?.absolutePath

    fun delete(uuid: String) {
        File(dir, "$uuid.png").delete()
    }

    /** Delete all image files not in `referenced`. */
    fun deleteOrphans(referenced: Set<String>) {
        dir.listFiles()?.forEach { f ->
            val uuid = f.nameWithoutExtension
            if (uuid !in referenced) f.delete()
        }
    }

    /** Nuke the directory (used by clearAll). */
    fun deleteAll() {
        dir.listFiles()?.forEach { it.delete() }
    }

    companion object {
        /**
         * Extract every image uuid referenced by a question (either as a
         * standard `[IMG:uuid]` placeholder or as the MathType-legacy
         * `[MATHTYPE_LEGACY:uuid]` marker). Used by delete-cleanup so we
         * don't leak WMF/EMF bytes when a question is removed.
         */
        fun extractReferences(vararg fields: String): Set<String> =
            fields.flatMap { f ->
                IMG_PATTERN.findAll(f).map { m -> m.groupValues[1] } +
                    MATHTYPE_LEGACY_PATTERN.findAll(f).map { m -> m.groupValues[1] }
            }.toSet()

        val IMG_PATTERN: Regex = Regex("""\[IMG:([0-9a-fA-F-]{36})]""")
        val MATHTYPE_LEGACY_PATTERN: Regex = Regex("""\[MATHTYPE_LEGACY:([0-9a-fA-F-]{36})]""")
    }
}
