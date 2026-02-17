package com.watchyou.app.signal

import org.json.JSONObject

data class SignalMessage(
    val type: String,
    val roomId: String? = null,
    val clientId: String? = null,
    val sdpType: String? = null,
    val sdp: String? = null,
    val sdpMid: String? = null,
    val sdpMLineIndex: Int? = null,
    val candidate: String? = null,
    val sender: String? = null,
    val text: String? = null,
    val reason: String? = null
) {
    fun toJson(): String {
        val json = JSONObject()
        json.put("type", type)
        roomId?.let { json.put("roomId", it) }
        clientId?.let { json.put("clientId", it) }
        sdpType?.let { json.put("sdpType", it) }
        sdp?.let { json.put("sdp", it) }
        sdpMid?.let { json.put("sdpMid", it) }
        sdpMLineIndex?.let { json.put("sdpMLineIndex", it) }
        candidate?.let { json.put("candidate", it) }
        sender?.let { json.put("sender", it) }
        text?.let { json.put("text", it) }
        reason?.let { json.put("reason", it) }
        return json.toString()
    }

    companion object {
        const val TYPE_HOST_REGISTER = "host_register"
        const val TYPE_HOST_REGISTERED = "host_registered"
        const val TYPE_JOIN = "join"
        const val TYPE_JOIN_ACK = "join_ack"
        const val TYPE_CLIENT_LEFT = "client_left"
        const val TYPE_OFFER = "offer"
        const val TYPE_ANSWER = "answer"
        const val TYPE_CANDIDATE = "candidate"
        const val TYPE_CHAT = "chat"
        const val TYPE_SERVER_STOPPED = "server_stopped"
        const val TYPE_ERROR = "error"

        fun fromJson(raw: String): SignalMessage? {
            return try {
                val json = JSONObject(raw)
                SignalMessage(
                    type = json.optString("type"),
                    roomId = json.optString("roomId").ifBlank { null },
                    clientId = json.optString("clientId").ifBlank { null },
                    sdpType = json.optString("sdpType").ifBlank { null },
                    sdp = json.optString("sdp").ifBlank { null },
                    sdpMid = json.optString("sdpMid").ifBlank { null },
                    sdpMLineIndex = if (json.has("sdpMLineIndex")) {
                        json.optInt("sdpMLineIndex")
                    } else {
                        null
                    },
                    candidate = json.optString("candidate").ifBlank { null },
                    sender = json.optString("sender").ifBlank { null },
                    text = json.optString("text").ifBlank { null },
                    reason = json.optString("reason").ifBlank { null }
                )
            } catch (_: Exception) {
                null
            }
        }

        fun join(roomId: String, clientId: String): SignalMessage {
            return SignalMessage(type = TYPE_JOIN, roomId = roomId, clientId = clientId)
        }

        fun hostRegister(roomId: String): SignalMessage {
            return SignalMessage(type = TYPE_HOST_REGISTER, roomId = roomId)
        }

        fun hostRegistered(roomId: String): SignalMessage {
            return SignalMessage(type = TYPE_HOST_REGISTERED, roomId = roomId)
        }

        fun joinAck(roomId: String, clientId: String): SignalMessage {
            return SignalMessage(type = TYPE_JOIN_ACK, roomId = roomId, clientId = clientId)
        }

        fun clientLeft(roomId: String, clientId: String): SignalMessage {
            return SignalMessage(type = TYPE_CLIENT_LEFT, roomId = roomId, clientId = clientId)
        }

        fun offer(roomId: String, clientId: String, sdp: String): SignalMessage {
            return SignalMessage(
                type = TYPE_OFFER,
                roomId = roomId,
                clientId = clientId,
                sdpType = "offer",
                sdp = sdp
            )
        }

        fun answer(roomId: String, clientId: String, sdp: String): SignalMessage {
            return SignalMessage(
                type = TYPE_ANSWER,
                roomId = roomId,
                clientId = clientId,
                sdpType = "answer",
                sdp = sdp
            )
        }

        fun candidate(
            roomId: String,
            clientId: String,
            sdpMid: String?,
            sdpMLineIndex: Int,
            candidate: String
        ): SignalMessage {
            return SignalMessage(
                type = TYPE_CANDIDATE,
                roomId = roomId,
                clientId = clientId,
                sdpMid = sdpMid,
                sdpMLineIndex = sdpMLineIndex,
                candidate = candidate
            )
        }

        fun chat(roomId: String, sender: String, text: String): SignalMessage {
            return SignalMessage(
                type = TYPE_CHAT,
                roomId = roomId,
                sender = sender,
                text = text
            )
        }

        fun serverStopped(reason: String): SignalMessage {
            return SignalMessage(
                type = TYPE_SERVER_STOPPED,
                reason = reason
            )
        }

        fun error(reason: String): SignalMessage {
            return SignalMessage(
                type = TYPE_ERROR,
                reason = reason
            )
        }
    }
}
