package dev.audy.app

import android.app.Application
import dev.audy.app.data.AudioMetadataReader
import dev.audy.app.data.DeviceAudioScanner
import dev.audy.app.data.PlaylistStore
import dev.audy.app.engine.AudyPlaybackEngine
import java.io.File

class AppContainer(application: Application) {
    val playlistStore = PlaylistStore(File(application.filesDir, "audio-playlists"))
    val metadataReader = AudioMetadataReader(application)
    val audioScanner = DeviceAudioScanner(application)
    val playbackEngine = AudyPlaybackEngine(application, playlistStore)
}

class AudyApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
