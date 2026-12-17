package com.labteto.dshmobile.desktop

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.Deflater

/** Pure JVM tests for the RFB ZRLE decoder in VncProtocol.kt (no android.graphics.Bitmap). */
class ZrleTest {

    @Test
    fun `client pixel format uses three byte BGRX CPIXEL`() {
        val format = VncPixelFormat()
        assertEquals(32, format.bitsPerPixel)
        assertEquals(24, format.depth)
        assertTrue(format.compactCpixel)
        assertEquals(3, format.bytesPerCpixel)
        // Little-endian BGRX CPIXEL bytes are B, G, R.
        assertEquals(0xFF112233.toInt(), format.cpixelToArgb(bytes(0x33, 0x22, 0x11)))
        // The max pixel is FFFFFF with an unused padding byte, matching encodeSetPixelFormat.
        val maxPixel = bytes(0xFF, 0xFF, 0xFF, 0x00)
        assertEquals(0xFFFFFFFF.toInt(), format.cpixelToArgb(maxPixel))
        // Depth > 24 or colour-map formats do not use the compact CPIXEL form.
        assertFalse(VncPixelFormat(depth = 30).compactCpixel)
        assertEquals(4, VncPixelFormat(depth = 30).bytesPerCpixel)
        assertFalse(VncPixelFormat(trueColor = false).compactCpixel)
        assertEquals(4, VncPixelFormat(trueColor = false).bytesPerCpixel)
    }

    @Test
    fun `cpixel layout adapts to endianness and four byte fallback`() {
        // Colour bits span both the high and low parts of the pixel: 4-byte CPIXEL.
        val split = VncPixelFormat(
            redShift = 24,
            greenShift = 16,
            blueShift = 0,
        )
        assertFalse(split.compactCpixel)
        assertEquals(4, split.bytesPerCpixel)
        assertEquals(
            0xFF443311.toInt(),
            split.cpixelToArgb(bytes(0x11, 0x22, 0x33, 0x44)),
        )
        // Big-endian format whose colour bits fit in the most significant 3 bytes.
        val bigEndianHigh = VncPixelFormat(
            bigEndian = true,
            redShift = 24,
            greenShift = 16,
            blueShift = 8,
        )
        assertTrue(bigEndianHigh.compactCpixel)
        assertEquals(3, bigEndianHigh.bytesPerCpixel)
        assertEquals(
            0xFF112233.toInt(),
            bigEndianHigh.cpixelToArgb(bytes(0x11, 0x22, 0x33)),
        )
        // 16 bpp RGB565 has 2-byte pixels and scales channels to 8 bits.
        val rgb565 = rgb565Format()
        assertEquals(2, rgb565.bytesPerCpixel)
        assertEquals(0xFFFF0000.toInt(), rgb565.cpixelToArgb(bytes(0x00, 0xF8)))
        assertEquals(0xFF00FF00.toInt(), rgb565.cpixelToArgb(bytes(0xE0, 0x07)))
        assertEquals(0xFF0000FF.toInt(), rgb565.cpixelToArgb(bytes(0x1F, 0x00)))
    }

    @Test
    fun `solid tile fills the whole rectangle`() {
        val colour = 0xFF112233.toInt()
        val pixels = decodeSingle(Payload().u8(1).cpixel(colour).build(), 3, 2)
        assertArrayEquals(IntArray(6) { colour }, pixels)
    }

    @Test
    fun `raw tile decodes BGRX CPIXELs in row major order`() {
        val payload = Payload()
            .u8(0)
            .cpixel(0xFFFF0000.toInt())
            .cpixel(0xFF00FF00.toInt())
            .cpixel(0xFF0000FF.toInt())
            .cpixel(0xFF010203.toInt())
            .build()
        assertArrayEquals(
            intArrayOf(
                0xFFFF0000.toInt(),
                0xFF00FF00.toInt(),
                0xFF0000FF.toInt(),
                0xFF010203.toInt(),
            ),
            decodeSingle(payload, 2, 2),
        )
    }

