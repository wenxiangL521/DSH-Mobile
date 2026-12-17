package com.labteto.dshmobile.desktop

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.labteto.dshmobile.ui.theme.DshTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Desktop viewer UI behaviour driven through the real Compose tree over a fake [VncSurface].
 *
 * Covers the pointer input (tap, right-click toggle, drag, long press), the debounced resize
 * request (connection gate, geometry, keyboard suppression, rotation), keyboard focus/key
 * mapping, the text bar, resize notice, retry creating a fresh client and disposal disconnecting.
 */
class DesktopUiTest {
    @get:Rule val compose = createComposeRule()

    private data class PointerCall(val x: Int, val y: Int, val mask: Int)
    private data class KeyCall(val keysym: Int, val down: Boolean)

    private class FakeVncSurface(
        screenWidth: Int = 400,
        screenHeight: Int = 300,
        initialState: VncState = VncState.Connecting,
    ) : VncSurface {
        private val _state = MutableStateFlow(initialState)
        override val state: StateFlow<VncState> = _state
        private val _frame = MutableStateFlow(VncFrame(width = screenWidth, height = screenHeight))
        override val frame: StateFlow<VncFrame> = _frame
        private val _resizeProblem = MutableStateFlow<VncResizeProblem?>(null)
        override val resizeProblem: StateFlow<VncResizeProblem?> = _resizeProblem
        private val _clipboard = MutableStateFlow<String?>(null)
        override val clipboard: StateFlow<String?> = _clipboard

        override var width: Int = screenWidth
        override var height: Int = screenHeight
        override var bitmap: Bitmap? = null

        val pointers = CopyOnWriteArrayList<PointerCall>()
        val keys = CopyOnWriteArrayList<KeyCall>()
        val typedTexts = CopyOnWriteArrayList<String>()
        val clipboardTexts = CopyOnWriteArrayList<String>()
        val resizeRequests = CopyOnWriteArrayList<Pair<Int, Int>>()
        @Volatile var connectCalls = 0
        @Volatile var disconnectCalls = 0

        fun setState(value: VncState) { _state.value = value }
        fun setResizeProblem(value: VncResizeProblem?) { _resizeProblem.value = value }

        override fun connect() { connectCalls += 1 }
        override fun disconnect() { disconnectCalls += 1 }
        override fun pointer(x: Int, y: Int, buttonMask: Int) {
            pointers.add(PointerCall(x, y, buttonMask))
        }
        override fun key(keysym: Int, down: Boolean) { keys.add(KeyCall(keysym, down)) }
        override fun tapKey(keysym: Int) {
            key(keysym, true)
            key(keysym, false)
        }
        override fun typeText(text: String) { typedTexts.add(text) }
        override fun sendClipboard(text: String) { clipboardTexts.add(text) }
        override fun requestDesktopSize(targetWidth: Int, targetHeight: Int) {
            resizeRequests.add(targetWidth to targetHeight)
        }
    }

    private class FakeClientFactory {
        val clients = CopyOnWriteArrayList<FakeVncSurface>()
        val passwords = CopyOnWriteArrayList<String>()

        fun create(password: String): VncSurface {
            passwords.add(password)
            val client = FakeVncSurface()
            clients.add(client)
            return client
        }
    }

    @OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
    @androidx.compose.runtime.Composable
    private fun KeyboardMode() {
        val mode = androidx.compose.ui.platform.LocalInputModeManager.current
        androidx.compose.runtime.SideEffect {
            mode.requestInputMode(androidx.compose.ui.input.InputMode.Keyboard)
        }
    }

    private fun showContent(
        fake: FakeVncSurface,
        width: Dp = 400.dp,
        height: Dp = 300.dp,
        keyboardMode: Boolean = false,
        onStop: () -> Unit = {},
    ) {
        compose.setContent {
            DshTheme {
                if (keyboardMode) KeyboardMode()
                Box(Modifier.size(width, height)) {
                    DesktopViewerContent(client = fake, onStop = onStop)
                }
            }
        }
        compose.waitForIdle()
    }

    private fun expectedResize(size: IntSize): Pair<Int, Int> =
        VncProtocol.desktopSizeForAspect(size.width.toFloat() / size.height.toFloat())

