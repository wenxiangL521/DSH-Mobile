package com.labteto.dshmobile.ui.screens.runtime

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.labteto.dshmobile.R
import com.labteto.dshmobile.connection.ConnectStage
import com.labteto.dshmobile.desktop.DesktopOverlayState
import com.labteto.dshmobile.runtime.BuiltInHarnessHost
import com.labteto.dshmobile.runtime.BuiltInHarnessState
import com.labteto.dshmobile.runtime.RuntimeAction
import com.labteto.dshmobile.runtime.RuntimeState
import com.labteto.dshmobile.ui.components.FeatherIcons
import com.labteto.dshmobile.ui.components.rememberDsHaptics

/**
 * Settings' "Built-in runtime" entry: one Material 3 Card with rows for the built-in harness
 * (opens its control page, or the set-up page before it is installed), the phone's projects and
 * the desktop. Only where the built-in harness can run.
 *
 * The section heading now belongs to the Settings category page, so this entry renders only the
 * card-content rows and keeps the old `settings_termux` string resource for compatibility.
 */
@Composable
internal fun BuiltInSettingsEntry(
    state: BuiltInHarnessState,
    port: Int,
    autoStart: Boolean,
    hostProvider: () -> BuiltInHarnessHost,
    isMetered: () -> Boolean,
    onAutoStartChange: (Boolean) -> Unit,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onRestart: () -> Unit,
    onSetUp: () -> Unit,
    onUninstall: (Boolean) -> Unit,
) {
    if (!state.supported) return
    val colors = MaterialTheme.colorScheme
    val haptics = rememberDsHaptics()
    val context = LocalContext.current
    val desktopRunning by DesktopOverlayState.running.collectAsStateWithLifecycle()
    var controlsOpen by rememberSaveable { mutableStateOf(false) }
    var controlsAtLog by rememberSaveable { mutableStateOf(false) }
    var setupOpen by rememberSaveable { mutableStateOf(false) }
    var projectsOpen by rememberSaveable { mutableStateOf(false) }

    val runtime = state.runtime
    val busy = runtime is RuntimeState.Starting || runtime is RuntimeState.Stopping || runtime is RuntimeState.Updating ||
        runtime is RuntimeState.Downloading || runtime is RuntimeState.Verifying || runtime is RuntimeState.Unpacking
    val statusLine = when (runtime) {
        RuntimeState.NotInstalled -> stringResource(R.string.runtime_status_not_set_up)
        is RuntimeState.Running -> stringResource(R.string.runtime_card_running, port.toString())
        is RuntimeState.Stopped -> stringResource(R.string.runtime_status_stopped)
        is RuntimeState.Starting -> stringResource(R.string.runtime_card_starting)
        is RuntimeState.Stopping -> stringResource(R.string.runtime_card_stopping)
        is RuntimeState.Updating -> stringResource(R.string.runtime_card_updating)
        is RuntimeState.Failed -> stringResource(R.string.runtime_status_needs_attention)
        else -> stringResource(R.string.runtime_card_setting_up)
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = colors.surfaceContainerLowest),
    ) {
        Column {
            ListItem(
                headlineContent = {
                    Text(
                        stringResource(R.string.runtime_card_title),
                        style = MaterialTheme.typography.bodyLarge,
                        color = colors.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                supportingContent = {
                    Text(
                        statusLine,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                    )
                },
                leadingContent = {
                    when {
                        runtime is RuntimeState.Running -> Icon(Icons.Filled.Check, contentDescription = null, tint = colors.primary, modifier = Modifier.size(20.dp))
                        runtime is RuntimeState.Failed -> Icon(Icons.Filled.Warning, contentDescription = null, tint = colors.error, modifier = Modifier.size(20.dp))
                        busy -> CircularProgressIndicator(Modifier.size(18.dp), color = colors.primary, strokeWidth = 2.dp)
                        else -> Icon(Icons.Outlined.RadioButtonUnchecked, contentDescription = null, tint = colors.onSurfaceVariant, modifier = Modifier.size(20.dp))
                    }
                },
                trailingContent = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (state.updateWorthShowing) {
                            UpdateBadge(onClick = {
                                haptics.tap()
                                controlsOpen = true
                            })
                            androidx.compose.foundation.layout.Spacer(Modifier.width(8.dp))
                        }
                        Icon(
                            Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = colors.onSurfaceVariant,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                modifier = Modifier
                    .heightIn(min = 64.dp)
                    .clickable(role = Role.Button) {
                        haptics.tap()
                        if (state.installed == null && !runtime.busy && runtime !is RuntimeState.Failed) setupOpen = true else controlsOpen = true
                    },
            )
            HorizontalDivider()
            ListItem(
                headlineContent = { Text(stringResource(R.string.projects_title), style = MaterialTheme.typography.bodyLarge, color = colors.onSurface) },
                supportingContent = {
                    Text(
                        stringResource(R.string.projects_manage),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                    )
                },
                leadingContent = { Icon(Icons.Outlined.FolderOpen, contentDescription = null, tint = colors.primary, modifier = Modifier.size(24.dp)) },
                trailingContent = {
                    Icon(
                        Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = colors.onSurfaceVariant,
                        modifier = Modifier.size(24.dp),
                    )
                },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                modifier = Modifier
                    .heightIn(min = 64.dp)
                    .clickable(role = Role.Button) {
                        haptics.tap()
                        projectsOpen = true
                    },
            )
            HorizontalDivider()
            ListItem(
                headlineContent = { Text(stringResource(R.string.desktop_title), style = MaterialTheme.typography.bodyLarge, color = colors.onSurface) },
                supportingContent = {
                    Text(
                        stringResource(if (desktopRunning) R.string.common_connected else R.string.desktop_stopped),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                    )
                },
                leadingContent = { Icon(FeatherIcons.Monitor, contentDescription = null, tint = colors.primary, modifier = Modifier.size(24.dp)) },
                trailingContent = {
                    Icon(
                        Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = colors.onSurfaceVariant,
                        modifier = Modifier.size(24.dp),
                    )
                },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                modifier = Modifier
                    .heightIn(min = 64.dp)
                    .clickable(role = Role.Button) {
                        haptics.tap()
                        DesktopOverlayState.requestOpen()
                    },
            )
        }
    }

    fun action(action: RuntimeAction) {
        when (action) {
            RuntimeAction.SetUp, RuntimeAction.ShowProgress -> setupOpen = true
            RuntimeAction.Start, RuntimeAction.RetryStart -> onStart()
            RuntimeAction.Stop -> onStop()
            RuntimeAction.Restart -> onRestart()
            RuntimeAction.RetryInstall -> {
                if (!isMetered()) onSetUp()
                setupOpen = true
            }
            RuntimeAction.FreeSpace -> RuntimeSystem.openStorageSettings(context)
            RuntimeAction.UpdateApp -> hostProvider().updateApp { RuntimeSystem.openAppUpdate(context) }
            RuntimeAction.OpenControls -> controlsOpen = true
            RuntimeAction.ShowLog -> {
                controlsAtLog = true
                controlsOpen = true
            }
            // Connecting and moving ports belong to the Connect screen, where the card offers them.
            RuntimeAction.Connect, RuntimeAction.UseOtherPort -> controlsOpen = true
        }
    }

    // Only opening a page needs the host (and its runtime/engine graph); the row itself is drawn
    // from the lightweight probe state above.
    val activeHost = if (setupOpen || controlsOpen) hostProvider() else null
    if (setupOpen && activeHost != null) {
        RuntimeSetupPage(
            host = activeHost,
            state = state,
            connectStage = ConnectStage.Idle,
            onSetUp = onSetUp,
            onConnect = { setupOpen = false },
            canConnect = false,
            onAction = ::action,
            onClose = { setupOpen = false },
        )
    }
    if (controlsOpen && activeHost != null) {
        RuntimeControlPage(
            host = activeHost,
            port = port,
            autoStart = autoStart,
            onAutoStartChange = onAutoStartChange,
            onStart = onStart,
            onStop = onStop,
            onRestart = onRestart,
            onSetUp = {
                controlsOpen = false
                setupOpen = true
            },
            onAction = ::action,
            onClose = {
                controlsOpen = false
                controlsAtLog = false
            },
            onUninstall = onUninstall,
            scrollToLog = controlsAtLog,
        )
    }
    if (projectsOpen) {
        val projectsVm: ProjectsViewModel = androidx.hilt.navigation.compose.hiltViewModel()
        ProjectsPage(projectsVm.operations, onClose = { projectsOpen = false })
    }
}
