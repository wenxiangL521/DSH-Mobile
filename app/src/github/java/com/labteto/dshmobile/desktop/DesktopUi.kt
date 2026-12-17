@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.labteto.dshmobile.desktop

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.MediumFlexibleTopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.labteto.dshmobile.R
import com.labteto.dshmobile.ui.components.FullScreenDialog
import com.labteto.dshmobile.ui.components.FeatherIcons
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import kotlin.math.roundToInt

/** Bridges the singleton desktop manager into Compose. */
@HiltViewModel
class DesktopViewModel @Inject constructor(val desktop: DesktopManager) : ViewModel()

/**
 * Lightweight desktop open/close state that exists without constructing [DesktopManager]. The
 * manager (and the runtime graph behind it) is only created when the overlay is actually opened.
 */
object DesktopOverlayState {
    private val _requested = MutableStateFlow(false)
    val requested: StateFlow<Boolean> = _requested.asStateFlow()
    private val _running = MutableStateFlow(false)
    val running: StateFlow<Boolean> = _running.asStateFlow()

    fun requestOpen() {
        _requested.value = true
    }

    fun finishClose() {
        _requested.value = false
    }

    fun setRunning(value: Boolean) {
        _running.value = value
    }
}

/** The top-right chat bar button: opens the desktop overlay (starts LXQt when needed). */
@Composable
fun DesktopMonitorButton() {
    val running by DesktopOverlayState.running.collectAsStateWithLifecycle()
    val colors = MaterialTheme.colorScheme
    FilledTonalIconButton(
        onClick = DesktopOverlayState::requestOpen,
        shapes = IconButtonDefaults.shapes(
            shape = IconButtonDefaults.smallRoundShape,
            pressedShape = IconButtonDefaults.smallPressedShape,
        ),
        colors = IconButtonDefaults.filledTonalIconButtonColors(
            containerColor = colors.surfaceContainerHighest,
            contentColor = colors.onSurfaceVariant,
        ),
    ) {
        Icon(
            FeatherIcons.Monitor,
            contentDescription = stringResource(R.string.desktop_title),
            tint = if (running) colors.primary else colors.onSurfaceVariant,
        )
    }
}

/** The full-screen desktop page; sitting beside the built-in runtime's overlays in AppRoot. */
@Composable
fun DesktopOverlayHost() {
    val requested by DesktopOverlayState.requested.collectAsStateWithLifecycle()
    if (!requested) return
    val viewModel: DesktopViewModel = hiltViewModel()
    val manager = viewModel.desktop
    val state by manager.state.collectAsStateWithLifecycle()
    val open by manager.viewerOpen.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) {
        manager.openViewer()
        // A freshly constructed singleton may still report its initial NoRuntime before its
        // init collector reads installed.json. startInternal re-checks and is a no-op when no
        // runtime is installed, so this closes that race without eagerly creating the manager.
        if (manager.state.value is DesktopState.NoRuntime) manager.startDesktop()
    }
    LaunchedEffect(state) { DesktopOverlayState.setRunning(state is DesktopState.Running) }
    if (!open) return
    val close = {
        manager.closeViewer()
        DesktopOverlayState.finishClose()
    }
    // Window/insets shell only; everything inside is Material 3.
    FullScreenDialog(
        onDismissRequest = close,
        hideSystemBars = true,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Box(Modifier.fillMaxSize()) {
            DesktopContent(manager, onClose = close)
        }
    }
}

