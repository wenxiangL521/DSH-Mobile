package com.labteto.dshmobile.desktop

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pure JVM tests for the RFB wire helpers and resize state machine in VncProtocol. */
class VncProtocolTest {

    @Test
    fun `button masks keep right click on bit 2 and cover middle wheel and extra buttons`() {
        assertEquals(1, VncProtocol.BUTTON_LEFT)
        assertEquals(2, VncProtocol.BUTTON_MIDDLE)
        assertEquals(4, VncProtocol.BUTTON_RIGHT)
        assertEquals(8, VncProtocol.BUTTON_WHEEL_UP)
        assertEquals(16, VncProtocol.BUTTON_WHEEL_DOWN)
        assertEquals(32, VncProtocol.BUTTON_LEFT_EXTRA)
        assertEquals(64, VncProtocol.BUTTON_RIGHT_EXTRA)
        assertEquals(1, VncProtocol.pointerButtonMask(rightClick = false))
        assertEquals(4, VncProtocol.pointerButtonMask(rightClick = true))
        assertEquals(4, VncClient.pointerButtonMask(rightClick = true))
        assertEquals(8, VncProtocol.wheelButtonMask(up = true))
        assertEquals(16, VncProtocol.wheelButtonMask(up = false))
    }

    @Test
    fun `pointer events encode right click middle click and wheel as complete 6 byte messages`() {
        assertBytes(
            bytes(5, 4, 0x12, 0x34, 0x05, 0x06),
            VncProtocol.encodePointerEvent(0x1234, 0x0506, VncProtocol.BUTTON_RIGHT),
        )
        assertBytes(
            bytes(5, 2, 0x00, 0x2a, 0x00, 0x63),
            VncProtocol.encodePointerEvent(42, 99, VncProtocol.BUTTON_MIDDLE),
        )
        assertBytes(
            bytes(5, 8, 0x00, 0x0a, 0x00, 0x14),
            VncProtocol.encodePointerEvent(10, 20, VncProtocol.BUTTON_WHEEL_UP),
        )
        assertBytes(
            bytes(5, 16, 0x00, 0x0a, 0x00, 0x14),
            VncProtocol.encodePointerEvent(10, 20, VncProtocol.BUTTON_WHEEL_DOWN),
        )
        // Wheel clicks are sent as press + zero-mask release by the UI; zero is just a mask here.
        assertBytes(
            bytes(5, 0, 0x00, 0x0a, 0x00, 0x14),
            VncProtocol.encodePointerEvent(10, 20, 0),
        )
    }

    @Test
    fun `key events encode 8 bytes with down flag and big endian keysym`() {
        assertBytes(
            bytes(4, 1, 0, 0, 0, 0, 0, 0x61),
            VncProtocol.encodeKeyEvent(0x0061, down = true),
        )
        assertBytes(
            bytes(4, 0, 0, 0, 0, 0, 0xff, 0x0d),
            VncProtocol.encodeKeyEvent(0xff0d, down = false),
        )
    }

    @Test
    fun `framebuffer update request encodes incremental flag and rectangle`() {
        assertBytes(
            bytes(3, 0, 0, 0, 0, 0, 0x05, 0x00, 0x02, 0xd0),
            VncProtocol.encodeFramebufferUpdateRequest(incremental = false, width = 1280, height = 720),
        )
        assertBytes(
            bytes(3, 1, 0, 0, 0, 0, 0x05, 0x00, 0x02, 0xd0),
            VncProtocol.encodeFramebufferUpdateRequest(incremental = true, width = 1280, height = 720),
        )
        assertBytes(
            bytes(3, 1, 0x00, 0x10, 0x00, 0x20, 0x00, 0x40, 0x00, 0x50),
            VncProtocol.encodeFramebufferUpdateRequest(true, 64, 80, x = 16, y = 32),
        )
    }

