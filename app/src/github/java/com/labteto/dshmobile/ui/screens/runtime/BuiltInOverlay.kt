package com.labteto.dshmobile.ui.screens.runtime

import android.content.Context
import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.labteto.dshmobile.BuildConfig
import com.labteto.dshmobile.R
import com.labteto.dshmobile.connection.ConnectStage
import com.labteto.dshmobile.connection.ConnectionManager
import com.labteto.dshmobile.connection.ConnectionPhase
import com.labteto.dshmobile.connection.HostConfig
import com.labteto.dshmobile.connection.HostsStore
import com.labteto.dshmobile.notify.DshNotifications
import com.labteto.dshmobile.runtime.BuiltInHarnessHost
import com.labteto.dshmobile.runtime.ChatNotice
import com.labteto.dshmobile.runtime.ChatNoticeKind
import com.labteto.dshmobile.runtime.LazyBuiltInHarness
import com.labteto.dshmobile.runtime.RuntimeAction
import com.labteto.dshmobile.runtime.RuntimeInstaller
import com.labteto.dshmobile.runtime.RuntimeState
import com.labteto.dshmobile.runtime.RuntimeUpdates
import com.labteto.dshmobile.runtime.builtInChatNotice
import com.labteto.dshmobile.runtime.rememberBuiltInRuntimeEntryPoint
import com.labteto.dshmobile.runtime.runtimeActionLabel
import com.labteto.dshmobile.runtime.runtimeIssueText
import com.labteto.dshmobile.ui.components.DsIcons
import com.labteto.dshmobile.ui.components.rememberDsHaptics
import com.labteto.dshmobile.ui.screens.connect.ConnectButtonVariant
import com.labteto.dshmobile.ui.screens.connect.DsConnectButton
import com.labteto.dshmobile.ui.theme.DsAnimations
import com.labteto.dshmobile.ui.theme.DsSpacing
import com.labteto.dshmobile.ui.theme.DsTheme
import com.labteto.dshmobile.ui.theme.DsType
import com.labteto.dshmobile.update.UpdateChecker
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * A notification asked for the built-in harness's control page ("Harness update available").
 * Set from `MainActivity`'s intent; the app root opens the page over whatever is on screen.
 */
object OpenRuntimeControls {
    private val _requested = MutableStateFlow(false)
    val requested: StateFlow<Boolean> = _requested.asStateFlow()

    fun from(intent: Intent?) {
        if (intent?.getStringExtra(DshNotifications.EXTRA_OPEN) != DshNotifications.OPEN_RUNTIME_CONTROLS) return
        // Once: a rotation re-delivers the same intent to onCreate.
        intent.removeExtra(DshNotifications.EXTRA_OPEN)
        _requested.value = true
    }

    fun done() {
        _requested.value = false
    }
}

/**
 * The built-in harness from anywhere in the app: what the control page needs when it is opened
 * from a notification or from the chat, outside the Connect and Settings screens that wire it
 * themselves. Also the update checks of the control page itself.
 */
@HiltViewModel
class BuiltInControlsViewModel @Inject constructor(
    private val harness: LazyBuiltInHarness,
    private val updates: RuntimeUpdates,
    private val connectionManager: ConnectionManager,
    private val hostsStore: HostsStore,
    private val updateChecker: UpdateChecker,
) : ViewModel() {

    /** Built on first real use; constructing this view model or reading its light state does not build it. */
    val host: BuiltInHarnessHost get() = harness.host()

    /** The port the "this phone" record uses; 3080 until the Connect screen says otherwise. */
    val port: StateFlow<Int> = hostsStore.hosts
        .map { hosts -> hosts.firstOrNull { it.isLoopback && !it.isRelay }?.port ?: DEFAULT_PORT }
        .stateIn(viewModelScope, SharingStarted.Eagerly, DEFAULT_PORT)

    val autoStart: StateFlow<Boolean> = hostsStore.settings
        .map { it.autoStartBuiltInHarness }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    val connection = connectionManager.state

    fun setAutoStart(on: Boolean) {
        viewModelScope.launch { hostsStore.setSetting { it.copy(autoStartBuiltInHarness = on) } }
    }

    fun start() = host.start(port.value)

    fun stop() {
        // Leave a connection to this phone's port first, as Settings does.
        val active = connectionManager.state.value.host
        if (active != null && active.isLoopback && active.port == port.value) connectionManager.disconnect()
        host.stop()
    }

    /** Restart a running harness, or start a stopped or crashed one. The app reconnects by itself. */
    fun restart() {
        if (host.state.value.runtime is RuntimeState.Running) host.restart() else host.start(port.value)
    }

    fun setUp() = host.setUp(port.value)

    fun uninstall(keepUserData: Boolean) {
        val active = connectionManager.state.value.host
        if (active != null && active.isLoopback && active.port == port.value) connectionManager.disconnect()
        host.uninstall(keepUserData)
    }

    /** "Check now": reads the latest release and says what it found. */
    suspend fun checkNow(): RuntimeInstaller.CheckResult = updates.checkNow()

    /**
     * The app's own update path for a harness release that needs a newer app: the app's update
     * check, whose dialog offers the install; the releases page when it finds nothing newer.
     */
    fun updateApp(context: Context) {
        viewModelScope.launch {
            val outcome = runCatching { updateChecker.checkNow(BuildConfig.VERSION_NAME) }.getOrNull()
            if (outcome !is UpdateChecker.CheckOutcome.Available) RuntimeSystem.openAppUpdate(context)
        }
    }

    private companion object {
        const val DEFAULT_PORT = 3080
    }
}