@Composable
private fun DesktopContent(manager: DesktopManager, onClose: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val state by manager.state.collectAsStateWithLifecycle()
    val log by manager.log.collectAsStateWithLifecycle()
    val legacyUpgradeAvailable by manager.legacyUpgradeAvailable.collectAsStateWithLifecycle()
    val upgradeError by manager.upgradeError.collectAsStateWithLifecycle()
    val current = state
    if (current is DesktopState.Running) {
        DesktopViewer(manager, current.session, onStop = manager::stopDesktop)
        return
    }
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = colors.surfaceContainer,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            MediumFlexibleTopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.desktop_title),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    FilledTonalIconButton(onClick = onClose) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.common_back))
                    }
                },
                windowInsets = WindowInsets(0, 0, 0, 0),
            )
        },
    ) { innerPadding ->
        Box(Modifier.fillMaxSize().padding(innerPadding).fillMaxWidth()) {
            when (current) {
                DesktopState.NoRuntime -> DesktopMessage(
                    title = stringResource(R.string.desktop_title),
                    body = stringResource(R.string.desktop_no_runtime),
                )
                DesktopState.NeedsInstall -> DesktopMessage(
                    title = stringResource(R.string.desktop_install_title),
                    body = stringResource(R.string.desktop_install_body),
                    action = stringResource(R.string.desktop_install) to manager::installAndStart,
                )
                is DesktopState.Installing -> DesktopMessage(
                    title = stringResource(R.string.desktop_installing),
                    body = current.detail ?: "",
                    action = stringResource(R.string.common_back) to onClose,
                )
                DesktopState.Starting -> DesktopMessage(
                    title = stringResource(R.string.desktop_starting),
                    body = "",
                )
                DesktopState.Stopping -> DesktopMessage(
                    title = stringResource(R.string.desktop_stopping),
                    body = "",
                )
                DesktopState.Stopped -> DesktopStoppedContent(
                    error = upgradeError,
                    legacyUpgradeAvailable = legacyUpgradeAvailable,
                    onStart = manager::startDesktop,
                    onUpgrade = manager::upgradeDesktop,
                )
                is DesktopState.Failed -> DesktopMessage(
                    title = current.message,
                    body = current.detail.ifBlank { log },
                    action = stringResource(R.string.desktop_retry) to manager::startDesktop,
                )
                is DesktopState.Running -> Unit
            }
        }
    }
}

@Composable
private fun DesktopMessage(
    title: String,
    body: String,
    action: Pair<String, () -> Unit>? = null,
    footer: (@Composable () -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = colors.onSurface,
            modifier = Modifier.widthIn(max = 360.dp),
        )
        if (body.isNotBlank()) {
            Spacer(Modifier.heightIn(min = 8.dp))
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
                modifier = Modifier
                    .widthIn(max = 360.dp)
                    .heightIn(max = 220.dp)
                    .verticalScroll(rememberScrollState()),
            )
        }
        if (action != null) {
            Spacer(Modifier.heightIn(min = 20.dp))
            Button(onClick = action.second) { Text(action.first) }
        }
        if (footer != null) {
            Spacer(Modifier.heightIn(min = 20.dp))
            footer()
        }
    }
}

/** The stopped desktop page: keeps Start available and adds the legacy-upgrade offer below it. */
@Composable
internal fun DesktopStoppedContent(
    error: String?,
    legacyUpgradeAvailable: Boolean,
    onStart: () -> Unit,
    onUpgrade: () -> Unit,
) {
    DesktopMessage(
        title = stringResource(R.string.desktop_stopped),
        body = error.orEmpty(),
        action = stringResource(R.string.desktop_start) to onStart,
        footer = if (legacyUpgradeAvailable) {
            { DesktopLegacyUpgradeBanner(onUpgrade = onUpgrade) }
        } else {
            null
        },
    )
}

/** A tonal Material 3 card offering an upgrade of an old desktop install to the signed desktop feature. */
@Composable
internal fun DesktopLegacyUpgradeBanner(
    onUpgrade: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    OutlinedCard(
        modifier = modifier
            .widthIn(max = 340.dp)
            .fillMaxWidth()
            .testTag(DESKTOP_UPGRADE_BANNER_TAG),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(
                text = stringResource(R.string.desktop_upgrade_title),
                style = MaterialTheme.typography.titleMedium,
                color = colors.onSurface,
            )
            Spacer(Modifier.heightIn(min = 4.dp))
            Text(
                text = stringResource(R.string.desktop_upgrade_body),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
            Spacer(Modifier.heightIn(min = 12.dp))
            OutlinedButton(
                onClick = onUpgrade,
                modifier = Modifier.testTag(DESKTOP_UPGRADE_ACTION_TAG),
            ) {
                Text(stringResource(R.string.desktop_upgrade_action))
            }
        }
    }
}

@Composable
private fun DesktopViewer(manager: DesktopManager, session: Long, onStop: () -> Unit) {
    val password = remember(session) { manager.vncPassword }.orEmpty()
    DesktopViewerSession(
        session = session,
        password = password,
        onStop = onStop,
    )
}

/**
 * Owns the viewer's client lifetime: one [VncClient] per session/password attempt, replaced by a
 * fresh client on retry and disconnected when the viewer leaves composition or that client is
 * replaced. [createClient] is injectable so instrumented tests can drive the surface with a fake.
 */
