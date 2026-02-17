package com.watchyou.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.watchyou.app.core.AppConnectionConfig
import com.watchyou.app.core.AppMode
import com.watchyou.app.core.ChatMessage
import com.watchyou.app.core.ClientUiState
import com.watchyou.app.core.HostUiState
import com.watchyou.app.core.ServerStatus
import org.webrtc.VideoTrack

@Composable
fun WatchYouScreen(
    viewModel: MainViewModel,
    onStartHostServer: () -> Unit,
    onStopHostServer: () -> Unit,
    onJoinRoom: (String) -> Unit
) {
    val mode by viewModel.mode.collectAsStateWithLifecycle()
    val hostState by viewModel.hostState.collectAsStateWithLifecycle()
    val clientState by viewModel.clientState.collectAsStateWithLifecycle()
    val hostMessages by viewModel.hostMessages.collectAsStateWithLifecycle()
    val clientMessages by viewModel.clientMessages.collectAsStateWithLifecycle()
    val hostPreviewTrack by viewModel.hostPreviewTrack.collectAsStateWithLifecycle()
    val clientRemoteTrack by viewModel.clientRemoteTrack.collectAsStateWithLifecycle()
    val appConnectionConfig by viewModel.appConnectionConfig.collectAsStateWithLifecycle()

    MaterialTheme {
        Surface(modifier = Modifier.fillMaxSize()) {
            Scaffold { innerPadding ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(16.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "WatchYou",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold
                    )

                    ModeSelector(
                        currentMode = mode,
                        onModeChanged = viewModel::setMode
                    )

                    ConnectionSettingsCard(
                        config = appConnectionConfig,
                        onSave = viewModel::saveConnectionConfig,
                        onResetDefaults = viewModel::resetConnectionConfigToDefaults
                    )

                    if (mode == AppMode.HOST) {
                        HostModePanel(
                            hostState = hostState,
                            previewTrack = hostPreviewTrack,
                            messages = hostMessages,
                            onStartServer = onStartHostServer,
                            onStopServer = onStopHostServer,
                            onSendChat = viewModel::sendHostChatMessage
                        )
                    } else {
                        ClientModePanel(
                            clientState = clientState,
                            remoteTrack = clientRemoteTrack,
                            messages = clientMessages,
                            onJoinRoom = onJoinRoom,
                            onDisconnect = viewModel::disconnectClient,
                            onSendChat = viewModel::sendClientChatMessage
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ConnectionSettingsCard(
    config: AppConnectionConfig,
    onSave: (String, String, String, String) -> Unit,
    onResetDefaults: () -> Unit
) {
    var signalingUrlInput by rememberSaveable { mutableStateOf(config.signalingServerUrl) }
    var turnUrlInput by rememberSaveable { mutableStateOf(config.turnServerUrl) }
    var turnUsernameInput by rememberSaveable { mutableStateOf(config.turnServerUsername) }
    var turnPasswordInput by rememberSaveable { mutableStateOf(config.turnServerPassword) }
    var savedMessage by rememberSaveable { mutableStateOf<String?>(null) }

    // Keeps editable fields in sync after Save/Reset updates repository state.
    LaunchedEffect(config) {
        signalingUrlInput = config.signalingServerUrl
        turnUrlInput = config.turnServerUrl
        turnUsernameInput = config.turnServerUsername
        turnPasswordInput = config.turnServerPassword
    }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("Connection Settings", fontWeight = FontWeight.SemiBold)
            Text(
                text = "Changes apply to new Host/Join sessions.",
                style = MaterialTheme.typography.bodySmall
            )

            OutlinedTextField(
                value = signalingUrlInput,
                onValueChange = { signalingUrlInput = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Signaling Server URL (ws/wss)") },
                singleLine = true
            )
            OutlinedTextField(
                value = turnUrlInput,
                onValueChange = { turnUrlInput = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("TURN URL (optional)") },
                singleLine = true
            )
            OutlinedTextField(
                value = turnUsernameInput,
                onValueChange = { turnUsernameInput = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("TURN Username (optional)") },
                singleLine = true
            )
            OutlinedTextField(
                value = turnPasswordInput,
                onValueChange = { turnPasswordInput = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("TURN Password (optional)") },
                singleLine = true
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        onSave(
                            signalingUrlInput,
                            turnUrlInput,
                            turnUsernameInput,
                            turnPasswordInput
                        )
                        savedMessage = "Saved"
                    }
                ) {
                    Text("Save")
                }
                OutlinedButton(
                    onClick = {
                        onResetDefaults()
                        savedMessage = "Reset to defaults"
                    }
                ) {
                    Text("Reset")
                }
            }

            savedMessage?.let { message ->
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}

@Composable
private fun ModeSelector(
    currentMode: AppMode,
    onModeChanged: (AppMode) -> Unit
) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(
            selected = currentMode == AppMode.HOST,
            onClick = { onModeChanged(AppMode.HOST) },
            label = { Text("Host Mode") }
        )
        FilterChip(
            selected = currentMode == AppMode.CLIENT,
            onClick = { onModeChanged(AppMode.CLIENT) },
            label = { Text("Client Mode") }
        )
    }
}

@Composable
private fun HostModePanel(
    hostState: HostUiState,
    previewTrack: VideoTrack?,
    messages: List<ChatMessage>,
    onStartServer: () -> Unit,
    onStopServer: () -> Unit,
    onSendChat: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = "Host Screen Preview",
            style = MaterialTheme.typography.titleMedium
        )

        VideoCard(videoTrack = previewTrack, placeholder = "Preview appears after capture starts")

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            StatusIndicator(status = hostState.status, label = "Server Status: ${hostState.statusText}")
            Text("Clients: ${hostState.connectedClients}")
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = onStartServer,
                enabled = hostState.status != ServerStatus.RUNNING && hostState.status != ServerStatus.STARTING
            ) {
                Text("Start Server")
            }

            OutlinedButton(
                onClick = onStopServer,
                enabled = hostState.status == ServerStatus.RUNNING || hostState.status == ServerStatus.STARTING
            ) {
                Text("Stop Server")
            }
        }

        Text(
            text = if (hostState.roomCode.isBlank()) {
                "Room Code: -"
            } else {
                "Room Code: ${hostState.roomCode}"
            },
            style = MaterialTheme.typography.titleMedium
        )

        hostState.lastError?.let { error ->
            Text(
                text = error,
                color = MaterialTheme.colorScheme.error
            )
        }

        ChatPanel(
            title = "Host Chat",
            messages = messages,
            onSend = onSendChat
        )
    }
}