/**
 * The control page (and the set-up page it can lead to) opened from outside Connect and Settings:
 * a notification tap, or "Show log" in the chat's notice.
 */
@Composable
fun BuiltInControlsOverlay(
    open: Boolean,
    atLog: Boolean,
    onClose: () -> Unit,
    viewModel: BuiltInControlsViewModel? = null,
) {
    // Keep the saveable setup flag before the early return: a notification can open only the setup
    // page, and closing the control page must not tear that page down.
    var setupOpen by rememberSaveable { mutableStateOf(false) }
    if (!open && !setupOpen) return
    val vm = viewModel ?: hiltViewModel<BuiltInControlsViewModel>()
    val context = LocalContext.current
    val state by vm.host.state.collectAsStateWithLifecycle()
    val port by vm.port.collectAsStateWithLifecycle()
    val autoStart by vm.autoStart.collectAsStateWithLifecycle()
    if (!state.supported) return

    fun action(action: RuntimeAction) {
        when (action) {
            RuntimeAction.SetUp, RuntimeAction.ShowProgress -> setupOpen = true
            RuntimeAction.Start, RuntimeAction.RetryStart -> vm.start()
            RuntimeAction.Stop -> vm.stop()
            RuntimeAction.Restart -> vm.restart()
            RuntimeAction.RetryInstall -> {
                if (!vm.host.isMetered()) vm.setUp()
                setupOpen = true
            }
            RuntimeAction.FreeSpace -> RuntimeSystem.openStorageSettings(context)
            RuntimeAction.UpdateApp -> vm.updateApp(context)
            // Already on the control page; connecting and ports belong to the Connect screen.
            RuntimeAction.OpenControls, RuntimeAction.ShowLog, RuntimeAction.Connect, RuntimeAction.UseOtherPort -> Unit
        }
    }

    if (open) {
        RuntimeControlPage(
            host = vm.host,
            port = port,
            autoStart = autoStart,
            onAutoStartChange = vm::setAutoStart,
            onStart = vm::start,
            onStop = vm::stop,
            onRestart = vm::restart,
            onSetUp = {
                onClose()
                setupOpen = true
            },
            onAction = ::action,
            onClose = onClose,
            onUninstall = vm::uninstall,
            scrollToLog = atLog,
        )
    }
    if (setupOpen) {
        RuntimeSetupPage(
            host = vm.host,
            state = state,
            connectStage = ConnectStage.Idle,
            onSetUp = vm::setUp,
            onConnect = { setupOpen = false },
            canConnect = false,
            onAction = ::action,
            onClose = { setupOpen = false },
        )
    }
}

/**
 * In the chat, when the harness it talks to is the one on this phone and that harness is not up:
 * what happened, in one calm sentence, and the one thing to do (Restart, which reconnects by itself
 * once the harness is ready), plus the log. Nothing while the app is connected; the chat's own
 * "Reconnecting" strip covers a harness that is up but not reached yet.
 *
 * The light gate below reads the facade, connection and hosts store only; the host and the control
 * page's view model are created only when the notice is shown or its log is opened.
 */
