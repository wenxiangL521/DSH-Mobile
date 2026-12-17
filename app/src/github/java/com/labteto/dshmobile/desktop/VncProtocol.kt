package com.labteto.dshmobile.desktop

import java.util.zip.DataFormatException
import java.util.zip.Inflater
import kotlin.math.roundToInt

/**
 * Pure RFB 3.8 wire helpers and framing/geometry math shared by [VncClient] and the desktop UI.
 *
 * This file deliberately has no android.* dependency so every encoder, raw-pixel conversion and
 * resize transition can be exercised by plain JVM unit tests.
 */
object VncProtocol {
    // RFB PointerEvent button-mask bits. Bit 0 is button 1 (left), bit 1 is button 2 (middle),
    // bit 2 is button 3 (right); wheel and extended buttons follow.
    const val BUTTON_LEFT = 1
    const val BUTTON_MIDDLE = 2
    const val BUTTON_RIGHT = 4
    const val BUTTON_WHEEL_UP = 8
    const val BUTTON_WHEEL_DOWN = 16
    const val BUTTON_LEFT_EXTRA = 32
    const val BUTTON_RIGHT_EXTRA = 64

    const val MIN_DESKTOP_SIDE = 64
    const val MAX_DESKTOP_SIDE = 2048

    const val ENCODING_RAW = 0
    const val ENCODING_COPY_RECT = 1
    const val ENCODING_ZRLE = 16
    const val ENCODING_EXTENDED_DESKTOP_SIZE = -308
    const val ENCODING_DESKTOP_SIZE = -223

    /** Largest ServerCutText/ClientCutText payload we read or send (1 MiB of Latin-1 text). */
    const val MAX_CLIPBOARD_BYTES = 1_048_576

    /** RFB ZRLE divides a rectangle into tiles of at most this many pixels per side. */
    const val ZRLE_TILE_SIZE = 64

    /** Hard cap for one ZRLE rectangle's compressed payload. */
    const val MAX_ZRLE_BYTES = 32 * 1024 * 1024

    val DEFAULT_ENCODINGS: IntArray = intArrayOf(
        ENCODING_ZRLE,
        ENCODING_RAW,
        ENCODING_COPY_RECT,
        ENCODING_EXTENDED_DESKTOP_SIZE,
        ENCODING_DESKTOP_SIZE,
    )

    fun pointerButtonMask(rightClick: Boolean): Int =
        if (rightClick) BUTTON_RIGHT else BUTTON_LEFT

    fun wheelButtonMask(up: Boolean): Int =
        if (up) BUTTON_WHEEL_UP else BUTTON_WHEEL_DOWN

    fun isValidDesktopSize(width: Int, height: Int): Boolean =
        width in MIN_DESKTOP_SIDE..MAX_DESKTOP_SIDE &&
            height in MIN_DESKTOP_SIDE..MAX_DESKTOP_SIDE

    /** RFB PointerEvent (6 bytes): type, button mask, x (u16), y (u16). */
    fun encodePointerEvent(x: Int, y: Int, buttonMask: Int): ByteArray {
        val message = ByteArray(6)
        message[0] = 5
        message[1] = (buttonMask and 0xFF).toByte()
        putShort(message, 2, x.coerceIn(0, 0xFFFF))
        putShort(message, 4, y.coerceIn(0, 0xFFFF))
        return message
    }

    /** RFB KeyEvent (8 bytes): type, down flag, 2 pad bytes, keysym (u32). */
    fun encodeKeyEvent(keysym: Int, down: Boolean): ByteArray {
        val message = ByteArray(8)
        message[0] = 4
        message[1] = if (down) 1 else 0
        putInt(message, 4, keysym)
        return message
    }

    /** RFB FramebufferUpdateRequest (10 bytes). */
    fun encodeFramebufferUpdateRequest(
        incremental: Boolean,
        width: Int,
        height: Int,
        x: Int = 0,
        y: Int = 0,
    ): ByteArray {
        val message = ByteArray(10)
        message[0] = 3
        message[1] = if (incremental) 1 else 0
        putShort(message, 2, x)
        putShort(message, 4, y)
        putShort(message, 6, width)
        putShort(message, 8, height)
        return message
    }

