@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.labteto.dshmobile.ui.screens.connect

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MediumFlexibleTopAppBar
import androidx.compose.material3.toShape
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.labteto.dshmobile.connection.ConnectMode
import com.labteto.dshmobile.connection.DiscoveredHost
import com.labteto.dshmobile.connection.HostConfig
import com.labteto.dshmobile.runtime.BuiltInCard
import com.labteto.dshmobile.runtime.BuiltInCardPhase
import com.labteto.dshmobile.runtime.RuntimeAction
import com.labteto.dshmobile.runtime.runtimeActionLabel
import com.labteto.dshmobile.shared.resources.Res
import com.labteto.dshmobile.shared.resources.common_cancel
import com.labteto.dshmobile.shared.resources.common_close
import com.labteto.dshmobile.shared.resources.connect_auto_lan
import com.labteto.dshmobile.shared.resources.connect_auto_last
import com.labteto.dshmobile.shared.resources.connect_auto_loopback
import com.labteto.dshmobile.shared.resources.connect_auto_relay
import com.labteto.dshmobile.shared.resources.connect_auto_start_loopback
import com.labteto.dshmobile.shared.resources.connect_auto_start_loopback_hint
import com.labteto.dshmobile.shared.resources.connect_auto_title
import com.labteto.dshmobile.shared.resources.connect_button
import com.labteto.dshmobile.shared.resources.connect_checking
import com.labteto.dshmobile.shared.resources.connect_discovered_hint
import com.labteto.dshmobile.shared.resources.connect_forget_harness
import com.labteto.dshmobile.shared.resources.connect_found_untrusted
import com.labteto.dshmobile.shared.resources.connect_found_untrusted_hint
import com.labteto.dshmobile.shared.resources.connect_harness_actions
import com.labteto.dshmobile.shared.resources.connect_hero_subtitle
import com.labteto.dshmobile.shared.resources.connect_hero_subtitle_phone
import com.labteto.dshmobile.shared.resources.connect_hero_subtitle_relay
import com.labteto.dshmobile.shared.resources.connect_host_hint
import com.labteto.dshmobile.shared.resources.connect_host_label
import com.labteto.dshmobile.shared.resources.connect_lan_notice
import com.labteto.dshmobile.shared.resources.connect_loopback_notice
import com.labteto.dshmobile.shared.resources.connect_loopback_notice_builtin
import com.labteto.dshmobile.shared.resources.connect_loopback_start
import com.labteto.dshmobile.shared.resources.connect_manual_paste_hint
import com.labteto.dshmobile.shared.resources.connect_manual_title
import com.labteto.dshmobile.shared.resources.connect_mode_lan
import com.labteto.dshmobile.shared.resources.connect_mode_loopback
import com.labteto.dshmobile.shared.resources.connect_mode_relay
import com.labteto.dshmobile.shared.resources.connect_paste
import com.labteto.dshmobile.shared.resources.connect_reachable
import com.labteto.dshmobile.shared.resources.connect_relay_discovered_hint
import com.labteto.dshmobile.shared.resources.connect_relay_encrypted
import com.labteto.dshmobile.shared.resources.connect_relay_notice
import com.labteto.dshmobile.shared.resources.connect_relay_pair_action
import com.labteto.dshmobile.shared.resources.connect_relay_pair_this
import com.labteto.dshmobile.shared.resources.connect_relay_plaintext
import com.labteto.dshmobile.shared.resources.connect_relay_refused
import com.labteto.dshmobile.shared.resources.connect_relay_refused_hint
import com.labteto.dshmobile.shared.resources.connect_relay_remembered
import com.labteto.dshmobile.shared.resources.connect_relay_remembered_empty
import com.labteto.dshmobile.shared.resources.connect_relay_scan
import com.labteto.dshmobile.shared.resources.connect_relay_unpaired
import com.labteto.dshmobile.shared.resources.connect_remembered
import com.labteto.dshmobile.shared.resources.connect_remembered_empty
import com.labteto.dshmobile.shared.resources.connect_same_device
import com.labteto.dshmobile.shared.resources.connect_scan
import com.labteto.dshmobile.shared.resources.connect_scan_progress_short
import com.labteto.dshmobile.shared.resources.connect_scanning
import com.labteto.dshmobile.shared.resources.connect_section_discovered
import com.labteto.dshmobile.shared.resources.connect_section_discovered_relay
import com.labteto.dshmobile.shared.resources.connect_sign_in
import com.labteto.dshmobile.shared.resources.connect_sign_in_label
import com.labteto.dshmobile.shared.resources.connect_sign_in_link_body
import com.labteto.dshmobile.shared.resources.connect_sign_in_no_host
import com.labteto.dshmobile.shared.resources.connect_sign_in_refused
import com.labteto.dshmobile.shared.resources.connect_sign_in_subtitle
import com.labteto.dshmobile.shared.resources.connect_sign_in_title
import com.labteto.dshmobile.shared.resources.connect_sign_in_to
import com.labteto.dshmobile.shared.resources.connect_sign_in_token_hint
import com.labteto.dshmobile.shared.resources.connect_sign_in_unreachable
import com.labteto.dshmobile.shared.resources.connect_title
import com.labteto.dshmobile.shared.resources.connect_unreachable
import com.labteto.dshmobile.shared.resources.runtime_button_starting
import com.labteto.dshmobile.shared.resources.runtime_button_stopping
import com.labteto.dshmobile.shared.resources.runtime_switch_auto_start
import com.labteto.dshmobile.shared.resources.runtime_switch_auto_start_hint
import com.labteto.dshmobile.shared.resources.settings_title
import com.labteto.dshmobile.ui.components.DsIcons
import com.labteto.dshmobile.ui.components.FeatherIcons
import com.labteto.dshmobile.ui.components.MascotMark
import com.labteto.dshmobile.ui.components.MascotState
import com.labteto.dshmobile.ui.components.PlatformBackHandler
import com.labteto.dshmobile.ui.components.handCursor
import com.labteto.dshmobile.ui.components.localizedCount
import com.labteto.dshmobile.ui.components.onSecondaryClick
import com.labteto.dshmobile.ui.components.rememberDsHaptics
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/**
 * Choose how to reach a harness, then reach one.
 *
 * The screen is one of three surfaces, picked from the connection state rather than from a local
 * flag, so the view model keeps owning the truth: the form, the connecting takeover and the
 * connection-lost surface. The form lays out one decision at a time: mode segmented buttons,
 * the path's notice and local card, remembered/discovered/manual endpoints, auto-connect, and one
 * pinned primary action.
 */
