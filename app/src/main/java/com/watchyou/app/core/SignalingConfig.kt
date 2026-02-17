package com.watchyou.app.core

import com.watchyou.app.BuildConfig

object SignalingConfig {
    fun defaultServerUrl(): String {
        return BuildConfig.SIGNALING_SERVER_URL.trim()
    }

    fun defaultTurnUrl(): String {
        return BuildConfig.TURN_SERVER_URL.trim()
    }

    fun defaultTurnUsername(): String {
        return BuildConfig.TURN_SERVER_USERNAME.trim()
    }

    fun defaultTurnPassword(): String {
        return BuildConfig.TURN_SERVER_PASSWORD.trim()
    }

    fun normalizeWebSocketUrl(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return null
        if (trimmed.startsWith("ws://") || trimmed.startsWith("wss://")) return trimmed
        if (trimmed.startsWith("http://")) return "ws://${trimmed.removePrefix("http://")}"
        if (trimmed.startsWith("https://")) return "wss://${trimmed.removePrefix("https://")}"
        return "ws://$trimmed"
    }
}
