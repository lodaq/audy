package dev.audy.app.data

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class AudioProbe(
    val durationMs: Long?,
    val available: Boolean,
)

/**
 * Probes audio durations off the main thread and caches results per URI
 * so playlist switching and scrolling remain zero-allocation and instant.
 */
class AudioMetadataReader(private val context: Context) {
    private val cache = ConcurrentHashMap<String, AudioProbe>()

    fun cached(uri: String): AudioProbe? = cache[uri]

    suspend fun probe(uri: String): AudioProbe {
        cache[uri]?.let { return it }
        return withContext(Dispatchers.IO) {
            cache[uri]?.let { return@withContext it }
            val result = probeUncached(uri)
            cache[uri] = result
            result
        }
    }

    fun invalidate(uri: String) {
        cache.remove(uri)
    }

    private fun probeUncached(uriString: String): AudioProbe {
        val retriever = MediaMetadataRetriever()
        return try {
            if (uriString.startsWith("content://") || uriString.startsWith("file://")) {
                val parsed = Uri.parse(uriString)
                if (parsed.scheme == "file") {
                    val file = parsed.path?.let(::File)
                    if (file == null || !file.isFile) return AudioProbe(null, false)
                    retriever.setDataSource(file.absolutePath)
                } else {
                    retriever.setDataSource(context, parsed)
                }
            } else {
                val file = File(uriString)
                if (!file.isFile) return AudioProbe(null, false)
                retriever.setDataSource(file.absolutePath)
            }
            val durationStr = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
            val duration = durationStr?.toLongOrNull()?.takeIf { it >= 0L }
            AudioProbe(durationMs = duration, available = true)
        } catch (_: Throwable) {
            AudioProbe(durationMs = null, available = false)
        } finally {
            runCatching { retriever.release() }
        }
    }
}