    @Test
    fun `packed palette tile with two colours ignores row padding bits`() {
        val a = 0xFF112233.toInt()
        val b = 0xFF445566.toInt()
        // Rows are [A,B,A,B,B] -> 01011 + pad 111 = 0x5F and [B,B,A,A,A] -> 11000 + pad 111 = 0xC7.
        val payload = Payload()
            .u8(2)
            .cpixel(a)
            .cpixel(b)
            .u8(0x5F)
            .u8(0xC7)
            .build()
        assertArrayEquals(
            intArrayOf(a, b, a, b, b, b, b, a, a, a),
            decodeSingle(payload, 5, 2),
        )
    }

    @Test
    fun `packed palette tile with four colours uses two bit indices`() {
        val palette = intArrayOf(
            0xFF101010.toInt(),
            0xFF202020.toInt(),
            0xFF303030.toInt(),
            0xFF404040.toInt(),
        )
        // Row 0 indices 0,1,2 -> 00 01 10 11 = 0x1B; row 1 indices 3,2,1 -> 11 10 01 11 = 0xE7.
        val payload = Payload().u8(4)
        palette.forEach { payload.cpixel(it) }
        payload.u8(0x1B).u8(0xE7)
        assertArrayEquals(
            intArrayOf(palette[0], palette[1], palette[2], palette[3], palette[2], palette[1]),
            decodeSingle(payload.build(), 3, 2),
        )
    }

    @Test
    fun `packed palette tile with sixteen colours uses four bit indices`() {
        val palette = IntArray(16) { 0xFF000000.toInt() or (it shl 16) or (it shl 8) or it }
        // Row 0 indices 0,5,15 (+ pad 0xA) -> 0x05, 0xFA; row 1 indices 15,5,0 (+ pad 0x3) -> 0xF5, 0x03.
        val payload = Payload().u8(16)
        palette.forEach { payload.cpixel(it) }
        payload.u8(0x05).u8(0xFA).u8(0xF5).u8(0x03)
        assertArrayEquals(
            intArrayOf(palette[0], palette[5], palette[15], palette[15], palette[5], palette[0]),
            decodeSingle(payload.build(), 3, 2),
        )
    }

    @Test
    fun `plain RLE runs span rows and encode 255 continuation`() {
        val a = 0xFF102030.toInt()
        val b = 0xFF405060.toInt()
        // 64x8 = 512 pixels: run A of 511 pixels ([255,255,0]) then run B of 1 pixel ([0]).
        val payload = Payload()
            .u8(128)
            .cpixel(a)
            .u8(255)
            .u8(255)
            .u8(0)
            .cpixel(b)
            .u8(0)
            .build()
        assertArrayEquals(
            IntArray(512) { if (it < 511) a else b },
            decodeSingle(payload, 64, 8),
        )
    }

    @Test
    fun `palette RLE handles single pixel runs and 255 continuation`() {
        val a = 0xFF0A0B0C.toInt()
        val b = 0xFF1A1B1C.toInt()
        // 64x5 = 320 pixels: 256 A ([0x80,255,0]), one B (0x01), then 63 B ([0x81,62]).
        val payload = Payload()
            .u8(130)
            .cpixel(a)
            .cpixel(b)
            .u8(0x80)
            .u8(255)
            .u8(0)
            .u8(0x01)
            .u8(0x81)
            .u8(62)
            .build()
        assertArrayEquals(
            IntArray(320) { if (it < 256) a else b },
            decodeSingle(payload, 64, 5),
        )
    }

    @Test
    fun `tile 64 boundary splits a 65 by 65 rectangle into four tiles`() {
        val a = 0xFF111111.toInt()
        val b = 0xFF222222.toInt()
        val c = 0xFF333333.toInt()
        val d = 0xFF444444.toInt()
        val e = 0xFF555555.toInt()
        val payload = Payload()
            .u8(1).cpixel(a)
            .u8(1).cpixel(b)
            .u8(0)
        for (x in 0 until 64) payload.cpixel(if (x % 2 == 0) c else d)
        payload.u8(1).cpixel(e)
        val expected = IntArray(65 * 65)
        for (y in 0 until 65) {
            for (x in 0 until 65) {
                expected[y * 65 + x] = when {
                    x < 64 && y < 64 -> a
                    x == 64 && y < 64 -> b
                    x < 64 -> if (x % 2 == 0) c else d
                    else -> e
                }
            }
        }
        assertArrayEquals(expected, decodeSingle(payload.build(), 65, 65))
    }

