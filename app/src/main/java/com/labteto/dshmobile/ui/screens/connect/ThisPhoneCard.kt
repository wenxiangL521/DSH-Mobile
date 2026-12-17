@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.labteto.dshmobile.ui.screens.connect

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.labteto.dshmobile.R
import com.labteto.dshmobile.termux.HarnessControl
import com.labteto.dshmobile.termux.HarnessControlFailure
import com.labteto.dshmobile.termux.StartSignIn
import com.labteto.dshmobile.termux.TermuxPaths
import com.labteto.dshmobile.ui.components.rememberDsHaptics
import kotlinx.coroutines.delay

// The "This phone" card and the Termux wording around it. Android only, because the harness it
// controls runs in Termux: it stays in :app while the rest of the Connect screen is shared, and
// the shared screen hosts it through the loopbackCard slot of ConnectContent.

/**
 * The harness on this device: what it is doing, and the one or two things to do about it.
 *
 * Four states drive it — down, up but not signed in, ready, or the port is someone else's — and
 * each offers only the action that changes it. Connecting and signing in for the loopback mode
 * live on the Connect screen's pinned primary action, so this card does not repeat them. With
 * Termux on the phone the card can also start and stop the harness, which is where the permission
 * is asked for: on the first tap of Start, never on launch.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ThisPhoneCard(
    state: ConnectUiState,
    viewModel: ConnectViewModel,
    onRecordAttempt: (() -> Unit) -> Unit,
) {
    val controller = viewModel.controller
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val haptics = rememberDsHaptics()
    val clipboard = LocalClipboardManager.current
    val status = state.loopback
    val control = state.harnessControl
    val busy = control.busy
    var portText by rememberSaveable { mutableStateOf(state.loopbackPort.toString()) }
    LaunchedEffect(state.loopbackPort) {
        if (portText.toIntOrNull() != state.loopbackPort) portText = state.loopbackPort.toString()
    }
    var pendingStop by rememberSaveable { mutableStateOf(false) }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        controller.onTermuxPermissionResult(granted, pendingStop)
        pendingStop = false
    }
    LaunchedEffect(control) {
        if (control is HarnessControl.Started) {
            delay(STARTED_NOTICE_MS)
            controller.acknowledgeHarnessControl()
        }
    }
    val dot = when {
        busy -> scheme.primary
        else -> when (status) {
            LoopbackStatus.Unknown -> scheme.tertiary
            is LoopbackStatus.Down -> scheme.outline
            LoopbackStatus.NeedsSignIn, is LoopbackStatus.Foreign -> scheme.tertiary
            is LoopbackStatus.Ready -> scheme.primary
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = scheme.surfaceContainerLowest),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(dot),
                )
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.connect_loopback_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = scheme.onSurface,
                    )
                    Text(
                        "127.0.0.1:${state.loopbackPort}",
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        color = scheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.width(10.dp))
                val portLabel = stringResource(R.string.connect_port_label)
                OutlinedTextField(
                    value = portText,
                    onValueChange = { typed ->
                        portText = typed.filter { c -> c.isDigit() }
                        controller.setLoopbackPort(portText)
                    },
                    modifier = Modifier
                        .width(104.dp)
                        .semantics { contentDescription = portLabel },
                    enabled = !busy,
                    singleLine = true,
                    placeholder = { Text(stringResource(R.string.connect_port_hint)) },
                    textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Monospace),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
            }
            Text(
                loopbackStatusText(status, control, state.loopbackPort),
                style = MaterialTheme.typography.bodyMedium,
                color = when {
                    busy -> scheme.onSurfaceVariant
                    control is HarnessControl.Started -> scheme.primary
                    status is LoopbackStatus.Ready -> scheme.primary
                    status is LoopbackStatus.NeedsSignIn || status is LoopbackStatus.Foreign -> scheme.tertiary
                    else -> scheme.onSurfaceVariant
                },
            )
            loopbackHint(status, state)?.let { hint ->
                Text(hint, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
            }
            (control as? HarnessControl.Failed)?.let { failed ->
                HarnessControlFailureBlock(
                    failure = failed.reason,
                    onCopyCommand = { command ->
                        clipboard.setText(AnnotatedString(command))
                        haptics.confirm()
                    },
                    onAcknowledge = controller::acknowledgeHarnessControl,
                )
            }
            if (state.termuxInstalled) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    when (status) {
                        is LoopbackStatus.Down -> FilledTonalButton(
                            onClick = {
                                if (state.termuxPermission) {
                                    controller.startHarness()
                                } else {
                                    pendingStop = false
                                    permissionLauncher.launch(TermuxPaths.PERMISSION)
                                }
                            },
                            enabled = !busy,
                        ) {
                            Text(stringResource(R.string.connect_loopback_start))
                        }
                        LoopbackStatus.Unknown -> Unit
                        else -> OutlinedButton(
                            onClick = {
                                if (state.termuxPermission) {
                                    controller.stopHarness()
                                } else {
                                    pendingStop = true
                                    permissionLauncher.launch(TermuxPaths.PERMISSION)
                                }
                            },
                            enabled = !busy,
                        ) {
                            Text(stringResource(R.string.connect_loopback_stop))
                        }
                    }
                    TextButton(
                        onClick = {
                            viewModel.openTermuxIntent()?.let { intent ->
                                runCatching { context.startActivity(intent) }
                            }
                        },
                    ) {
                        Text(stringResource(R.string.connect_loopback_open_termux))
                    }
                }
            }
        }
    }
}

@Composable
private fun loopbackHint(status: LoopbackStatus, state: ConnectUiState): String? = when {
    state.harnessControl.busy || state.harnessControl is HarnessControl.Failed -> null
    status is LoopbackStatus.Down -> if (state.termuxInstalled) {
        stringResource(R.string.connect_loopback_down_hint, state.loopbackPort)
    } else {
        stringResource(R.string.connect_loopback_termux_missing)
    }
    status is LoopbackStatus.NeedsSignIn -> stringResource(R.string.connect_loopback_needs_sign_in_hint)
    else -> null
}

@Composable
private fun HarnessControlFailureBlock(
    failure: HarnessControlFailure,
    onCopyCommand: (String) -> Unit,
    onAcknowledge: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val message = harnessFailureMessage(failure)
    val command = harnessFailureCommand(failure)
    val detail = when (failure) {
        is HarnessControlFailure.Exited -> failure.tail
        is HarnessControlFailure.ReadyTimeout -> failure.tail
        is HarnessControlFailure.TermuxUnavailable -> failure.detail.orEmpty()
        else -> ""
    }.trim().ifBlank { null }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = scheme.errorContainer,
        contentColor = scheme.onErrorContainer,
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Filled.Warning,
                    contentDescription = null,
                    tint = scheme.onErrorContainer,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    message,
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onErrorContainer,
                    modifier = Modifier.weight(1f),
                )
            }
            (command ?: detail)?.let { text ->
                Text(
                    text,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    color = scheme.onErrorContainer,
                    maxLines = 8,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (command != null) {
                    TextButton(onClick = { onCopyCommand(command) }) {
                        Text(stringResource(R.string.common_copy))
                    }
                }
                TextButton(onClick = onAcknowledge) {
                    Text(stringResource(R.string.common_ok))
                }
            }
        }
    }
}

/** One sentence per way a Termux command can fail; shared with the Settings card. */
@Composable
internal fun harnessFailureMessage(reason: HarnessControlFailure): String = when (reason) {
    HarnessControlFailure.NotInstalled -> stringResource(R.string.connect_loopback_termux_missing)
    HarnessControlFailure.PermissionDenied -> stringResource(R.string.connect_loopback_permission_denied)
    HarnessControlFailure.ExternalAppsDisabled -> stringResource(R.string.connect_loopback_external_apps)
    HarnessControlFailure.DshMissing -> stringResource(R.string.connect_loopback_dsh_missing)
    HarnessControlFailure.NodeMissing -> stringResource(R.string.connect_loopback_node_missing)
    is HarnessControlFailure.Exited -> stringResource(R.string.connect_loopback_exited)
    is HarnessControlFailure.ReadyTimeout -> stringResource(R.string.connect_loopback_ready_timeout)
    is HarnessControlFailure.TermuxUnavailable -> stringResource(R.string.connect_loopback_termux_unavailable)
    is HarnessControlFailure.InstallFailed -> stringResource(R.string.update_install_failed, reason.detail)
}

