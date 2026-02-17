package com.watchyou.app.core

enum class AppMode {
    HOST,
    CLIENT
}

enum class ServerStatus {
    STOPPED,
    STARTING,
    RUNNING,
    ERROR
}

data class HostUiState(
    val status: ServerStatus = ServerStatus.STOPPED,
    val statusText: String = "Server stopped",
    val roomCode: String = "",
    val connectedClients: Int = 0,
    val lastError: String? = null
)

data class ClientUiState(
    val isConnecting: Boolean = false,
    val isConnected: Boolean = false,
    val currentRoomCode: String = "",
    val statusText: String = "Disconnected",
    val lastError: String? = null
)

data class ChatMessage(
    val id: String,
    val sender: String,
    val text: String,
    val timestampMs: Long
)
