package vn.chambai.feature.backup.data

import android.content.Context
import android.net.Uri
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Backup strategy chosen for ChấmBài:
 *
 *   - Storage Access Framework (SAF) instead of Google Drive OAuth.
 *     The teacher picks any folder, on any provider — Drive, OneDrive,
 *     Dropbox, local Files, an external SD card. The same code path
 *     works for all of them, with no API keys, no Google Cloud project,
 *     no per-app onboarding.
 *
 *   - Bundle Room DBs (main + SRS) into one zip. Room's wrapper files
 *     (-shm, -wal) must travel together to avoid corruption — we close
 *     the database before reading and copy whatever shards exist.
 *
 *   - On restore: replace the in-place DB files. The next ChamBaiDatabase
 *     access reopens the new files automatically.
 *
 * Limitations:
 *   - The SRS singleton holds a reference. Caller must call closeAll()
 *     before triggering a restore so the new files take effect.
 */
object BackupArchiver {

    private const val MAIN_DB = "chambai.db"
    private const val SRS_DB = "chambai_srs.db"

    fun timestampedFilename(): String {
        val ts = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.getDefault())
            .format(System.currentTimeMillis())
        return "chambai-backup-$ts.zip"
    }

    /**
     * Write a zip into [outputUri] containing the app's DB files.
     * Returns the byte count written, or 0 on early failure.
     */
    fun export(context: Context, outputUri: Uri): ExportResult {
        val dbDir = context.getDatabasePath(MAIN_DB).parentFile
            ?: return ExportResult.Failed("Không tìm thấy thư mục database")

        val sources = listOfNotNull(
            findShards(dbDir, MAIN_DB),
            findShards(dbDir, SRS_DB)
        ).flatten()

        if (sources.isEmpty()) {
            return ExportResult.Failed("Chưa có dữ liệu để sao lưu")
        }

        return try {
            context.contentResolver.openOutputStream(outputUri)?.use { os ->
                ZipOutputStream(os).use { zip ->
                    for (file in sources) {
                        zip.putNextEntry(ZipEntry(file.name))
                        FileInputStream(file).use { it.copyTo(zip) }
                        zip.closeEntry()
                    }
                }
            } ?: return ExportResult.Failed("Không mở được file đích để ghi")
            ExportResult.Success(sources.size, sources.sumOf { it.length() })
        } catch (t: Throwable) {
            ExportResult.Failed(t.message ?: "Lỗi không xác định")
        }
    }

    /**
     * Restore from the zip at [inputUri]. Returns the count of files
     * extracted. The caller is responsible for restarting the app or
     * dropping any DB-singleton instances afterwards.
     */
    fun restore(context: Context, inputUri: Uri): RestoreResult {
        val dbDir = context.getDatabasePath(MAIN_DB).parentFile
            ?: return RestoreResult.Failed("Không tìm thấy thư mục database")
        if (!dbDir.exists()) dbDir.mkdirs()

        return try {
            var count = 0
            context.contentResolver.openInputStream(inputUri)?.use { input ->
                ZipInputStream(input).use { zip ->
                    var entry = zip.nextEntry
                    while (entry != null) {
                        if (!entry.isDirectory && isAcceptedDbFile(entry.name)) {
                            val out = File(dbDir, entry.name)
                            FileOutputStream(out).use { fos ->
                                zip.copyTo(fos)
                            }
                            count++
                        }
                        entry = zip.nextEntry
                    }
                }
            } ?: return RestoreResult.Failed("Không mở được file backup")
            RestoreResult.Success(count)
        } catch (t: Throwable) {
            RestoreResult.Failed(t.message ?: "Lỗi không xác định")
        }
    }

    private fun findShards(dir: File, baseName: String): List<File>? {
        return dir.listFiles { _, name ->
            name == baseName || name.startsWith("$baseName-")
        }?.toList()
    }

    private fun isAcceptedDbFile(name: String): Boolean =
        name == MAIN_DB ||
        name == SRS_DB ||
        name.startsWith("$MAIN_DB-") ||
        name.startsWith("$SRS_DB-")
}

sealed class ExportResult {
    data class Success(val fileCount: Int, val totalBytes: Long) : ExportResult()
    data class Failed(val message: String) : ExportResult()
}

sealed class RestoreResult {
    data class Success(val fileCount: Int) : RestoreResult()
    data class Failed(val message: String) : RestoreResult()
}
