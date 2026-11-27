package dev.audy.app.data

import dev.audy.app.model.Playlist
import dev.audy.app.model.RepeatMode
import dev.audy.app.model.TransportPrefs
import java.io.File
import java.security.MessageDigest
import org.json.JSONArray
import org.json.JSONObject

/**
 * Local-first M3U playlist, order sidecar, transport preferences, and bookmark store.
 * Mirrors the Noctalia storage layout under a single root directory.
 */
class PlaylistStore(private val rootDir: File) {
    private val positionsDir = File(rootDir, ".positions")
    private val shownFile = File(rootDir, ".shown")
    private val orderFile = File(rootDir, ".order.json")
    private val transportFile = File(rootDir, ".transport.json")

    @Synchronized
    fun ensureInitialized(): String {
        rootDir.mkdirs()
        val existing = listM3uFiles()
        if (existing.isEmpty()) {
            atomicWrite(playlistFile("Favorites"), "")
            saveShown("Favorites")
            return "Favorites"
        }
        val names = listPlaylists().map { it.name }
        val shown = loadShown()
        return if (shown != null && shown in names) shown else names.first()
    }

    @Synchronized
    fun listPlaylists(): List<Playlist> {
        rootDir.mkdirs()
        val files = listM3uFiles()
        val byName = files.associateBy { it.nameWithoutExtension }
        val savedOrder = loadOrder()
        val orderedNames = buildList {
            for (name in savedOrder) {
                if (name in byName && name !in this) add(name)
            }
            byName.keys
                .filter { it !in this }
                .sortedWith(String.CASE_INSENSITIVE_ORDER)
                .forEach { add(it) }
        }
        return orderedNames.map { name ->
            val entries = readTracks(name)
            Playlist(name = name, trackCount = entries.size)
        }
    }

    @Synchronized
    fun readTracks(playlistName: String): List<M3uEntry> {
        val file = playlistFile(playlistName)
        if (!file.isFile) return emptyList()
        return M3uCodec.parse(file.readText())
    }

    @Synchronized
    fun saveTracks(playlistName: String, entries: List<M3uEntry>) {
        rootDir.mkdirs()
        atomicWrite(playlistFile(playlistName), M3uCodec.serialize(entries))
    }

    @Synchronized
    fun createPlaylist(requestedName: String? = null): String {
        rootDir.mkdirs()
        val name = if (requestedName != null) {
            validatePlaylistName(requestedName)
            if (playlistFile(requestedName).exists()) {
                throw IllegalArgumentException("A playlist with that name already exists.")
            }
            requestedName
        } else {
            nextDefaultName()
        }
        atomicWrite(playlistFile(name), "")
        val currentOrder = listPlaylists().map { it.name }.toMutableList()
        if (name !in currentOrder) currentOrder.add(name)
        saveOrder(currentOrder)
        saveShown(name)
        return name
    }

    @Synchronized
    fun renamePlaylist(oldName: String, rawNewName: String): String {
        val newName = rawNewName.trim()
        validatePlaylistName(newName)
        if (newName == oldName) return oldName
        val oldFile = playlistFile(oldName)
        val newFile = playlistFile(newName)
        if (!oldFile.exists()) throw IllegalArgumentException("Playlist not found.")
        if (newFile.exists()) throw IllegalArgumentException("A playlist with that name already exists.")
        if (!oldFile.renameTo(newFile)) {
            throw IllegalStateException("Could not rename playlist.")
        }
        val order = loadOrder().map { if (it == oldName) newName else it }
        if (order.isNotEmpty()) saveOrder(order)
        if (loadShown() == oldName) saveShown(newName)
        return newName
    }

    @Synchronized
    fun deletePlaylist(name: String): Boolean {
        val all = listPlaylists()
        if (all.size <= 1) return false
        val removed = playlistFile(name).delete()
        if (removed) {
            val remaining = loadOrder().filter { it != name }
            if (remaining.isNotEmpty()) saveOrder(remaining)
            if (loadShown() == name) {
                val fallback = listPlaylists().firstOrNull()?.name
                if (fallback != null) saveShown(fallback) else shownFile.delete()
            }
        }
        return removed
    }

    @Synchronized
    fun saveOrder(names: List<String>) {
        rootDir.mkdirs()
        val array = JSONArray()
        names.forEach { array.put(it) }
        atomicWrite(orderFile, array.toString())
    }

    @Synchronized
    fun loadShown(): String? =
        if (shownFile.isFile) shownFile.readText().trim().takeIf { it.isNotEmpty() } else null

    @Synchronized
    fun saveShown(name: String) {
        rootDir.mkdirs()
        atomicWrite(shownFile, name)
    }

    @Synchronized
    fun loadTransportPrefs(): TransportPrefs {
        if (!transportFile.isFile) return TransportPrefs()
        return runCatching {
            val json = JSONObject(transportFile.readText())
            TransportPrefs(
                volume = json.optInt("volume", 100).coerceIn(0, 100),
                repeat = RepeatMode.fromWire(json.optString("repeat", "off")),
                shuffle = json.optBoolean("shuffle", false),
            )
        }.getOrDefault(TransportPrefs())
    }

    @Synchronized
    fun saveTransportPrefs(prefs: TransportPrefs) {
        rootDir.mkdirs()
        val json = JSONObject()
            .put("volume", prefs.volume.coerceIn(0, 100))
            .put("repeat", prefs.repeat.wireValue)
            .put("shuffle", prefs.shuffle)
        atomicWrite(transportFile, json.toString())
    }

    fun getBookmark(uri: String): Long {
        val file = bookmarkFile(uri)
        if (!file.isFile) return 0L
        return file.readText().trim().toLongOrNull()?.coerceAtLeast(0L) ?: 0L
    }

    fun saveBookmark(uri: String, positionMs: Long) {
        if (positionMs <= 0L) return
        positionsDir.mkdirs()
        atomicWrite(bookmarkFile(uri), positionMs.toString())
    }

    fun clearBookmark(uri: String) {
        bookmarkFile(uri).delete()
    }

    private fun bookmarkFile(uri: String): File {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(uri.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        return File(positionsDir, digest)
    }

    private fun nextDefaultName(): String {
        var candidate = "new playlist"
        var index = 1
        while (playlistFile(candidate).exists()) {
            index += 1
            candidate = "new playlist $index"
        }
        return candidate
    }

    private fun loadOrder(): List<String> {
        if (!orderFile.isFile) return emptyList()
        return runCatching {
            val array = JSONArray(orderFile.readText())
            List(array.length()) { array.getString(it) }
        }.getOrDefault(emptyList())
    }

    private fun listM3uFiles(): List<File> =
        rootDir.listFiles { file ->
            file.isFile && !file.name.startsWith(".") && file.extension.equals("m3u", ignoreCase = true)
        }?.toList() ?: emptyList()

    private fun playlistFile(name: String): File = File(rootDir, "$name.m3u")

    private fun atomicWrite(target: File, content: String) {
        target.parentFile?.mkdirs()
        val tmp = File(target.parentFile, "${target.name}.tmp")
        tmp.writeText(content)
        if (!tmp.renameTo(target)) {
            target.writeText(content)
            tmp.delete()
        }
    }

    companion object {
        fun validatePlaylistName(name: String) {
            if (name.isEmpty() || name.startsWith(".") || name.any { it == '/' || it == '\\' || it.code < 32 }) {
                throw IllegalArgumentException("Enter a name without slashes, control characters, or a leading dot.")
            }
        }
    }
}
