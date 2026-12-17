package com.labteto.dshmobile.desktop

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pure JVM tests for RFB ServerCutText/ClientCutText Latin-1 helpers and length limits. */
class VncClipboardTest {

    @Test
    fun `client cut text encodes type padding length and latin1 bytes`() {
        assertArrayEquals(
            bytes(6, 0, 0, 0, 0, 0, 0, 0),
            VncProtocol.encodeClientCutText(""),
        )
        assertArrayEquals(
            bytes(6, 0, 0, 0, 0, 0, 0, 3, 'a'.code, 'b'.code, 'c'.code),
            VncProtocol.encodeClientCutText("abc"),
        )
        val latin1 = VncProtocol.encodeClientCutText("caf\u00e9")
        assertArrayEquals(
            bytes(6, 0, 0, 0, 0, 0, 0, 4, 'c'.code, 'a'.code, 'f'.code, 0xe9),
            latin1,
        )
        assertEquals("caf\u00e9", VncProtocol.decodeServerCutText(latin1.copyOfRange(8, latin1.size)))
    }

    @Test
    fun `client cut text announces the big endian length`() {
        val message = VncProtocol.encodeClientCutText("x".repeat(300))
        assertEquals(8 + 300, message.size)
        // 300 = 0x0000012C.
        assertEquals(0, message[4].toInt() and 0xFF)
        assertEquals(0, message[5].toInt() and 0xFF)
        assertEquals(0x01, message[6].toInt() and 0xFF)
        assertEquals(0x2C, message[7].toInt() and 0xFF)
        assertArrayEquals(ByteArray(3), message.copyOfRange(1, 4))
    }

    @Test
    fun `client cut text replaces non latin1 code points one for one`() {
        val message = VncProtocol.encodeClientCutText("\u4E2DA\uD83D\uDE00")
        assertArrayEquals(
            bytes(6, 0, 0, 0, 0, 0, 0, 3, '?'.code, 'A'.code, '?'.code),
            message,
        )
    }

    @Test
    fun `latin1 helper round trips every byte and caps at the maximum`() {
        val allLatin1 = (0..255).map { it.toChar() }.joinToString("")
        val encoded = VncProtocol.encodeClientCutText(allLatin1)
        assertEquals(8 + 256, encoded.size)
        assertEquals(
            allLatin1,
            VncProtocol.decodeServerCutText(encoded.copyOfRange(8, encoded.size)),
        )
        assertArrayEquals(
            bytes('a'.code, 'b'.code),
            VncProtocol.latin1ForClipboard("abcd", maxBytes = 2),
        )
        assertTrue(VncProtocol.latin1ForClipboard("abcd", maxBytes = 0).isEmpty())
        assertTrue(VncProtocol.latin1ForClipboard("abcd", maxBytes = -1).isEmpty())
        val capped = VncProtocol.encodeClientCutText("a".repeat(VncProtocol.MAX_CLIPBOARD_BYTES + 5))
        assertEquals(8 + VncProtocol.MAX_CLIPBOARD_BYTES, capped.size)
        val announced = ((capped[4].toInt() and 0xFF) shl 24) or
            ((capped[5].toInt() and 0xFF) shl 16) or
            ((capped[6].toInt() and 0xFF) shl 8) or
            (capped[7].toInt() and 0xFF)
        assertEquals(VncProtocol.MAX_CLIPBOARD_BYTES, announced)
    }

    @Test
    fun `server cut text decodes latin1 and honors the declared length`() {
        assertEquals("", VncProtocol.decodeServerCutText(ByteArray(0)))
        assertEquals("\u00e9A", VncProtocol.decodeServerCutText(bytes(0xE9, 'A'.code)))
        assertEquals(
            "hi",
            VncProtocol.decodeServerCutText(bytes('h'.code, 'i'.code, 'x'.code), length = 2),
        )
        assertNull(VncProtocol.decodeServerCutText(bytes('h'.code), length = 2))
        assertNull(VncProtocol.decodeServerCutText(bytes('h'.code), length = -1))
        assertEquals("\u0000\u00ff", VncProtocol.decodeServerCutText(bytes(0, 0xFF)))
    }

    @Test
    fun `clipboard length limit accepts boundaries and rejects oversize`() {
        assertTrue(VncProtocol.isValidClipboardLength(0))
        assertTrue(VncProtocol.isValidClipboardLength(VncProtocol.MAX_CLIPBOARD_BYTES))
        assertFalse(VncProtocol.isValidClipboardLength(-1))
        assertFalse(VncProtocol.isValidClipboardLength(VncProtocol.MAX_CLIPBOARD_BYTES + 1))
        assertEquals(1_048_576, VncProtocol.MAX_CLIPBOARD_BYTES)

        val atLimit = ByteArray(VncProtocol.MAX_CLIPBOARD_BYTES) { 'a'.code.toByte() }
        val decoded = VncProtocol.decodeServerCutText(atLimit, VncProtocol.MAX_CLIPBOARD_BYTES)
        assertEquals(VncProtocol.MAX_CLIPBOARD_BYTES, decoded?.length)
        assertNull(VncProtocol.decodeServerCutText(atLimit, VncProtocol.MAX_CLIPBOARD_BYTES + 1))

        val overLimit = ByteArray(VncProtocol.MAX_CLIPBOARD_BYTES + 1) { 'a'.code.toByte() }
        assertNull(VncProtocol.decodeServerCutText(overLimit))
    }

    private fun bytes(vararg values: Int): ByteArray = ByteArray(values.size) { values[it].toByte() }
}