    /**
     * RFB SetPixelFormat (20 bytes): 32 bpp, depth 24, little-endian true colour with
     * red shift 16 / green shift 8 / blue shift 0. On the wire each pixel is therefore B, G, R, X,
     * matching [decodeRawBgrx].
     */
    fun encodeSetPixelFormat(): ByteArray {
        val message = ByteArray(20)
        message[0] = 0
        message[4] = 32
        message[5] = 24
        message[6] = 0
        message[7] = 1
        putShort(message, 8, 255)
        putShort(message, 10, 255)
        putShort(message, 12, 255)
        message[14] = 16
        message[15] = 8
        message[16] = 0
        return message
    }

    /** RFB SetEncodings (4 + 4 * count bytes). */
    fun encodeSetEncodings(encodings: IntArray = DEFAULT_ENCODINGS): ByteArray {
        val message = ByteArray(4 + encodings.size * 4)
        message[0] = 2
        putShort(message, 2, encodings.size)
        for (index in encodings.indices) {
            putInt(message, 4 + index * 4, encodings[index])
        }
        return message
    }

    /** RFB SetDesktopSize (24 bytes) describing one screen. */
    fun encodeSetDesktopSize(width: Int, height: Int, screenId: Int = 0): ByteArray {
        val message = ByteArray(24)
        message[0] = 251.toByte()
        putShort(message, 2, width)
        putShort(message, 4, height)
        message[6] = 1
        putInt(message, 8, screenId)
        putShort(message, 12, 0)
        putShort(message, 14, 0)
        putShort(message, 16, width)
        putShort(message, 18, height)
        putInt(message, 20, 0)
        return message
    }

    fun bgrxToArgb(blue: Int, green: Int, red: Int): Int =
        (0xFF shl 24) or
            ((red and 0xFF) shl 16) or
            ((green and 0xFF) shl 8) or
            (blue and 0xFF)

    /**
     * Convert [width] x [height] raw BGRX pixels (fourth padding byte ignored) from [source] into
     * ARGB ints in [destination]. The destination may be a reusable buffer larger than this block.
     */
    fun decodeRawBgrx(
        source: ByteArray,
        width: Int,
        height: Int,
        destination: IntArray = IntArray(width * height),
        sourceOffset: Int = 0,
        destinationOffset: Int = 0,
    ): IntArray {
        if (width < 0 || height < 0) throw IllegalArgumentException("negative raw rectangle")
        val pixels = width * height
        val bytes = pixels * 4
        if (sourceOffset < 0 || destinationOffset < 0 ||
            sourceOffset + bytes > source.size ||
            destinationOffset + pixels > destination.size
        ) {
            throw IllegalArgumentException("raw buffer too small")
        }
        var src = sourceOffset
        var dst = destinationOffset
        repeat(pixels) {
            val b = source[src].toInt() and 0xFF
            val g = source[src + 1].toInt() and 0xFF
            val r = source[src + 2].toInt() and 0xFF
            destination[dst++] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            src += 4
        }
        return destination
    }

    /** X11/RFB keysym for a Unicode code point, matching the client's text-input mapping. */
    fun keysymForCodePoint(codePoint: Int): Int = when {
        codePoint == '\n'.code || codePoint == '\r'.code -> 0xff0d
        codePoint == '\t'.code -> 0xff09
        codePoint == '\b'.code -> 0xff08
        codePoint in 0x20..0x7e || codePoint in 0xa0..0xff -> codePoint
        else -> 0x01000000 or codePoint
    }

    fun keysymsForText(text: String): List<Int> {
        val keysyms = ArrayList<Int>(text.length)
        var index = 0
        while (index < text.length) {
            val codePoint = text.codePointAt(index)
            index += Character.charCount(codePoint)
            keysyms.add(keysymForCodePoint(codePoint))
        }
        return keysyms
    }

    fun isValidClipboardLength(length: Int): Boolean = length in 0..MAX_CLIPBOARD_BYTES

    /** True when a ZRLE rectangle's unsigned 32-bit compressed length is within our cap. */
    fun isValidZrleLength(length: Long): Boolean {
        val maximum = MAX_ZRLE_BYTES.toLong()
        return length in 0L..maximum
    }

