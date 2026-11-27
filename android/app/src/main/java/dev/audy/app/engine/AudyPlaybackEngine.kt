package dev.audy.app.engine

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.MoreExecutors
import dev.audy.app.data.M3uCodec
import dev.audy.app.data.PlaylistStore
import dev.audy.app.model.PlaybackState
import dev.audy.app.model.PlayerSnapshot
import dev.audy.app.model.QueueAction
import dev.audy.app.model.QueueLogic
import dev.audy.app.model.RepeatMode
import dev.audy.app.model.TransportPrefs
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Coordinates ExoPlayer, MediaSessionService connection, non-repeating shuffle,
 * repeat modes, and 10-second/lifecycle per-track resume bookmarks.
 */
class AudyPlaybackEngine(
    private val context: Context,
    private val store: PlaylistStore,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var player: ExoPlayer? = null
    private var serviceControllerStarted = false
    private var bookmarkJob: Job? = null
    private var lastBookmarkWriteMs = 0L

    private var currentUri: String? = null
    private var originPlaylist: String? = null
    private var currentTitle: String? = null
    private var visitedUris = mutableSetOf<String>()
    private var prefs: TransportPrefs = store.loadTransportPrefs()

    private val _snapshot = MutableStateFlow(PlayerSnapshot(prefs = prefs))
    val snapshot: StateFlow<PlayerSnapshot> = _snapshot.asStateFlow()

    private val _errorEvents = MutableStateFlow<String?>(null)
    val errorEvents: StateFlow<String?> = _errorEvents.asStateFlow()

    fun consumeError() {
        _errorEvents.value = null
    }

    @Synchronized
    fun getOrCreatePlayer(): ExoPlayer {
        player?.let { return it }
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        val exo = ExoPlayer.Builder(context)
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .build()
        exo.volume = prefs.volume / 100f
        exo.addListener(playerListener)
        player = exo
        return exo
    }

    fun releasePlayer() {
        bookmarkJob?.cancel()
        bookmarkJob = null
        saveCurrentBookmark(force = true)
        player?.let {
            it.removeListener(playerListener)
            it.release()
        }
        player = null
        serviceControllerStarted = false
        currentUri = null
        originPlaylist = null
        currentTitle = null
        visitedUris.clear()
        emitSnapshot()
    }

    private fun ensureServiceConnected() {
        if (serviceControllerStarted) return
        serviceControllerStarted = true
        val token = SessionToken(context, ComponentName(context, AudyPlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        future.addListener({
            runCatching { future.get() }
        }, MoreExecutors.directExecutor())
    }

    fun playTrack(uri: String, playlistName: String?, resumeBookmark: Boolean = true) {
        val exo = getOrCreatePlayer()
        ensureServiceConnected()

        if (uri == currentUri && playlistName == originPlaylist && exo.playbackState != Player.STATE_IDLE) {
            if (exo.isPlaying) {
                exo.pause()
                saveCurrentBookmark(force = true)
            } else {
                if (exo.playbackState == Player.STATE_ENDED) {
                    exo.seekTo(0L)
                }
                exo.play()
            }
            emitSnapshot()
            return
        }

        saveCurrentBookmark(force = true)
        visitedUris.clear()
        visitedUris.add(uri)
        loadAndPlay(uri = uri, playlistName = playlistName, resumeBookmark = resumeBookmark)
    }

    fun playAll(playlistName: String) {
        scope.launch {
            val first = withContext(Dispatchers.IO) {
                store.readTracks(playlistName).firstOrNull()
            } ?: return@launch
            val exo = getOrCreatePlayer()
            ensureServiceConnected()
            saveCurrentBookmark(force = true)
            visitedUris.clear()
            visitedUris.add(first.uri)
            loadAndPlay(uri = first.uri, playlistName = playlistName, resumeBookmark = false)
            exo.play()
        }
    }

    fun togglePlayPause(activePlaylist: String?) {
        val exo = player
        if (currentUri != null && exo != null && exo.playbackState != Player.STATE_IDLE) {
            if (exo.isPlaying) {
                exo.pause()
                saveCurrentBookmark(force = true)
            } else {
                if (exo.playbackState == Player.STATE_ENDED) {
                    exo.seekTo(0L)
                }
                exo.play()
            }
            emitSnapshot()
            return
        }
        val playlist = activePlaylist ?: return
        scope.launch {
            val first = withContext(Dispatchers.IO) {
                store.readTracks(playlist).firstOrNull()
            } ?: return@launch
            playTrack(first.uri, playlist, resumeBookmark = true)
        }
    }

    fun pauseFromSystem() {
        player?.let {
            if (it.isPlaying) {
                it.pause()
                saveCurrentBookmark(force = true)
                emitSnapshot()
            }
        }
    }

    fun previous() {
        advanceQueue(QueueAction.PREV)
    }

    fun next() {
        advanceQueue(QueueAction.NEXT)
    }

    fun seekTo(positionMs: Long) {
        val exo = player ?: return
        val clamped = positionMs.coerceAtLeast(0L)
        exo.seekTo(clamped)
        emitSnapshot(overridePositionMs = clamped)
    }

    fun setVolume(volumePercent: Int) {
        val clamped = volumePercent.coerceIn(0, 100)
        prefs = prefs.copy(volume = clamped)
        player?.volume = clamped / 100f
        scope.launch(Dispatchers.IO) { store.saveTransportPrefs(prefs) }
        emitSnapshot()
    }

    fun toggleShuffle() {
        prefs = prefs.copy(shuffle = !prefs.shuffle)
        scope.launch(Dispatchers.IO) { store.saveTransportPrefs(prefs) }
        emitSnapshot()
    }

    fun cycleRepeat() {
        prefs = prefs.copy(repeat = prefs.repeat.next())
        scope.launch(Dispatchers.IO) { store.saveTransportPrefs(prefs) }
        emitSnapshot()
    }

    fun onPlaylistRenamed(oldName: String, newName: String) {
        if (originPlaylist == oldName) {
            originPlaylist = newName
            emitSnapshot()
        }
    }

    fun onPlaylistDeleted(name: String) {
        if (originPlaylist == name) {
            stopPlayback()
        }
    }

    fun onTrackRemoved(uri: String, playlistName: String) {
        if (currentUri == uri && originPlaylist == playlistName) {
            stopPlayback()
        }
    }

    fun onTrackRenamed(uri: String, playlistName: String, newTitle: String) {
        if (currentUri == uri && originPlaylist == playlistName) {
            currentTitle = newTitle
            emitSnapshot()
        }
    }

    fun stopPlayback() {
        saveCurrentBookmark(force = true)
        player?.stop()
        player?.clearMediaItems()
        currentUri = null
        originPlaylist = null
        currentTitle = null
        visitedUris.clear()
        bookmarkJob?.cancel()
        bookmarkJob = null
        emitSnapshot()
    }

    fun currentPositionMs(): Long = player?.currentPosition?.coerceAtLeast(0L) ?: 0L

    private fun loadAndPlay(uri: String, playlistName: String?, resumeBookmark: Boolean) {
        val exo = getOrCreatePlayer()
        scope.launch {
            val (resolvedTitle, startPosMs, playableUri) = withContext(Dispatchers.IO) {
                val entries = playlistName?.let { store.readTracks(it) }.orEmpty()
                val title = entries.firstOrNull { it.uri == uri }?.customTitle
                    ?: M3uCodec.defaultTitleForUri(uri)
                val bookmark = if (resumeBookmark) store.getBookmark(uri) else 0L
                val resolvedUri = resolvePlayableUri(uri)
                Triple(title, bookmark, resolvedUri)
            }

            if (playableUri == null) {
                _errorEvents.value = "Audio file is unavailable: ${M3uCodec.defaultTitleForUri(uri)}"
                return@launch
            }

            currentUri = uri
            originPlaylist = playlistName
            currentTitle = resolvedTitle
            lastBookmarkWriteMs = System.currentTimeMillis()

            val metadata = MediaMetadata.Builder()
                .setTitle(resolvedTitle)
                .setAlbumTitle(playlistName ?: "audy")
                .build()
            val item = MediaItem.Builder()
                .setUri(playableUri)
                .setMediaId(uri)
                .setMediaMetadata(metadata)
                .build()

            exo.setMediaItem(item, startPosMs)
            exo.prepare()
            exo.volume = prefs.volume / 100f
            exo.play()
            startBookmarkTicker()
            emitSnapshot(overridePositionMs = startPosMs)
        }
    }

    private fun resolvePlayableUri(uri: String): Uri? {
        return if (uri.startsWith("content://") || uri.startsWith("file://")) {
            Uri.parse(uri)
        } else {
            val file = File(uri)
            if (file.isFile) Uri.fromFile(file) else null
        }
    }

    private fun advanceQueue(action: QueueAction) {
        val current = currentUri ?: return
        val playlistName = originPlaylist
        val elapsedMs = player?.currentPosition?.coerceAtLeast(0L) ?: 0L
        scope.launch {
            val catalog = withContext(Dispatchers.IO) {
                playlistName?.let { store.readTracks(it).map { entry -> entry.uri } }
                    ?.ifEmpty { listOf(current) }
                    ?: listOf(current)
            }
            val transition = QueueLogic.nextTarget(
                tracks = catalog,
                current = current,
                action = action,
                elapsedMs = elapsedMs,
                repeat = prefs.repeat,
                shuffle = prefs.shuffle,
                visited = visitedUris,
            )
            visitedUris = transition.updatedVisited.toMutableSet()

            if (action == QueueAction.END) {
                withContext(Dispatchers.IO) { store.clearBookmark(current) }
            } else {
                saveCurrentBookmark(force = true)
            }

            val next = transition.nextUri
            if (next == null) {
                stopPlayback()
                return@launch
            }
            if (next == current) {
                player?.seekTo(0L)
                player?.play()
                emitSnapshot(overridePositionMs = 0L)
            } else {
                loadAndPlay(uri = next, playlistName = playlistName, resumeBookmark = false)
            }
        }
    }

    private fun startBookmarkTicker() {
        bookmarkJob?.cancel()
        bookmarkJob = scope.launch {
            while (isActive) {
                delay(1000L)
                val exo = player ?: continue
                if (exo.isPlaying && currentUri != null) {
                    val now = System.currentTimeMillis()
                    if (now - lastBookmarkWriteMs >= 10_000L) {
                        saveCurrentBookmark(force = false)
                    }
                    emitSnapshot()
                }
            }
        }
    }

    private fun saveCurrentBookmark(force: Boolean) {
        val uri = currentUri ?: return
        val exo = player ?: return
        if (exo.playbackState == Player.STATE_ENDED) return
        val pos = exo.currentPosition.coerceAtLeast(0L)
        if (!force && pos <= 0L) return
        lastBookmarkWriteMs = System.currentTimeMillis()
        scope.launch(Dispatchers.IO) {
            store.saveBookmark(uri, pos)
        }
    }

    private fun emitSnapshot(overridePositionMs: Long? = null) {
        val exo = player
        val state = when {
            currentUri == null || exo == null || exo.playbackState == Player.STATE_IDLE -> PlaybackState.STOPPED
            exo.isPlaying || (exo.playWhenReady && exo.playbackState == Player.STATE_BUFFERING) -> PlaybackState.PLAYING
            else -> PlaybackState.PAUSED
        }
        val duration = exo?.duration?.takeIf { it != C.TIME_UNSET && it > 0L } ?: 0L
        val pos = overridePositionMs ?: exo?.currentPosition?.coerceAtLeast(0L) ?: 0L
        _snapshot.update {
            PlayerSnapshot(
                state = state,
                currentUri = currentUri,
                originPlaylist = originPlaylist,
                title = currentTitle,
                positionMs = pos,
                durationMs = duration,
                prefs = prefs,
            )
        }
    }

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (!isPlaying && player?.playbackState != Player.STATE_ENDED) {
                saveCurrentBookmark(force = false)
            }
            emitSnapshot()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_ENDED) {
                advanceQueue(QueueAction.END)
            } else {
                emitSnapshot()
            }
        }

        override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
            _errorEvents.value = error.localizedMessage ?: "Could not play audio track"
            emitSnapshot()
        }
    }
}
