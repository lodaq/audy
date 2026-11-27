package dev.audy.app

import dev.audy.app.data.M3uCodec
import dev.audy.app.data.M3uEntry
import dev.audy.app.data.PlaylistStore
import dev.audy.app.model.RepeatMode
import dev.audy.app.model.TransportPrefs
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaylistStoreTest {
    @Test
    fun m3uRoundTripPreservesCustomTitlesAndDeduplicates() {
        val entries = listOf(
            M3uEntry("/music/a.mp3", "Custom Track A"),
            M3uEntry("/music/b.flac", null),
        )
        val serialized = M3uCodec.serialize(entries)
        assertTrue(serialized.startsWith("#EXTM3U\n"))
        val parsed = M3uCodec.parse(serialized + "/music/a.mp3\n")
        assertEquals(entries, parsed)
        assertEquals("b", M3uCodec.defaultTitleForUri("/music/b.flac"))
    }

    @Test
    fun storeManagesPlaylistsOrderTransportAndBookmarks() {
        val tempDir = Files.createTempDirectory("audy-store-test").toFile()
        try {
            val store = PlaylistStore(tempDir)
            val initial = store.ensureInitialized()
            assertEquals("Favorites", initial)
            assertFalse(store.deletePlaylist("Favorites"))

            val second = store.createPlaylist()
            assertEquals("new playlist", second)
            val third = store.createPlaylist()
            assertEquals("new playlist 2", third)

            store.saveOrder(listOf(third, initial, second))
            assertEquals(listOf(third, initial, second), store.listPlaylists().map { it.name })

            val renamed = store.renamePlaylist(second, "Late Night")
            assertEquals("Late Night", renamed)
            assertEquals(listOf(third, initial, "Late Night"), store.listPlaylists().map { it.name })

            assertTrue(store.deletePlaylist(third))

            val prefs = TransportPrefs(volume = 42, repeat = RepeatMode.ALL, shuffle = true)
            store.saveTransportPrefs(prefs)
            assertEquals(prefs, store.loadTransportPrefs())

            store.saveBookmark("/music/mix.opus", 123_456L)
            assertEquals(123_456L, store.getBookmark("/music/mix.opus"))
            store.clearBookmark("/music/mix.opus")
            assertEquals(0L, store.getBookmark("/music/mix.opus"))
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