@Composable
fun ConnectContent(
    state: ConnectUiState,
    controller: ConnectController,
    features: ConnectFeatures,
    onOpenSettings: () -> Unit,
    onPair: (prefillUrl: String?) -> Unit,
    loopbackCard: @Composable (recordAttempt: (() -> Unit) -> Unit) -> Unit = {},
    initialHost: String = "",
    onBuiltInAction: (RuntimeAction) -> Unit = {},
) {
    val haptics = rememberDsHaptics()
    var host by rememberSaveable { mutableStateOf(initialHost) }
    var lastAttempt by remember { mutableStateOf<(() -> Unit)?>(null) }
    fun attempt(action: () -> Unit) {
        lastAttempt = action
        action()
    }

    val relayMode = state.mode == ConnectMode.RELAY
    val loopbackMode = state.mode == ConnectMode.LOOPBACK
    val paired = state.visibleHosts

    val lostFailure = state.failure?.takeIf { it !is ConnectFailure.InvalidInput }
    var lastLostFailure by remember { mutableStateOf<ConnectFailure?>(null) }
    SideEffect { if (lostFailure != null) lastLostFailure = lostFailure }

    val retryAction: (() -> Unit)? = state.failure?.takeIf { it.isRetryable() }?.let {
        lastAttempt ?: state.attempted?.let { attempted ->
            state.remembered.firstOrNull { it.authority == attempted }?.let { remembered ->
                { attempt { controller.connectTo(remembered) } }
            }
        }
    }

    val surface = when {
        lostFailure != null -> ConnectSurface.Lost
        state.connecting -> ConnectSurface.Connecting
        else -> ConnectSurface.Form
    }

    LaunchedEffect(surface) {
        if (surface == ConnectSurface.Lost) haptics.reject()
    }
    LaunchedEffect(state.failure) {
        if (state.failure is ConnectFailure.InvalidInput) haptics.reject()
    }
    PlatformBackHandler(enabled = surface != ConnectSurface.Form) { controller.cancelConnect() }

    var forgetTarget by remember { mutableStateOf<HostConfig?>(null) }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Box(Modifier.fillMaxSize()) {
            when (surface) {
                ConnectSurface.Form -> ConnectForm(
                    state = state,
                    host = host,
                    onHostChange = { host = it },
                    relayMode = relayMode,
                    loopbackMode = loopbackMode,
                    paired = paired,
                    onOpenSettings = onOpenSettings,
                    onPair = onPair,
                    recordAttempt = ::attempt,
                    controller = controller,
                    features = features,
                    loopbackCard = loopbackCard,
                    onForgetRequest = { forgetTarget = it },
                    onBuiltInAction = onBuiltInAction,
                )
                ConnectSurface.Connecting -> Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    contentWindowInsets = WindowInsets.safeDrawing,
                ) { padding ->
                    ConnectConnectingSurface(
                        stage = state.stage,
                        attempted = state.attempted,
                        remembered = state.remembered,
                        onCancel = controller::cancelConnect,
                        onRetry = retryAction,
                        modifier = Modifier.padding(padding),
                    )
                }
                ConnectSurface.Lost -> {
                    val failure = lostFailure ?: lastLostFailure
                    if (failure != null) {
                        Scaffold(
                            modifier = Modifier.fillMaxSize(),
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            contentWindowInsets = WindowInsets.safeDrawing,
                        ) { padding ->
                            ConnectLostSurface(
                                failure = failure,
                                attempted = state.attempted,
                                remembered = state.remembered,
                                attempts = state.attempts,
                                retrying = state.retrying,
                                onRetry = retryAction,
                                onChooseAnother = controller::cancelConnect,
                                onPairAgain = { onPair(state.attemptedBaseUrl) },
                                onSignIn = { controller.setSignInOpen(true) },
                                onForget = { forgotten ->
                                    controller.forget(forgotten)
                                    controller.cancelConnect()
                                    forgetTarget = null
                                },
                                modifier = Modifier.padding(padding),
                            )
                        }
                    }
                }
            }

            if (state.signInOpen) {
                SignInSheet(
                    signingIn = state.signingIn,
                    error = state.signInError,
                    hostName = connectHostName(state.attempted, state.remembered),
                    onDismiss = { controller.setSignInOpen(false) },
                    onSubmit = controller::signIn,
                )
            }
        }
    }

    forgetTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { forgetTarget = null },
            title = { Text(stringResource(Res.string.connect_forget_harness)) },
            text = {
                Text(
                    listOf(target.name, target.displayAddress).joinToString("\n"),
                    style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        controller.forget(target)
                        forgetTarget = null
                    },
                ) {
                    Text(stringResource(Res.string.connect_forget_harness), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { forgetTarget = null }) {
                    Text(stringResource(Res.string.common_cancel))
                }
            },
        )
    }
}

