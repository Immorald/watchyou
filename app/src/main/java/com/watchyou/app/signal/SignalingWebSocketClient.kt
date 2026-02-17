package com.watchyou.app.signal

import org.java_websocket.client.WebSocketClient
import org.java_websocket.handshake.ServerHandshake
import java.net.URI

class SignalingWebSocketClient(
    uri: URI,
    private val onOpened: () -> Unit,
    private val onMessageReceived: (SignalMessage) -> Unit,
    private val onClosed: (String) -> Unit,
    private val onFailed: (String) -> Unit
) : WebSocketClient(uri) {

    override fun onOpen(handshakedata: ServerHandshake?) {
        onOpened()
    }

    override fun onMessage(message: String?) {
        val parsed = message?.let { SignalMessage.fromJson(it) }
        if (parsed == null) {
            onFailed("Malformed signaling payload")
        } else {
            onMessageReceived(parsed)
        }
    }

    override fun onClose(code: Int, reason: String?, remote: Boolean) {
        onClosed(reason ?: "Connection closed")
    }

    override fun onError(ex: Exception?) {
        onFailed(ex?.message ?: "Signaling socket error")
    }

    fun sendSignal(message: SignalMessage) {
        if (isOpen) {
            send(message.toJson())
        } else {
            onFailed("Signaling connection is not open")
        }
    }
}