    /** ISO-8859-1 clipboard bytes, replacing unrepresentable code points with '?' one-for-one. */
    fun latin1ForClipboard(text: String, maxBytes: Int = MAX_CLIPBOARD_BYTES): ByteArray {
        val limit = maxBytes.coerceIn(0, MAX_CLIPBOARD_BYTES)
        val bytes = ByteArray(minOf(text.length, limit))
        var count = 0
        var index = 0
        while (index < text.length && count < bytes.size) {
            val codePoint = text.codePointAt(index)
            index += Character.charCount(codePoint)
            bytes[count++] = if (codePoint <= 0xFF) codePoint.toByte() else '?'.code.toByte()
        }
        return if (count == bytes.size) bytes else bytes.copyOf(count)
    }

    /**
     * RFB ClientCutText (type 6, 3 pad bytes, u32 length, ISO-8859-1 text). RFB clipboard text is
     * plain Latin-1; characters outside that repertoire become '?' and the payload is capped at
     * [MAX_CLIPBOARD_BYTES] so the announced length always matches the bytes sent.
     */
    fun encodeClientCutText(text: String): ByteArray {
        val payload = latin1ForClipboard(text)
        val message = ByteArray(8 + payload.size)
        message[0] = 6
        putInt(message, 4, payload.size)
        payload.copyInto(message, destinationOffset = 8)
        return message
    }

    /**
     * Decode a ServerCutText payload as ISO-8859-1. Returns null when [length] is negative, larger
     * than [bytes] or above [MAX_CLIPBOARD_BYTES]; an empty payload decodes to the empty string.
     */
    fun decodeServerCutText(bytes: ByteArray, length: Int = bytes.size): String? {
        if (!isValidClipboardLength(length) || length > bytes.size) return null
        return String(bytes, 0, length, Charsets.ISO_8859_1)
    }

    /** True when rectangle [x],[y],[width],[height] fits inside the logical framebuffer. */
    fun rectWithin(
        x: Int,
        y: Int,
        width: Int,
        height: Int,
        screenWidth: Int,
        screenHeight: Int,
    ): Boolean {
        if (screenWidth <= 0 || screenHeight <= 0) return false
        if (x < 0 || y < 0 || width < 0 || height < 0) return false
        return x + width <= screenWidth && y + height <= screenHeight
    }

    /** Map a view-space point to framebuffer pixels, accounting for centred letterboxing. */
    fun mapToVnc(
        positionX: Float,
        positionY: Float,
        viewWidth: Int,
        viewHeight: Int,
        screenWidth: Int,
        screenHeight: Int,
    ): Pair<Int, Int> {
        if (screenWidth <= 0 || screenHeight <= 0 || viewWidth <= 0 || viewHeight <= 0) {
            return 0 to 0
        }
        val scale = minOf(
            viewWidth.toFloat() / screenWidth,
            viewHeight.toFloat() / screenHeight,
        )
        val dx = (viewWidth - screenWidth * scale) / 2f
        val dy = (viewHeight - screenHeight * scale) / 2f
        val x = ((positionX - dx) / scale).toInt().coerceIn(0, screenWidth - 1)
        val y = ((positionY - dy) / scale).toInt().coerceIn(0, screenHeight - 1)
        return x to y
    }

    /**
     * Pick a 720-short-side desktop geometry for a view aspect ratio, clamped to 960..2048 on
     * the long side and rounded to even dimensions. Mirrors DesktopManager's initial geometry.
     */
    fun desktopSizeForAspect(aspect: Float, shortSide: Int = 720): Pair<Int, Int> {
        val safeAspect = if (aspect.isNaN()) 16f / 9f else aspect
        val clamped = safeAspect.coerceIn(0.3f, 3.5f)
        val rawLong = if (clamped >= 1f) shortSide * clamped else shortSide / clamped
        val longSide = rawLong.roundToInt().coerceIn(960, 2048).let {
            if (it % 2 == 0) it else it + 1
        }
        return if (clamped >= 1f) longSide to shortSide else shortSide to longSide
    }

    private fun putShort(destination: ByteArray, offset: Int, value: Int) {
        destination[offset] = (value ushr 8).toByte()
        destination[offset + 1] = value.toByte()
    }

    private fun putInt(destination: ByteArray, offset: Int, value: Int) {
        destination[offset] = (value ushr 24).toByte()
        destination[offset + 1] = (value ushr 16).toByte()
        destination[offset + 2] = (value ushr 8).toByte()
        destination[offset + 3] = value.toByte()
    }
}

