package com.wanadolabs

import com.wanadolabs.utils.Sha256
import com.wanadolabs.utils.fixed
import com.wanadolabs.utils.ohmsLabel
import kotlin.test.Test
import kotlin.test.assertEquals

class UtilsTest {
    @Test
    fun sha256KnownVectors() {
        assertEquals(
            "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
            Sha256.hex(ByteArray(0)),
        )
        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            Sha256.hex("abc".encodeToByteArray()),
        )
        assertEquals(
            "cdc76e5c9914fb9281a1c7e284d73e67f1809a48a497200e046d39ccc7112cd0",
            Sha256.hex(ByteArray(1_000_000) { 'a'.code.toByte() }),
        )
    }

    @Test
    fun numberFormatting() {
        assertEquals("14.9", fixed(14.893, 1))
        assertEquals("-2.00", fixed(-2.0, 2))
        assertEquals("0.0", fixed(-0.01, 1))
        assertEquals("70", fixed(69.99, 0))
        assertEquals("470 Ω", ohmsLabel(470.0))
        assertEquals("2.2 kΩ", ohmsLabel(2200.0))
        assertEquals("10 kΩ", ohmsLabel(10000.0))
    }
}