    @Test
    fun `tile callback reports RFB tile order and dimensions`() {
        val colours = intArrayOf(
            0xFF111111.toInt(),
            0xFF222222.toInt(),
            0xFF333333.toInt(),
            0xFF444444.toInt(),
        )
        val payload = Payload()
        colours.forEach { payload.u8(1).cpixel(it) }
        val compressed = encodeRects(payload.build()).single()
        val bounds = ArrayList<String>()
        val firstPixels = ArrayList<Int>()
        val decoder = ZrleDecoder()
        try {
            decoder.decodeRectTiles(compressed, 65, 65) { tx, ty, tw, th, pixels ->
                bounds.add("$tx,$ty,${tw}x$th")
                firstPixels.add(pixels[0])
            }
        } finally {
            decoder.reset()
        }
        assertEquals(
            listOf("0,0,64x64", "64,0,1x64", "0,64,64x1", "64,64,1x1"),
            bounds,
        )
        assertEquals(colours.toList(), firstPixels)
    }

    @Test
    fun `decodeRect writes into a reusable destination with an offset`() {
        val colour = 0xFF778899.toInt()
        val compressed = encodeRects(Payload().u8(1).cpixel(colour).build()).single()
        val destination = IntArray(6) { -1 }
        val decoder = ZrleDecoder()
        try {
            val returned = decoder.decodeRect(
                compressed,
                width = 2,
                height = 1,
                length = compressed.size,
                destination = destination,
                destinationOffset = 2,
            )
            assertEquals(destination, returned)
            assertArrayEquals(
                intArrayOf(-1, -1, colour, colour, -1, -1),
                destination,
            )
        } finally {
            decoder.reset()
        }
    }

    @Test
    fun `persistent zlib stream decodes consecutive rectangles`() {
        val a = 0xFF123456.toInt()
        val b = 0xFF654321.toInt()
        val chunks = encodeRects(
            Payload().u8(1).cpixel(a).build(),
            Payload().u8(1).cpixel(b).build(),
        )
        val decoder = ZrleDecoder()
        try {
            assertArrayEquals(intArrayOf(a, a), decoder.decodeRect(chunks[0], 2, 1))
            assertArrayEquals(IntArray(6) { b }, decoder.decodeRect(chunks[1], 3, 2))
        } finally {
            decoder.reset()
        }
    }

    @Test
    fun `reset starts a new zlib stream after a reconnect`() {
        val a = 0xFF0F0F0F.toInt()
        val b = 0xFFF0F0F0.toInt()
        val first = encodeRects(Payload().u8(1).cpixel(a).build()).single()
        val second = encodeRects(Payload().u8(1).cpixel(b).build()).single()
        val decoder = ZrleDecoder()
        try {
            assertArrayEquals(intArrayOf(a), decoder.decodeRect(first, 1, 1))
            decoder.reset()
            assertArrayEquals(intArrayOf(b), decoder.decodeRect(second, 1, 1))
        } finally {
            decoder.reset()
        }
    }

    @Test
    fun `zero area rectangle leaves the zlib stream usable`() {
        val colour = 0xFF010203.toInt()
        val compressed = encodeRects(Payload().u8(1).cpixel(colour).build()).single()
        val decoder = ZrleDecoder()
        try {
            assertArrayEquals(IntArray(0), decoder.decodeRect(ByteArray(0), 0, 0))
            assertArrayEquals(intArrayOf(colour), decoder.decodeRect(compressed, 1, 1))
        } finally {
            decoder.reset()
        }
    }

    @Test
    fun `decoder uses two byte CPIXELs for a sixteen bit pixel format`() {
        val payload = Payload()
            .u8(0)
            .bytes(0x00, 0xF8)
            .bytes(0xE0, 0x07)
            .bytes(0x1F, 0x00)
            .build()
        assertArrayEquals(
            intArrayOf(0xFFFF0000.toInt(), 0xFF00FF00.toInt(), 0xFF0000FF.toInt()),
            decodeSingle(payload, 3, 1, format = rgb565Format()),
        )
    }

