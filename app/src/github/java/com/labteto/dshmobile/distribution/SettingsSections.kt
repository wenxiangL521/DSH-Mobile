package com.labteto.dshmobile.distribution

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.labteto.dshmobile.BuildConfig
import com.labteto.dshmobile.R
import com.labteto.dshmobile.connection.AppSettings
import com.labteto.dshmobile.runtime.rememberBuiltInRuntimeEntryPoint
import com.labteto.dshmobile.ui.screens.runtime.BuiltInSettingsEntry
import com.labteto.dshmobile.ui.screens.settings.SettingsViewModel
import com.labteto.dshmobile.ui.update.LocalUpdateUi
import com.labteto.dshmobile.ui.update.UpdatePanel
import com.labteto.dshmobile.update.UpdateChecker
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Settings, the built-in harness: where it is started, stopped and set up. Returns whether
 * this phone can run the built-in harness at all, which the Termux card beside it needs to name itself.
 */
@Composable
fun BuiltInSettingsSection(viewModel: SettingsViewModel, settings: AppSettings): Boolean {
    // Light gate: reading the facade's state does not build the host (or its runtime/engine graph).
    // The host is created only when a page or action actually needs it.
    val harness = rememberBuiltInRuntimeEntryPoint().lazyBuiltInHarness()
    val builtInState by harness.state.collectAsStateWithLifecycle()
    val builtInPort by viewModel.loopbackPort.collectAsStateWithLifecycle()
    BuiltInSettingsEntry(
        state = builtInState,
        port = builtInPort,
        autoStart = settings.autoStartBuiltInHarness,
        hostProvider = { harness.host() },
        isMetered = { harness.isMetered() },
        onAutoStartChange = { on -> viewModel.set { it.copy(autoStartBuiltInHarness = on) } },
        onStart = { harness.host().start(builtInPort) },
        onStop = {
            viewModel.leaveLoopback()
            harness.host().stop()
        },
        onRestart = { harness.host().restart() },
        onSetUp = { harness.host().setUp(builtInPort) },
        onUninstall = { keepUserData ->
            viewModel.leaveLoopback()
            harness.host().uninstall(keepUserData)
        },
    )
    return builtInState.supported
}

@HiltViewModel
class UpdateSettingsViewModel @Inject constructor(
    private val updateChecker: UpdateChecker,
) : ViewModel() {
    /** The manual update check; see [UpdateChecker.checkNow]. */
    suspend fun checkForUpdateNow(currentVersion: String): UpdateChecker.CheckOutcome =
        updateChecker.checkNow(currentVersion)
}

/**
 * Settings, Data and updates: the update-check switches, the check on demand and the in-app
 * update, beside the version they would replace. Not in the Google Play distribution.
 */
@Composable
fun UpdateSettingsRows(settings: AppSettings, onSet: ((AppSettings) -> AppSettings) -> Unit) {
    val viewModel: UpdateSettingsViewModel = hiltViewModel()
    val colors = MaterialTheme.colorScheme
    // Beside the version, because that is what it is about, and off-switchable,
    // since it is the one request this app makes to anything but the harness.
    UpdateSwitchRow(
        title = stringResource(R.string.settings_update_check),
        supporting = stringResource(R.string.settings_update_check_hint),
        checked = settings.updateCheckEnabled,
    ) { onSet { it.copy(updateCheckEnabled = !it.updateCheckEnabled) } }
    // Off unless asked for: it makes the check run in the background, once a day.
    UpdateSwitchRow(
        title = stringResource(R.string.settings_update_notify),
        supporting = stringResource(R.string.settings_update_notify_hint),
        checked = settings.updateCheckEnabled && settings.updateNotifyEnabled,
        enabled = settings.updateCheckEnabled,
    ) { onSet { it.copy(updateNotifyEnabled = !it.updateNotifyEnabled) } }
    // The same check, on demand. Every outcome is reported: a button that says
    // nothing when there is nothing to offer looks broken.
    var checking by remember { mutableStateOf(false) }
    var checkResult by remember { mutableStateOf<UpdateChecker.CheckOutcome?>(null) }
    val scope = rememberCoroutineScope()
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        OutlinedButton(
            onClick = {
                checking = true
                scope.launch {
                    try { checkResult = viewModel.checkForUpdateNow(BuildConfig.VERSION_NAME) } finally { checking = false }
                }
            },
            enabled = !checking,
        ) {
            Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(if (checking) R.string.common_loading else R.string.settings_update_check_now))
        }
        // A newer version is offered by the app's own update dialog, which the
        // checker raises; only the two outcomes that dialog cannot show are said here.
        when (val outcome = checkResult) {
            is UpdateChecker.CheckOutcome.UpToDate -> Text(
                stringResource(R.string.settings_update_up_to_date),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            UpdateChecker.CheckOutcome.Unreachable -> Text(
                stringResource(R.string.settings_update_unreachable),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.tertiary,
                modifier = Modifier.weight(1f),
            )
            is UpdateChecker.CheckOutcome.Available, is UpdateChecker.CheckOutcome.Dismissed, null -> Unit
        }
    }
    // The in-app update, beside the version it would replace. It stays here after
    // "Later" in the dialog, and shows the same progress the dialog does.
    LocalUpdateUi.current?.let { updateUi ->
        val latest by updateUi.latest.collectAsStateWithLifecycle()
        val updaterState by updateUi.state.collectAsStateWithLifecycle()
        (updaterState.update ?: latest)?.let { shown ->
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    stringResource(R.string.update_settings_available, shown.version),
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.onSurface,
                )
                UpdatePanel(shown, updaterState, updateUi)
            }
        }
    }
}

@Composable
private fun UpdateSwitchRow(
    title: String,
    supporting: String,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    ListItem(
        headlineContent = {
            Text(
                title,
                style = MaterialTheme.typography.bodyLarge,
                color = if (enabled) colors.onSurface else colors.onSurface.copy(alpha = 0.38f),
            )
        },
        supportingContent = {
            Text(
                supporting,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
            )
        },
        trailingContent = {
            Switch(checked = checked, onCheckedChange = null, enabled = enabled)
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.toggleable(
            value = checked,
            enabled = enabled,
            role = Role.Switch,
        ) { onCheckedChange() },
    )
}
