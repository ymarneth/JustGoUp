package org.clc.justgoup.scoring

import java.security.MessageDigest
import java.nio.charset.StandardCharsets

internal actual fun sha256Hex(input: String): String {
    val digest = MessageDigest.getInstance("SHA-256")
        .digest(input.toByteArray(StandardCharsets.UTF_8))
    val hex = "0123456789abcdef"
    return "sha256:" + digest.joinToString("") { byte ->
        val n = byte.toInt() and 255
        "${hex[n shr 4]}${hex[n and 15]}"
    }
}
