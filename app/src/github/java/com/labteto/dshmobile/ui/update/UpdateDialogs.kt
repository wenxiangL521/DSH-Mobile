package com.labteto.dshmobile.ui.update

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.labteto.dshmobile.BuildConfig
import com.labteto.dshmobile.R
import com.labteto.dshmobile.termux.TermuxPaths
import com.labteto.dshmobile.update.AvailableUpdate
import com.labteto.dshmobile.update.JustUpdated
import com.labteto.dshmobile.update.UpdaterState

/**
 * "There is a newer release."
 *
 * A standard Material 3 AlertDialog. The one primary action downloads the APK inside the app,
 * checks it and installs it through Android's package installer ([UpdatePanel]). The older routes
 * stay as secondary options: Termux downloading and opening the installer, the same command for
 * the clipboard, and the release page. While something is under way the dialog shows only the
 * panel, and closing it ([onHide]) leaves the work running; Settings shows the same progress.
 */
@Composable
fun UpdateDialog(
    update: AvailableUpdate,
    state: UpdaterState,
    ui: UpdateUiController,
    installCommand: String?,
    onInstallViaTermux: (() -> Unit)?,
    hasTermuxPermission: () -> Boolean,
    onCopied: () -> Unit,
    onLater: () -> Unit,
    onHide: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val clipboard = LocalClipboardManager.current
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted -> if (granted) onInstallViaTermux?.invoke() }
    val ownState = state.takeIf { it.update?.version == update.version } ?: UpdaterState.Idle
    val idle = ownState == UpdaterState.Idle
    // Closing an idle dialog declines the release, as it always has; closing one with a download
    // or an outcome on screen only hides it, so the download goes on and the release is still offered.
    val dismiss = if (idle) onLater else onHide
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(stringResource(R.string.update_available_title), style = MaterialTheme.typography.headlineSmall) },
        text = {
            Column(
                modifier = Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    stringResource(R.string.update_available_body, update.version, BuildConfig.VERSION_NAME),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                )
                // The panel (with the one primary action) comes before the notes: opening a long "What's
                // new" then grows below the action instead of pushing it out of sight.
                UpdatePanel(update, ownState, ui, onHide = onHide, feedback = true)
                update.notes?.let { ReleaseNotes(it) }
                if (idle) {
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (onInstallViaTermux != null) {
                            OutlinedButton(
                                onClick = {
                                    if (hasTermuxPermission()) onInstallViaTermux() else permissionLauncher.launch(TermuxPaths.PERMISSION)
                                },
                                modifier = Modifier.fillMaxWidth(),
                            ) { Text(stringResource(R.string.update_install_termux)) }
                        }
                        OutlinedButton(
                            onClick = {
                                ui.openUrl(update.url)
                                onLater()
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text(stringResource(R.string.update_open)) }
                        if (installCommand != null) {
                            TextButton(
                                onClick = {
                                    clipboard.setText(AnnotatedString(installCommand))
                                    onCopied()
                                },
                                modifier = Modifier.fillMaxWidth(),
                            ) { Text(stringResource(R.string.update_copy_command)) }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (idle) {
                TextButton(onClick = onLater) { Text(stringResource(R.string.update_later)) }
            }
        },
    )
}

/**
 * The first launch after an in-app update: which version this is now, and what changed. Shown
 * once (see `JustUpdatedTracker`).
 */
@Composable
fun UpdatedDialog(updated: JustUpdated, onOpenUrl: (String) -> Unit, onDismiss: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(R.string.update_updated_title, updated.version),
                style = MaterialTheme.typography.headlineSmall,
            )
        },
        text = {
            Column(
                modifier = Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    stringResource(R.string.update_updated_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                )
                updated.notes?.let { ReleaseNotes(it, title = stringResource(R.string.update_view_changes)) }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) { Text(stringResource(R.string.update_done)) }
        },
        dismissButton = {
            TextButton(onClick = { onOpenUrl(updated.releaseUrl) }) { Text(stringResource(R.string.update_open)) }
        },
    )
}
