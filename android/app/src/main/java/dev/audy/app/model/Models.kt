package dev.audy.app.model

import androidx.compose.runtime.Immutable

val SUPPORTED_AUDIO_EXTENSIONS = setOf(
    "mp3", "flac", "ogg", "opus", "wav", "m4a", "aac", "wma", "aiff", "alac"
)

@Immutable
data class Track(
    val uri: String,
    val title: String,
    val hasCustomTitle: Boolean = false,
    val durationMs: Long? = null,
    val isAvailable: Boolean = true,
)

@Immutable
data class Playlist(
    val name: String,
    val trackCount: Int,
)

enum class RepeatMode(val wireValue: String, val label: String) {
    OFF("off", "Off"),
    ALL("all", "All tracks"),
    ONE("one", "Current track");

    fun next(): RepeatMode = when (this) {
        OFF -> ALL
        ALL -> ONE
        ONE -> OFF
    }

    companion object {
        fun fromWire(value: String?): RepeatMode =
            entries.firstOrNull { it.wireValue == value } ?: OFF
    }
}

@Immutable
data class TransportPrefs(
    val volume: Int = 100,
    val repeat: RepeatMode = RepeatMode.OFF,
    val shuffle: Boolean = false,
)

enum class PlaybackState {
    STOPPED,
    PLAYING,
    PAUSED,
}

@Immutable
data class PlayerSnapshot(
    val state: PlaybackState = PlaybackState.STOPPED,
    val currentUri: String? = null,
    val originPlaylist: String? = null,
    val title: String? = null,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val prefs: TransportPrefs = TransportPrefs(),
)

enum class QueueAction {
    PREV,
    NEXT,
    END,
}

data class QueueTransition(
    val nextUri: String?,
    val updatedVisited: Set<String>,
)

object QueueLogic {
    /**
     * Resolves the next track URI using non-repeating shuffle cycles, repeat modes,
     * and the 3-second restart threshold on Previous.
     */
    fun nextTarget(
        tracks: List<String>,
        current: String,
        action: QueueAction,
        elapsedMs: Long,
        repeat: RepeatMode,
        shuffle: Boolean,
        visited: Set<String>,
        pickRandom: (List<String>) -> String = { it.random() },
    ): QueueTransition {
        val index = tracks.indexOf(current)
        if (index < 0) return QueueTransition(null, visited)

        if (action == QueueAction.PREV) {
            val target = if (elapsedMs > 3000L || index == 0) current else tracks[index - 1]
            return QueueTransition(target, visited + target)
        }

        if (action == QueueAction.END && repeat == RepeatMode.ONE) {
            return QueueTransition(current, visited + current)
        }

        if (shuffle) {
            var nextVisited = visited
            var remaining = tracks.filter { it !in nextVisited && it != current }
            if (remaining.isEmpty() && repeat == RepeatMode.ALL) {
                nextVisited = emptySet()
                remaining = tracks.filter { it != current }.ifEmpty { listOf(current) }
            }
            val target = if (remaining.isNotEmpty()) pickRandom(remaining) else null
            return QueueTransition(
                nextUri = target,
                updatedVisited = if (target != null) nextVisited + target else nextVisited,
            )
        }

        val target = when {
            index + 1 < tracks.size -> tracks[index + 1]
            repeat == RepeatMode.ALL -> tracks.firstOrNull()
            else -> null
        }
        return QueueTransition(
            nextUri = target,
            updatedVisited = if (target != null) visited + target else visited,
        )
    }
}

fun formatDuration(ms: Long?): String {
    if (ms == null || ms < 0L) return "–"
    val totalSeconds = ms / 1000L
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        "%d:%02d:%02d".format(hours, minutes, seconds)
    } else {
        "%d:%02d".format(minutes, seconds)
    }
}
