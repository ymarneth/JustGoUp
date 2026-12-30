package org.clc.justgoup.scoring

/** Lowercase hex SHA-256 of [input] encoded as UTF-8, prefixed with `sha256:`. */
internal fun sha256Hex(input: String): String =
    "sha256:" + sha256(input.encodeToByteArray()).toHexString()

/** Raw 32-byte SHA-256 digest of [bytes], which may be empty. */
internal expect fun sha256(bytes: ByteArray): ByteArray
