package com.gskumar.personalledger.data

import java.nio.charset.StandardCharsets
import java.security.MessageDigest

enum class AppLockType(val wireValue: String) {
    NONE("none"),
    PIN("pin"),
    PATTERN("pattern");

    companion object {
        fun fromWire(value: String?): AppLockType =
            entries.firstOrNull { it.wireValue == value } ?: NONE
    }
}

object AppLockHelper {
    private const val SALT = "personal_ledger_lock_v1:"

    fun hashSecret(secret: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest((SALT + secret).toByteArray(StandardCharsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun verifySecret(secret: String, expectedHash: String): Boolean {
        if (expectedHash.isEmpty() || secret.isEmpty()) return false
        return hashSecret(secret) == expectedHash
    }

    fun isValidPin(pin: String): Boolean =
        pin.length in 4..6 && pin.all { it.isDigit() }

    fun isValidPattern(nodes: List<Int>): Boolean =
        nodes.size >= 4 && nodes.distinct().size == nodes.size && nodes.all { it in 0..8 }

    fun encodePattern(nodes: List<Int>): String = nodes.joinToString("-")
}