    @Test
    fun `decoder uses four byte CPIXELs when the format does not fit three bytes`() {
        val format = VncPixelFormat(redShift = 24, greenShift = 16, blueShift = 0)
        val payload = Payload()
            .u8(1)
            .bytes(0x11, 0x22, 0x33, 0x44)
            .build()
        assertArrayEquals(intArrayOf(0xFF443311.toInt()), decodeSingle(payload, 1, 1, format = format))
    }

    @Test
    fun `invalid subencodings are rejected`() {
        for (invalid in intArrayOf(17, 126, 127, 129)) {
            assertDecodeFails(Payload().u8(invalid).build(), 2, 2)
        }
    }

    @Test
    fun `packed palette index beyond palette size is rejected`() {
        val payload = Payload().u8(3)
        payload.cpixel(0xFF111111.toInt()).cpixel(0xFF222222.toInt()).cpixel(0xFF333333.toInt())
        payload.u8(0x30) // 2-bit indices 00, 11 -> second index 3 is outside a 3-colour palette.
        assertDecodeFails(payload.build(), 2, 1)
    }

    @Test
    fun `palette RLE index beyond palette size is rejected`() {
        val payload = Payload()
            .u8(130)
            .cpixel(0xFF111111.toInt())
            .cpixel(0xFF222222.toInt())
            .u8(0x02)
            .build()
        assertDecodeFails(payload, 2, 1)
    }

    @Test
    fun `run lengths longer than remaining tile pixels are rejected`() {
        val plain = Payload()
            .u8(128)
            .cpixel(0xFF111111.toInt())
            .u8(10)
            .build()
        assertDecodeFails(plain, 2, 2)
        val palette = Payload()
            .u8(130)
            .cpixel(0xFF111111.toInt())
            .cpixel(0xFF222222.toInt())
            .u8(0x80)
            .u8(10)
            .build()
        assertDecodeFails(palette, 2, 2)
    }

    @Test
    fun `truncated trailing and corrupt ZRLE streams are rejected`() {
        val raw = Payload().u8(0)
        for (i in 0 until 64) {
            raw.cpixel(
                0xFF000000.toInt() or
                    (i shl 16) or
                    ((i * 3 and 0xFF) shl 8) or
                    (i * 7 and 0xFF),
            )
        }
        val compressed = encodeRects(raw.build()).single()
        val truncated = compressed.copyOf(compressed.size / 2)
        val decoder = ZrleDecoder()
        try {
            assertZrleFails { decoder.decodeRect(truncated, 8, 8) }
        } finally {
            decoder.reset()
        }
        assertDecodeFails(Payload().u8(1).cpixel(0xFF111111.toInt()).u8(0).build(), 2, 1)
        val corruptDecoder = ZrleDecoder()
        try {
            assertZrleFails {
                corruptDecoder.decodeRect(bytes(0x78, 0x9C, 0xFF, 0xFF, 0x00, 0x00), 2, 2)
            }
        } finally {
            corruptDecoder.reset()
        }
    }

    @Test
    fun `zero length and out of range decoder arguments are rejected`() {
        val decoder = ZrleDecoder()
        try {
            assertZrleFails { decoder.decodeRect(ByteArray(0), 2, 2) }
        } finally {
            decoder.reset()
        }
        val valid = encodeRects(Payload().u8(1).cpixel(0xFF111111.toInt()).build()).single()
        val argumentDecoder = ZrleDecoder()
        try {
            assertIllegalArgument { argumentDecoder.decodeRect(valid, -1, 1) }
            assertIllegalArgument { argumentDecoder.decodeRect(valid, 1, -1) }
            assertIllegalArgument { argumentDecoder.decodeRect(valid, 1, 1, valid.size + 1) }
            assertIllegalArgument {
                argumentDecoder.decodeRect(valid, 2, 2, valid.size, IntArray(3))
            }
        } finally {
            argumentDecoder.reset()
        }
    }