/** The Termux one-liner that fixes [reason], for the three failures one line does fix. */
internal fun harnessFailureCommand(reason: HarnessControlFailure): String? = when (reason) {
    HarnessControlFailure.ExternalAppsDisabled -> ENABLE_EXTERNAL_APPS_COMMAND
    HarnessControlFailure.DshMissing -> INSTALL_DSH_COMMAND
    HarnessControlFailure.NodeMissing -> INSTALL_NODE_COMMAND
    else -> null
}

/** The status line for a harness on this device; shared with the Settings card. */
@Composable
internal fun loopbackStatusText(status: LoopbackStatus, control: HarnessControl, port: Int): String = when (control) {
    is HarnessControl.Starting -> stringResource(R.string.connect_loopback_starting)
    is HarnessControl.Stopping -> stringResource(R.string.connect_loopback_stopping)
    is HarnessControl.Started -> when (control.signIn) {
        StartSignIn.SIGNED_IN -> stringResource(R.string.connect_loopback_started)
        StartSignIn.NO_TOKEN -> stringResource(R.string.connect_loopback_started_no_token)
        StartSignIn.REFUSED, StartSignIn.UNREACHABLE -> stringResource(R.string.connect_loopback_sign_in_failed)
    }
    else -> when (status) {
        LoopbackStatus.Unknown -> stringResource(R.string.connect_checking)
        is LoopbackStatus.Down -> stringResource(R.string.connect_loopback_down)
        LoopbackStatus.NeedsSignIn -> stringResource(R.string.connect_loopback_needs_sign_in)
        is LoopbackStatus.Ready -> status.description?.home?.let { stringResource(R.string.connect_harness_home, it) }
            ?: stringResource(R.string.connect_loopback_ready)
        is LoopbackStatus.Foreign -> stringResource(R.string.connect_loopback_foreign, port)
    }
}

/** How long a finished start stays on the card before it clears itself. */
private const val STARTED_NOTICE_MS = 5_000L

/** The one line that lets other apps run commands in Termux; `termux-reload-settings` applies it. */
private const val ENABLE_EXTERNAL_APPS_COMMAND =
    "mkdir -p ~/.termux && echo 'allow-external-apps = true' >> ~/.termux/termux.properties && termux-reload-settings"

private const val INSTALL_NODE_COMMAND = "pkg install nodejs"

private const val INSTALL_DSH_COMMAND = "pkg install nodejs && npm install -g @deepseek-ai/dsh"
