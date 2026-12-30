package org.clc.justgoup.scoring

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class Sha256Test {

    @Test
    fun `hashes ascii text`() {
        assertEquals("sha256:ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", sha256Hex("abc"))
    }

    @Test
    fun `hashes empty text`() {
        assertEquals("sha256:e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855", sha256Hex(""))
    }

    @Test
    fun `encodes non-ascii text as utf-8`() {
        assertEquals("sha256:fda0a5d9c74ffa1ff3ece660a1e0082b8b3f00f9e53a9fa7847dd5d8eb0ec610", sha256Hex("Kletterführe 4A–4B 🧗"))
    }

    @Test
    fun `includes nul separators`() {
        // Since the scoring fingerprint separates its fields with NUL characters.
        assertEquals("sha256:8fb20ef63ced4145fc2e983ffe597d1dcff39154c3bf21f0fa9dde6a0c50fdc9", sha256Hex("a\u0000b\u0000"))
    }

    @Test
    fun `accepts invalid unicode`() {
        // Half of a surrogate pair. The replacement character differs per platform, so only check the format.
        val loneSurrogate = Char(0xD83E).toString()
        assertTrue(Regex("sha256:[0-9a-f]{64}").matches(sha256Hex(loneSurrogate)))
    }
}