    @Test
    fun `pixel format advertises little endian BGRX matching the raw decoder`() {
        assertBytes(
            bytes(
                0, 0, 0, 0, 32, 24, 0, 1,
                0, 255, 0, 255, 0, 255,
                16, 8, 0,
                0, 0, 0,
            ),
            VncProtocol.encodeSetPixelFormat(),
        )
        val raw = bytes(
            0x00, 0x00, 0xFF, 0xAA, // red, padding ignored
            0x00, 0xFF, 0x00, 0x55, // green
            0xFF, 0x00, 0x00, 0x00, // blue
            0x12, 0x34, 0x56, 0x99, // gray, padding ignored
        )
        val pixels = VncProtocol.decodeRawBgrx(raw, 4, 1)
        assertArrayEquals(
            intArrayOf(
                0xFFFF0000.toInt(),
                0xFF00FF00.toInt(),
                0xFF0000FF.toInt(),
                0xFF563412.toInt(),
            ),
            pixels,
        )
        assertEquals(0xFF030201.toInt(), VncProtocol.bgrxToArgb(1, 2, 3))
    }

    @Test
    fun `raw decoder supports reusable destination buffers with offsets`() {
        val raw = bytes(0x01, 0x02, 0x03, 0x00, 0x04, 0x05, 0x06, 0x00)
        val destination = intArrayOf(-1, -1, -1, -1)
        VncProtocol.decodeRawBgrx(raw, 2, 1, destination, destinationOffset = 2)
        assertArrayEquals(
            intArrayOf(-1, -1, 0xFF030201.toInt(), 0xFF060504.toInt()),
            destination,
        )
        val tooSmall = ByteArray(3)
        try {
            VncProtocol.decodeRawBgrx(tooSmall, 1, 1)
            throw AssertionError("expected IllegalArgumentException")
        } catch (_: IllegalArgumentException) {
            // expected
        }
    }

    @Test
    fun `set encodings and set desktop size encode RFB messages`() {
        assertBytes(
            bytes(
                2, 0, 0, 5,
                0, 0, 0, 16,
                0, 0, 0, 0,
                0, 0, 0, 1,
                0xFF, 0xFF, 0xFE, 0xCC,
                0xFF, 0xFF, 0xFF, 0x21,
            ),
            VncProtocol.encodeSetEncodings(),
        )
        assertArrayEquals(
            intArrayOf(16, 0, 1, -308, -223),
            VncProtocol.DEFAULT_ENCODINGS,
        )
        assertBytes(
            bytes(
                251, 0, 0x05, 0x00, 0x02, 0xD0, 1, 0,
                0, 0, 0, 0x2A,
                0, 0, 0, 0,
                0x05, 0x00, 0x02, 0xD0,
                0, 0, 0, 0,
            ),
            VncProtocol.encodeSetDesktopSize(1280, 720, screenId = 42),
        )
    }

    @Test
    fun `keysyms map newlines tabs latin1 and unicode code points`() {
        assertEquals(0xff0d, VncProtocol.keysymForCodePoint('\r'.code))
        assertEquals(0xff0d, VncProtocol.keysymForCodePoint('\n'.code))
        assertEquals(0xff09, VncProtocol.keysymForCodePoint('\t'.code))
        assertEquals(0xff08, VncProtocol.keysymForCodePoint('\b'.code))
        assertEquals(0x61, VncProtocol.keysymForCodePoint('a'.code))
        assertEquals(0xe9, VncProtocol.keysymForCodePoint(0xe9))
        assertEquals(0x01004E2D, VncProtocol.keysymForCodePoint(0x4E2D))
        assertEquals(0x0101F600, VncProtocol.keysymForCodePoint(0x1F600))
        assertEquals(
            listOf(0x61, 0xff0d, 0xff0d, 0x01004E2D),
            VncProtocol.keysymsForText("a\r\n中"),
        )
    }

