package com.watchyou.app.core

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.webrtc.VideoTrack

class HostSessionRepository {
    private val _state = MutableStateFlow(HostUiState())
    val state: StateFlow<HostUiState> = _state.asStateFlow()

    fun setStarting() {
        _state.value = HostUiState(
            status = ServerStatus.STARTING,
            statusText = "Starting server...",
            roomCode = "",
            connectedClients = 0,
            lastError = null
        )
    }

    fun setRunning(roomCode: String) {
        _state.value = HostUiState(
            status = ServerStatus.RUNNING,
            statusText = "Running",
            roomCode = roomCode,
            connectedClients = _state.value.connectedClients,
            lastError = null
        )
    }

    fun setStopped(reason: String = "Server stopped") {
        _state.value = HostUiState(
            status = ServerStatus.STOPPED,
            statusText = reason,
            roomCode = "",
            connectedClients = 0,
            lastError = null
        )
    }

    fun setError(error: String) {
        _state.value = HostUiState(
            status = ServerStatus.ERROR,
            statusText = "Error",
            roomCode = "",
            connectedClients = 0,
            lastError = error
        )
    }

    fun setConnectedClients(count: Int) {
        _state.value = _state.value.copy(connectedClients = count)
    }
}

class ClientSessionRepository {
    private val _state = MutableStateFlow(ClientUiState())
    val state: StateFlow<ClientUiState> = _state.asStateFlow()

    fun setConnecting(roomCode: String) {
        _state.value = ClientUiState(
            isConnecting = true,
            isConnected = false,
            currentRoomCode = roomCode,
            statusText = "Connecting...",
            lastError = null
        )
    }

    fun setConnected(roomCode: String) {
        _state.value = ClientUiState(
            isConnecting = false,
            isConnected = true,
            currentRoomCode = roomCode,
            statusText = "Connected",
            lastError = null
        )
    }

    fun setDisconnected(
        roomCode: String = _state.value.currentRoomCode,
        reason: String = "Disconnected"
    ) {
        _state.value = ClientUiState(
            isConnecting = false,
            isConnected = false,
            currentRoomCode = roomCode,
            statusText = reason,
            lastError = null
        )
    }

    fun setError(
        roomCode: String = _state.value.currentRoomCode,
        error: String
    ) {
        _state.value = ClientUiState(
            isConnecting = false,
            isConnected = false,
            currentRoomCode = roomCode,
            statusText = "Error",
            lastError = error
        )
    }
}

class MediaTrackRepository {
    private val _hostPreviewTrack = MutableStateFlow<VideoTrack?>(null)
    val hostPreviewTrack: StateFlow<VideoTrack?> = _hostPreviewTrack.asStateFlow()

    private val _clientRemoteTrack = MutableStateFlow<VideoTrack?>(null)
    val clientRemoteTrack: StateFlow<VideoTrack?> = _clientRemoteTrack.asStateFlow()

    fun setHostPreviewTrack(track: VideoTrack?) {
        _hostPreviewTrack.value = track
    }

    fun setClientRemoteTrack(track: VideoTrack?) {
        _clientRemoteTrack.value = track
    }
}
