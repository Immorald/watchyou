package com.watchyou.app.webrtc

import android.app.Activity
import android.content.Context
import android.content.Intent
import com.watchyou.app.chat.ChatRepository
import com.watchyou.app.core.AppConfigRepository
import com.watchyou.app.core.HostSessionRepository
import com.watchyou.app.core.MediaTrackRepository
import com.watchyou.app.core.RoomCodeUtil
import com.watchyou.app.core.SignalingConfig
import com.watchyou.app.signal.SignalMessage
import com.watchyou.app.signal.SignalingWebSocketClient
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.EglBase
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.ScreenCapturerAndroid
import org.webrtc.SessionDescription
import org.webrtc.SurfaceTextureHelper
import org.webrtc.VideoCapturer
import org.webrtc.VideoSource
import org.webrtc.VideoTrack
import java.net.URI
import java.util.concurrent.ConcurrentHashMap

class HostWebRtcManager(
    private val chatRepository: ChatRepository,
    private val hostSessionRepository: HostSessionRepository,
    private val mediaTrackRepository: MediaTrackRepository,
    private val appConfigRepository: AppConfigRepository
) {

    private val peerConnections = ConcurrentHashMap<String, PeerConnection>()
    private val connectedClientIds = ConcurrentHashMap.newKeySet<String>()

    private var eglBase: EglBase? = null
    private var peerConnectionFactory: PeerConnectionFactory? = null
    private var screenCapturer: VideoCapturer? = null
    private var surfaceTextureHelper: SurfaceTextureHelper? = null
    private var videoSource: VideoSource? = null
    private var audioSource: AudioSource? = null
    private var localVideoTrack: VideoTrack? = null
    private var localAudioTrack: AudioTrack? = null
    private var signalingClient: SignalingWebSocketClient? = null

    @Volatile
    private var ignoreSignalingEvents = false

    private var currentRoomId: String? = null
    private var currentRoomCode: String? = null
    private var sessionConfig = appConfigRepository.current()

    @Synchronized
    fun start(
        context: Context,
        mediaProjectionResultCode: Int,
        mediaProjectionData: Intent
    ): Result<String> {
        if (isRunning()) {
            return Result.success(currentRoomCode.orEmpty())
        }

        return try {
            if (mediaProjectionResultCode != Activity.RESULT_OK) {
                throw IllegalStateException("MediaProjection permission was not granted")
            }

            hostSessionRepository.setStarting()
            chatRepository.clearHostMessages()
            connectedClientIds.clear()
            peerConnections.clear()
            ignoreSignalingEvents = false

            eglBase = EglBase.create()
            peerConnectionFactory = WebRtcFactoryProvider.createFactory(
                context = context,
                eglContext = requireNotNull(eglBase).eglBaseContext
            )

            createLocalTracks(context, mediaProjectionData)
            val roomId = RoomCodeUtil.generateCode()
            currentRoomId = roomId
            currentRoomCode = roomId
            sessionConfig = appConfigRepository.current()
            val signalingServerUrl = SignalingConfig.normalizeWebSocketUrl(sessionConfig.signalingServerUrl)
                ?: throw IllegalStateException("Invalid signaling server URL")
            connectToSignalingServer(roomId, signalingServerUrl)

            hostSessionRepository.setRunning(requireNotNull(currentRoomCode))
            hostSessionRepository.setConnectedClients(0)
            chatRepository.postHostMessage(
                sender = "System",
                text = "Signaling URL: $signalingServerUrl"
            )
            chatRepository.postHostMessage(
                sender = "System",
                text = "Room code generated. Share it with your clients."
            )

            Result.success(requireNotNull(currentRoomCode))
        } catch (t: Throwable) {
            stop("Startup failed")
            hostSessionRepository.setError("Failed to start host server: ${t.message}")
            Result.failure(t)
        }
    }

    @Synchronized
    fun stop(reason: String = "Host stopped server") {
        ignoreSignalingEvents = true
        val roomId = currentRoomId

        if (roomId != null) {
            signalingClient?.sendSignal(SignalMessage.serverStopped(reason))
        }
        try {
            signalingClient?.close()
        } catch (_: Exception) {
            // Best-effort close.
        }
        signalingClient = null

        peerConnections.values.forEach { peer ->
            try {
                peer.close()
                peer.dispose()
            } catch (_: Exception) {
                // Best-effort close.
            }
        }
        peerConnections.clear()
        connectedClientIds.clear()

        try {
            screenCapturer?.stopCapture()
        } catch (_: Exception) {
            // Ignore capture stop failures during teardown.
        }
        screenCapturer?.dispose()
        surfaceTextureHelper?.dispose()
        videoSource?.dispose()
        audioSource?.dispose()
        localVideoTrack?.dispose()
        localAudioTrack?.dispose()
        peerConnectionFactory?.dispose()
        eglBase?.release()

        screenCapturer = null
        surfaceTextureHelper = null
        videoSource = null
        audioSource = null
        localVideoTrack = null
        localAudioTrack = null
        peerConnectionFactory = null
        eglBase = null
        currentRoomId = null
        currentRoomCode = null
        sessionConfig = appConfigRepository.current()

        mediaTrackRepository.setHostPreviewTrack(null)
        hostSessionRepository.setStopped(reason)
        hostSessionRepository.setConnectedClients(0)
    }

    fun isRunning(): Boolean {
        return signalingClient != null || localVideoTrack != null
    }

    fun sendHostChatMessage(rawText: String) {
        val roomId = currentRoomId ?: return
        val text = rawText.trim()
        if (text.isBlank()) return

        chatRepository.postHostMessage(sender = "Host", text = text)
        signalingClient?.sendSignal(
            SignalMessage.chat(
                roomId = roomId,
                sender = "Host",
                text = text
            )
        )
    }

    private fun onClientJoined(clientId: String) {
        connectedClientIds.add(clientId)
        hostSessionRepository.setConnectedClients(connectedClientIds.size)
        chatRepository.postHostMessage(sender = "System", text = "Client $clientId joined")
    }

    private fun onClientDisconnected(clientId: String) {
        connectedClientIds.remove(clientId)
        removePeer(clientId)
        hostSessionRepository.setConnectedClients(connectedClientIds.size)
        chatRepository.postHostMessage(sender = "System", text = "Client $clientId disconnected")
    }

    private fun onOffer(clientId: String, sdp: String) {
        val peer = getOrCreatePeerConnection(clientId) ?: return
        val remoteOffer = SessionDescription(SessionDescription.Type.OFFER, sdp)
        peer.setRemoteDescription(
            object : SimpleSdpObserver() {
                override fun onSetSuccess() {
                    createAndSendAnswer(clientId, peer)
                }

                override fun onSetFailure(error: String?) {
                    hostSessionRepository.setError("Failed to set remote offer: $error")
                }
            },
            remoteOffer
        )
    }

    private fun onCandidate(clientId: String, sdpMid: String?, sdpMLineIndex: Int, candidate: String) {
        val peer = getOrCreatePeerConnection(clientId) ?: return
        peer.addIceCandidate(IceCandidate(sdpMid, sdpMLineIndex, candidate))
    }

    private fun createLocalTracks(context: Context, mediaProjectionData: Intent) {
        val factory = requireNotNull(peerConnectionFactory)

        // ScreenCapturerAndroid uses MediaProjection permission intent to capture display frames.
        screenCapturer = ScreenCapturerAndroid(
            mediaProjectionData,
            object : android.media.projection.MediaProjection.Callback() {}
        )

        surfaceTextureHelper = SurfaceTextureHelper.create("WatchYouCaptureThread", eglBase?.eglBaseContext)
        videoSource = factory.createVideoSource(true)
        screenCapturer?.initialize(
            surfaceTextureHelper,
            context,
            requireNotNull(videoSource).capturerObserver
        )
        screenCapturer?.startCapture(CAPTURE_WIDTH, CAPTURE_HEIGHT, CAPTURE_FPS)

        localVideoTrack = factory.createVideoTrack(VIDEO_TRACK_ID, requireNotNull(videoSource))

        // Audio track uses microphone input; swap with playback capture for system audio if needed.
        val audioConstraints = MediaConstraints()
        audioSource = factory.createAudioSource(audioConstraints)
        localAudioTrack = factory.createAudioTrack(AUDIO_TRACK_ID, requireNotNull(audioSource))

        mediaTrackRepository.setHostPreviewTrack(localVideoTrack)
    }

    private fun connectToSignalingServer(roomId: String, signalingServerUrl: String) {
        signalingClient = SignalingWebSocketClient(
            uri = URI(signalingServerUrl),
            onOpened = {
                if (ignoreSignalingEvents) return@SignalingWebSocketClient
                signalingClient?.sendSignal(SignalMessage.hostRegister(roomId))
            },
            onMessageReceived = { message ->
                if (!ignoreSignalingEvents) handleSignalMessage(message)
            },
            onClosed = { reason ->
                if (ignoreSignalingEvents) return@SignalingWebSocketClient
                hostSessionRepository.setError("Signaling disconnected: $reason")
                stop("Signaling disconnected")
            },
            onFailed = { error ->
                if (ignoreSignalingEvents) return@SignalingWebSocketClient
                hostSessionRepository.setError("Signaling error: $error")
                stop("Signaling error")
            }
        ).also { it.connect() }
    }

    private fun handleSignalMessage(message: SignalMessage) {
        when (message.type) {
            SignalMessage.TYPE_HOST_REGISTERED -> {
                chatRepository.postHostMessage(
                    sender = "System",
                    text = "Room is live on signaling server."
                )
            }

            SignalMessage.TYPE_JOIN -> {
                val clientId = message.clientId ?: return
                onClientJoined(clientId)
            }

            SignalMessage.TYPE_CLIENT_LEFT -> {
                val clientId = message.clientId ?: return
                onClientDisconnected(clientId)
            }

            SignalMessage.TYPE_OFFER -> {
                val clientId = message.clientId ?: return
                val sdp = message.sdp ?: return
                onOffer(clientId, sdp)
            }

            SignalMessage.TYPE_CANDIDATE -> {
                val clientId = message.clientId ?: return
                val index = message.sdpMLineIndex ?: return
                val candidate = message.candidate ?: return
                onCandidate(clientId, message.sdpMid, index, candidate)
            }

            SignalMessage.TYPE_CHAT -> {
                val sender = message.sender ?: return
                val text = message.text ?: return
                if (sender != "Host") {
                    chatRepository.postHostMessage(sender = sender, text = text)
                }
            }

            SignalMessage.TYPE_ERROR -> {
                hostSessionRepository.setError(message.reason ?: "Signaling error")
            }
        }
    }

    private fun getOrCreatePeerConnection(clientId: String): PeerConnection? {
        peerConnections[clientId]?.let { return it }
        val factory = peerConnectionFactory ?: return null

        val config = PeerConnection.RTCConfiguration(
            WebRtcFactoryProvider.defaultIceServers(
                turnUrl = sessionConfig.turnServerUrl,
                turnUsername = sessionConfig.turnServerUsername,
                turnPassword = sessionConfig.turnServerPassword
            )
        ).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
        }

        val peer = factory.createPeerConnection(
            config,
            object : PeerConnection.Observer {
                override fun onSignalingChange(newState: PeerConnection.SignalingState?) = Unit
                override fun onIceConnectionChange(newState: PeerConnection.IceConnectionState?) = Unit
                override fun onIceConnectionReceivingChange(receiving: Boolean) = Unit
                override fun onIceGatheringChange(newState: PeerConnection.IceGatheringState?) = Unit
                override fun onIceCandidate(candidate: IceCandidate?) {
                    if (ignoreSignalingEvents) return
                    val roomId = currentRoomId ?: return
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
                override fun onAddStream(stream: org.webrtc.MediaStream?) = Unit
                override fun onRemoveStream(stream: org.webrtc.MediaStream?) = Unit
                override fun onDataChannel(dataChannel: org.webrtc.DataChannel?) = Unit
                override fun onRenegotiationNeeded() = Unit
                override fun onAddTrack(receiver: RtpReceiver?, streams: Array<out org.webrtc.MediaStream>?) = Unit
            }
        ) ?: return null

        localVideoTrack?.let { peer.addTrack(it, listOf(STREAM_ID)) }
        localAudioTrack?.let { peer.addTrack(it, listOf(STREAM_ID)) }
        peerConnections[clientId] = peer
        connectedClientIds.add(clientId)
        hostSessionRepository.setConnectedClients(connectedClientIds.size)
        return peer
    }

    private fun createAndSendAnswer(clientId: String, peer: PeerConnection) {
        peer.createAnswer(
            object : SimpleSdpObserver() {
                override fun onCreateSuccess(sessionDescription: SessionDescription?) {
                    val description = sessionDescription ?: return
                    peer.setLocalDescription(
                        object : SimpleSdpObserver() {
                            override fun onSetSuccess() {
                                signalingClient?.sendSignal(
                                    SignalMessage.answer(
                                        roomId = currentRoomId ?: return,
                                        clientId = clientId,
                                        sdp = description.description
                                    )
                                )
                            }

                            override fun onSetFailure(error: String?) {
                                hostSessionRepository.setError("Failed to set local answer: $error")
                            }
                        },
                        description
                    )
                }

                override fun onCreateFailure(error: String?) {
                    hostSessionRepository.setError("Failed to create answer: $error")
                }
            },
            MediaConstraints()
        )
    }

    private fun removePeer(clientId: String) {
        connectedClientIds.remove(clientId)
        val peer = peerConnections.remove(clientId) ?: return
        try {
            peer.close()
            peer.dispose()
        } catch (_: Exception) {
            // Best-effort close.
        }
    }

    companion object {
        private const val CAPTURE_WIDTH = 1280
        private const val CAPTURE_HEIGHT = 720
        private const val CAPTURE_FPS = 30
        private const val VIDEO_TRACK_ID = "WATCHYOU_HOST_VIDEO"
        private const val AUDIO_TRACK_ID = "WATCHYOU_HOST_AUDIO"
        private const val STREAM_ID = "WATCHYOU_STREAM"
    }
}
