package com.labteto.dshmobile.desktop

import android.graphics.Bitmap
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.atomic.AtomicBoolean
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec

sealed interface VncState {
    data object Connecting : VncState
    data object Connected : VncState
    data object Disconnected : VncState
    data class Failed(val message: String) : VncState
}

/** Published atomically to Compose: framebuffer geometry, backing bitmap and a repaint version. */
data class VncFrame(
    val width: Int = 0,
    val height: Int = 0,
    val version: Long = 0L,
    val bitmap: Bitmap? = null,
)

/**
 * A small native RFB 3.8 client for the local TigerVNC server: VNC password auth, 32-bit true
 * colour Raw/CopyRect/ZRLE updates, pointer and key events. No web view and no third-party client.
 */
class VncClient(private val password: String) : VncSurface {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state = MutableStateFlow<VncState>(VncState.Connecting)
    override val state: StateFlow<VncState> = _state.asStateFlow()
    private val _frame = MutableStateFlow(VncFrame())
    override val frame: StateFlow<VncFrame> = _frame.asStateFlow()
    private val _resizeProblem = MutableStateFlow<VncResizeProblem?>(null)
    override val resizeProblem: StateFlow<VncResizeProblem?> = _resizeProblem.asStateFlow()
    private val _clipboard = MutableStateFlow<String?>(null)
    /** Latest ServerCutText received from the desktop; null until the server sends one. */
    override val clipboard: StateFlow<String?> = _clipboard.asStateFlow()

    @Volatile override var width: Int = 0
        private set
    @Volatile override var height: Int = 0
        private set
    override val bitmap: Bitmap?
        get() = _frame.value.bitmap

    private val writeLock = Any()
    private val bitmapLock = Any()
    private val closed = AtomicBoolean(false)
    private val writes = Channel<ByteArray>(Channel.UNLIMITED)
    @Volatile private var socket: Socket? = null
    @Volatile private var output: DataOutputStream? = null
    private var connectionJob: Job? = null
    private var writerJob: Job? = null
    @Volatile private var drawingBitmap: Bitmap? = null
    private var rawBytes = ByteArray(0)
    private var rawPixels = IntArray(0)
    private var copyPixels = IntArray(0)
    private var zrleBytes = ByteArray(0)
    private var zrleBand = IntArray(0)
    private val zrleDecoder = ZrleDecoder()

    private class RemoteScreen(
        val id: Int,
        val x: Int,
        val y: Int,
        val width: Int,
        val height: Int,
        val flags: Int,
    )

    private val resizeLock = Any()
    private var screenLayout: List<RemoteScreen> = emptyList()
    private val resizeState = VncResizeState()
    private var resizeTimeoutJob: Job? = null
    private var rawLogged = false
    private var zrleLogged = false

