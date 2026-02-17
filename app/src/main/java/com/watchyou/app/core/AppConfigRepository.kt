package com.watchyou.app.core

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class AppConnectionConfig(
    val signalingServerUrl: String,
    val turnServerUrl: String,
    val turnServerUsername: String,
    val turnServerPassword: String
)

class AppConfigRepository(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _config = MutableStateFlow(load())
    val config: StateFlow<AppConnectionConfig> = _config.asStateFlow()

    fun current(): AppConnectionConfig = _config.value

    fun save(
        signalingServerUrl: String,
        turnServerUrl: String,
        turnServerUsername: String,
        turnServerPassword: String
    ) {
        val updated = AppConnectionConfig(
            signalingServerUrl = signalingServerUrl.trim(),
            turnServerUrl = turnServerUrl.trim(),
            turnServerUsername = turnServerUsername.trim(),
            turnServerPassword = turnServerPassword.trim()
        )
        prefs.edit()
            .putString(KEY_SIGNALING_SERVER_URL, updated.signalingServerUrl)
            .putString(KEY_TURN_SERVER_URL, updated.turnServerUrl)
            .putString(KEY_TURN_SERVER_USERNAME, updated.turnServerUsername)
            .putString(KEY_TURN_SERVER_PASSWORD, updated.turnServerPassword)
            .apply()
        _config.value = updated
    }

    fun resetDefaults() {
        val defaults = defaultConfig()
        prefs.edit().clear().apply()
        _config.value = defaults
    }

    private fun load(): AppConnectionConfig {
        val defaults = defaultConfig()
        return AppConnectionConfig(
            signalingServerUrl = prefs.getString(KEY_SIGNALING_SERVER_URL, defaults.signalingServerUrl)
                ?.trim()
                ?.ifBlank { defaults.signalingServerUrl }
                ?: defaults.signalingServerUrl,
            turnServerUrl = prefs.getString(KEY_TURN_SERVER_URL, defaults.turnServerUrl)
                ?.trim()
                .orEmpty(),
            turnServerUsername = prefs.getString(KEY_TURN_SERVER_USERNAME, defaults.turnServerUsername)
                ?.trim()
                .orEmpty(),
            turnServerPassword = prefs.getString(KEY_TURN_SERVER_PASSWORD, defaults.turnServerPassword)
                ?.trim()
                .orEmpty()
        )
    }

    private fun defaultConfig(): AppConnectionConfig {
        return AppConnectionConfig(
            signalingServerUrl = SignalingConfig.defaultServerUrl(),
            turnServerUrl = SignalingConfig.defaultTurnUrl(),
            turnServerUsername = SignalingConfig.defaultTurnUsername(),
            turnServerPassword = SignalingConfig.defaultTurnPassword()
        )
    }

    companion object {
        private const val PREFS_NAME = "watchyou_connection_config"
        private const val KEY_SIGNALING_SERVER_URL = "signaling_server_url"
        private const val KEY_TURN_SERVER_URL = "turn_server_url"
        private const val KEY_TURN_SERVER_USERNAME = "turn_server_username"
        private const val KEY_TURN_SERVER_PASSWORD = "turn_server_password"
    }
}
