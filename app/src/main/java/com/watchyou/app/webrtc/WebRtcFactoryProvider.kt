package com.watchyou.app.webrtc

import android.content.Context
import org.webrtc.DefaultVideoDecoderFactory
import org.webrtc.DefaultVideoEncoderFactory
import org.webrtc.EglBase
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory

object WebRtcFactoryProvider {
    @Volatile
    private var initialized = false

    fun createFactory(context: Context, eglContext: EglBase.Context): PeerConnectionFactory {
        initializeIfNeeded(context)
        val options = PeerConnectionFactory.Options()
        val encoderFactory = DefaultVideoEncoderFactory(eglContext, true, true)
        val decoderFactory = DefaultVideoDecoderFactory(eglContext)
        return PeerConnectionFactory.builder()
            .setOptions(options)
            .setVideoEncoderFactory(encoderFactory)
            .setVideoDecoderFactory(decoderFactory)
            .createPeerConnectionFactory()
    }

    fun defaultIceServers(
        turnUrl: String = "",
        turnUsername: String = "",
        turnPassword: String = ""
    ): List<PeerConnection.IceServer> {
        val servers = mutableListOf(
            PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer()
        )

        val normalizedTurnUrl = turnUrl.trim()
        if (normalizedTurnUrl.isNotBlank()) {
            val builder = PeerConnection.IceServer.builder(normalizedTurnUrl)
            val normalizedTurnUsername = turnUsername.trim()
            val normalizedTurnPassword = turnPassword.trim()
            if (normalizedTurnUsername.isNotBlank()) {
                builder.setUsername(normalizedTurnUsername)
            }
            if (normalizedTurnPassword.isNotBlank()) {
                builder.setPassword(normalizedTurnPassword)
            }
            servers.add(builder.createIceServer())
        }
        return servers
    }

    @Synchronized
    private fun initializeIfNeeded(context: Context) {
        if (initialized) return
        PeerConnectionFactory.initialize(
            PeerConnectionFactory.InitializationOptions.builder(context)
                .setEnableInternalTracer(false)
                .createInitializationOptions()
        )
        initialized = true
    }
}