    override fun connect() {
        if (connectionJob != null) return
        writerJob = scope.launch {
            for (message in writes) {
                try {
                    writeMessage(message)
                } catch (e: Exception) {
                    fail(e.message ?: "VNC write failed")
                    break
                }
            }
        }
        connectionJob = scope.launch {
            try {
                runSession()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!closed.get()) fail(e.message ?: "VNC connection failed")
            } finally {
                zrleDecoder.reset()
                closeSocket()
            }
        }
    }

    /** End both halves of a broken connection once, without overwriting Disconnected. */
    private fun fail(message: String) {
        if (!closed.compareAndSet(false, true)) return
        _state.value = VncState.Failed(message)
        writes.close()
        closeSocket()
        connectionJob?.cancel()
        writerJob?.cancel()
        scope.cancel()
    }

    override fun disconnect() {
        if (!closed.compareAndSet(false, true)) return
        _state.value = VncState.Disconnected
        writes.close()
        closeSocket()
        connectionJob?.cancel()
        writerJob?.cancel()
        scope.cancel()
    }

    private fun closeSocket() {
        val s = socket
        socket = null
        runCatching { s?.close() }
    }

    private suspend fun runSession() {
        // A reconnect may reuse this instance; ZRLE's persistent zlib stream must start fresh.
        zrleDecoder.reset()
        val s = Socket()
        s.tcpNoDelay = true
        // Publish the socket before the blocking connect so disconnect() can close it mid-connect.
        socket = s
        try {
            s.connect(InetSocketAddress("127.0.0.1", DesktopManager.VNC_PORT), 5_000)
        } catch (e: Exception) {
            if (closed.get()) return
            throw e
        }
        if (closed.get()) return
        val inp = DataInputStream(BufferedInputStream(s.getInputStream()))
        val out = DataOutputStream(BufferedOutputStream(s.getOutputStream()))
        output = out

        readServerVersion(inp)
        writeMessage("RFB 003.008\n".toByteArray(Charsets.US_ASCII))
        authenticate(inp, out)
        writeMessage(byteArrayOf(1))

        val w = inp.readUnsignedShort()
        val h = inp.readUnsignedShort()
        val pixelFormat = ByteArray(16)
        inp.readFully(pixelFormat)
        val nameLength = inp.readInt()
        if (nameLength < 0 || nameLength > 1_048_576) error("Invalid VNC server name")
        skipFully(inp, nameLength)
        if (w <= 0 || h <= 0 || w > 8192 || h > 8192) error("Invalid VNC screen size")

        if (w > MAX_DIM || h > MAX_DIM) error("VNC screen too large")
        val newBitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        synchronized(bitmapLock) {
            drawingBitmap = newBitmap
            width = w
            height = h
        }
        publishFrame()
        Log.i(TAG, "connected screen=${w}x${h}")

        writeMessage(VncProtocol.encodeSetPixelFormat())
        writeMessage(VncProtocol.encodeSetEncodings())
        writeMessage(VncProtocol.encodeFramebufferUpdateRequest(false, w, h))
        if (closed.get()) return
        _state.value = VncState.Connected

        while (!closed.get()) {
            when (val type = inp.readUnsignedByte()) {
                0 -> readFramebufferUpdate(inp)
                1 -> {
                    inp.readUnsignedByte()
                    inp.readUnsignedShort()
                    val count = inp.readUnsignedShort()
                    skipFully(inp, count * 6)
                }
                2 -> Unit
                3 -> {
                    skipFully(inp, 3)
                    val length = inp.readInt()
                    if (!VncProtocol.isValidClipboardLength(length)) error("Invalid VNC cut text")
                    val payload = ByteArray(length)
                    inp.readFully(payload)
                    _clipboard.value = VncProtocol.decodeServerCutText(payload, length)
                }
                else -> error("Unsupported VNC message: $type")
            }
        }
    }

    private fun readServerVersion(inp: DataInputStream) {
        val version = ByteArray(12)
        inp.readFully(version)
        if (!String(version, Charsets.US_ASCII).startsWith("RFB ")) error("Not a VNC server")
    }

    private fun authenticate(inp: DataInputStream, out: DataOutputStream) {
        val count = inp.readUnsignedByte()
        if (count == 0) {
            val length = inp.readInt()
            val reason = if (length in 1..4096) {
                val bytes = ByteArray(length)
                inp.readFully(bytes)
                String(bytes, Charsets.UTF_8)
            } else {
                ""
            }
            error(if (reason.isBlank()) "VNC connection refused" else reason)
        }
        val types = ByteArray(count)
        inp.readFully(types)
        if (types.none { it.toInt() == 2 }) error("VNC server does not offer VNC password authentication")
        out.writeByte(2)
        out.flush()
        val challenge = ByteArray(16)
        inp.readFully(challenge)
        val response = encryptVncPassword(password, challenge)
        out.write(response)
        out.flush()
        val result = inp.readInt()
        if (result != 0) {
            val length = runCatching { inp.readInt() }.getOrDefault(0)
            val reason = if (length in 1..4096) {
                val bytes = ByteArray(length)
                inp.readFully(bytes)
                String(bytes, Charsets.UTF_8)
            } else {
                ""
            }
            error(if (reason.isBlank()) "VNC password authentication failed" else reason)
        }
    }

    /**
     * Ask the running X server to resize its framebuffer to [targetWidth] x [targetHeight] via
     * RFB SetDesktopSize. No desktop restart: the X screen, LXQt panel and open windows follow
     * the RandR screen change, and only the framebuffer size changes.
     */
    override fun requestDesktopSize(targetWidth: Int, targetHeight: Int) {
        val connected = _state.value is VncState.Connected
        synchronized(resizeLock) {
            if (VncProtocol.isValidDesktopSize(targetWidth, targetHeight)) {
                Log.i(TAG, "requestDesktopSize ${targetWidth}x${targetHeight} current=${width}x${height} connected=$connected")
            }
            val event = resizeState.request(
                width = targetWidth,
                height = targetHeight,
                connected = connected,
                currentWidth = width,
                currentHeight = height,
            )
            applyResizeEventLocked(event)
        }
    }

    /** Caller must hold [resizeLock]. */
    private fun applyResizeEventLocked(event: VncResizeEvent) {
        when (event) {
            VncResizeEvent.None -> Unit
            is VncResizeEvent.Settled -> {
                resizeTimeoutJob?.cancel()
                resizeTimeoutJob = null
                _resizeProblem.value = null
            }
            is VncResizeEvent.Problem -> {
                resizeTimeoutJob?.cancel()
                resizeTimeoutJob = null
                _resizeProblem.value = event.problem
                Log.i(TAG, "resize problem=${event.problem.name}")
            }
            is VncResizeEvent.Pending -> {
                _resizeProblem.value = null
                armResizeTimeoutLocked(event.token)
            }
            is VncResizeEvent.Send -> {
                _resizeProblem.value = null
                val screenId = screenLayout.firstOrNull()?.id ?: 0
                send(VncProtocol.encodeSetDesktopSize(event.width, event.height, screenId))
                armResizeTimeoutLocked(event.token)
            }
        }
    }

    /** Caller must hold [resizeLock]. */
    private fun armResizeTimeoutLocked(token: Long) {
        resizeTimeoutJob?.cancel()
        resizeTimeoutJob = scope.launch {
            delay(RESIZE_TIMEOUT_MS)
            synchronized(resizeLock) {
                applyResizeEventLocked(resizeState.onTimeout(token))
            }
        }
    }

    private fun updateScreenLayout(screens: List<RemoteScreen>, status: Int, newWidth: Int, newHeight: Int) {
        synchronized(resizeLock) {
            screenLayout = screens
            val event = resizeState.onExtendedDesktopSize(newWidth, newHeight, status)
            Log.i(
                TAG,
                "layout screens=${screens.joinToString { "${it.width}x${it.height}" }} status=$status problem=${resizeState.problem?.name}",
            )
            applyResizeEventLocked(event)
        }
    }

    private fun applyFramebufferSize(w: Int, h: Int): Boolean {
        if (w !in 1..MAX_DIM || h !in 1..MAX_DIM) error("Invalid VNC framebuffer size")
        if (w == width && h == height) return false
        val nextBitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        synchronized(bitmapLock) {
            width = w
            height = h
            drawingBitmap = nextBitmap
        }
        Log.i(TAG, "resized ${w}x${h}")
        return true
    }

    private fun readFramebufferUpdate(inp: DataInputStream) {
        inp.readUnsignedByte()
        val rectangles = inp.readUnsignedShort()
        var resized = false
        repeat(rectangles) {
            val x = inp.readUnsignedShort()
            val y = inp.readUnsignedShort()
            val w = inp.readUnsignedShort()
            val h = inp.readUnsignedShort()
            when (val encoding = inp.readInt()) {
                0 -> {
                    if (!rawLogged) {
                        rawLogged = true
                        Log.i(TAG, "first raw rect ${x},${y} ${w}x${h} screen=${width}x${height}")
                    }
                    val bmp = drawingBitmap ?: return
                    readRaw(inp, bmp, x, y, w, h)
                }
                1 -> {
                    val bmp = drawingBitmap ?: return
                    readCopyRect(inp, bmp, x, y, w, h)
                }
                16 -> {
                    if (!zrleLogged) {
                        zrleLogged = true
                        Log.i(TAG, "first ZRLE rect ${x},${y} ${w}x${h} screen=${width}x${height}")
                    }
                    val bmp = drawingBitmap ?: return
                    readZrle(inp, bmp, x, y, w, h)
                }
                -223 -> {
                    if (applyFramebufferSize(w, h)) resized = true
                }
                -308 -> {
                    val screenCount = inp.readUnsignedByte()
                    skipFully(inp, 3)
                    val screens = ArrayList<RemoteScreen>(screenCount)
                    repeat(screenCount) {
                        val id = inp.readInt()
                        val sx = inp.readUnsignedShort()
                        val sy = inp.readUnsignedShort()
                        val sw = inp.readUnsignedShort()
                        val sh = inp.readUnsignedShort()
                        val flags = inp.readInt()
                        screens.add(RemoteScreen(id, sx, sy, sw, sh, flags))
                    }
                    // x is the reason code, y is the status code; 0 means the resize succeeded.
                    if (y == 0 && applyFramebufferSize(w, h)) resized = true
                    if (y != 0) Log.i(TAG, "resize rejected status=$y")
                    // Apply the new size before updating the layout so a pending resize is sent after it.
                    updateScreenLayout(screens, y, w, h)
                }
                else -> error("Unsupported VNC encoding: $encoding")
            }
        }
        publishFrame()
        writeMessage(VncProtocol.encodeFramebufferUpdateRequest(!resized, width, height))
        if (resized) Log.i(TAG, "requested full frame after resize ${width}x${height}")
    }

    private fun publishFrame() {
        val current = _frame.value
        _frame.value = VncFrame(width, height, current.version + 1L, drawingBitmap)
    }

    private fun readRaw(inp: DataInputStream, bmp: Bitmap, x: Int, y: Int, w: Int, h: Int) {
        if (w == 0 || h == 0) return
        val screenWidth = width
        val screenHeight = height
        if (!VncProtocol.rectWithin(x, y, w, h, screenWidth, screenHeight)) {
            error("VNC rectangle outside screen")
        }
        val rowBytes = w * 4
        var targetY = y
        var remainingRows = h
        while (remainingRows > 0) {
            val rows = minOf(remainingRows, RAW_CHUNK_ROWS)
            val byteCount = rowBytes * rows
            if (rawBytes.size < byteCount) rawBytes = ByteArray(byteCount)
            if (rawPixels.size < w * rows) rawPixels = IntArray(w * rows)
            inp.readFully(rawBytes, 0, byteCount)
            VncProtocol.decodeRawBgrx(rawBytes, w, rows, rawPixels)
            synchronized(bitmapLock) {
                bmp.setPixels(rawPixels, 0, w, x, targetY, w, rows)
            }
            targetY += rows
            remainingRows -= rows
        }
    }

    private fun readCopyRect(inp: DataInputStream, bmp: Bitmap, x: Int, y: Int, w: Int, h: Int) {
        val sx = inp.readUnsignedShort()
        val sy = inp.readUnsignedShort()
        if (w == 0 || h == 0) return
        val screenWidth = width
        val screenHeight = height
        if (!VncProtocol.rectWithin(sx, sy, w, h, screenWidth, screenHeight) ||
            !VncProtocol.rectWithin(x, y, w, h, screenWidth, screenHeight)
        ) {
            error("VNC CopyRect outside screen")
        }
        val pixelCount = w * h
        if (copyPixels.size < pixelCount) copyPixels = IntArray(pixelCount)
        synchronized(bitmapLock) {
            bmp.getPixels(copyPixels, 0, w, sx, sy, w, h)
            bmp.setPixels(copyPixels, 0, w, x, y, w, h)
        }
    }

    private fun readZrle(inp: DataInputStream, bmp: Bitmap, x: Int, y: Int, w: Int, h: Int) {
        val screenWidth = width
        val screenHeight = height
        if (!VncProtocol.rectWithin(x, y, w, h, screenWidth, screenHeight)) {
            error("VNC ZRLE rectangle outside screen")
        }
        val compressedLength = inp.readInt().toLong() and 0xFFFFFFFFL
        if (!VncProtocol.isValidZrleLength(compressedLength)) {
            error("Invalid VNC ZRLE length: $compressedLength")
        }
        val byteCount = compressedLength.toInt()
        if (zrleBytes.size < byteCount) zrleBytes = ByteArray(byteCount)
        inp.readFully(zrleBytes, 0, byteCount)
        if (w == 0 || h == 0) {
            // Feed a zero-area chunk through the stream so trailing zlib state stays in sync.
            zrleDecoder.decodeRectTiles(zrleBytes, w, h, byteCount) { _, _, _, _, _ -> }
            return
        }
        val bandHeight = minOf(h, VncProtocol.ZRLE_TILE_SIZE)
        if (zrleBand.size < w * bandHeight) zrleBand = IntArray(w * bandHeight)
        zrleDecoder.decodeRectTiles(zrleBytes, w, h, byteCount) { tileX, tileY, tileWidth, tileHeight, pixels ->
            for (row in 0 until tileHeight) {
                System.arraycopy(
                    pixels,
                    row * tileWidth,
                    zrleBand,
                    row * w + tileX,
                    tileWidth,
                )
            }
            if (tileX + tileWidth >= w) {
                synchronized(bitmapLock) {
                    bmp.setPixels(zrleBand, 0, w, x, y + tileY, w, tileHeight)
                }
            }
        }
    }

    override fun pointer(x: Int, y: Int, buttonMask: Int) {
        val w = width
        val h = height
        if (w <= 0 || h <= 0) return
        val cx = x.coerceIn(0, w - 1)
        val cy = y.coerceIn(0, h - 1)
        send(VncProtocol.encodePointerEvent(cx, cy, buttonMask))
    }

    override fun key(keysym: Int, down: Boolean) {
        send(VncProtocol.encodeKeyEvent(keysym, down))
    }

    override fun tapKey(keysym: Int) {
        key(keysym, true)
        key(keysym, false)
    }

    override fun typeText(text: String) {
        for (keysym in VncProtocol.keysymsForText(text)) tapKey(keysym)
    }

    /** Send RFB ClientCutText (Latin-1, unsupported characters become '?'). */
    override fun sendClipboard(text: String) {
        send(VncProtocol.encodeClientCutText(text))
    }

    private fun send(message: ByteArray) {
        if (closed.get() || _state.value !is VncState.Connected) return
        writes.trySend(message)
    }

    private fun writeMessage(message: ByteArray) {
        val out = output ?: throw IOException("VNC not connected")
        synchronized(writeLock) {
            out.write(message)
            out.flush()
        }
    }

    companion object {
        private const val TAG = "DshVnc"
        private const val MAX_DIM = 2048
        private const val RAW_CHUNK_ROWS = 32
        private const val RESIZE_TIMEOUT_MS = 4_000L

        private fun skipFully(inp: DataInputStream, count: Int) {
            var remaining = count
            val scratch = ByteArray(8192)
            while (remaining > 0) {
                val n = inp.read(scratch, 0, minOf(scratch.size, remaining))
                if (n < 0) throw EOFException()
                remaining -= n
            }
        }

        private fun reverseBits(value: Int): Int {
            var x = value and 0xFF
            var out = 0
            repeat(8) {
                out = (out shl 1) or (x and 1)
                x = x ushr 1
            }
            return out
        }

        private fun encryptVncPassword(password: String, challenge: ByteArray): ByteArray {
            val raw = password.toByteArray(Charsets.ISO_8859_1)
            val key = ByteArray(8)
            for (i in 0 until 8) {
                key[i] = if (i < raw.size) reverseBits(raw[i].toInt()).toByte() else 0
            }
            val cipher = Cipher.getInstance("DES/ECB/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "DES"))
            return cipher.doFinal(challenge)
        }

        /**
         * RFB PointerEvent button-mask bits: bit 0 (1) is button 1 (left), bit 1 (2) is button 2
         * (middle), bit 2 (4) is button 3 (right), bit 3 (8) is wheel up and bit 4 (16) wheel down.
         */
        fun pointerButtonMask(rightClick: Boolean): Int = VncProtocol.pointerButtonMask(rightClick)

        /**
         * A tiny VNC auth handshake used as the desktop readiness probe: proves that the server on
         * [port] accepts this start's random password, not merely that something listens on 5901.
         */
        fun probeAuth(port: Int, password: String, timeoutMs: Int = 400): Boolean {
            return try {
                Socket().use { socket ->
                    socket.tcpNoDelay = true
                    socket.connect(InetSocketAddress("127.0.0.1", port), timeoutMs)
                    socket.soTimeout = timeoutMs
                    val inp = DataInputStream(BufferedInputStream(socket.getInputStream()))
                    val out = DataOutputStream(socket.getOutputStream())
                    val version = ByteArray(12)
                    inp.readFully(version)
                    if (!String(version, Charsets.US_ASCII).startsWith("RFB ")) return false
                    out.write("RFB 003.008\n".toByteArray(Charsets.US_ASCII))
                    out.flush()
                    val count = inp.readUnsignedByte()
                    if (count == 0) return false
                    val types = ByteArray(count)
                    inp.readFully(types)
                    if (types.none { it.toInt() == 2 }) return false
                    out.writeByte(2)
                    out.flush()
                    val challenge = ByteArray(16)
                    inp.readFully(challenge)
                    out.write(encryptVncPassword(password, challenge))
                    out.flush()
                    inp.readInt() == 0
                }
            } catch (_: Exception) {
                false
            }
        }
    }
}