    @Test
    fun `zrle length cap and logical rectangle bounds are enforced`() {
        assertTrue(VncProtocol.isValidZrleLength(0L))
        assertTrue(VncProtocol.isValidZrleLength(VncProtocol.MAX_ZRLE_BYTES.toLong()))
        assertFalse(VncProtocol.isValidZrleLength(VncProtocol.MAX_ZRLE_BYTES + 1L))
        assertFalse(VncProtocol.isValidZrleLength(-1L))
        assertFalse(VncProtocol.isValidZrleLength(0xFFFFFFFFL))
        assertEquals(16, VncProtocol.ENCODING_ZRLE)
        assertEquals(64, VncProtocol.ZRLE_TILE_SIZE)
        assertTrue(VncProtocol.rectWithin(0, 0, 64, 64, 64, 64))
        assertFalse(VncProtocol.rectWithin(1, 0, 64, 64, 64, 64))
        assertFalse(VncProtocol.rectWithin(0, 1, 64, 64, 64, 64))
    }

    private fun rgb565Format(): VncPixelFormat = VncPixelFormat(
        bitsPerPixel = 16,
        depth = 16,
        redMax = 31,
        greenMax = 63,
        blueMax = 31,
        redShift = 11,
        greenShift = 5,
        blueShift = 0,
    )

    private fun decodeSingle(
        payload: ByteArray,
        width: Int,
        height: Int,
        format: VncPixelFormat = VncPixelFormat(),
    ): IntArray {
        val compressed = encodeRects(payload).single()
        val decoder = ZrleDecoder(format)
        try {
            return decoder.decodeRect(compressed, width, height)
        } finally {
            decoder.reset()
        }
    }

    private fun assertDecodeFails(
        payload: ByteArray,
        width: Int,
        height: Int,
        format: VncPixelFormat = VncPixelFormat(),
    ) {
        val compressed = encodeRects(payload).single()
        val decoder = ZrleDecoder(format)
        try {
            assertZrleFails { decoder.decodeRect(compressed, width, height) }
        } finally {
            decoder.reset()
        }
    }

    private fun assertZrleFails(block: () -> Unit) {
        try {
            block()
        } catch (_: ZrleException) {
            return
        }
        throw AssertionError("expected ZrleException")
    }

    private fun assertIllegalArgument(block: () -> Unit) {
        try {
            block()
        } catch (_: IllegalArgumentException) {
            return
        }
        throw AssertionError("expected IllegalArgumentException")
    }

    /**
     * Compress each rectangle as one ZRLE chunk using a single persistent Deflater. Each chunk
     * ends with Z_SYNC_FLUSH, matching TigerVNC's server: one zlib stream per connection, flushed
     * to a byte boundary after every rectangle.
     */
    private fun encodeRects(vararg rectangles: ByteArray): List<ByteArray> {
        val deflater = Deflater()
        try {
            val buffer = ByteArray(8192)
            return rectangles.map { uncompressed ->
                val output = ByteArrayOutputStream()
                deflater.setInput(uncompressed)
                while (true) {
                    val count = deflater.deflate(buffer, 0, buffer.size, Deflater.SYNC_FLUSH)
                    if (count <= 0) break
                    output.write(buffer, 0, count)
                }
                output.toByteArray()
            }
        } finally {
            deflater.end()
        }
    }

    private class Payload {
        private val output = ByteArrayOutputStream()

        fun u8(value: Int): Payload {
            output.write(value and 0xFF)
            return this
        }

        fun bytes(vararg values: Int): Payload {
            for (value in values) output.write(value and 0xFF)
            return this
        }

        /** Default client pixel format: 3-byte little-endian BGRX CPIXEL (B, G, R). */
        fun cpixel(argb: Int): Payload {
            output.write(argb and 0xFF)
            output.write((argb ushr 8) and 0xFF)
            output.write((argb ushr 16) and 0xFF)
            return this
        }

        fun build(): ByteArray = output.toByteArray()
    }

    private fun bytes(vararg values: Int): ByteArray = ByteArray(values.size) { values[it].toByte() }
}
