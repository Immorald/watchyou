package com.watchyou.app

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.content.ContextCompat
import com.watchyou.app.core.AppContainer
import com.watchyou.app.service.ScreenShareService
import com.watchyou.app.ui.MainViewModel
import com.watchyou.app.ui.WatchYouScreen

class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels()
    private lateinit var mediaProjectionManager: MediaProjectionManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppContainer.initialize(applicationContext)
        mediaProjectionManager = getSystemService(MediaProjectionManager::class.java)

        setContent {
            val notificationPermissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestPermission()
            ) { _ ->
                // Notification permission is optional for functionality.
            }

            val mediaProjectionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.StartActivityForResult()
            ) { result ->
                val data = result.data
                if (result.resultCode == Activity.RESULT_OK && data != null) {
                    ScreenShareService.start(
                        context = this,
                        resultCode = result.resultCode,
                        projectionData = data
                    )
                } else {
                    AppContainer.hostSessionRepository.setError("Screen capture permission was denied")
                }
            }

            val recordAudioPermissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestPermission()
            ) { granted ->
                if (granted) {
                    mediaProjectionLauncher.launch(mediaProjectionManager.createScreenCaptureIntent())
                } else {
                    AppContainer.hostSessionRepository.setError("Microphone permission was denied")
                }
            }

            val startServer = {
                // Notification permission is requested for foreground visibility on Android 13+.
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    if (
                        ContextCompat.checkSelfPermission(
                            this,
                            Manifest.permission.POST_NOTIFICATIONS
                        ) != PackageManager.PERMISSION_GRANTED
                    ) {
                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }

                if (
                    ContextCompat.checkSelfPermission(
                        this,
                        Manifest.permission.RECORD_AUDIO
                    ) == PackageManager.PERMISSION_GRANTED
                ) {
                    mediaProjectionLauncher.launch(mediaProjectionManager.createScreenCaptureIntent())
                } else {
                    recordAudioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
            }

            WatchYouScreen(
                viewModel = viewModel,
                onStartHostServer = startServer,
                onStopHostServer = { ScreenShareService.stop(this) },
                onJoinRoom = { code -> viewModel.joinRoom(this, code) }
            )
        }
    }
}
