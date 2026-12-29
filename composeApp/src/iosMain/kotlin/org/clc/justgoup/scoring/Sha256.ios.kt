package org.clc.justgoup.scoring

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.CoreCrypto.CC_SHA256
import platform.CoreCrypto.CC_SHA256_DIGEST_LENGTH
import platform.Foundation.NSData
import platform.Foundation.NSString
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.create
import platform.Foundation.dataUsingEncoding

@OptIn(ExperimentalForeignApi::class)
internal actual fun sha256Hex(input: String): String {
    val data: NSData = NSString.create(string = input).dataUsingEncoding(NSUTF8StringEncoding)!!
    val digest = UByteArray(CC_SHA256_DIGEST_LENGTH)
    val inputBytes = data.bytes ?: error("Empty SHA-256 input buffer")
    digest.usePinned { pinned ->
        CC_SHA256(inputBytes, data.length.toUInt(), pinned.addressOf(0))
    }
    val hex = "0123456789abcdef"
    return "sha256:" + digest.joinToString("") { byte ->
        val n = byte.toInt()
        "${hex[n shr 4]}${hex[n and 15]}"
    }
}
