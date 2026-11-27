package dev.audy.app.data

import android.content.ContentUris
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.compose.runtime.Immutable
import dev.audy.app.model.SUPPORTED_AUDIO_EXTENSIONS
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Immutable
data class PickerEntry(
    val name: String,
    val path: String,
    val uri: String,
    val isDir: Boolean,
    val durationMs: Long? = null,
)

/**
 * Scans local folders and MediaStore audio entries off the main thread for the Add-Tracks picker.
 */
class DeviceAudioScanner(private val context: Context) {

    fun defaultStartPath(): String {
        val music = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC)
        if (music != null && music.isDirectory) return music.absolutePath
        return Environment.getExternalStorageDirectory()?.absolutePath ?: "/storage/emulated/0"
    }

    suspend fun listFolder(folderPath: String): Result<List<PickerEntry>> = withContext(Dispatchers.IO) {
        runCatching {
            val normalized = folderPath.trimEnd('/').ifEmpty { "/" }
            val dir = File(normalized)
            val directEntries = if (dir.isDirectory && dir.canRead()) {
                dir.listFiles()?.mapNotNull { file ->
                    val name = file.name
                    if (name.startsWith(".")) return@mapNotNull null
                    if (file.isDirectory) {
                        PickerEntry(
                            name = name,
                            path = file.absolutePath,
                            uri = file.absolutePath,
                            isDir = true,
                        )
                    } else {
                        val ext = file.extension.lowercase()
                        if (ext !in SUPPORTED_AUDIO_EXTENSIONS) return@mapNotNull null
                        PickerEntry(
                            name = name,
                            path = file.absolutePath,
                            uri = file.absolutePath,
                            isDir = false,
                        )
                    }
                }.orEmpty()
            } else {
                emptyList()
            }

            if (directEntries.isNotEmpty()) {
                return@runCatching directEntries.sortedWith(
                    compareBy<PickerEntry> { !it.isDir }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.name }
                )
            }

            // Fallback / virtual folder view via MediaStore so scoped storage always works cleanly.
            queryMediaStoreFolder(normalized)
        }
    }

    private fun queryMediaStoreFolder(folderPath: String): List<PickerEntry> {
        val projection = buildList {
            add(MediaStore.Audio.Media._ID)
            add(MediaStore.Audio.Media.DISPLAY_NAME)
            add(MediaStore.Audio.Media.DURATION)
            @Suppress("DEPRECATION")
            add(MediaStore.Audio.Media.DATA)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.Audio.Media.RELATIVE_PATH)
            }
        }.toTypedArray()

        val prefix = if (folderPath == "/") "/" else "$folderPath/"
        val folders = linkedMapOf<String, PickerEntry>()
        val files = mutableListOf<PickerEntry>()

        context.contentResolver.query(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
            projection,
            null,
            null,
            "${MediaStore.Audio.Media.DISPLAY_NAME} ASC"
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
            val durCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
            @Suppress("DEPRECATION")
            val dataCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATA)

            while (cursor.moveToNext()) {
                val id = cursor.getLong(idCol)
                val displayName = cursor.getString(nameCol) ?: continue
                if (displayName.startsWith(".")) continue
                val ext = displayName.substringAfterLast('.', "").lowercase()
                if (ext !in SUPPORTED_AUDIO_EXTENSIONS) continue

                val rawPath = if (dataCol >= 0) cursor.getString(dataCol) else null
                val itemPath = rawPath ?: "/storage/emulated/0/Music/$displayName"
                if (!itemPath.startsWith(prefix)) continue

                val remainder = itemPath.removePrefix(prefix)
                val slashIdx = remainder.indexOf('/')
                if (slashIdx >= 0) {
                    val subName = remainder.substring(0, slashIdx)
                    if (!subName.startsWith(".")) {
                        val subPath = prefix + subName
                        folders.putIfAbsent(
                            subPath,
                            PickerEntry(name = subName, path = subPath, uri = subPath, isDir = true)
                        )
                    }
                } else {
                    val contentUri = ContentUris.withAppendedId(
                        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                        id
                    ).toString()
                    val durationMs = cursor.getLong(durCol).takeIf { it > 0L }
                    files.add(
                        PickerEntry(
                            name = displayName,
                            path = itemPath,
                            uri = rawPath?.takeIf { File(it).canRead() } ?: contentUri,
                            isDir = false,
                            durationMs = durationMs,
                        )
                    )
                }
            }
        }

        return (folders.values + files).sortedWith(
            compareBy<PickerEntry> { !it.isDir }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.name }
        )
    }
}