    private fun canvasResizeRequest(): Pair<Int, Int> =
        expectedResize(compose.onNodeWithTag(DESKTOP_CANVAS_TAG).fetchSemanticsNode().size)

    private fun assertCentered(call: PointerCall) {
        // A 400x300 desktop in a 400x300 view is centred, so the canvas centre maps to (200,150).
        assertTrue("centre mapped to x=${call.x}", call.x in 199..200)
        assertTrue("centre mapped to y=${call.y}", call.y in 149..150)
    }

    @Test
    fun aCanvasTapSendsLeftButtonPressAndRelease() {
        val fake = FakeVncSurface(initialState = VncState.Connected)
        showContent(fake)

        compose.onNodeWithTag(DESKTOP_CANVAS_TAG).performTouchInput { click(center) }
        compose.waitForIdle()

        assertEquals(listOf(1, 0), fake.pointers.map { it.mask })
        assertCentered(fake.pointers[0])
        assertEquals(fake.pointers[0].x, fake.pointers[1].x)
        assertEquals(fake.pointers[0].y, fake.pointers[1].y)
    }

    @Test
    fun rightClickModeSendsRightButtonOnceAndResetsAfterATap() {
        val fake = FakeVncSurface(initialState = VncState.Connected)
        showContent(fake)

        compose.onNodeWithTag(DESKTOP_RIGHT_CLICK_TAG).performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag(DESKTOP_CANVAS_TAG).performTouchInput { click(center) }
        compose.waitForIdle()
        // The mode is one-shot: the next tap is back to the left button.
        compose.onNodeWithTag(DESKTOP_CANVAS_TAG).performTouchInput { click(center) }
        compose.waitForIdle()

        assertEquals(listOf(4, 0, 1, 0), fake.pointers.map { it.mask })
    }

    @Test
    fun draggingSendsPressMovesAndASingleReleaseWithoutLongPress() {
        val fake = FakeVncSurface(initialState = VncState.Connected)
        showContent(fake)
        val drag = with(compose.density) { 40.dp.toPx() }

        compose.onNodeWithTag(DESKTOP_CANVAS_TAG).performTouchInput {
            down(center)
            moveBy(Offset(drag, 0f), 100)
            // Still holding well past the long-press timeout after crossing the slop.
            advanceEventTime(700)
            up()
        }
        compose.waitForIdle()

        val masks = fake.pointers.map { it.mask }
        assertTrue("no right-click on a drag, got $masks", masks.none { it == 4 })
        assertEquals("exactly one release on lift, got $masks", 1, masks.count { it == 0 })
        assertEquals("release is last, got $masks", 0, masks.last())
        assertTrue("drag starts with the left button, got $masks", masks.first() == 1)
        assertTrue("drag has press and move moves, got $masks", masks.size >= 3)
        assertTrue("held button stays down until release, got $masks", masks.dropLast(1).all { it == 1 })
        assertTrue(
            "drag moved right, got ${fake.pointers.map { it.x }}",
            fake.pointers.last { it.mask == 1 }.x > fake.pointers.first().x,
        )

        val countAfterLift = fake.pointers.size
        compose.waitForIdle()
        assertEquals(countAfterLift, fake.pointers.size)
    }

    @Test
    fun longPressSendsOneRightButtonPressAndRelease() {
        val fake = FakeVncSurface(initialState = VncState.Connected)
        showContent(fake)

        compose.onNodeWithTag(DESKTOP_CANVAS_TAG).performTouchInput { down(center) }
        compose.waitUntil(5_000) { fake.pointers.size >= 2 }
        compose.onNodeWithTag(DESKTOP_CANVAS_TAG).performTouchInput { up() }
        compose.waitForIdle()

        assertEquals(listOf(4, 0), fake.pointers.map { it.mask })
        assertCentered(fake.pointers[0])
        assertEquals(fake.pointers[0].x, fake.pointers[1].x)
        assertEquals(fake.pointers[0].y, fake.pointers[1].y)
    }