@Composable
private fun ClientModePanel(
    clientState: ClientUiState,
    remoteTrack: VideoTrack?,
    messages: List<ChatMessage>,
    onJoinRoom: (String) -> Unit,
    onDisconnect: () -> Unit,
    onSendChat: (String) -> Unit
) {
    var roomCodeInput by rememberSaveable { mutableStateOf(clientState.currentRoomCode) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = roomCodeInput,
                onValueChange = { raw ->
                    roomCodeInput = raw.uppercase()
                        .filter { it.isLetterOrDigit() }
                        .take(6)
                },
                modifier = Modifier.weight(1f),
                label = { Text("Room Code") },
                singleLine = true
            )

            Button(
                onClick = { onJoinRoom(roomCodeInput) },
                enabled = !clientState.isConnecting
            ) {
                Text(if (clientState.isConnected) "Reconnect" else "Join Room")
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = onDisconnect,
                enabled = clientState.isConnected || clientState.isConnecting
            ) {
                Text("Disconnect")
            }
            Text(
                text = "Status: ${clientState.statusText}",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.align(Alignment.CenterVertically)
            )
        }

        clientState.lastError?.let { error ->
            Text(
                text = error,
                color = MaterialTheme.colorScheme.error
            )
        }

        VideoCard(videoTrack = remoteTrack, placeholder = "Remote host stream appears here")

        ChatPanel(
            title = "Client Chat",
            messages = messages,
            onSend = onSendChat
        )
    }
}

@Composable
private fun VideoCard(videoTrack: VideoTrack?, placeholder: String) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .height(220.dp)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (videoTrack == null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center
                ) {
                    Text(placeholder)
                }
            } else {
                VideoTrackRenderer(
                    videoTrack = videoTrack,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}

@Composable
private fun ChatPanel(
    title: String,
    messages: List<ChatMessage>,
    onSend: (String) -> Unit
) {
    var input by rememberSaveable { mutableStateOf("") }
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .height(260.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(title, fontWeight = FontWeight.SemiBold)
            HorizontalDivider()
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(messages, key = { it.id }) { message ->
                    Text(
                        text = "${message.sender}: ${message.text}",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    modifier = Modifier.weight(1f),
                    label = { Text("Message") },
                    singleLine = true
                )
                Button(
                    onClick = {
                        val text = input.trim()
                        if (text.isNotBlank()) {
                            onSend(text)
                            input = ""
                        }
                    }
                ) {
                    Text("Send")
                }
            }
        }
    }
}

@Composable
private fun StatusIndicator(status: ServerStatus, label: String) {
    val color = when (status) {
        ServerStatus.RUNNING -> MaterialTheme.colorScheme.primary
        ServerStatus.STARTING -> MaterialTheme.colorScheme.tertiary
        ServerStatus.ERROR -> MaterialTheme.colorScheme.error
        ServerStatus.STOPPED -> MaterialTheme.colorScheme.outline
    }
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Spacer(
            modifier = Modifier
                .size(12.dp)
                .background(color = color, shape = CircleShape)
        )
        Text(label)
    }
}