@Composable
fun BuiltInChatNotice(
    /** What the chat shows instead while there is no notice: its connection error and "Reconnecting" strips. */
    otherwise: @Composable () -> Unit,
) {
    val entry = rememberBuiltInRuntimeEntryPoint()
    val harness = entry.lazyBuiltInHarness()
    val state by harness.state.collectAsStateWithLifecycle()
    val connection by entry.connectionManager().state.collectAsStateWithLifecycle()
    val hosts by entry.hostsStore().hosts.collectAsStateWithLifecycle(initialValue = emptyList<HostConfig>())
    val port = hosts.firstOrNull { it.isLoopback && !it.isRelay }?.port ?: CHAT_DEFAULT_PORT
    val active = connection.host
    val onBuiltIn = active != null && active.isLoopback && !active.isRelay && active.port == port && harness.servedThisProcess(port)
    val notice = if (state.supported) builtInChatNotice(state.runtime, onBuiltIn, connected = connection.phase == ConnectionPhase.CONNECTED) else null
    var logOpen by rememberSaveable { mutableStateOf(false) }
    if (notice == null) otherwise()
    BuiltInChatNoticeStrip(
        notice = notice,
        onRestart = { harness.restart() },
        onShowLog = { logOpen = true },
    )
    BuiltInControlsOverlay(open = logOpen, atLog = true, onClose = { logOpen = false })
}

private const val CHAT_DEFAULT_PORT = 3080

@Composable
private fun BuiltInChatNoticeStrip(
    notice: ChatNotice?,
    onRestart: () -> Unit,
    onShowLog: () -> Unit,
) {
    val colors = DsTheme.colors
    val haptics = rememberDsHaptics()
    AnimatedVisibility(
        visible = notice != null,
        enter = fadeIn(DsAnimations.fade) + expandVertically(DsAnimations.expand),
        exit = fadeOut(DsAnimations.fade) + shrinkVertically(DsAnimations.expand),
    ) {
        // Held through the exit, so the words do not vanish before the strip has folded away.
        val shown = notice ?: return@AnimatedVisibility
        val live = shown.kind == ChatNoticeKind.Restarting || shown.kind == ChatNoticeKind.Updating
        // Calm: amber, as for anything the app can put right with one tap. Red only for a start
        // that already failed, where the tap may not be enough.
        val alarm = shown.kind == ChatNoticeKind.StartFailed
        Surface(
            color = if (alarm) colors.errorTertiary else colors.warnTertiary,
            border = BorderStroke(1.dp, if (alarm) colors.errorBorder else colors.warnBorder),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = DsSpacing.comfortable, vertical = DsSpacing.small)
                    .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
                verticalArrangement = Arrangement.spacedBy(DsSpacing.small),
            ) {
                Row(verticalAlignment = Alignment.Top) {
                    val tint = if (alarm) colors.error else colors.warnLabel
                    if (live) {
                        CircularProgressIndicator(Modifier.padding(top = 2.dp).size(14.dp), color = tint, strokeWidth = 2.dp)
                    } else {
                        Icon(DsIcons.Warning, contentDescription = null, tint = tint, modifier = Modifier.padding(top = 1.dp).size(16.dp))
                    }
                    Spacer(Modifier.width(DsSpacing.small))
                    Text(
                        when (shown.kind) {
                            ChatNoticeKind.Crashed -> stringResource(R.string.runtime_chat_crashed)
                            ChatNoticeKind.Stopped -> stringResource(R.string.runtime_chat_stopped)
                            ChatNoticeKind.Restarting -> stringResource(R.string.runtime_chat_restarting)
                            ChatNoticeKind.Updating -> stringResource(R.string.runtime_chat_updating)
                            ChatNoticeKind.StartFailed -> shown.issue?.let { runtimeIssueText(it) }.orEmpty()
                        },
                        style = DsType.small13,
                        color = tint,
                        modifier = Modifier.weight(1f),
                    )
                }
                if (!live) {
                    @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
                    androidx.compose.foundation.layout.FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(DsSpacing.small),
                        verticalArrangement = Arrangement.spacedBy(DsSpacing.small),
                    ) {
                        DsConnectButton(
                            text = runtimeActionLabel(RuntimeAction.Restart),
                            onClick = {
                                haptics.confirm()
                                onRestart()
                            },
                        )
                        DsConnectButton(
                            text = runtimeActionLabel(RuntimeAction.ShowLog),
                            onClick = {
                                haptics.tap()
                                onShowLog()
                            },
                            variant = ConnectButtonVariant.Outline,
                        )
                    }
                }
            }
        }
    }
}