private enum class ConnectSurface { Form, Connecting, Lost }

/**
 * The connect form: top bar, mode segmented buttons, then the chosen path's cards and one pinned
 * primary action.
 */
@Composable
private fun ConnectForm(
    state: ConnectUiState,
    host: String,
    onHostChange: (String) -> Unit,
    relayMode: Boolean,
    loopbackMode: Boolean,
    paired: List<HostConfig>,
    onOpenSettings: () -> Unit,
    onPair: (String?) -> Unit,
    recordAttempt: (() -> Unit) -> Unit,
    controller: ConnectController,
    features: ConnectFeatures,
    loopbackCard: @Composable (recordAttempt: (() -> Unit) -> Unit) -> Unit,
    onForgetRequest: (HostConfig) -> Unit,
    onBuiltInAction: (RuntimeAction) -> Unit,
) {
    val haptics = rememberDsHaptics()
    var autoExpanded by rememberSaveable { mutableStateOf(false) }

    Scaffold(
        modifier = Modifier.fillMaxSize().imePadding(),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        topBar = {
            ConnectTopBar(
                mode = state.mode,
                onOpenSettings = onOpenSettings.takeIf { features.settings },
            )
        },
        bottomBar = {
            ConnectBottomBar(
                state = state,
                mode = state.mode,
                host = host,
                paired = paired,
                relayMode = relayMode,
                loopbackMode = loopbackMode,
                recordAttempt = recordAttempt,
                onPair = onPair,
                controller = controller,
                onBuiltInAction = onBuiltInAction,
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            val segments = buildList {
                if (features.thisPhone) add(ConnectMode.LOOPBACK to stringResource(Res.string.connect_mode_loopback))
                add(ConnectMode.LAN to stringResource(Res.string.connect_mode_lan))
                if (features.relay) add(ConnectMode.RELAY to stringResource(Res.string.connect_mode_relay))
            }
            if (segments.size > 1) {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    segments.forEachIndexed { index, (key, label) ->
                        SegmentedButton(
                            selected = state.mode == key,
                            onClick = {
                                haptics.tap()
                                controller.setMode(key)
                            },
                            shape = SegmentedButtonDefaults.itemShape(index = index, count = segments.size),
                            label = {
                                Text(
                                    label,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center,
                                )
                            },
                        )
                    }
                }
            }

            AnimatedContent(
                targetState = state.mode,
                transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) },
                label = "connectMode",
            ) { mode ->
                val modeRelay = mode == ConnectMode.RELAY
                val modeLoopback = mode == ConnectMode.LOOPBACK
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    ModeNotice(mode = mode, onPair = onPair, builtIn = state.builtIn.supported)

                    if (modeLoopback) {
                        loopbackCard(recordAttempt)
                    }

                    if (!modeLoopback && (paired.isNotEmpty() || !modeRelay)) {
                        RecentSection(
                            relayMode = modeRelay,
                            hosts = paired,
                            status = state.recentStatus,
                            onConnect = { target -> recordAttempt { controller.connectTo(target) } },
                            onForgetRequest = onForgetRequest,
                        )
                    }

                    if (!modeLoopback && features.discovery) {
                        DiscoveredSection(
                            relayMode = modeRelay,
                            state = state,
                            onScan = controller::scan,
                            onCancelScan = controller::cancelScan,
                            onConnect = { found -> recordAttempt { controller.connectDiscovered(found) } },
                            onPair = onPair,
                        )
                    }

                    if (mode == ConnectMode.LAN) {
                        ManualSection(
                            host = host,
                            onHostChange = onHostChange,
                            onConnect = { recordAttempt { controller.connectManual(host, DEFAULT_PORT) } },
                            connecting = state.connecting,
                        )
                    }

                    val hasAutoOptions = when (mode) {
                        ConnectMode.RELAY -> features.relay
                        ConnectMode.LOOPBACK -> features.thisPhone
                        else -> features.discovery
                    }
                    if (hasAutoOptions) {
                        AutoConnectSection(
                            mode = mode,
                            state = state,
                            expanded = autoExpanded,
                            onToggleExpanded = {
                                haptics.tap()
                                autoExpanded = !autoExpanded
                            },
                            onAutoChange = { key, value ->
                                haptics.toggle(value)
                                controller.setAuto(key, value)
                            },
                        )
                    }

                    state.failure?.takeIf { it is ConnectFailure.InvalidInput }?.let { failure ->
                        InlineFailureCard(body = failureBody(failure, state.attempted.orEmpty()))
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ConnectTopBar(mode: String, onOpenSettings: (() -> Unit)?) {
    val scheme = MaterialTheme.colorScheme
    MediumFlexibleTopAppBar(
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(
                    shape = MaterialShapes.Cookie9Sided.toShape(),
                    color = scheme.primaryContainer,
                    modifier = Modifier.size(44.dp),
                ) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        MascotMark(Modifier.size(30.dp), state = MascotState.Idle)
                    }
                }
                Text(
                    stringResource(Res.string.connect_title),
                    style = MaterialTheme.typography.titleLargeEmphasized,
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        },
        subtitle = {
            AnimatedContent(
                targetState = mode,
                transitionSpec = { fadeIn(tween(160)) togetherWith fadeOut(tween(100)) },
                label = "connectSubtitle",
            ) { shown ->
                Text(
                    stringResource(
                        when (shown) {
                            ConnectMode.LOOPBACK -> Res.string.connect_hero_subtitle_phone
                            ConnectMode.RELAY -> Res.string.connect_hero_subtitle_relay
                            else -> Res.string.connect_hero_subtitle
                        },
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        },
        actions = {
            if (onOpenSettings != null) {
                IconButton(onClick = onOpenSettings) {
                    Icon(
                        DsIcons.Settings,
                        contentDescription = stringResource(Res.string.settings_title),
                        tint = scheme.onSurfaceVariant,
                    )
                }
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = scheme.surfaceContainerLow,
            titleContentColor = scheme.onSurface,
            actionIconContentColor = scheme.onSurfaceVariant,
        ),
    )
}

@Composable
private fun ModeNotice(mode: String, onPair: (String?) -> Unit, builtIn: Boolean) {
    val scheme = MaterialTheme.colorScheme
    val haptics = rememberDsHaptics()
    when (mode) {
        ConnectMode.RELAY -> Surface(
            onClick = {
                haptics.tap()
                onPair(null)
            },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = scheme.primaryContainer,
            contentColor = scheme.onPrimaryContainer,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(DsIcons.QrCodeScanner, contentDescription = null, tint = scheme.onPrimaryContainer, modifier = Modifier.size(18.dp))
                Text(
                    stringResource(Res.string.connect_relay_notice),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onPrimaryContainer,
                    modifier = Modifier.weight(1f),
                )
                Icon(DsIcons.ChevronRight, contentDescription = null, tint = scheme.onPrimaryContainer, modifier = Modifier.size(18.dp))
            }
        }
        ConnectMode.LOOPBACK -> Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = scheme.surfaceContainerLow,
            contentColor = scheme.onSurface,
            border = BorderStroke(1.dp, scheme.outlineVariant),
        ) {
            NoticeRow(
                icon = null,
                text = stringResource(if (builtIn) Res.string.connect_loopback_notice_builtin else Res.string.connect_loopback_notice),
                textColor = scheme.onSurfaceVariant,
            )
        }
        else -> Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = scheme.tertiaryContainer,
            contentColor = scheme.onTertiaryContainer,
            border = BorderStroke(1.dp, scheme.outlineVariant),
        ) {
            NoticeRow(
                icon = DsIcons.Shield,
                text = stringResource(Res.string.connect_lan_notice),
                textColor = scheme.onTertiaryContainer,
                iconTint = scheme.onTertiaryContainer,
            )
        }
    }
}

@Composable
private fun NoticeRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector?,
    text: String,
    textColor: Color,
    iconTint: Color? = null,
) {
    Row(
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (icon != null) {
            Icon(
                icon,
                contentDescription = null,
                tint = iconTint ?: textColor,
                modifier = Modifier.padding(top = 1.dp).size(18.dp),
            )
        }
        Text(text, style = MaterialTheme.typography.bodySmall, color = textColor)
    }
}

@Composable
private fun RecentSection(
    relayMode: Boolean,
    hosts: List<HostConfig>,
    status: Map<String, HostProbe>,
    onConnect: (HostConfig) -> Unit,
    onForgetRequest: (HostConfig) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ConnectSectionLabel(
            stringResource(if (relayMode) Res.string.connect_relay_remembered else Res.string.connect_remembered),
        )
        if (hosts.isEmpty()) {
            Text(
                stringResource(
                    if (relayMode) Res.string.connect_relay_remembered_empty else Res.string.connect_remembered_empty,
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            hosts.forEach { host ->
                RecentHarnessCard(
                    host = host,
                    probe = status[host.authority],
                    onConnect = { onConnect(host) },
                    onMore = { onForgetRequest(host) },
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RecentHarnessCard(
    host: HostConfig,
    probe: HostProbe?,
    onConnect: () -> Unit,
    onMore: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val haptics = rememberDsHaptics()
    val reachable = probe as? HostProbe.Reachable
    val title = if (host.isLoopback) stringResource(Res.string.connect_same_device) else host.name
    val home = reachable?.description?.home ?: host.lastHome
    val meta = listOfNotNull(
        host.displayAddress,
        if (host.isRelay) {
            stringResource(
                if (host.isPlaintext) Res.string.connect_relay_plaintext else Res.string.connect_relay_encrypted,
            )
        } else {
            null
        },
        home?.let { basename(it) },
    ).joinToString(" · ")
    val interaction = remember { MutableInteractionSource() }
    val dotColor = when (probe) {
        is HostProbe.Reachable -> scheme.primary
        HostProbe.Probing -> scheme.tertiary
        HostProbe.Unreachable -> scheme.error
        null -> scheme.outline
    }
    OutlinedCard(
        shape = RoundedCornerShape(24.dp),
        modifier = Modifier
            .fillMaxWidth()
            .onSecondaryClick { onMore() }
            .handCursor()
            .combinedClickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                role = Role.Button,
                onLongClickLabel = stringResource(Res.string.connect_forget_harness),
                onLongClick = {
                    haptics.longPress()
                    onMore()
                },
                onClick = onConnect,
            ),
        colors = CardDefaults.outlinedCardColors(containerColor = scheme.surfaceContainerLowest),
    ) {
        ListItem(
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            leadingContent = {
                Box(
                    Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(dotColor),
                )
            },
            headlineContent = {
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            supportingContent = {
                Text(
                    meta,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            trailingContent = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RecentStatusTag(probe)
                    IconButton(onClick = onMore) {
                        Icon(
                            DsIcons.MoreVert,
                            contentDescription = stringResource(Res.string.connect_harness_actions),
                            tint = scheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            },
        )
    }
}

@Composable
private fun RecentStatusTag(probe: HostProbe?) {
    when (probe) {
        is HostProbe.Reachable -> ConnectStatusTag(stringResource(Res.string.connect_reachable), TagTone.Success)
        HostProbe.Unreachable -> ConnectStatusTag(stringResource(Res.string.connect_unreachable), TagTone.Warn)
        else -> ConnectStatusTag(stringResource(Res.string.connect_checking), TagTone.Neutral)
    }
}

@Composable
private fun DiscoveredSection(
    relayMode: Boolean,
    state: ConnectUiState,
    onScan: () -> Unit,
    onCancelScan: () -> Unit,
    onConnect: (DiscoveredHost) -> Unit,
    onPair: (String?) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val haptics = rememberDsHaptics()
    val found = state.unknownDiscovered
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ConnectSectionLabel(
            text = stringResource(
                if (relayMode) Res.string.connect_section_discovered_relay else Res.string.connect_section_discovered,
            ),
            action = {
                if (state.scanning) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            color = scheme.primary,
                            strokeWidth = 2.dp,
                        )
                        Text(
                            state.scanProgress?.let {
                                stringResource(Res.string.connect_scan_progress_short, localizedCount(it.probed), localizedCount(it.total))
                            } ?: stringResource(Res.string.connect_scanning),
                            style = MaterialTheme.typography.labelMedium,
                            color = scheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                } else {
                    TextButton(
                        onClick = {
                            haptics.tap()
                            onScan()
                        },
                    ) {
                        Text(
                            stringResource(if (relayMode) Res.string.connect_relay_scan else Res.string.connect_scan),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            },
        )
        if (state.scanning) {
            DashedSkeletonCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(scheme.surfaceContainerHighest),
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            Modifier
                                .fillMaxWidth(0.46f)
                                .height(12.dp)
                                .clip(MaterialTheme.shapes.small)
                                .background(scheme.surfaceContainerHighest),
                        )
                        Box(
                            Modifier
                                .fillMaxWidth(0.70f)
                                .height(10.dp)
                                .clip(MaterialTheme.shapes.small)
                                .background(scheme.surfaceContainerHigh),
                        )
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onCancelScan) {
                    Text(stringResource(Res.string.common_cancel))
                }
            }
        }
        if (found.isEmpty()) {
            if (!state.scanning && !relayMode) {
                Text(
                    stringResource(Res.string.connect_discovered_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            }
            if (!state.scanning && relayMode && state.visibleHosts.isEmpty()) {
                Text(
                    stringResource(Res.string.connect_relay_discovered_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            }
        } else {
            found.forEach { host ->
                FoundHarnessCard(
                    authority = host.authority,
                    detail = hostDetail(host),
                    warn = if (host.isRelay) {
                        host.hostRefused || host.fingerprint == null
                    } else {
                        host.description == null
                    },
                    actionLabel = when {
                        host.isRelay && !host.hostRefused -> stringResource(Res.string.connect_relay_pair_this)
                        !host.isRelay && host.description != null -> stringResource(Res.string.connect_button)
                        else -> null
                    },
                    tagText = if (host.isRelay) {
                        stringResource(Res.string.connect_relay_refused)
                    } else {
                        stringResource(Res.string.connect_found_untrusted)
                    },
                    onAction = {
                        if (host.isRelay) {
                            if (!host.hostRefused) onPair(host.baseUrl)
                        } else if (host.description != null) {
                            onConnect(host)
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun hostDetail(host: DiscoveredHost): String {
    val description = host.description
    return when {
        host.isRelay -> if (host.hostRefused) {
            stringResource(Res.string.connect_relay_refused_hint, host.authority)
        } else {
            listOf(
                stringResource(Res.string.connect_relay_unpaired),
                stringResource(
                    if (host.fingerprint != null) Res.string.connect_relay_encrypted else Res.string.connect_relay_plaintext,
                ),
            ).joinToString(" · ")
        }
        description != null -> basename(description.home).takeIf { it.isNotBlank() }
            ?: stringResource(Res.string.connect_checking)
        else -> stringResource(Res.string.connect_found_untrusted_hint)
    }
}

@Composable
private fun FoundHarnessCard(
    authority: String,
    detail: String,
    warn: Boolean,
    actionLabel: String?,
    tagText: String,
    onAction: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val haptics = rememberDsHaptics()
    OutlinedCard(
        shape = RoundedCornerShape(24.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = actionLabel != null, role = Role.Button) {
                haptics.tap()
                onAction()
            },
        colors = CardDefaults.outlinedCardColors(containerColor = scheme.surfaceContainerLowest),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                FeatherIcons.Globe,
                contentDescription = null,
                tint = if (warn) scheme.tertiary else scheme.primary,
                modifier = Modifier.size(18.dp),
            )
            Column(Modifier.weight(1f)) {
                Text(
                    authority,
                    style = MaterialTheme.typography.titleSmall,
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (warn) scheme.onSurfaceVariant else scheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (actionLabel != null) {
                Text(
                    actionLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = scheme.primary,
                    maxLines = 1,
                )
            } else {
                ConnectStatusTag(tagText, TagTone.Warn)
            }
        }
    }
}

@Composable
private fun ManualSection(
    host: String,
    onHostChange: (String) -> Unit,
    onConnect: () -> Unit,
    connecting: Boolean,
) {
    val probe = LocalAddressFieldProbe.current
    val hostLabel = stringResource(Res.string.connect_host_label)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ConnectSectionLabel(stringResource(Res.string.connect_manual_title))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = host,
                onValueChange = onHostChange,
                modifier = Modifier
                    .weight(1f)
                    .then(
                        if (probe != null) {
                            Modifier
                                .focusRequester(probe.focusRequester)
                                .onGloballyPositioned { probe.onBounds(it.boundsInWindow()) }
                        } else {
                            Modifier
                        },
                    )
                    .semantics { contentDescription = hostLabel },
                enabled = !connecting,
                singleLine = true,
                placeholder = { Text(stringResource(Res.string.connect_host_hint)) },
                textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Monospace),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Uri,
                    autoCorrectEnabled = false,
                    imeAction = ImeAction.Go,
                ),
                keyboardActions = KeyboardActions(onGo = { if (host.isNotBlank() && !connecting) onConnect() }),
                trailingIcon = { PasteIconButton(onPaste = onHostChange) },
            )
        }
        Text(
            stringResource(Res.string.connect_manual_paste_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun PasteIconButton(onPaste: (String) -> Unit) {
    val haptics = rememberDsHaptics()
    val clipboard = LocalClipboardManager.current
    val description = stringResource(Res.string.connect_paste)
    IconButton(
        onClick = {
            val text = clipboard.getText()?.text?.trim().orEmpty()
            if (text.isEmpty()) {
                haptics.reject()
            } else {
                onPaste(text)
                haptics.confirm()
            }
        },
    ) {
        Icon(
            imageVector = DsIcons.ContentPaste,
            contentDescription = description,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun AutoConnectSection(
    mode: String,
    state: ConnectUiState,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    onAutoChange: (String, Boolean) -> Unit,
) {
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.small)
                .clickable(onClick = onToggleExpanded)
                .heightIn(min = 48.dp)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(Res.string.connect_auto_title),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            Icon(
                DsIcons.ExpandMore,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .size(20.dp)
                    .rotate(if (expanded) 180f else 0f),
            )
        }
        AnimatedVisibility(
            visible = expanded,
            enter = fadeIn(tween(160)) + expandVertically(),
            exit = fadeOut(tween(120)),
        ) {
            Column {
                when (mode) {
                    ConnectMode.RELAY -> AutoToggle(
                        label = stringResource(Res.string.connect_auto_relay),
                        checked = state.autoConnectRelay,
                    ) { onAutoChange("relay", !state.autoConnectRelay) }
                    ConnectMode.LOOPBACK -> {
                        AutoToggle(
                            label = stringResource(Res.string.connect_auto_loopback),
                            checked = state.autoConnectLoopback,
                        ) { onAutoChange("loopback", !state.autoConnectLoopback) }
                        if (state.builtIn.installed != null) {
                            AutoToggle(
                                label = stringResource(Res.string.runtime_switch_auto_start),
                                hint = stringResource(Res.string.runtime_switch_auto_start_hint),
                                checked = state.autoStartBuiltInHarness,
                            ) { onAutoChange("autoStartBuiltIn", !state.autoStartBuiltInHarness) }
                        }
                        if (state.termuxInstalled) {
                            AutoToggle(
                                label = stringResource(Res.string.connect_auto_start_loopback),
                                hint = stringResource(Res.string.connect_auto_start_loopback_hint),
                                checked = state.autoStartLoopbackHarness,
                            ) { onAutoChange("autoStart", !state.autoStartLoopbackHarness) }
                        }
                    }
                    else -> AutoToggle(
                        label = stringResource(Res.string.connect_auto_lan),
                        checked = state.autoConnectLan,
                    ) { onAutoChange("lan", !state.autoConnectLan) }
                }
            }
        }
    }
}

@Composable
private fun AutoToggle(label: String, checked: Boolean, hint: String? = null, onChange: () -> Unit) {
    val haptics = rememberDsHaptics()
    ListItem(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(
                value = checked,
                role = Role.Switch,
                onValueChange = {
                    haptics.toggle(it)
                    onChange()
                },
            ),
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        headlineContent = { Text(label, style = MaterialTheme.typography.bodyLarge) },
        supportingContent = hint?.let { { Text(it, style = MaterialTheme.typography.bodySmall) } },
        trailingContent = { Switch(checked = checked, onCheckedChange = null) },
    )
}

private const val DEFAULT_PORT = "3080"

@Composable
private fun ConnectBottomBar(
    state: ConnectUiState,
    mode: String,
    host: String,
    paired: List<HostConfig>,
    relayMode: Boolean,
    loopbackMode: Boolean,
    recordAttempt: (() -> Unit) -> Unit,
    onPair: (String?) -> Unit,
    controller: ConnectController,
    onBuiltInAction: (RuntimeAction) -> Unit,
) {
    val haptics = rememberDsHaptics()
    val builtIn = state.builtInCard
    val primary: PrimaryAction? = when {
        relayMode -> {
            val target = paired.firstOrNull()
            if (target != null) {
                PrimaryAction(stringResource(Res.string.connect_button), true) {
                    recordAttempt { controller.connectTo(target) }
                }
            } else {
                PrimaryAction(stringResource(Res.string.connect_relay_pair_action), true) { onPair(null) }
            }
        }
        loopbackMode -> {
            val status = state.loopback
            when {
                // The built-in harness card owns its own primary action (set up, start, connect,
                // restart). Repeating it in the pinned bar below the auto-connect switch made the
                // screen show the same button twice, e.g. two "Set up" buttons before set-up.
                state.harnessControl.busy -> null
                status is LoopbackStatus.Ready -> if (builtIn == null) {
                    PrimaryAction(stringResource(Res.string.connect_button), true) {
                        recordAttempt(controller::connectLoopback)
                    }
                } else {
                    null
                }
                status is LoopbackStatus.NeedsSignIn -> PrimaryAction(stringResource(Res.string.connect_sign_in), true) {
                    controller.openLoopbackSignIn()
                }
                status is LoopbackStatus.Down && state.termuxInstalled && state.termuxPermission &&
                    (builtIn == null || builtIn.phase == BuiltInCardPhase.NotSetUp) ->
                    PrimaryAction(stringResource(Res.string.connect_loopback_start), true) {
                        recordAttempt(controller::startHarness)
                    }
                builtIn != null -> null
                else -> PrimaryAction(stringResource(Res.string.connect_button), false) {}
            }
        }
        else -> {
            val typed = host.trim()
            when {
                typed.isNotEmpty() -> PrimaryAction(stringResource(Res.string.connect_button), true) {
                    recordAttempt { controller.connectManual(host, DEFAULT_PORT) }
                }
                paired.isNotEmpty() -> PrimaryAction(stringResource(Res.string.connect_button), true) {
                    recordAttempt { controller.connectTo(paired.first()) }
                }
                else -> PrimaryAction(stringResource(Res.string.connect_button), false) {}
            }
        }
    }

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 0.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(top = 4.dp),
        ) {
            ListItem(
                modifier = Modifier
                    .fillMaxWidth()
                    .toggleable(
                        value = state.autoConnectLast,
                        role = Role.Switch,
                        onValueChange = {
                            haptics.toggle(it)
                            controller.setAuto("last", it)
                        },
                    ),
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                headlineContent = { Text(stringResource(Res.string.connect_auto_last), style = MaterialTheme.typography.bodyLarge) },
                trailingContent = { Switch(checked = state.autoConnectLast, onCheckedChange = null) },
            )
            if (primary != null) {
                Button(
                    onClick = primary.run,
                    enabled = primary.enabled && !state.connecting,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .padding(bottom = 16.dp)
                        .heightIn(min = 56.dp),
                ) {
                    Text(
                        primary.label,
                        style = MaterialTheme.typography.titleMedium,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

private class PrimaryAction(val label: String, val enabled: Boolean, val run: () -> Unit)

@Composable
private fun builtInPrimary(
    card: BuiltInCard,
    recordAttempt: (() -> Unit) -> Unit,
    controller: ConnectController,
    onBuiltInAction: (RuntimeAction) -> Unit,
): PrimaryAction {
    val action = card.primary ?: return when (card.phase) {
        BuiltInCardPhase.Stopping -> PrimaryAction(stringResource(Res.string.runtime_button_stopping), false) {}
        BuiltInCardPhase.Starting -> PrimaryAction(stringResource(Res.string.runtime_button_starting), false) {}
        else -> PrimaryAction(stringResource(Res.string.connect_button), false) {}
    }
    val label = runtimeActionLabel(action, card.issue)
    return PrimaryAction(label, true) {
        when (action) {
            RuntimeAction.Connect -> recordAttempt(controller::connectLoopback)
            RuntimeAction.Start, RuntimeAction.RetryStart -> recordAttempt(controller::startBuiltIn)
            RuntimeAction.Restart -> recordAttempt(controller::restartBuiltIn)
            else -> onBuiltInAction(action)
        }
    }
}

@Composable
private fun SignInSheet(
    signingIn: Boolean,
    error: SignInError?,
    hostName: String?,
    onDismiss: () -> Unit,
    onSubmit: (String) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val haptics = rememberDsHaptics()
    var input by remember { mutableStateOf("") }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    LaunchedEffect(error) {
        if (error != null) haptics.reject()
    }
    val message = when (error) {
        SignInError.Refused -> stringResource(Res.string.connect_sign_in_refused)
        SignInError.Unreachable -> stringResource(Res.string.connect_sign_in_unreachable)
        SignInError.NoHost -> stringResource(Res.string.connect_sign_in_no_host)
        null -> null
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = scheme.surfaceContainerLow,
        dragHandle = { BottomSheetDefaults.DragHandle() },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(horizontal = 24.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                MascotMark(size = 44.dp, state = MascotState.NeedsYou)
                Column(Modifier.weight(1f)) {
                    Text(
                        hostName?.let { stringResource(Res.string.connect_sign_in_to, it) }
                            ?: stringResource(Res.string.connect_sign_in_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = scheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        stringResource(Res.string.connect_sign_in_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
                IconButton(
                    onClick = {
                        scope.launch { sheetState.hide() }.invokeOnCompletion { onDismiss() }
                    },
                ) {
                    Icon(DsIcons.Close, contentDescription = stringResource(Res.string.common_close))
                }
            }
            Text(
                stringResource(Res.string.connect_sign_in_link_body),
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant,
            )
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                modifier = Modifier.fillMaxWidth().heightIn(min = 76.dp),
                enabled = !signingIn,
                label = { Text(stringResource(Res.string.connect_sign_in_label)) },
                singleLine = false,
                maxLines = 3,
                textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Monospace),
                trailingIcon = { PasteIconButton(onPaste = { input = it }) },
            )
            Text(
                stringResource(Res.string.connect_sign_in_token_hint),
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
            if (message != null) {
                Text(message, style = MaterialTheme.typography.bodySmall, color = scheme.error)
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(stringResource(Res.string.common_cancel))
                }
                Button(
                    onClick = {
                        haptics.confirm()
                        onSubmit(input)
                    },
                    enabled = !signingIn && input.isNotBlank(),
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                ) {
                    Text(stringResource(Res.string.connect_sign_in))
                }
            }
        }
    }
}

@Composable
private fun InlineFailureCard(body: String) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = scheme.errorContainer,
        contentColor = scheme.onErrorContainer,
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                DsIcons.Warning,
                contentDescription = null,
                tint = scheme.onErrorContainer,
                modifier = Modifier.size(16.dp),
            )
            Text(body, style = MaterialTheme.typography.bodySmall, color = scheme.onErrorContainer)
        }
    }
}

/** Last path segment of a host cwd, so a card can name the project rather than print a full path. */
private fun basename(path: String): String =
    path.trimEnd('/', '\\').substringAfterLast('/').substringAfterLast('\\').ifBlank { path }