    @Test
    fun `coordinate mapping accounts for letterboxing and clamps to the screen`() {
        assertEquals(640 to 360, VncProtocol.mapToVnc(640f, 360f, 1280, 720, 1280, 720))
        assertEquals(0 to 0, VncProtocol.mapToVnc(-10f, -10f, 1280, 720, 1280, 720))
        assertEquals(1279 to 719, VncProtocol.mapToVnc(5000f, 5000f, 1280, 720, 1280, 720))
        // A 200x100 view of a 100x100 screen is pillarboxed by 50 px on each side.
        assertEquals(0 to 0, VncProtocol.mapToVnc(50f, 0f, 200, 100, 100, 100))
        assertEquals(99 to 99, VncProtocol.mapToVnc(149.9f, 99.9f, 200, 100, 100, 100))
        // A 100x200 view of a 100x100 screen is letterboxed vertically by 50 px.
        assertEquals(0 to 0, VncProtocol.mapToVnc(0f, 50f, 100, 200, 100, 100))
        assertEquals(0 to 0, VncProtocol.mapToVnc(10f, 10f, 0, 100, 100, 100))
        assertEquals(0 to 0, VncProtocol.mapToVnc(10f, 10f, 100, 100, 0, 100))
    }

    @Test
    fun `desktop geometry matches the manager aspect formula`() {
        assertEquals(1280 to 720, VncProtocol.desktopSizeForAspect(16f / 9f))
        assertEquals(720 to 1280, VncProtocol.desktopSizeForAspect(9f / 16f))
        assertEquals(960 to 720, VncProtocol.desktopSizeForAspect(1f))
        assertEquals(2048 to 720, VncProtocol.desktopSizeForAspect(4f))
        assertEquals(720 to 2048, VncProtocol.desktopSizeForAspect(0.1f))
        assertEquals(980 to 720, VncProtocol.desktopSizeForAspect(1.36f))
        assertEquals(1280 to 720, VncProtocol.desktopSizeForAspect(Float.NaN))
    }

    @Test
    fun `rect bounds check rejects out of bounds logical rectangles`() {
        assertTrue(VncProtocol.rectWithin(0, 0, 1280, 720, 1280, 720))
        assertTrue(VncProtocol.rectWithin(1279, 719, 1, 1, 1280, 720))
        assertTrue(!VncProtocol.rectWithin(1280, 0, 1, 1, 1280, 720))
        assertTrue(!VncProtocol.rectWithin(0, 720, 1, 1, 1280, 720))
        assertTrue(!VncProtocol.rectWithin(100, 600, 200, 200, 1280, 720))
        assertTrue(!VncProtocol.rectWithin(0, 0, 1, 1, 0, 0))
    }

    @Test
    fun `resize request reports not connected and rejects out of range sizes`() {
        val state = VncResizeState()
        assertEquals(VncResizeEvent.None, state.request(32, 720, true, 1280, 720))
        assertNull(state.problem)
        assertEquals(
            VncResizeEvent.Problem(VncResizeProblem.NOT_CONNECTED),
            state.request(1000, 700, connected = false, currentWidth = 1280, currentHeight = 720),
        )
        assertEquals(VncResizeProblem.NOT_CONNECTED, state.problem)
    }

    @Test
    fun `resize queues before layout then sends after the layout arrives`() {
        val state = VncResizeState()
        val pending = state.request(1000, 700, true, 1280, 720)
        assertTrue(pending is VncResizeEvent.Pending)
        val pendingToken = (pending as VncResizeEvent.Pending).token
        assertEquals(1000, state.pendingWidth)
        assertEquals(700, state.pendingHeight)

        // Initial ExtendedDesktopSize reports the current 1280x720 layout.
        val send = state.onExtendedDesktopSize(1280, 720, status = 0)
        assertTrue(send is VncResizeEvent.Send)
        val sendEvent = send as VncResizeEvent.Send
        assertEquals(1000, sendEvent.width)
        assertEquals(700, sendEvent.height)
        assertTrue(sendEvent.token > pendingToken)
        assertEquals(1000, state.inFlightWidth)
        assertEquals(700, state.inFlightHeight)
        assertEquals(0, state.pendingWidth)
        assertNull(state.problem)

        // Server applies the requested size and replies with status 0.
        val settled = state.onExtendedDesktopSize(1000, 700, status = 0)
        assertEquals(VncResizeEvent.Settled, settled)
        assertEquals(0, state.inFlightWidth)
        assertNull(state.problem)
        assertEquals(
            VncResizeEvent.Settled,
            state.request(1000, 700, true, 1000, 700),
        )
    }