    @Test
    fun resizeWaitsForConnectionThenSendsTheDebouncedCanvasGeometry() {
        val fake = FakeVncSurface()
        var width by mutableStateOf(400.dp)
        var height by mutableStateOf(300.dp)
        compose.setContent {
            DshTheme {
                Box(Modifier.size(width, height)) {
                    DesktopViewerContent(client = fake, onStop = {})
                }
            }
        }
        // Let the activity launch and the first composition settle before pausing the clock;
        // with autoAdvance=false during setContent the device test waits forever for a frame.
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        try {
            // Not connected yet: no resize request even after the debounce window.
            compose.mainClock.advanceTimeBy(1_000)
            assertEquals(emptyList<Pair<Int, Int>>(), fake.resizeRequests.toList())

            compose.runOnIdle { fake.setState(VncState.Connected) }
            compose.mainClock.advanceTimeByFrame()
            compose.mainClock.advanceTimeBy(200)
            assertEquals("request must wait for the resize debounce", 0, fake.resizeRequests.size)

            compose.mainClock.advanceTimeBy(200)
            compose.mainClock.advanceTimeByFrame()
            val first = canvasResizeRequest()
            assertEquals(listOf(first), fake.resizeRequests.toList())

            // Rotation: a new canvas aspect requests the matching desktop size again.
            compose.runOnIdle {
                width = 300.dp
                height = 400.dp
            }
            repeat(3) { compose.mainClock.advanceTimeByFrame() }
            compose.mainClock.advanceTimeBy(200)
            assertEquals(1, fake.resizeRequests.size)
            compose.mainClock.advanceTimeBy(200)
            compose.mainClock.advanceTimeByFrame()
            val second = canvasResizeRequest()
            assertEquals(listOf(first, second), fake.resizeRequests.toList())
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }

    @Test
    fun keyboardOpenSuppressesResizeAndClosingSendsTheCurrentGeometry() {
        val fake = FakeVncSurface()
        var width by mutableStateOf(400.dp)
        var height by mutableStateOf(300.dp)
        compose.setContent {
            DshTheme {
                Box(Modifier.size(width, height)) {
                    DesktopViewerContent(client = fake, onStop = {})
                }
            }
        }
        compose.waitForIdle()

        compose.onNodeWithTag(DESKTOP_INPUT_TAG).performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag(DESKTOP_TEXT_FIELD_TAG).assertExists()
        compose.runOnIdle { fake.setState(VncState.Connected) }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
        assertEquals("keyboard open must not request a resize", 0, fake.resizeRequests.size)

        compose.runOnIdle {
            width = 300.dp
            height = 400.dp
        }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
        assertEquals("rotation while the keyboard is open must not resize", 0, fake.resizeRequests.size)

        compose.onNodeWithTag(DESKTOP_INPUT_TAG).performScrollTo().performClick()
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(500)
        compose.waitForIdle()
        val first = canvasResizeRequest()
        assertEquals(listOf(first), fake.resizeRequests.toList())

        // A later resize with the keyboard closed sends the new geometry too.
        compose.runOnIdle {
            width = 400.dp
            height = 300.dp
        }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(500)
        compose.waitForIdle()
        val second = canvasResizeRequest()
        assertEquals(listOf(first, second), fake.resizeRequests.toList())
    }

    @Test
    fun connectedCanvasTakesFocusAndHardwareKeysReachTheSurface() {
        val fake = FakeVncSurface(initialState = VncState.Connected)
        showContent(fake, keyboardMode = true)

        compose.onNodeWithTag(DESKTOP_CANVAS_TAG).assertIsFocused()
        compose.onNodeWithTag(DESKTOP_CANVAS_TAG).performKeyInput { pressKey(Key.A) }
        compose.waitForIdle()

        assertEquals(
            listOf(KeyCall('a'.code, true), KeyCall('a'.code, false)),
            fake.keys.toList(),
        )
    }

    @Test
    fun textBarSendsTypedText() {
        val fake = FakeVncSurface(initialState = VncState.Connected)
        showContent(fake)

        compose.onNodeWithTag(DESKTOP_INPUT_TAG).performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag(DESKTOP_TEXT_FIELD_TAG).performTextInput("hello")
        compose.onNodeWithTag(DESKTOP_SEND_TAG).performClick()
        compose.waitForIdle()

        assertEquals(listOf("hello"), fake.typedTexts.toList())
    }

    @Test
    fun retryCreatesANewClientAndDisconnectsTheFailedOne() {
        val factory = FakeClientFactory()
        compose.setContent {
            DshTheme {
                Box(Modifier.size(400.dp, 300.dp)) {
                    DesktopViewerSession(
                        session = 7L,
                        password = "secret",
                        onStop = {},
                        createClient = factory::create,
                    )
                }
            }
        }
        compose.waitForIdle()
        assertEquals(1, factory.clients.size)
        val first = factory.clients[0]
        assertEquals(1, first.connectCalls)
        assertEquals(listOf("secret"), factory.passwords.toList())

        compose.runOnIdle { first.setState(VncState.Failed("boom")) }
        compose.waitForIdle()
        compose.onNodeWithTag(DESKTOP_RETRY_TAG).performClick()
        compose.waitForIdle()

        assertEquals(2, factory.clients.size)
        val second = factory.clients[1]
        assertEquals("the failed client is disconnected on retry", 1, first.disconnectCalls)
        assertEquals(1, second.connectCalls)
        assertEquals(0, second.disconnectCalls)
    }

    @Test
    fun leavingTheViewerDisconnectsTheClient() {
        val factory = FakeClientFactory()
        var show by mutableStateOf(true)
        compose.setContent {
            DshTheme {
                Box(Modifier.size(400.dp, 300.dp)) {
                    if (show) {
                        DesktopViewerSession(
                            session = 1L,
                            password = "secret",
                            onStop = {},
                            createClient = factory::create,
                        )
                    }
                }
            }
        }
        compose.waitForIdle()
        val client = factory.clients.single()
        assertEquals(1, client.connectCalls)
        assertEquals(0, client.disconnectCalls)

        compose.runOnIdle { show = false }
        compose.waitForIdle()

        assertEquals(1, client.disconnectCalls)
    }

    @Test
    fun resizeProblemShowsAndClearsTheNotice() {
        val fake = FakeVncSurface(initialState = VncState.Connected)
        showContent(fake)
        compose.onNodeWithTag(DESKTOP_RESIZE_PROBLEM_TAG).assertDoesNotExist()

        compose.runOnIdle { fake.setResizeProblem(VncResizeProblem.TIMEOUT) }
        compose.waitForIdle()
        compose.onNodeWithTag(DESKTOP_RESIZE_PROBLEM_TAG).assertExists()

        compose.runOnIdle { fake.setResizeProblem(null) }
        compose.waitForIdle()
        compose.onNodeWithTag(DESKTOP_RESIZE_PROBLEM_TAG).assertDoesNotExist()
    }

    @Test
    fun stopButtonCallsOnStop() {
        val fake = FakeVncSurface(initialState = VncState.Connected)
        var stops = 0
        showContent(fake, onStop = { stops += 1 })

        compose.onNodeWithTag(DESKTOP_STOP_TAG).performClick()
        compose.waitForIdle()

        assertEquals(1, stops)
    }

    @Test
    fun legacyUpgradeBannerShowsAndCallsOnUpgradeOnlyWhenAvailable() {
        var upgrades = 0
        var available by mutableStateOf(false)
        compose.setContent {
            DshTheme {
                Box(Modifier.size(400.dp, 520.dp)) {
                    DesktopStoppedContent(
                        error = null,
                        legacyUpgradeAvailable = available,
                        onStart = {},
                        onUpgrade = { upgrades += 1 },
                    )
                }
            }
        }
        compose.waitForIdle()
        compose.onNodeWithTag(DESKTOP_UPGRADE_BANNER_TAG).assertDoesNotExist()

        compose.runOnIdle { available = true }
        compose.waitForIdle()
        compose.onNodeWithTag(DESKTOP_UPGRADE_BANNER_TAG).assertExists()
        compose.onNodeWithTag(DESKTOP_UPGRADE_ACTION_TAG).performClick()
        compose.waitForIdle()

        assertEquals(1, upgrades)
    }
}