@Composable
internal fun DesktopViewerSession(
    session: Any?,
    password: String,
    onStop: () -> Unit,
    modifier: Modifier = Modifier,
    createClient: (String) -> VncSurface = { VncClient(it) },
) {
    var retry by remember(session) { mutableIntStateOf(0) }
    val client = remember(session, password, retry) { createClient(password) }
    DesktopViewerContent(
        client = client,
        onStop = onStop,
        modifier = modifier,
        onRetry = { retry += 1 },
    )
}

@Composable
internal fun DesktopViewerContent(
    client: VncSurface,
    onStop: () -> Unit,
    modifier: Modifier = Modifier,
    onRetry: () -> Unit = {},
) {
    val colors = MaterialTheme.colorScheme
    val focusRequester = remember { FocusRequester() }
    val hardwareKeys = remember(client) { VncHardwareKeyboard() }
    val clipboard = LocalClipboardManager.current
    DisposableEffect(client) {
        client.connect()
        onDispose { client.disconnect() }
    }
    val vncState by client.state.collectAsStateWithLifecycle()
    val frame by client.frame.collectAsStateWithLifecycle()
    val resizeProblem by client.resizeProblem.collectAsStateWithLifecycle()
    val remoteClipboard by client.clipboard.collectAsStateWithLifecycle()
    val tick = frame.version
    val bitmap = frame.bitmap
    val imageBitmap = remember(bitmap) { bitmap?.asImageBitmap() }
    val width = frame.width
    val height = frame.height
    LaunchedEffect(width, height) {
        if (width > 0 && height > 0) android.util.Log.i("DshVnc", "ui frame ${width}x${height}")
    }

    var viewSize by remember { mutableStateOf(IntSize.Zero) }
    var rightClick by remember { mutableStateOf(false) }
    var ctrlDown by remember { mutableStateOf(false) }
    var altDown by remember { mutableStateOf(false) }
    var keyboardOpen by remember { mutableStateOf(false) }
    var text by remember { mutableStateOf("") }
    val currentRightClick by rememberUpdatedState(rightClick)
    val currentViewSize by rememberUpdatedState(viewSize)

    LaunchedEffect(client) {
        // Retry creates a new RFB connection whose modifier keys and mode start fresh.
        rightClick = false
        ctrlDown = false
        altDown = false
        keyboardOpen = false
        text = ""
    }

    LaunchedEffect(viewSize, keyboardOpen, vncState) {
        // Resize the live X framebuffer (RFB SetDesktopSize) to the viewer aspect. No desktop
        // restart on rotation; the IME temporarily shrinking the canvas must not trigger it.
        if (!keyboardOpen && vncState is VncState.Connected && viewSize.width > 0 && viewSize.height > 0) {
            delay(RESIZE_DEBOUNCE_MS)
            val (w, h) = VncProtocol.desktopSizeForAspect(
                viewSize.width.toFloat() / viewSize.height.toFloat(),
            )
            client.requestDesktopSize(w, h)
        }
    }

    DisposableEffect(client) {
        onDispose {
            if (ctrlDown) client.key(0xffe3, false)
            if (altDown) client.key(0xffe9, false)
            hardwareKeys.releaseAll().forEach { keysym -> client.key(keysym, false) }
        }
    }

    LaunchedEffect(vncState, keyboardOpen, client) {
        // Give the canvas focus for a physical keyboard once connected, unless the text bar is open.
        if (vncState is VncState.Connected && !keyboardOpen) {
            runCatching { focusRequester.requestFocus() }
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        Box(Modifier.weight(1f).fillMaxWidth().background(Color.Black)) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag(DESKTOP_CANVAS_TAG)
                    .onSizeChanged { viewSize = it }
                    .focusRequester(focusRequester)
                    .onFocusChanged { focusState ->
                        if (!focusState.isFocused) {
                            hardwareKeys.releaseAll().forEach { keysym -> client.key(keysym, false) }
                        }
                    }
                    .focusable()
                    .onKeyEvent { event ->
                        val native = event.nativeKeyEvent
                        if (vncState !is VncState.Connected) return@onKeyEvent false
                        if (native.flags and android.view.KeyEvent.FLAG_SOFT_KEYBOARD != 0) {
                            return@onKeyEvent false
                        }
                        // Never swallow system Back; let the dialog/activity handle it.
                        if (native.keyCode == VncKeyMapper.KEYCODE_BACK) return@onKeyEvent false
                        val down = when (event.type) {
                            KeyEventType.KeyDown -> true
                            KeyEventType.KeyUp -> false
                            else -> return@onKeyEvent false
                        }
                        if (down && native.repeatCount > 0) {
                            return@onKeyEvent hardwareKeys.isPressed(native.keyCode)
                        }
                        val transition = hardwareKeys.onKeyEvent(
                            keyCode = native.keyCode,
                            metaState = native.metaState,
                            down = down,
                        ) ?: return@onKeyEvent false
                        client.key(transition.keysym, transition.down)
                        true
                    }
                    .pointerInput(client, focusRequester) {
                        val slop = viewConfiguration.touchSlop
                        val wheelStep = 48.dp.toPx()
                        val longPressTimeoutNanos = viewConfiguration.longPressTimeoutMillis * 1_000_000L
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            runCatching { focusRequester.requestFocus() }
                            val button = VncProtocol.pointerButtonMask(currentRightClick)
                            val longPressDeadline = System.nanoTime() + longPressTimeoutNanos
                            var longPressTriggered = false
                            var pressed = false
                            var released = false
                            var last = down.position
                            var twoFingerMode = false
                            var twoFingerStartX = 0f
                            var twoFingerStartY = 0f
                            var twoFingerLastX = 0f
                            var twoFingerLastY = 0f
                            var wheelAccum = 0f
                            var twoFingerMoved = false
                            var twoFingerWheeled = false
                            try {
                                while (true) {
                                    val event: PointerEvent
                                    if (!pressed && !twoFingerMode && !longPressTriggered) {
                                        val remainingNanos = longPressDeadline - System.nanoTime()
                                        val remainingMs = if (remainingNanos > 0) {
                                            (remainingNanos + 999_999L) / 1_000_000L
                                        } else {
                                            0L
                                        }
                                        val timed = if (remainingMs > 0) {
                                            withTimeoutOrNull(remainingMs) { awaitPointerEvent() }
                                        } else {
                                            null
                                        }
                                        if (timed == null) {
                                            longPressTriggered = true
                                            val p = mapToVnc(down.position, currentViewSize, client.width, client.height)
                                            client.pointer(p.first, p.second, VncProtocol.BUTTON_RIGHT)
                                            client.pointer(p.first, p.second, 0)
                                            continue
                                        }
                                        event = timed
                                    } else {
                                        event = awaitPointerEvent()
                                    }
                                    val active = event.changes.filter { it.pressed }
                                    if (twoFingerMode || active.size >= 2) {
                                        if (!twoFingerMode) {
                                            if (pressed && !released) {
                                                val p = mapToVnc(last, currentViewSize, client.width, client.height)
                                                client.pointer(p.first, p.second, 0)
                                                pressed = false
                                                released = true
                                            }
                                            twoFingerMode = true
                                            var sumX = 0f
                                            var sumY = 0f
                                            for (change in active) {
                                                sumX += change.position.x
                                                sumY += change.position.y
                                            }
                                            val count = active.size.coerceAtLeast(1)
                                            twoFingerLastX = sumX / count
                                            twoFingerLastY = sumY / count
                                            twoFingerStartX = twoFingerLastX
                                            twoFingerStartY = twoFingerLastY
                                        } else if (active.size >= 2) {
                                            var sumX = 0f
                                            var sumY = 0f
                                            for (change in active) {
                                                sumX += change.position.x
                                                sumY += change.position.y
                                            }
                                            val cx = sumX / active.size
                                            val cy = sumY / active.size
                                            val dx = cx - twoFingerStartX
                                            val dyStart = cy - twoFingerStartY
                                            if (dx * dx + dyStart * dyStart > slop * slop) {
                                                twoFingerMoved = true
                                            }
                                            wheelAccum += twoFingerLastY - cy
                                            val p = mapToVnc(
                                                Offset(cx, cy),
                                                currentViewSize,
                                                client.width,
                                                client.height,
                                            )
                                            while (wheelAccum >= wheelStep) {
                                                client.pointer(p.first, p.second, VncProtocol.BUTTON_WHEEL_DOWN)
                                                client.pointer(p.first, p.second, 0)
                                                wheelAccum -= wheelStep
                                                twoFingerWheeled = true
                                            }
                                            while (wheelAccum <= -wheelStep) {
                                                client.pointer(p.first, p.second, VncProtocol.BUTTON_WHEEL_UP)
                                                client.pointer(p.first, p.second, 0)
                                                wheelAccum += wheelStep
                                                twoFingerWheeled = true
                                            }
                                            twoFingerLastX = cx
                                            twoFingerLastY = cy
                                        }
                                        if (active.isNotEmpty()) {
                                            for (change in active) change.consume()
                                        } else {
                                            if (!longPressTriggered && !twoFingerMoved && !twoFingerWheeled) {
                                                val p = mapToVnc(
                                                    Offset(twoFingerLastX, twoFingerLastY),
                                                    currentViewSize,
                                                    client.width,
                                                    client.height,
                                                )
                                                client.pointer(p.first, p.second, VncProtocol.BUTTON_MIDDLE)
                                                client.pointer(p.first, p.second, 0)
                                            }
                                            break
                                        }
                                        continue
                                    }
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    val pos = change.position
                                    last = pos
                                    val dx = pos.x - down.position.x
                                    val dy = pos.y - down.position.y
                                    if (!pressed && !longPressTriggered && dx * dx + dy * dy > slop * slop) {
                                        pressed = true
                                        val p = mapToVnc(down.position, currentViewSize, client.width, client.height)
                                        client.pointer(p.first, p.second, button)
                                    }
                                    if (pressed) {
                                        val p = mapToVnc(pos, currentViewSize, client.width, client.height)
                                        client.pointer(p.first, p.second, button)
                                    }
                                    if (change.changedToUpIgnoreConsumed()) {
                                        if (!longPressTriggered) {
                                            val p = mapToVnc(pos, currentViewSize, client.width, client.height)
                                            if (pressed) {
                                                client.pointer(p.first, p.second, 0)
                                                pressed = false
                                                released = true
                                            } else {
                                                client.pointer(p.first, p.second, button)
                                                client.pointer(p.first, p.second, 0)
                                                if (currentRightClick) rightClick = false
                                            }
                                        }
                                        change.consume()
                                        break
                                    }
                                    if (pressed || longPressTriggered) change.consume()
                                }
                            } finally {
                                if (pressed && !released) {
                                    val p = mapToVnc(last, currentViewSize, client.width, client.height)
                                    client.pointer(p.first, p.second, 0)
                                }
                            }
                        }
                    },
            ) {
                if (tick >= 0L && imageBitmap != null && width > 0 && height > 0) {
                    val scale = minOf(size.width / width.toFloat(), size.height / height.toFloat())
                    val dw = width * scale
                    val dh = height * scale
                    val dx = (size.width - dw) / 2f
                    val dy = (size.height - dh) / 2f
                    drawImage(
                        image = imageBitmap,
                        srcOffset = IntOffset.Zero,
                        srcSize = IntSize(width, height),
                        dstOffset = IntOffset(dx.roundToInt(), dy.roundToInt()),
                        dstSize = IntSize(dw.roundToInt(), dh.roundToInt()),
                        filterQuality = FilterQuality.Low,
                    )
                }
            }

            if (resizeProblem != null) {
                Surface(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 8.dp)
                        .testTag(DESKTOP_RESIZE_PROBLEM_TAG),
                    shape = MaterialTheme.shapes.small,
                    color = Color.Black.copy(alpha = 0.65f),
                    contentColor = Color.White,
                ) {
                    Text(
                        text = stringResource(R.string.desktop_resize_failed),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }

            when (val s = vncState) {
                VncState.Connecting -> Surface(
                    modifier = Modifier.align(Alignment.Center),
                    shape = MaterialTheme.shapes.small,
                    color = Color.Black.copy(alpha = 0.65f),
                    contentColor = Color.White,
                ) {
                    Text(
                        text = stringResource(R.string.desktop_connecting),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                }
                is VncState.Failed -> Card(
                    modifier = Modifier.align(Alignment.Center).padding(24.dp),
                    colors = CardDefaults.cardColors(containerColor = colors.surfaceContainer),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = s.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onSurface,
                            modifier = Modifier.widthIn(max = 300.dp),
                        )
                        Spacer(Modifier.heightIn(min = 12.dp))
                        Button(
                            onClick = onRetry,
                            modifier = Modifier.testTag(DESKTOP_RETRY_TAG),
                        ) {
                            Text(stringResource(R.string.desktop_retry))
                        }
                    }
                }
                else -> Unit
            }
        }

        if (keyboardOpen) {
            Surface(color = colors.surfaceContainer) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = text,
                        onValueChange = { text = it },
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag(DESKTOP_TEXT_FIELD_TAG),
                    )
                    FilledTonalButton(
                        onClick = {
                            if (text.isNotEmpty()) {
                                client.typeText(text)
                                text = ""
                            }
                        },
                        modifier = Modifier.testTag(DESKTOP_SEND_TAG),
                    ) {
                        Text(stringResource(R.string.desktop_send))
                    }
                }
            }
        }

        Surface(color = colors.surfaceContainer, tonalElevation = 2.dp) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ToolbarButton("Esc") { client.tapKey(0xff1b) }
                    ToolbarButton("Tab") { client.tapKey(0xff09) }
                    ToolbarButton("Ctrl", selected = ctrlDown) {
                        ctrlDown = !ctrlDown
                        client.key(0xffe3, ctrlDown)
                    }
                    ToolbarButton("Alt", selected = altDown) {
                        altDown = !altDown
                        client.key(0xffe9, altDown)
                    }
                    ToolbarButton("Enter") { client.tapKey(0xff0d) }
                    ToolbarButton("Back") { client.tapKey(0xff08) }
                    ToolbarButton("←") { client.tapKey(0xff51) }
                    ToolbarButton("↑") { client.tapKey(0xff52) }
                    ToolbarButton("↓") { client.tapKey(0xff54) }
                    ToolbarButton("→") { client.tapKey(0xff53) }
                    ToolbarButton(
                        stringResource(R.string.desktop_input),
                        selected = keyboardOpen,
                        modifier = Modifier.testTag(DESKTOP_INPUT_TAG),
                    ) {
                        keyboardOpen = !keyboardOpen
                    }
                    ToolbarButton(
                        stringResource(R.string.desktop_clipboard_copy),
                        modifier = Modifier.testTag(DESKTOP_CLIPBOARD_COPY_TAG),
                    ) {
                        val remote = remoteClipboard
                        if (remote != null) clipboard.setText(AnnotatedString(remote))
                    }
                    ToolbarButton(
                        stringResource(R.string.desktop_clipboard_paste),
                        modifier = Modifier.testTag(DESKTOP_CLIPBOARD_PASTE_TAG),
                    ) {
                        val local = clipboard.getText()?.text
                        if (!local.isNullOrEmpty()) client.sendClipboard(local)
                    }
                    ToolbarButton(
                        stringResource(R.string.desktop_right_click),
                        selected = rightClick,
                        modifier = Modifier.testTag(DESKTOP_RIGHT_CLICK_TAG),
                    ) {
                        rightClick = !rightClick
                    }
                }
                Spacer(Modifier.width(8.dp))
                FilledTonalButton(
                    onClick = onStop,
                    modifier = Modifier.testTag(DESKTOP_STOP_TAG),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = colors.errorContainer,
                        contentColor = colors.onErrorContainer,
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    Text(stringResource(R.string.desktop_stop), maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun ToolbarButton(
    label: String,
    selected: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    if (selected) {
        FilledTonalButton(
            onClick = onClick,
            modifier = modifier,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        ) {
            Text(label, maxLines = 1)
        }
    } else {
        TextButton(
            onClick = onClick,
            modifier = modifier,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        ) {
            Text(label, maxLines = 1)
        }
    }
}

internal const val DESKTOP_CANVAS_TAG = "desktop-canvas"
internal const val DESKTOP_RIGHT_CLICK_TAG = "desktop-right-click"
internal const val DESKTOP_INPUT_TAG = "desktop-input"
internal const val DESKTOP_TEXT_FIELD_TAG = "desktop-text-field"
internal const val DESKTOP_SEND_TAG = "desktop-send"
internal const val DESKTOP_RETRY_TAG = "desktop-retry"
internal const val DESKTOP_RESIZE_PROBLEM_TAG = "desktop-resize-problem"
internal const val DESKTOP_STOP_TAG = "desktop-stop"
internal const val DESKTOP_CLIPBOARD_COPY_TAG = "desktop-clipboard-copy"
internal const val DESKTOP_CLIPBOARD_PASTE_TAG = "desktop-clipboard-paste"
internal const val DESKTOP_UPGRADE_BANNER_TAG = "desktop-upgrade-banner"
internal const val DESKTOP_UPGRADE_ACTION_TAG = "desktop-upgrade-action"

private const val RESIZE_DEBOUNCE_MS = 300L

private fun mapToVnc(position: Offset, view: IntSize, width: Int, height: Int): Pair<Int, Int> =
    VncProtocol.mapToVnc(position.x, position.y, view.width, view.height, width, height)
