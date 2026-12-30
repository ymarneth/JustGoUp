package org.clc.justgoup.scoring

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.CoreCrypto.CC_SHA256
import platform.CoreCrypto.CC_SHA256_DIGEST_LENGTH

@OptIn(ExperimentalForeignApi::class)
internal actual fun sha256(bytes: ByteArray): ByteArray {
    val digest = UByteArray(CC_SHA256_DIGEST_LENGTH)
    digest.usePinned { output ->
        if (bytes.isEmpty()) {
            // An empty array has no first element to take the address of.
            CC_SHA256(null, 0u, output.addressOf(0))
        } else {
            bytes.usePinned { input ->
                CC_SHA256(input.addressOf(0), bytes.size.toUInt(), output.addressOf(0))
            }
        }
    }
    return digest.toByteArray()
}