/**
 * Pure RFB pixel format description used by the ZRLE decoder.
 *
 * The defaults mirror [VncProtocol.encodeSetPixelFormat]: 32 bits-per-pixel, depth 24,
 * little-endian true colour BGRX with red shift 16, green shift 8 and blue shift 0. Because all
 * colour bits fit in the least significant three bytes, RFC 6143 7.7.5 makes its ZRLE CPIXEL
 * three bytes long (B, G, R) instead of a full four-byte PIXEL.
 */
data class VncPixelFormat(
    val bitsPerPixel: Int = 32,
    val depth: Int = 24,
    val bigEndian: Boolean = false,
    val trueColor: Boolean = true,
    val redMax: Int = 255,
    val greenMax: Int = 255,
    val blueMax: Int = 255,
    val redShift: Int = 16,
    val greenShift: Int = 8,
    val blueShift: Int = 0,
) {
    init {
        require(bitsPerPixel == 8 || bitsPerPixel == 16 || bitsPerPixel == 32) {
            "unsupported bits-per-pixel: $bitsPerPixel"
        }
        require(depth in 1..bitsPerPixel) { "invalid depth: $depth" }
        require(redMax in 1..255 && greenMax in 1..255 && blueMax in 1..255) {
            "invalid colour max"
        }
        require(
            redShift in 0 until bitsPerPixel &&
                greenShift in 0 until bitsPerPixel &&
                blueShift in 0 until bitsPerPixel,
        ) { "invalid colour shift" }
    }

    val bytesPerPixel: Int
        get() = bitsPerPixel / 8

    private val colourMask: Int
        get() = (redMax shl redShift) or (greenMax shl greenShift) or (blueMax shl blueShift)

    private val colourBitsInLeastSignificantThreeBytes: Boolean
        get() = (colourMask and 0xFF000000.toInt()) == 0

    private val colourBitsInMostSignificantThreeBytes: Boolean
        get() = (colourMask and 0xFF) == 0

    /**
     * True when RFC 6143's special compact CPIXEL applies: true colour, 32 bpp, depth 24 or less,
     * and every colour bit fits in either the least or the most significant three bytes.
     */
    val compactCpixel: Boolean
        get() = trueColor && bitsPerPixel == 32 && depth <= 24 &&
            (colourBitsInLeastSignificantThreeBytes || colourBitsInMostSignificantThreeBytes)

    private val cpixelUsesLeastSignificantThreeBytes: Boolean
        get() = colourBitsInLeastSignificantThreeBytes

    val bytesPerCpixel: Int
        get() = if (compactCpixel) 3 else bytesPerPixel

    /** Convert one encoded CPIXEL starting at [offset] in [source] into opaque ARGB (0xFFRRGGBB). */
    fun cpixelToArgb(source: ByteArray, offset: Int = 0): Int {
        val size = bytesPerCpixel
        if (offset < 0 || size > source.size - offset) {
            throw IllegalArgumentException("CPIXEL source too small")
        }
        val pixelValue = when {
            bitsPerPixel == 8 -> source[offset].toInt() and 0xFF
            bitsPerPixel == 16 -> {
                val b0 = source[offset].toInt() and 0xFF
                val b1 = source[offset + 1].toInt() and 0xFF
                if (bigEndian) {
                    (b0 shl 8) or b1
                } else {
                    (b1 shl 8) or b0
                }
            }
            compactCpixel -> {
                val cp0 = source[offset].toInt() and 0xFF
                val cp1 = source[offset + 1].toInt() and 0xFF
                val cp2 = source[offset + 2].toInt() and 0xFF
                if (bigEndian) {
                    if (cpixelUsesLeastSignificantThreeBytes) {
                        (cp0 shl 16) or (cp1 shl 8) or cp2
                    } else {
                        (cp0 shl 24) or (cp1 shl 16) or (cp2 shl 8)
                    }
                } else {
                    if (cpixelUsesLeastSignificantThreeBytes) {
                        (cp2 shl 16) or (cp1 shl 8) or cp0
                    } else {
                        (cp2 shl 24) or (cp1 shl 16) or (cp0 shl 8)
                    }
                }
            }
            else -> {
                val b0 = source[offset].toInt() and 0xFF
                val b1 = source[offset + 1].toInt() and 0xFF
                val b2 = source[offset + 2].toInt() and 0xFF
                val b3 = source[offset + 3].toInt() and 0xFF
                if (bigEndian) {
                    (b0 shl 24) or (b1 shl 16) or (b2 shl 8) or b3
                } else {
                    (b3 shl 24) or (b2 shl 16) or (b1 shl 8) or b0
                }
            }
        }
        val red = (pixelValue ushr redShift) and redMax
        val green = (pixelValue ushr greenShift) and greenMax
        val blue = (pixelValue ushr blueShift) and blueMax
        return (0xFF shl 24) or
            (scaleChannel(red, redMax) shl 16) or
            (scaleChannel(green, greenMax) shl 8) or
            scaleChannel(blue, blueMax)
    }

    private fun scaleChannel(value: Int, max: Int): Int =
        if (max == 255) value and 0xFF else (value * 255 + max / 2) / max
}

