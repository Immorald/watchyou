package com.watchyou.app.core

import android.content.Context
import com.watchyou.app.chat.ChatRepository
import com.watchyou.app.webrtc.ClientWebRtcManager
import com.watchyou.app.webrtc.HostWebRtcManager

object AppContainer {
    @Volatile
    private var initialized = false

    lateinit var appConfigRepository: AppConfigRepository
        private set

    fun initialize(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            appConfigRepository = AppConfigRepository(context.applicationContext)
            initialized = true
        }
    }

    val chatRepository: ChatRepository by lazy { ChatRepository() }
    val hostSessionRepository: HostSessionRepository by lazy { HostSessionRepository() }
    val clientSessionRepository: ClientSessionRepository by lazy { ClientSessionRepository() }
    val mediaTrackRepository: MediaTrackRepository by lazy { MediaTrackRepository() }

    val hostWebRtcManager: HostWebRtcManager by lazy {
        HostWebRtcManager(
            chatRepository = chatRepository,
            hostSessionRepository = hostSessionRepository,
            mediaTrackRepository = mediaTrackRepository,
            appConfigRepository = appConfigRepository
        )
    }

    val clientWebRtcManager: ClientWebRtcManager by lazy {
        ClientWebRtcManager(
            chatRepository = chatRepository,
            clientSessionRepository = clientSessionRepository,
            mediaTrackRepository = mediaTrackRepository,
            appConfigRepository = appConfigRepository
        )
    }
}
