package com.watchyou.app.core

import kotlin.random.Random

object RoomCodeUtil {
    private const val CODE_LENGTH = 6
    private const val ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789"
    private val roomCodeRegex = Regex("^[A-Z0-9]{$CODE_LENGTH}$")

    fun generateCode(length: Int = CODE_LENGTH): String {
        return buildString(length) {
            repeat(length) {
                append(ALPHABET[Random.nextInt(ALPHABET.length)])
            }
        }
    }

    fun normalize(raw: String): String {
        return raw.trim().uppercase()
    }

    fun isValid(code: String): Boolean {
        return roomCodeRegex.matches(code)
    }
}
