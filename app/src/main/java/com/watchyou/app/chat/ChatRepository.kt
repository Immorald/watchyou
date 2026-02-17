package com.watchyou.app.chat

import com.watchyou.app.core.ChatMessage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

class ChatRepository {
    private val _hostMessages = MutableStateFlow<List<ChatMessage>>(emptyList())
    val hostMessages: StateFlow<List<ChatMessage>> = _hostMessages.asStateFlow()

    private val _clientMessages = MutableStateFlow<List<ChatMessage>>(emptyList())
    val clientMessages: StateFlow<List<ChatMessage>> = _clientMessages.asStateFlow()

    fun postHostMessage(sender: String, text: String) {
        _hostMessages.value = _hostMessages.value + newMessage(sender, text)
    }

    fun postClientMessage(sender: String, text: String) {
        _clientMessages.value = _clientMessages.value + newMessage(sender, text)
    }

    fun clearHostMessages() {
        _hostMessages.value = emptyList()
    }

    fun clearClientMessages() {
        _clientMessages.value = emptyList()
    }

    private fun newMessage(sender: String, text: String): ChatMessage {
        return ChatMessage(
            id = UUID.randomUUID().toString(),
            sender = sender,
            text = text,
            timestampMs = System.currentTimeMillis()
        )
    }
}
