package dev.audy.app.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import dev.audy.app.AppContainer
import dev.audy.app.data.M3uCodec
import dev.audy.app.data.M3uEntry
import dev.audy.app.data.PickerEntry
import dev.audy.app.model.PlayerSnapshot
import dev.audy.app.model.Playlist
import dev.audy.app.model.SUPPORTED_AUDIO_EXTENSIONS
import dev.audy.app.model.Track
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Immutable
data class PickerUiState(
    val currentDir: String,
    val entries: List<PickerEntry> = emptyList(),
    val selectedUris: Set<String> = emptySet(),
    val query: String = "",
    val loading: Boolean = false,
    val error: String? = null,
)

@Immutable
data class AudyUiState(
    val playlists: List<Playlist> = emptyList(),
    val selectedPlaylist: String? = null,
    val tracks: List<Track> = emptyList(),
    val totalDurationMs: Long? = null,
    val sidebarCollapsed: Boolean = false,
    val editingPlaylistName: Boolean = false,
    val editingTrackUri: String? = null,
    val pendingDeletePlaylist: String? = null,
    val picker: PickerUiState? = null,
    val errorMessage: String? = null,
)

class AudyViewModel(
    private val appContext: Context,
    private val container: AppContainer,
) : ViewModel() {

    private val store = container.playlistStore
    private val metadataReader = container.metadataReader
    private val audioScanner = container.audioScanner
    private val engine = container.playbackEngine

    val playerSnapshot: StateFlow<PlayerSnapshot> = engine.snapshot

    private val _uiState = MutableStateFlow(AudyUiState())
    val uiState: StateFlow<AudyUiState> = _uiState.asStateFlow()

    private var probeJob: Job? = null
    private var scanGeneration = 0

    init {
        viewModelScope.launch {
            engine.errorEvents.collect { err ->
                if (err != null) {
                    _uiState.update { it.copy(errorMessage = err) }
                    engine.consumeError()
                }
            }
        }
        loadInitial()
    }

    private fun loadInitial() {
        viewModelScope.launch {
            val (playlists, selected, tracks) = withContext(Dispatchers.IO) {
                val active = store.ensureInitialized()
                val all = store.listPlaylists()
                val entries = store.readTracks(active).toTracks()
                Triple(all, active, entries)
            }
            _uiState.update {
                it.copy(
                    playlists = playlists,
                    selectedPlaylist = selected,
                    tracks = tracks,
                    totalDurationMs = computeTotalDuration(tracks),
                )
            }
            probeDurations(tracks)
        }
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    fun toggleSidebar() {
        _uiState.update { it.copy(sidebarCollapsed = !it.sidebarCollapsed) }
    }

    fun selectPlaylist(name: String) {
        viewModelScope.launch {
            val tracks = withContext(Dispatchers.IO) {
                store.saveShown(name)
                store.readTracks(name).toTracks()
            }
            _uiState.update {
                it.copy(
                    selectedPlaylist = name,
                    tracks = tracks,
                    totalDurationMs = computeTotalDuration(tracks),
                    editingPlaylistName = false,
                    editingTrackUri = null,
                )
            }
            probeDurations(tracks)
        }
    }

    fun createPlaylist() {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val name = store.createPlaylist()
                    val playlists = store.listPlaylists()
                    name to playlists
                }
            }
            result.onSuccess { (name, playlists) ->
                _uiState.update {
                    it.copy(
                        playlists = playlists,
                        selectedPlaylist = name,
                        tracks = emptyList(),
                        totalDurationMs = 0L,
                        editingPlaylistName = true,
                        editingTrackUri = null,
                    )
                }
            }.onFailure { err ->
                _uiState.update { it.copy(errorMessage = err.message) }
            }
        }
    }

    fun startRenamePlaylist() {
        if (_uiState.value.selectedPlaylist == null) return
        _uiState.update { it.copy(editingPlaylistName = true, editingTrackUri = null) }
    }

    fun cancelRenamePlaylist() {
        _uiState.update { it.copy(editingPlaylistName = false) }
    }

    fun commitRenamePlaylist(rawName: String) {
        val current = _uiState.value.selectedPlaylist ?: return
        val trimmed = rawName.trim()
        if (trimmed.isEmpty() || trimmed == current) {
            _uiState.update { it.copy(editingPlaylistName = false) }
            return
        }
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val renamed = store.renamePlaylist(current, trimmed)
                    val playlists = store.listPlaylists()
                    renamed to playlists
                }
            }
            result.onSuccess { (renamed, playlists) ->
                engine.onPlaylistRenamed(current, renamed)
                _uiState.update {
                    it.copy(
                        playlists = playlists,
                        selectedPlaylist = renamed,
                        editingPlaylistName = false,
                    )
                }
            }.onFailure { err ->
                _uiState.update { it.copy(errorMessage = err.message) }
            }
        }
    }

    fun movePlaylist(fromIndex: Int, toIndex: Int) {
        val list = _uiState.value.playlists
        if (fromIndex !in list.indices || toIndex !in list.indices || fromIndex == toIndex) return
        val updated = list.toMutableList().apply {
            add(toIndex, removeAt(fromIndex))
        }
        _uiState.update { it.copy(playlists = updated) }
        viewModelScope.launch(Dispatchers.IO) {
            store.saveOrder(updated.map { it.name })
        }
    }

    fun requestDeletePlaylist() {
        val current = _uiState.value.selectedPlaylist ?: return
        if (_uiState.value.playlists.size <= 1) return
        _uiState.update { it.copy(pendingDeletePlaylist = current) }
    }

    fun dismissDeletePlaylist() {
        _uiState.update { it.copy(pendingDeletePlaylist = null) }
    }

    fun confirmDeletePlaylist() {
        val target = _uiState.value.pendingDeletePlaylist ?: return
        viewModelScope.launch {
            val (playlists, nextSelected, tracks) = withContext(Dispatchers.IO) {
                store.deletePlaylist(target)
                val all = store.listPlaylists()
                val next = store.loadShown()?.takeIf { name -> all.any { it.name == name } }
                    ?: all.firstOrNull()?.name
                val entries = next?.let { store.readTracks(it).toTracks() }.orEmpty()
                Triple(all, next, entries)
            }
            engine.onPlaylistDeleted(target)
            _uiState.update {
                it.copy(
                    playlists = playlists,
                    selectedPlaylist = nextSelected,
                    tracks = tracks,
                    totalDurationMs = computeTotalDuration(tracks),
                    pendingDeletePlaylist = null,
                    editingPlaylistName = false,
                )
            }
            probeDurations(tracks)
        }
    }

    fun playOrToggleTrack(uri: String) {
        val playlist = _uiState.value.selectedPlaylist ?: return
        engine.playTrack(uri = uri, playlistName = playlist, resumeBookmark = true)
    }

    fun playAll() {
        val playlist = _uiState.value.selectedPlaylist ?: return
        engine.playAll(playlist)
    }

    fun togglePlayPause() {
        engine.togglePlayPause(_uiState.value.selectedPlaylist)
    }

    fun previous() = engine.previous()

    fun next() = engine.next()

    fun seekTo(positionMs: Long) = engine.seekTo(positionMs)

    fun setVolume(volumePercent: Int) = engine.setVolume(volumePercent)

    fun toggleShuffle() = engine.toggleShuffle()

    fun cycleRepeat() = engine.cycleRepeat()

    fun moveTrack(fromIndex: Int, toIndex: Int) {
        val playlist = _uiState.value.selectedPlaylist ?: return
        val current = _uiState.value.tracks
        if (fromIndex !in current.indices || toIndex !in current.indices || fromIndex == toIndex) return
        val updated = current.toMutableList().apply {
            add(toIndex, removeAt(fromIndex))
        }
        _uiState.update { it.copy(tracks = updated) }
        viewModelScope.launch(Dispatchers.IO) {
            store.saveTracks(playlist, updated.toM3uEntries())
        }
    }

    fun startRenameTrack(uri: String) {
        _uiState.update { it.copy(editingTrackUri = uri, editingPlaylistName = false) }
    }

    fun cancelRenameTrack() {
        _uiState.update { it.copy(editingTrackUri = null) }
    }

    fun commitRenameTrack(uri: String, rawTitle: String) {
        val playlist = _uiState.value.selectedPlaylist ?: return
        val title = rawTitle.trim()
        if (title.isEmpty() || title.any { it.code < 32 }) {
            _uiState.update { it.copy(errorMessage = "Enter a single-line track title.") }
            return
        }
        val updated = _uiState.value.tracks.map { track ->
            if (track.uri == uri) track.copy(title = title, hasCustomTitle = true) else track
        }
        _uiState.update { it.copy(tracks = updated, editingTrackUri = null) }
        engine.onTrackRenamed(uri, playlist, title)
        viewModelScope.launch(Dispatchers.IO) {
            store.saveTracks(playlist, updated.toM3uEntries())
        }
    }

    fun removeTrack(uri: String) {
        val playlist = _uiState.value.selectedPlaylist ?: return
        val updated = _uiState.value.tracks.filterNot { it.uri == uri }
        _uiState.update { state ->
            state.copy(
                tracks = updated,
                totalDurationMs = computeTotalDuration(updated),
                playlists = state.playlists.map { pl ->
                    if (pl.name == playlist) pl.copy(trackCount = updated.size) else pl
                },
                editingTrackUri = if (state.editingTrackUri == uri) null else state.editingTrackUri,
            )
        }
        engine.onTrackRemoved(uri, playlist)
        viewModelScope.launch(Dispatchers.IO) {
            store.saveTracks(playlist, updated.toM3uEntries())
        }
    }

    fun openPicker() {
        val startDir = audioScanner.defaultStartPath()
        _uiState.update { it.copy(picker = PickerUiState(currentDir = startDir, loading = true)) }
        navigatePicker(startDir)
    }

    fun refreshPicker() {
        val dir = _uiState.value.picker?.currentDir ?: return
        navigatePicker(dir)
    }

    fun closePicker() {
        _uiState.update { it.copy(picker = null) }
    }

    fun navigatePicker(folderPath: String) {
        val clean = folderPath.trim().ifEmpty { "/" }
        _uiState.update { state ->
            val current = state.picker ?: PickerUiState(currentDir = clean)
            state.copy(picker = current.copy(currentDir = clean, loading = true, error = null))
        }
        viewModelScope.launch {
            val result = audioScanner.listFolder(clean)
            _uiState.update { state ->
                val picker = state.picker ?: return@update state
                result.fold(
                    onSuccess = { entries ->
                        state.copy(
                            picker = picker.copy(
                                currentDir = clean,
                                entries = entries,
                                query = "",
                                loading = false,
                                error = null,
                            )
                        )
                    },
                    onFailure = { err ->
                        state.copy(
                            picker = picker.copy(
                                loading = false,
                                error = err.message ?: "Could not open folder",
                            )
                        )
                    },
                )
            }
        }
    }

    fun navigatePickerUp() {
        val current = _uiState.value.picker?.currentDir ?: return
        val parent = File(current).parent ?: "/"
        navigatePicker(parent)
    }

    fun updatePickerQuery(query: String) {
        _uiState.update { state ->
            val picker = state.picker ?: return@update state
            state.copy(picker = picker.copy(query = query))
        }
    }

    fun togglePickerSelection(uri: String) {
        _uiState.update { state ->
            val picker = state.picker ?: return@update state
            val next = if (uri in picker.selectedUris) {
                picker.selectedUris - uri
            } else {
                picker.selectedUris + uri
            }
            state.copy(picker = picker.copy(selectedUris = next))
        }
    }

    fun clearPickerSelection() {
        _uiState.update { state ->
            val picker = state.picker ?: return@update state
            state.copy(picker = picker.copy(selectedUris = emptySet()))
        }
    }

    fun addPickedTracks() {
        val picker = _uiState.value.picker ?: return
        if (picker.selectedUris.isEmpty()) return
        appendUrisToSelectedPlaylist(picker.selectedUris.sorted())
        _uiState.update { it.copy(picker = null) }
    }

    fun addSystemDocumentUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val resolved = withContext(Dispatchers.IO) {
                uris.mapNotNull { uri ->
                    runCatching {
                        appContext.contentResolver.takePersistableUriPermission(
                            uri,
                            Intent.FLAG_GRANT_READ_URI_PERMISSION,
                        )
                    }
                    val displayName = resolveDocumentDisplayName(uri)
                    val ext = displayName?.substringAfterLast('.', "")?.lowercase()
                    if (ext != null && ext.isNotEmpty() && ext !in SUPPORTED_AUDIO_EXTENSIONS) {
                        return@mapNotNull null
                    }
                    val title = displayName?.substringBeforeLast('.')?.takeIf { it.isNotBlank() }
                    M3uEntry(uri = uri.toString(), customTitle = title)
                }
            }
            appendEntriesToSelectedPlaylist(resolved)
            _uiState.update { it.copy(picker = null) }
        }
    }

    private fun resolveDocumentDisplayName(uri: Uri): String? {
        appContext.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) return cursor.getString(idx)
                }
            }
        return uri.lastPathSegment
    }

    private fun appendUrisToSelectedPlaylist(uris: List<String>) {
        appendEntriesToSelectedPlaylist(uris.map { M3uEntry(uri = it, customTitle = null) })
    }

    private fun appendEntriesToSelectedPlaylist(newEntries: List<M3uEntry>) {
        val playlist = _uiState.value.selectedPlaylist ?: return
        if (newEntries.isEmpty()) return
        viewModelScope.launch {
            val updated = withContext(Dispatchers.IO) {
                val existing = store.readTracks(playlist)
                val seen = existing.mapTo(HashSet()) { it.uri }
                val merged = existing.toMutableList()
                for (entry in newEntries) {
                    if (seen.add(entry.uri)) {
                        merged.add(entry)
                    }
                }
                store.saveTracks(playlist, merged)
                merged.toTracks()
            }
            _uiState.update { state ->
                state.copy(
                    tracks = updated,
                    totalDurationMs = computeTotalDuration(updated),
                    playlists = state.playlists.map { pl ->
                        if (pl.name == playlist) pl.copy(trackCount = updated.size) else pl
                    },
                )
            }
            probeDurations(updated)
        }
    }

    private fun probeDurations(tracks: List<Track>) {
        probeJob?.cancel()
        val generation = ++scanGeneration
        if (tracks.isEmpty()) return
        probeJob = viewModelScope.launch {
            for (track in tracks) {
                if (generation != scanGeneration) return@launch
                if (track.durationMs != null && track.isAvailable) continue
                val probe = metadataReader.probe(track.uri)
                if (generation != scanGeneration) return@launch
                _uiState.update { state ->
                    val updated = state.tracks.map { current ->
                        if (current.uri == track.uri) {
                            current.copy(durationMs = probe.durationMs, isAvailable = probe.available)
                        } else {
                            current
                        }
                    }
                    state.copy(
                        tracks = updated,
                        totalDurationMs = computeTotalDuration(updated),
                    )
                }
            }
        }
    }

    private fun List<M3uEntry>.toTracks(): List<Track> = map { entry ->
        val cached = metadataReader.cached(entry.uri)
        Track(
            uri = entry.uri,
            title = entry.customTitle ?: M3uCodec.defaultTitleForUri(entry.uri),
            hasCustomTitle = !entry.customTitle.isNullOrBlank(),
            durationMs = cached?.durationMs,
            isAvailable = cached?.available ?: true,
        )
    }

    private fun List<Track>.toM3uEntries(): List<M3uEntry> = map { track ->
        M3uEntry(
            uri = track.uri,
            customTitle = if (track.hasCustomTitle) track.title else null,
        )
    }

    private fun computeTotalDuration(tracks: List<Track>): Long? {
        if (tracks.isEmpty()) return 0L
        var sum = 0L
        for (track in tracks) {
            val dur = track.durationMs ?: return null
            sum += dur
        }
        return sum
    }

    class Factory(
        private val context: Context,
        private val container: AppContainer,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return AudyViewModel(context.applicationContext, container) as T
        }
    }
}
