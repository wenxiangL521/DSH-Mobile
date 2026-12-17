package com.labteto.dshmobile.ui.screens.settings

import android.Manifest
import android.app.NotificationManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.labteto.dshmobile.BuildConfig
import com.labteto.dshmobile.R
import com.labteto.dshmobile.core.DshCore
import com.labteto.dshmobile.distribution.rememberBuiltInHarnessVersion
import com.labteto.dshmobile.ui.screens.connect.loopbackStatusText

internal data class PermissionSnapshot(
    val notifications: Boolean,
    val microphone: Boolean,
    val batteryUnrestricted: Boolean,
)

private fun readPermissionSnapshot(context: Context): PermissionSnapshot = PermissionSnapshot(
    notifications = context.getSystemService(NotificationManager::class.java)?.areNotificationsEnabled() == true,
    microphone = context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED,
    batteryUnrestricted = context.getSystemService(PowerManager::class.java)?.isIgnoringBatteryOptimizations(context.packageName) == true,
)

@Composable
internal fun rememberPermissionSnapshot(): PermissionSnapshot {
    val context = LocalContext.current
    var snapshot by remember(context) { mutableStateOf(readPermissionSnapshot(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        snapshot = readPermissionSnapshot(context)
    }
    return snapshot
}

internal fun openNotificationSettings(context: Context) {
    runCatching {
        context.startActivity(
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}

private fun openAppDetails(context: Context) {
    runCatching {
        context.startActivity(
            Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", context.packageName, null),
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}

private fun openBatterySettings(context: Context) {
    runCatching {
        context.startActivity(
            Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }.onFailure { openAppDetails(context) }
}

private fun openTermux(context: Context, intent: Intent?) {
    intent ?: return
    runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

/** Permissions and background running, with live status and Android settings shortcuts. */
@Composable
internal fun PermissionsSection(viewModel: SettingsViewModel) {
    val context = LocalContext.current
    val snapshot = rememberPermissionSnapshot()
    val termuxInstalled = viewModel.termuxInstalled
    val allowed = stringResource(R.string.settings_permission_allowed)
    val denied = stringResource(R.string.settings_permission_denied)
    SettingsSectionCard(SettingsSection.Permissions.titleRes) {
        SettingsActionRow(
            title = stringResource(R.string.settings_permission_notifications),
            supporting = if (snapshot.notifications) allowed else denied,
            onClick = { openNotificationSettings(context) },
            testTag = "settings-permission-notifications",
            position = settingsCardPosition(0, 4),
        )
        SettingsActionRow(
            title = stringResource(R.string.settings_permission_microphone),
            supporting = if (snapshot.microphone) allowed else denied,
            onClick = { openAppDetails(context) },
            testTag = "settings-permission-microphone",
            position = settingsCardPosition(1, 4),
        )
        SettingsActionRow(
            title = stringResource(R.string.settings_permission_background),
            supporting = stringResource(
                if (snapshot.batteryUnrestricted) R.string.settings_permission_unrestricted
                else R.string.settings_permission_optimized,
            ),
            onClick = { openBatterySettings(context) },
            testTag = "settings-permission-background",
            position = settingsCardPosition(2, 4),
        )
        SettingsActionRow(
            title = stringResource(R.string.settings_permission_termux),
            supporting = stringResource(
                if (termuxInstalled) R.string.settings_permission_installed
                else R.string.settings_permission_not_installed,
            ),
            onClick = { openTermux(context, viewModel.openTermuxIntent()) },
            enabled = termuxInstalled,
            testTag = "settings-permission-termux",
            position = settingsCardPosition(3, 4),
        )
        SettingsNoteRow(stringResource(R.string.settings_help_permissions_desc))
    }
}

/** App, connection, runtime and permission snapshot with a copyable report. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
internal fun DiagnosticsSection(viewModel: SettingsViewModel) {
    val context = LocalContext.current
    val connectionState by viewModel.connectionState.collectAsStateWithLifecycle()
    val harnessControl by viewModel.harnessControl.collectAsStateWithLifecycle()
    val loopback by viewModel.loopback.collectAsStateWithLifecycle()
    val loopbackPort by viewModel.loopbackPort.collectAsStateWithLifecycle()
    val snapshot = rememberPermissionSnapshot()
    val allowed = stringResource(R.string.settings_permission_allowed)
    val denied = stringResource(R.string.settings_permission_denied)
    val builtInVersion = rememberBuiltInHarnessVersion()
    val protocolVersion = connectionState.hostVersion ?: if (connectionState.host?.isLoopback == true) builtInVersion else null
    val protocolText = protocolVersion ?: "—"
    val versionLine = stringResource(R.string.settings_about_version, BuildConfig.VERSION_NAME, protocolText)
    val androidLine = "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"
    val connectionLine = stringResource(connectionPhaseLabel(connectionState.phase))
    val hostLine = connectionState.host?.authority ?: "-"
    val runtimeLine = loopbackStatusText(loopback, harnessControl, loopbackPort)
    val notificationsLine = if (snapshot.notifications) allowed else denied
    val microphoneLine = if (snapshot.microphone) allowed else denied
    val backgroundLine = stringResource(
        if (snapshot.batteryUnrestricted) R.string.settings_permission_unrestricted
        else R.string.settings_permission_optimized,
    )
    val report = listOf(
        stringResource(R.string.settings_about_version, BuildConfig.VERSION_NAME, protocolText),
        "${stringResource(R.string.settings_diagnostics_android)}: $androidLine",
        "${stringResource(R.string.settings_connection_status)}: $connectionLine",
        "${stringResource(R.string.settings_connection_host)}: $hostLine",
        "${stringResource(R.string.settings_category_runtime)}: $runtimeLine",
        "${stringResource(R.string.settings_permission_notifications)}: $notificationsLine",
        "${stringResource(R.string.settings_permission_microphone)}: $microphoneLine",
        "${stringResource(R.string.settings_permission_background)}: $backgroundLine",
    ).joinToString("\n")
    var copied by remember { mutableStateOf(false) }
    LaunchedEffect(copied) {
        if (copied) {
            kotlinx.coroutines.delay(2000)
            copied = false
        }
    }
    SettingsSectionCard(SettingsSection.Diagnostics.titleRes) {
        SettingsInfoRow(
            label = stringResource(R.string.settings_section_about_version),
            value = versionLine,
            position = settingsCardPosition(0, 6),
        )
        SettingsInfoRow(
            label = stringResource(R.string.settings_diagnostics_android),
            value = androidLine,
            position = settingsCardPosition(1, 6),
        )
        SettingsInfoRow(
            label = stringResource(R.string.settings_connection_status),
            value = connectionLine,
            position = settingsCardPosition(2, 6),
        )
        SettingsInfoRow(
            label = stringResource(R.string.settings_connection_host),
            value = hostLine,
            position = settingsCardPosition(3, 6),
        )
        SettingsInfoRow(
            label = stringResource(R.string.settings_category_runtime),
            value = runtimeLine,
            position = settingsCardPosition(4, 6),
        )
        SettingsActionRow(
            title = stringResource(R.string.settings_diagnostics_copy),
            supporting = if (copied) stringResource(R.string.settings_diagnostics_copied) else null,
            onClick = {
                val clipboard = context.getSystemService(ClipboardManager::class.java)
                runCatching { clipboard?.setPrimaryClip(ClipData.newPlainText("DSH diagnostics", report)) }
                copied = true
            },
            testTag = "settings-diagnostics-copy",
            position = settingsCardPosition(5, 6),
        )
    }
}

@Composable
private fun HelpCard(title: String, body: String) {
    SettingsCard {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Static help cards and the project link. */
@Composable
internal fun HelpSection() {
    val uriHandler = LocalUriHandler.current
    SettingsSectionCard(SettingsSection.Help.titleRes) {
        SettingsNoteRow(stringResource(R.string.settings_help_intro))
        HelpCard(
            title = stringResource(R.string.settings_category_connection),
            body = stringResource(R.string.settings_help_connect_desc),
        )
        HelpCard(
            title = stringResource(R.string.settings_category_models_account),
            body = stringResource(R.string.settings_help_models_desc),
        )
        HelpCard(
            title = stringResource(R.string.settings_category_runtime),
            body = stringResource(R.string.runtime_setup_intro),
        )
        HelpCard(
            title = stringResource(R.string.settings_section_termux),
            body = stringResource(R.string.settings_termux_hint),
        )
        SettingsNoteRow(stringResource(R.string.settings_help_permissions_desc))
        SettingsActionRow(
            title = "GitHub",
            supporting = "wenxiangL521/DSH-Mobile",
            onClick = { runCatching { uriHandler.openUri("https://github.com/wenxiangL521/DSH-Mobile") } },
            testTag = "settings-help-github",
        )
    }
}