    @Test
    fun `resize sends immediately when layout is ready and queues one pending behind in-flight`() {
        val state = VncResizeState()
        assertEquals(VncResizeEvent.Settled, state.onExtendedDesktopSize(1280, 720, status = 0))
        assertTrue(state.layoutReady)

        val first = state.request(1100, 700, true, 1280, 720)
        assertTrue(first is VncResizeEvent.Send)
        assertEquals(1100, state.inFlightWidth)
        assertEquals(700, state.inFlightHeight)

        val second = state.request(1000, 700, true, 1280, 720)
        assertTrue(second is VncResizeEvent.Pending)
        assertEquals(1000, state.pendingWidth)
        assertEquals(700, state.pendingHeight)
        assertEquals(1100, state.inFlightWidth)

        // Reply to the first request: caller applies 1100x700 first, then the pending sends.
        val next = state.onExtendedDesktopSize(1100, 700, status = 0)
        assertTrue(next is VncResizeEvent.Send)
        val nextEvent = next as VncResizeEvent.Send
        assertEquals(1000, nextEvent.width)
        assertEquals(700, nextEvent.height)
        assertEquals(1000, state.inFlightWidth)
        assertEquals(0, state.pendingWidth)

        // If the pending target equals the just-applied size, it is dropped.
        val same = state.request(1000, 700, true, 1100, 700)
        assertTrue(same is VncResizeEvent.Pending)
        assertEquals(
            VncResizeEvent.Settled,
            state.onExtendedDesktopSize(1000, 700, status = 0),
        )
        assertEquals(0, state.pendingWidth)
        assertEquals(0, state.inFlightWidth)
    }

    @Test
    fun `resize exposes rejection and timeouts with stale token ignored`() {
        val rejected = VncResizeState()
        assertEquals(VncResizeEvent.Settled, rejected.onExtendedDesktopSize(1280, 720, status = 0))
        assertTrue(rejected.request(1100, 700, true, 1280, 720) is VncResizeEvent.Send)
        assertEquals(
            VncResizeEvent.Problem(VncResizeProblem.SERVER_REJECTED),
            rejected.onExtendedDesktopSize(1280, 720, status = 1),
        )
        assertEquals(VncResizeProblem.SERVER_REJECTED, rejected.problem)
        assertEquals(0, rejected.inFlightWidth)
        assertEquals(0, rejected.pendingWidth)

        val unsupported = VncResizeState()
        val pending = unsupported.request(1000, 700, true, 1280, 720) as VncResizeEvent.Pending
        assertEquals(
            VncResizeEvent.Problem(VncResizeProblem.UNSUPPORTED),
            unsupported.onTimeout(pending.token),
        )
        assertEquals(VncResizeProblem.UNSUPPORTED, unsupported.problem)
        assertEquals(VncResizeEvent.None, unsupported.onTimeout(pending.token))
        assertEquals(0, unsupported.pendingWidth)

        val timedOut = VncResizeState()
        assertEquals(VncResizeEvent.Settled, timedOut.onExtendedDesktopSize(1280, 720, status = 0))
        val sent = timedOut.request(1000, 700, true, 1280, 720) as VncResizeEvent.Send
        assertEquals(
            VncResizeEvent.None,
            timedOut.onTimeout(sent.token - 1),
        )
        assertEquals(
            VncResizeEvent.Problem(VncResizeProblem.TIMEOUT),
            timedOut.onTimeout(sent.token),
        )
        assertEquals(VncResizeProblem.TIMEOUT, timedOut.problem)
        assertEquals(0, timedOut.inFlightWidth)
    }

    private fun bytes(vararg values: Int): ByteArray = ByteArray(values.size) { values[it].toByte() }

    private fun assertBytes(expected: ByteArray, actual: ByteArray) {
        assertArrayEquals(expected, actual)
    }
}
