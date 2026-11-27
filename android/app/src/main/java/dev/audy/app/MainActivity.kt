package dev.audy.app

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import dev.audy.app.ui.AudyScreen
import dev.audy.app.ui.AudyViewModel
import dev.audy.app.ui.theme.AudyTheme

class MainActivity : ComponentActivity() {

    private lateinit var viewModel: AudyViewModel

    private val requestAudioPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.refreshPicker()
        }
    }

    private val requestNotificationPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { _ -> }

    private val openAudioDocuments = registerForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        viewModel.addSystemDocumentUris(uris)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val app = application as AudyApplication
        viewModel = AudyViewModel.Factory(this, app.container).create(AudyViewModel::class.java)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val notifGranted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!notifGranted) {
                requestNotificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        setContent {
            AudyTheme {
                AudyScreen(
                    viewModel = viewModel,
                    hasAudioPermission = ::hasAudioPermission,
                    onRequestAudioPermission = ::launchAudioPermissionPrompt,
                    onLaunchSystemPicker = { openAudioDocuments.launch(arrayOf("audio/*")) },
                )
            }
        }
    }

    private fun hasAudioPermission(): Boolean {
        val permission = audioPermissionName()
        return ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED
    }

    private fun launchAudioPermissionPrompt() {
        requestAudioPermission.launch(audioPermissionName())
    }

    private fun audioPermissionName(): String =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
}
