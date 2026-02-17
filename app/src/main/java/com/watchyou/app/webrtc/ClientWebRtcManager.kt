package com.watchyou.app.webrtc

import android.content.Context
import com.watchyou.app.chat.ChatRepository
import com.watchyou.app.core.AppConfigRepository
import com.watchyou.app.core.ClientSessionRepository
import com.watchyou.app.core.MediaTrackRepository
import com.watchyou.app.core.RoomCodeUtil
import com.watchyou.app.core.SignalingConfig
import com.watchyou.app.signal.SignalMessage
import com.watchyou.app.signal.SignalingWebSocketClient
import org.webrtc.EglBase
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.SessionDescription
import org.webrtc.VideoTrack
import java.net.URI
import java.util.UUID

class ClientWebRtcManager(
    private val chatRepository: ChatRepository,
    private val clientSessionRepository: ClientSessionRepository,
    private val mediaTrackRepository: MediaTrackRepository,
    private val appConfigRepository: AppConfigRepository
) {
    private var eglBase: EglBase? = null
    private var peerConnectionFactory: PeerConnectionFactory? = null
    private var peerConnection: PeerConnection? = null
    private var signalingClient: SignalingWebSocketClient? = null

    @Volatile
    private var ignoreSocketEvents = false

    private var currentRoomId: String? = null
    private var currentClientId: String? = null
    private var currentRoomCode: String? = null
    private var sessionConfig = appConfigRepository.current()

    @Synchronized
    fun joinRoom(context: Context, roomCode: String) {
        val normalizedRoomCode = RoomCodeUtil.normalize(roomCode)
        if (!RoomCodeUtil.isValid(normalizedRoomCode)) {
            clientSessionRepository.setError(
                roomCode = normalizedRoomCode,
                error = "Room code must be 6 uppercase letters/numbers"
            )
            return
        }

        disconnectInternal(updateState = false)
        chatRepository.clearClientMessages()
        clientSessionRepository.setConnecting(normalizedRoomCode)
        ignoreSocketEvents = false

        currentRoomId = normalizedRoomCode
        currentRoomCode = normalizedRoomCode
        currentClientId = UUID.randomUUID().toString().take(8)

        try {
            sessionConfig = appConfigRepository.current()
            val signalingUrl = SignalingConfig.normalizeWebSocketUrl(sessionConfig.signalingServerUrl)
                ?: throw IllegalStateException("Invalid signaling server URL")

            eglBase = EglBase.create()
            peerConnectionFactory = WebRtcFactoryProvider.createFactory(
                context = context.applicationContext,
                eglContext = requireNotNull(eglBase).eglBaseContext
            )

            signalingClient = SignalingWebSocketClient(
                uri = URI(signalingUrl),
                onOpened = {
                    if (ignoreSocketEvents) return@SignalingWebSocketClient
                    signalingClient?.sendSignal(
                        SignalMessage.join(
                            roomId = requireNotNull(currentRoomId),
                            clientId = requireNotNull(currentClientId)
                        )
                    )
                },
                onMessageReceived = { message ->
                    if (!ignoreSocketEvents) handleSignalMessage(message)
                },
                onClosed = { reason ->
                    if (ignoreSocketEvents) return@SignalingWebSocketClient
                    mediaTrackRepository.setClientRemoteTrack(null)
                    clientSessionRepository.setDisconnected(
                        roomCode = currentRoomCode.orEmpty(),
                        reason = reason
                    )
                },
                onFailed = { error ->
                    if (ignoreSocketEvents) return@SignalingWebSocketClient
                    clientSessionRepository.setError(
                        roomCode = currentRoomCode.orEmpty(),
                        error = error
                    )
                }
            ).also { it.connect() }
        } catch (t: Throwable) {
            disconnectInternal(updateState = false)
            clientSessionRepository.setError(
                roomCode = normalizedRoomCode,
                error = "Failed to start client session: ${t.message}"
            )
        }
    }

    @Synchronized
    fun disconnect(reason: String = "Disconnected by user") {
        disconnectInternal(updateState = true, reason = reason)
    }

    fun sendChatMessage(rawText: String) {
        val roomId = currentRoomId ?: return
        val text = rawText.trim()
        if (text.isBlank()) return

        signalingClient?.sendSignal(
            SignalMessage.chat(
                roomId = roomId,
                sender = "Client-${currentClientId.orEmpty()}",
                text = text
            )
        )
    }

    private fun handleSignalMessage(message: SignalMessage) {
        // Client reacts to signaling state and media negotiation messages from the host server.
        when (message.type) {
            SignalMessage.TYPE_JOIN_ACK -> {
                if (message.roomId != currentRoomId) return
                clientSessionRepository.setConnected(currentRoomCode.orEmpty())
                createPeerAndOffer()
            }

            SignalMessage.TYPE_ANSWER -> setRemoteAnswer(message.sdp)
            SignalMessage.TYPE_CANDIDATE -> addRemoteCandidate(message)
            SignalMessage.TYPE_CHAT -> {
                val sender = message.sender ?: "Unknown"
                val text = message.text ?: ""
                if (text.isNotBlank()) {
                    chatRepository.postClientMessage(sender, text)
                }
            }

            SignalMessage.TYPE_SERVER_STOPPED -> {
                disconnectInternal(updateState = false)
                clientSessionRepository.setError(
                    roomCode = currentRoomCode.orEmpty(),
                    error = message.reason ?: "Host stopped the server"
                )
            }

            SignalMessage.TYPE_ERROR -> {
                clientSessionRepository.setError(
                    roomCode = currentRoomCode.orEmpty(),
                    error = message.reason ?: "Signaling error"
                )
            }
        }
    }

    private fun createPeerAndOffer() {
        val roomId = currentRoomId ?: return
        val clientId = currentClientId ?: return
        val factory = peerConnectionFactory ?: return

        if (peerConnection == null) {
            val config = PeerConnection.RTCConfiguration(
                WebRtcFactoryProvider.defaultIceServers(
                    turnUrl = sessionConfig.turnServerUrl,
                    turnUsername = sessionConfig.turnServerUsername,
                    turnPassword = sessionConfig.turnServerPassword
                )
            ).apply {
                sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            }
            peerConnection = factory.createPeerConnection(config, peerObserver)
        }

        val peer = peerConnection ?: return
        peer.createOffer(
            object : SimpleSdpObserver() {
                override fun onCreateSuccess(sessionDescription: SessionDescription?) {
                    val description = sessionDescription ?: return
                    peer.setLocalDescription(
                        object : SimpleSdpObserver() {
                            override fun onSetSuccess() {
                                signalingClient?.sendSignal(
                                    SignalMessage.offer(
                                        roomId = roomId,
                                        clientId = clientId,
                                        sdp = description.description
                                    )
                                )
                            }
                        },
                        description
                    )
                }

                override fun onCreateFailure(error: String?) {
                    clientSessionRepository.setError(
                        roomCode = currentRoomCode.orEmpty(),
                        error = "Failed to create offer: $error"
                    )
                }
            },
            MediaConstraints()
        )
    }

    private fun setRemoteAnswer(sdp: String?) {
        val answer = sdp ?: return
        val peer = peerConnection ?: return
        peer.setRemoteDescription(
            object : SimpleSdpObserver() {
                override fun onSetFailure(error: String?) {
                    clientSessionRepository.setError(
                        roomCode = currentRoomCode.orEmpty(),
                        error = "Failed to set remote answer: $error"
                    )
                }
            },
            SessionDescription(SessionDescription.Type.ANSWER, answer)
        )
    }

    private fun addRemoteCandidate(message: SignalMessage) {
        val peer = peerConnection ?: return
        val candidate = message.candidate ?: return
        val index = message.sdpMLineIndex ?: return
        peer.addIceCandidate(IceCandidate(message.sdpMid, index, candidate))
    }

    private fun disconnectInternal(updateState: Boolean, reason: String = "Disconnected") {
        val roomCodeSnapshot = currentRoomCode.orEmpty()
        ignoreSocketEvents = true
        mediaTrackRepository.setClientRemoteTrack(null)

        try {
            signalingClient?.close()
        } catch (_: Exception) {
            // No-op for best-effort cleanup.
        }
        signalingClient = null

        try {
            peerConnection?.close()
            peerConnection?.dispose()
        } catch (_: Exception) {
            // No-op for best-effort cleanup.
        }
        peerConnection = null
        peerConnectionFactory?.dispose()
        peerConnectionFactory = null
        eglBase?.release()
        eglBase = null
        currentRoomId = null
        currentClientId = null
        currentRoomCode = null
        sessionConfig = appConfigRepository.current()

        if (updateState) {
            clientSessionRepository.setDisconnected(
                roomCode = roomCodeSnapshot,
                reason = reason
            )
        }
    }

    private val peerObserver = object : PeerConnection.Observer {
        override fun onSignalingChange(newState: PeerConnection.SignalingState?) = Unit
        override fun onIceConnectionChange(newState: PeerConnection.IceConnectionState?) {
            if (ignoreSocketEvents) return
            if (
                newState == PeerConnection.IceConnectionState.DISCONNECTED ||
                newState == PeerConnection.IceConnectionState.FAILED ||
                newState == PeerConnection.IceConnectionState.CLOSED
            ) {
                clientSessionRepository.setError(
                    roomCode = currentRoomCode.orEmpty(),
                    error = "WebRTC connection dropped. Tap Reconnect."
                )
            }
        }
        override fun onIceConnectionReceivingChange(receiving: Boolean) = Unit
        override fun onIceGatheringChange(newState: PeerConnection.IceGatheringState?) = Unit

        override fun onIceCandidate(candidate: IceCandidate?) {
            if (ignoreSocketEvents) return
            val roomId = currentRoomId ?: return
            val clientId = currentClientId ?: return
            val c = candidate ?: return
            signalingClient?.sendSignal(
                SignalMessage.candidate(
                    roomId = roomId,
                    clientId = clientId,
                    sdpMid = c.sdpMid,
                    sdpMLineIndex = c.sdpMLineIndex,
                    candidate = c.sdp
                )
            )
        }

        override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) = Unit

        override fun onAddStream(stream: org.webrtc.MediaStream?) {
            if (ignoreSocketEvents) return
            val videoTrack = stream?.videoTracks?.firstOrNull()
            if (videoTrack != null) {
                mediaTrackRepository.setClientRemoteTrack(videoTrack)
            }
        }

        override fun onRemoveStream(stream: org.webrtc.MediaStream?) {
            if (ignoreSocketEvents) return
            mediaTrackRepository.setClientRemoteTrack(null)
        }

        override fun onDataChannel(dataChannel: org.webrtc.DataChannel?) = Unit
        override fun onRenegotiationNeeded() = Unit

        override fun onAddTrack(receiver: RtpReceiver?, streams: Array<out org.webrtc.MediaStream>?) {
            if (ignoreSocketEvents) return
            val track = receiver?.track()
            if (track is VideoTrack) {
                mediaTrackRepository.setClientRemoteTrack(track)
            }
        }
    }

}
