package com.watchyou.app.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import com.watchyou.app.core.AppContainer
import com.watchyou.app.core.AppConnectionConfig
import com.watchyou.app.core.AppMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class MainViewModel : ViewModel() {
    private val _mode = MutableStateFlow(AppMode.HOST)
    val mode: StateFlow<AppMode> = _mode.asStateFlow()

    val hostState = AppContainer.hostSessionRepository.state
    val clientState = AppContainer.clientSessionRepository.state
    val hostMessages = AppContainer.chatRepository.hostMessages
    val clientMessages = AppContainer.chatRepository.clientMessages
    val hostPreviewTrack = AppContainer.mediaTrackRepository.hostPreviewTrack
    val clientRemoteTrack = AppContainer.mediaTrackRepository.clientRemoteTrack
    val appConnectionConfig = AppContainer.appConfigRepository.config

    fun setMode(mode: AppMode) {
        _mode.value = mode
    }

    fun sendHostChatMessage(text: String) {
        AppContainer.hostWebRtcManager.sendHostChatMessage(text)
    }

    fun joinRoom(context: Context, roomCode: String) {
        AppContainer.clientWebRtcManager.joinRoom(context.applicationContext, roomCode)
    }

    fun disconnectClient() {
        AppContainer.clientWebRtcManager.disconnect("Disconnected by user")
    }

    fun sendClientChatMessage(text: String) {
        AppContainer.clientWebRtcManager.sendChatMessage(text)
    }

    fun saveConnectionConfig(
        signalingServerUrl: String,
        turnServerUrl: String,
        turnServerUsername: String,
        turnServerPassword: String
    ) {
        AppContainer.appConfigRepository.save(
            signalingServerUrl = signalingServerUrl,
            turnServerUrl = turnServerUrl,
            turnServerUsername = turnServerUsername,
            turnServerPassword = turnServerPassword
        )
    }

    fun resetConnectionConfigToDefaults() {
        AppContainer.appConfigRepository.resetDefaults()
    }

    fun currentConnectionConfig(): AppConnectionConfig {
        return AppContainer.appConfigRepository.current()
    }
}
