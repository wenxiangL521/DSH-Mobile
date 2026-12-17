package com.labteto.dshmobile.ui.screens.runtime

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.labteto.dshmobile.R
import com.labteto.dshmobile.connection.HostConfig
import com.labteto.dshmobile.core.permission.sandboxRefusalShown
import com.labteto.dshmobile.core.session.ChatNode
import com.labteto.dshmobile.core.wire.dto.PermissionSelect
import com.labteto.dshmobile.runtime.CommandPermission
import com.labteto.dshmobile.runtime.rememberBuiltInRuntimeEntryPoint
import com.labteto.dshmobile.runtime.sandboxNoticeTarget
import com.labteto.dshmobile.ui.components.rememberDsHaptics
import com.labteto.dshmobile.ui.screens.main.permissionPresetLabel
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * In the chat: the last request's command was refused with `SANDBOX_UNAVAILABLE`, because the
 * session is on a mode that needs a kernel sandbox (a session from an older runtime, left on
 * Workspace Write). A calm strip says so; on the built-in harness it switches the session to the
 * person's own command choice in one tap. On another harness it only explains, since only the
 * person can tell which of that harness's presets suits the computer it runs on.
 *
 * @param pending the preset a switch is in flight for, so the button does not ask twice.
 */
@Composable
fun SandboxRefusalNotice(
    nodes: List<ChatNode>,
    permissions: PermissionSelect?,
    pending: String?,
    onSwitch: (String) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val haptics = rememberDsHaptics()
    val entry = rememberBuiltInRuntimeEntryPoint()
    val harness = entry.lazyBuiltInHarness()
    val connection by entry.connectionManager().state.collectAsStateWithLifecycle()
    val hosts by entry.hostsStore().hosts.collectAsStateWithLifecycle(initialValue = emptyList<HostConfig>())
    val port = hosts.firstOrNull { it.isLoopback && !it.isRelay }?.port ?: SANDBOX_DEFAULT_PORT
    val active = connection.host
    val onBuiltIn = active != null && active.isLoopback && !active.isRelay && active.port == port && harness.servedThisProcess(port)
    val fallbackChosen = remember { MutableStateFlow(CommandPermission.DEFAULT) }
    val chosenFlow = if (onBuiltIn) harness.hostOrNull()?.commandPermission ?: fallbackChosen else fallbackChosen
    val chosen by chosenFlow.collectAsStateWithLifecycle()
    // The phone's own harness can never sandbox a command, which also tells a refusal apart there
    // when the harness drops its code (see sandboxRefusalShown).
    val shown = remember(nodes, permissions?.currentValue, onBuiltIn) { sandboxRefusalShown(nodes, permissions?.currentValue, hostWithoutSandbox = onBuiltIn) }
    val target = sandboxNoticeTarget(onBuiltIn, chosen, permissions?.selectable?.map { it.value }.orEmpty())

    AnimatedVisibility(
        visible = shown,
        enter = fadeIn() + expandVertically(),
        exit = fadeOut() + shrinkVertically(),
    ) {
        // Held through the exit, so the button does not vanish before the strip folds away.
        var lastTarget by remember { mutableStateOf<String?>(null) }
        if (shown) lastTarget = target
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = colors.tertiaryContainer,
                contentColor = colors.onTertiaryContainer,
            ),
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
                    .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(verticalAlignment = Alignment.Top) {
                    Icon(
                        Icons.Filled.Warning,
                        contentDescription = null,
                        tint = colors.onTertiaryContainer,
                        modifier = Modifier.padding(top = 1.dp).size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        stringResource(if (lastTarget != null) R.string.sandbox_notice_builtin else R.string.sandbox_notice_other),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onTertiaryContainer,
                        modifier = Modifier.weight(1f),
                    )
                }
                lastTarget?.let { preset ->
                    val name = permissions?.options?.firstOrNull { it.value == preset }?.name
                    Button(
                        onClick = {
                            haptics.confirm()
                            onSwitch(preset)
                        },
                        enabled = pending == null,
                    ) {
                        Text(stringResource(R.string.sandbox_notice_switch, permissionPresetLabel(preset, name)))
                    }
                }
            }
        }
    }
}

private const val SANDBOX_DEFAULT_PORT = 3080