/** Malformed ZRLE payload or zlib stream; [VncClient] turns this into a connection failure. */
class ZrleException(message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * Pure JVM RFB ZRLE decoder (RFC 6143 7.7.6, encoding 16).
 *
 * One [Inflater] is kept across rectangles because RFB uses one zlib stream per connection: the
 * server flushes it to a byte boundary (zlib Z_SYNC_FLUSH) after every ZRLE rectangle without
 * ending or resetting it, which is also what TigerVNC's ZRLEEncoder/ZlibOutStream do. Call
 * [reset] when a connection ends or before reconnecting so the next stream starts fresh.
 *
 * [decodeRect] and [decodeRectTiles] expect the compressed bytes of exactly one ZRLE rectangle
 * for a width x height rectangle. Tiles are decoded in RFB order (64x64, left-to-right then
 * top-to-bottom) and delivered as opaque ARGB ints.
 */
class ZrleDecoder(
    private val pixelFormat: VncPixelFormat = VncPixelFormat(),
) {
    private var inflater: Inflater? = null
    private val inflated = ByteArray(INFLATE_BUFFER_SIZE)
    private var inflatedPosition = 0
    private var inflatedLimit = 0
    private val tilePixels = IntArray(VncProtocol.ZRLE_TILE_SIZE * VncProtocol.ZRLE_TILE_SIZE)
    private val pixelScratch = ByteArray(4)
    private val rawTileBytes = ByteArray(VncProtocol.ZRLE_TILE_SIZE * VncProtocol.ZRLE_TILE_SIZE * 4)
    private val palette = IntArray(128)

    /** End the persistent zlib stream; the next rectangle starts a new stream. */
    @Synchronized
    fun reset() {
        val current = inflater
        inflater = null
        inflatedPosition = 0
        inflatedLimit = 0
        if (current != null) runCatching { current.end() }
    }

    /** Decode one rectangle into a newly allocated width*height ARGB array. */
    @Synchronized
    fun decodeRect(
        compressed: ByteArray,
        width: Int,
        height: Int,
        length: Int = compressed.size,
    ): IntArray {
        val destination = IntArray(checkedPixelCount(width, height))
        decodeInternal(compressed, width, height, length) { tileX, tileY, tileWidth, tileHeight, pixels ->
            for (row in 0 until tileHeight) {
                System.arraycopy(
                    pixels,
                    row * tileWidth,
                    destination,
                    (tileY + row) * width + tileX,
                    tileWidth,
                )
            }
        }
        return destination
    }

    /** Decode one rectangle into [destination] starting at [destinationOffset]. */
    @Synchronized
    fun decodeRect(
        compressed: ByteArray,
        width: Int,
        height: Int,
        length: Int,
        destination: IntArray,
        destinationOffset: Int = 0,
    ): IntArray {
        val count = checkedPixelCount(width, height)
        if (destinationOffset < 0 || destinationOffset > destination.size ||
            count > destination.size - destinationOffset
        ) {
            throw IllegalArgumentException("ZRLE destination buffer too small")
        }
        decodeInternal(compressed, width, height, length) { tileX, tileY, tileWidth, tileHeight, pixels ->
            for (row in 0 until tileHeight) {
                System.arraycopy(
                    pixels,
                    row * tileWidth,
                    destination,
                    destinationOffset + (tileY + row) * width + tileX,
                    tileWidth,
                )
            }
        }
        return destination
    }

    /**
     * Decode one rectangle tile by tile. [onTile] receives the tile origin/size and a reusable
     * ARGB buffer holding tileWidth*tileHeight pixels row-major; the buffer is only valid during
     * the callback.
     */
    @Synchronized
    fun decodeRectTiles(
        compressed: ByteArray,
        width: Int,
        height: Int,
        length: Int = compressed.size,
        onTile: (tileX: Int, tileY: Int, tileWidth: Int, tileHeight: Int, pixels: IntArray) -> Unit,
    ) {
        decodeInternal(compressed, width, height, length, onTile)
    }

    private fun checkedPixelCount(width: Int, height: Int): Int {
        if (width < 0 || height < 0) throw IllegalArgumentException("negative ZRLE rectangle")
        val pixels = width.toLong() * height.toLong()
        if (pixels > Int.MAX_VALUE) throw IllegalArgumentException("ZRLE rectangle too large")
        return pixels.toInt()
    }

    private fun ensureInflater(): Inflater {
        val existing = inflater
        if (existing != null) return existing
        val created = Inflater()
        inflater = created
        return created
    }

    private fun decodeInternal(
        compressed: ByteArray,
        width: Int,
        height: Int,
        length: Int,
        onTile: (tileX: Int, tileY: Int, tileWidth: Int, tileHeight: Int, pixels: IntArray) -> Unit,
    ) {
        checkedPixelCount(width, height)
        if (length < 0 || length > compressed.size) {
            throw IllegalArgumentException("invalid ZRLE data length")
        }
        val inf = ensureInflater()
        if (inflatedPosition != inflatedLimit) {
            throw ZrleException("previous ZRLE rectangle left unread pixels")
        }
        if (inf.remaining != 0) {
            throw ZrleException("previous ZRLE rectangle left compressed bytes")
        }
        if (length > 0) {
            inf.setInput(compressed, 0, length)
        }
        var tileY = 0
        while (tileY < height) {
            val tileHeight = minOf(VncProtocol.ZRLE_TILE_SIZE, height - tileY)
            var tileX = 0
            while (tileX < width) {
                val tileWidth = minOf(VncProtocol.ZRLE_TILE_SIZE, width - tileX)
                decodeTile(tileWidth, tileHeight)
                onTile(tileX, tileY, tileWidth, tileHeight, tilePixels)
                tileX += VncProtocol.ZRLE_TILE_SIZE
            }
            tileY += VncProtocol.ZRLE_TILE_SIZE
        }
        finishRectangle(inf)
    }

    /** Consume the rest of the rectangle's compressed bytes and verify no extra pixels follow. */
    private fun finishRectangle(inf: Inflater) {
        if (inflatedPosition != inflatedLimit) {
            throw ZrleException("ZRLE rectangle has extra decompressed data")
        }
        while (true) {
            val before = inf.remaining
            val produced = inflateInto(inf)
            if (produced > 0) {
                throw ZrleException("ZRLE rectangle has extra decompressed data")
            }
            if (inf.finished()) {
                if (inf.remaining != 0) {
                    throw ZrleException("ZRLE rectangle has trailing compressed data")
                }
                // RFC 6143 uses one zlib stream per connection, but tolerate a server that ends
                // its stream at a rectangle boundary by starting fresh for the next rectangle.
                reset()
                return
            }
            if (inf.needsDictionary()) {
                throw ZrleException("ZRLE zlib stream requires a dictionary")
            }
            if (inf.needsInput()) return
            if (inf.remaining == before) {
                throw ZrleException("ZRLE inflater made no progress")
            }
        }
    }

    private fun inflateInto(inf: Inflater): Int {
        return try {
            inf.inflate(inflated, 0, inflated.size)
        } catch (e: DataFormatException) {
            throw ZrleException("invalid ZRLE zlib stream", e)
        }
    }

    private fun fill() {
        val inf = ensureInflater()
        while (true) {
            val before = inf.remaining
            val produced = inflateInto(inf)
            if (produced > 0) {
                inflatedPosition = 0
                inflatedLimit = produced
                return
            }
            if (inf.finished()) throw ZrleException("ZRLE zlib stream ended early")
            if (inf.needsDictionary()) throw ZrleException("ZRLE zlib stream requires a dictionary")
            if (inf.needsInput()) throw ZrleException("truncated ZRLE data")
            if (inf.remaining == before) {
                throw ZrleException("ZRLE inflater made no progress")
            }
        }
    }

    private fun readByte(): Int {
        if (inflatedPosition >= inflatedLimit) fill()
        return inflated[inflatedPosition++].toInt() and 0xFF
    }

    private fun readBytes(destination: ByteArray, count: Int) {
        var written = 0
        var remaining = count
        while (remaining > 0) {
            if (inflatedPosition >= inflatedLimit) fill()
            val available = minOf(remaining, inflatedLimit - inflatedPosition)
            System.arraycopy(inflated, inflatedPosition, destination, written, available)
            inflatedPosition += available
            written += available
            remaining -= available
        }
    }

    private fun decodeTile(tileWidth: Int, tileHeight: Int) {
        val subencoding = readByte()
        val pixelCount = tileWidth * tileHeight
        when {
            subencoding == 0 -> decodeRawTile(pixelCount)
            subencoding == 1 -> {
                val colour = readCpixel()
                tilePixels.fill(colour, 0, pixelCount)
            }
            subencoding in 2..16 -> decodePackedPaletteTile(subencoding, tileWidth, tileHeight)
            subencoding == 128 -> decodePlainRleTile(pixelCount)
            subencoding in 130..255 -> decodePaletteRleTile(subencoding - 128, pixelCount)
            else -> throw ZrleException("invalid ZRLE subencoding: $subencoding")
        }
    }

    private fun decodeRawTile(pixelCount: Int) {
        val cpixelBytes = pixelFormat.bytesPerCpixel
        readBytes(rawTileBytes, pixelCount * cpixelBytes)
        var sourceOffset = 0
        for (index in 0 until pixelCount) {
            tilePixels[index] = pixelFormat.cpixelToArgb(rawTileBytes, sourceOffset)
            sourceOffset += cpixelBytes
        }
    }

    private fun readCpixel(): Int {
        val size = pixelFormat.bytesPerCpixel
        for (index in 0 until size) {
            pixelScratch[index] = readByte().toByte()
        }
        return pixelFormat.cpixelToArgb(pixelScratch, 0)
    }

    private fun readPalette(paletteSize: Int) {
        for (index in 0 until paletteSize) {
            palette[index] = readCpixel()
        }
    }

    private fun decodePackedPaletteTile(paletteSize: Int, tileWidth: Int, tileHeight: Int) {
        readPalette(paletteSize)
        val bitsPerIndex = when {
            paletteSize == 2 -> 1
            paletteSize <= 4 -> 2
            else -> 4
        }
        val indicesPerByte = 8 / bitsPerIndex
        val indexMask = (1 shl bitsPerIndex) - 1
        var destination = 0
        for (row in 0 until tileHeight) {
            var remainingPixels = tileWidth
            while (remainingPixels > 0) {
                val packed = readByte()
                val count = minOf(remainingPixels, indicesPerByte)
                for (slot in 0 until count) {
                    val shift = 8 - bitsPerIndex * (slot + 1)
                    val index = (packed ushr shift) and indexMask
                    if (index >= paletteSize) {
                        throw ZrleException("ZRLE palette index out of range")
                    }
                    tilePixels[destination++] = palette[index]
                }
                remainingPixels -= count
            }
        }
    }

    private fun decodePlainRleTile(pixelCount: Int) {
        var filled = 0
        while (filled < pixelCount) {
            val colour = readCpixel()
            val runLength = readRunLength(pixelCount - filled)
            tilePixels.fill(colour, filled, filled + runLength)
            filled += runLength
        }
    }

    private fun decodePaletteRleTile(paletteSize: Int, pixelCount: Int) {
        readPalette(paletteSize)
        var filled = 0
        while (filled < pixelCount) {
            val packedIndex = readByte()
            val paletteIndex = packedIndex and 0x7F
            if (paletteIndex >= paletteSize) {
                throw ZrleException("ZRLE palette index out of range")
            }
            val runLength = if ((packedIndex and 0x80) != 0) {
                readRunLength(pixelCount - filled)
            } else {
                1
            }
            tilePixels.fill(palette[paletteIndex], filled, filled + runLength)
            filled += runLength
        }
    }

    private fun readRunLength(maximum: Int): Int {
        var length = 1
        while (true) {
            val continuation = readByte()
            length += continuation
            if (length > maximum) throw ZrleException("ZRLE run length exceeds tile")
            if (continuation != 255) return length
        }
    }

    private companion object {
        const val INFLATE_BUFFER_SIZE = 8192
    }
}

/** Why a requested desktop resize could not be applied; exposed to the UI by [VncClient]. */
enum class VncResizeProblem {
    NOT_CONNECTED,
    UNSUPPORTED,
    SERVER_REJECTED,
    TIMEOUT,
}

/** Result of one pure resize-state transition. */
sealed interface VncResizeEvent {
    data object None : VncResizeEvent
    data class Pending(val token: Long) : VncResizeEvent
    data class Send(val width: Int, val height: Int, val token: Long) : VncResizeEvent
    data object Settled : VncResizeEvent
    data class Problem(val problem: VncResizeProblem) : VncResizeEvent
}

/**
 * Pure state machine for ExtendedDesktopSize resizes: validates requests, queues at most one
 * pending resize until the layout is known, tracks one in-flight SetDesktopSize and reports
 * missing-layout/timeout/rejection problems instead of silently dropping a resize.
 */
class VncResizeState {
    var layoutReady: Boolean = false
        private set
    var pendingWidth: Int = 0
        private set
    var pendingHeight: Int = 0
        private set
    var inFlightWidth: Int = 0
        private set
    var inFlightHeight: Int = 0
        private set
    var problem: VncResizeProblem? = null
        private set
    var token: Long = 0L
        private set

    fun request(
        width: Int,
        height: Int,
        connected: Boolean,
        currentWidth: Int,
        currentHeight: Int,
    ): VncResizeEvent {
        if (!VncProtocol.isValidDesktopSize(width, height)) return VncResizeEvent.None
        if (!connected) {
            clearPending()
            problem = VncResizeProblem.NOT_CONNECTED
            token += 1
            return VncResizeEvent.Problem(VncResizeProblem.NOT_CONNECTED)
        }
        if (width == currentWidth && height == currentHeight) {
            clearPending()
            problem = null
            token += 1
            return VncResizeEvent.Settled
        }
        problem = null
        token += 1
        if (layoutReady && inFlightWidth == 0 && inFlightHeight == 0) {
            pendingWidth = 0
            pendingHeight = 0
            inFlightWidth = width
            inFlightHeight = height
            return VncResizeEvent.Send(width, height, token)
        }
        pendingWidth = width
        pendingHeight = height
        return VncResizeEvent.Pending(token)
    }

    /**
     * A -308 ExtendedDesktopSize rectangle arrived. When [status] is 0 the caller must apply the
     * new [width] x [height] framebuffer size before acting on the returned event, so a queued
     * pending resize is measured against the just-applied size.
     */
    fun onExtendedDesktopSize(width: Int, height: Int, status: Int): VncResizeEvent {
        layoutReady = true
        if (status != 0) {
            clearPending()
            problem = VncResizeProblem.SERVER_REJECTED
            token += 1
            return VncResizeEvent.Problem(VncResizeProblem.SERVER_REJECTED)
        }
        inFlightWidth = 0
        inFlightHeight = 0
        problem = null
        if (pendingWidth > 0 && pendingHeight > 0) {
            val targetWidth = pendingWidth
            val targetHeight = pendingHeight
            pendingWidth = 0
            pendingHeight = 0
            token += 1
            if (targetWidth == width && targetHeight == height) {
                return VncResizeEvent.Settled
            }
            inFlightWidth = targetWidth
            inFlightHeight = targetHeight
            return VncResizeEvent.Send(targetWidth, targetHeight, token)
        }
        token += 1
        return VncResizeEvent.Settled
    }

    fun onTimeout(token: Long): VncResizeEvent {
        if (token != this.token) return VncResizeEvent.None
        if (pendingWidth == 0 && inFlightWidth == 0) return VncResizeEvent.None
        val reason = if (!layoutReady) VncResizeProblem.UNSUPPORTED else VncResizeProblem.TIMEOUT
        clearPending()
        problem = reason
        this.token += 1
        return VncResizeEvent.Problem(reason)
    }

    private fun clearPending() {
        pendingWidth = 0
        pendingHeight = 0
        inFlightWidth = 0
        inFlightHeight = 0
    }
}
