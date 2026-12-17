@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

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
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.labteto.dshmobile.R
import com.labteto.dshmobile.runtime.BuiltInHarnessHost
import com.labteto.dshmobile.runtime.BuiltInHarnessState
import com.labteto.dshmobile.runtime.CommandPermission
import com.labteto.dshmobile.runtime.offersCommandPermissionRestart
import com.labteto.dshmobile.ui.components.FeatherIcons
import com.labteto.dshmobile.ui.components.rememberDsHaptics

/** Where the choice is shown: the two pages word the same block a little differently. */
internal enum class CommandChoicePlace { SetUp, Control }

/**
 * "When the agent wants to run a command": Run it or Ask me first, for the built-in harness.
 *
 * Shown with its one-time explanation the first time: on the set-up page while the download runs,
 * or on the control page for someone who set up before the choice existed. It counts as seen once
 * it is on screen, and stays open for that visit until "Got it" (or the page closes), so it does
 * not jump away under the finger that picked an option.
 *
 * A change while the harness runs offers a restart: the choice is the preset new sessions start on,
 * read when the harness starts. Sessions that exist keep theirs.
 *
 * Hidden by the caller when the installed (or, during set-up, the downloading) release has no
 * `runtime.permissions`; [CommandChoiceUnsupported] stands in for it there.
 */
@Composable
internal fun CommandChoiceBlock(
    host: BuiltInHarnessHost,
    state: BuiltInHarnessState,
    place: CommandChoicePlace,
    onRestart: () -> Unit,
    modifier: Modifier = Modifier,
    /** "Got it" was tapped; the set-up page folds the whole block away then. */
    onDone: () -> Unit = {},
    /** Install the update a check found (control page only). */
    onUpdate: (() -> Unit)? = null,
    /** Look for an update (control page only). */
    onCheck: (() -> Unit)? = null,
    checking: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    val haptics = rememberDsHaptics()
    val choice by host.commandPermission.collectAsStateWithLifecycle()
    val explained by host.commandPermissionExplained.collectAsStateWithLifecycle()
    val startedWith by host.startedWithCommandPermission.collectAsStateWithLifecycle()
    // Open for this visit of the page once it has been shown, until "Got it".
    var keepOpen by rememberSaveable { mutableStateOf(false) }
    var askRestart by rememberSaveable { mutableStateOf(false) }
    val explaining = !explained || keepOpen
    // Shown once: it counts as seen the moment it is on screen, and stays for this visit.
    LaunchedEffect(explained) {
        if (!explained) {
            keepOpen = true
            host.markCommandPermissionExplained()
        }
    }

    fun pick(next: CommandPermission) {
        haptics.selection()
        if (next == choice) return
        host.setCommandPermission(next)
        if (offersCommandPermissionRestart(state.runtime, startedWith, next)) askRestart = true
    }

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        AnimatedVisibility(
            visible = explaining,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically(),
        ) {
            CommandExplanation()
        }
        Text(
            stringResource(R.string.cmdperm_title),
            style = MaterialTheme.typography.titleSmall,
            color = colors.onSurface,
            modifier = Modifier.semantics { heading() },
        )
        CommandChoiceCards(choice = choice, onPick = ::pick)
        // A runtime with permissions version 1 cut an approval's text at 2,000 characters: "Ask me
        // first" could then ask about a command whose end the person never sees. Say so, and offer
        // the update (version 2 sends the whole text, release 2026.11.15-2).
        val installed = state.installed
        if (installed != null && installed.commandPermissions && !installed.askFirstTrusted) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.cmdperm_v1_update), style = MaterialTheme.typography.bodySmall, color = colors.tertiary)
                val canUpdate = state.update != null && state.updateNeedsApp == null && !state.runtime.busy
                when {
                    canUpdate && onUpdate != null -> Button(onClick = onUpdate) {
                        Text(stringResource(R.string.runtime_update_button))
                    }
                    state.update == null && onCheck != null -> OutlinedButton(
                        onClick = onCheck,
                        enabled = !checking && !state.runtime.busy,
                    ) {
                        Text(stringResource(if (checking) R.string.runtime_update_checking else R.string.runtime_update_check))
                    }
                }
            }
        }
        // Changed while the harness runs, and the restart was put off: say what is still in force.
        val pending = offersCommandPermissionRestart(state.runtime, startedWith, choice)
        AnimatedVisibility(
            visible = pending && !askRestart,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically(),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    stringResource(R.string.cmdperm_pending, commandChoiceLabel(startedWith ?: choice)),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.tertiary,
                )
                OutlinedButton(onClick = {
                    haptics.confirm()
                    onRestart()
                }) { Text(stringResource(R.string.cmdperm_restart_now)) }
            }
        }
        AnimatedVisibility(
            visible = explaining,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically(),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.cmdperm_explain_later), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                val onGotIt = {
                        haptics.confirm()
                        keepOpen = false
                        onDone()
                    }
                if (place == CommandChoicePlace.SetUp) {
                    OutlinedButton(onClick = onGotIt) { Text(stringResource(R.string.cmdperm_got_it)) }
                } else {
                    Button(onClick = onGotIt) { Text(stringResource(R.string.cmdperm_got_it)) }
                }
            }
        }
    }

    if (askRestart) {
        RuntimeAlertDialog(
            title = stringResource(R.string.cmdperm_restart_title),
            onDismissRequest = { askRestart = false },
            confirmText = stringResource(R.string.cmdperm_restart_now),
            onConfirm = {
                askRestart = false
                haptics.confirm()
                onRestart()
            },
            dismissText = stringResource(R.string.cmdperm_later),
        ) {
            Text(
                stringResource(R.string.cmdperm_restart_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** The two options as selectable Material 3 cards, with the chosen one marked by a RadioButton. */
@Composable
internal fun CommandChoiceCards(choice: CommandPermission, onPick: (CommandPermission) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        CommandPermission.entries.forEach { option ->
            val selected = option == choice
            val warn = option == CommandPermission.RunIt
            val container = when {
                selected && warn -> colors.tertiaryContainer
                selected -> colors.secondaryContainer
                else -> colors.surface
            }
            val content = if (selected && warn) colors.onTertiaryContainer else colors.onSurface
            OutlinedCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .selectable(selected = selected, role = Role.RadioButton, onClick = { onPick(option) }),
                colors = CardDefaults.outlinedCardColors(containerColor = container, contentColor = content),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        commandChoiceIcon(option),
                        contentDescription = null,
                        tint = if (selected && warn) colors.onTertiaryContainer else colors.primary,
                        modifier = Modifier.size(24.dp),
                    )
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            commandChoiceLabel(option),
                            style = MaterialTheme.typography.titleMedium,
                            color = content,
                        )
                        Text(
                            stringResource(
                                when (option) {
                                    CommandPermission.RunIt -> R.string.cmdperm_run_desc
                                    CommandPermission.AskFirst -> R.string.cmdperm_ask_desc
                                },
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (selected && warn) colors.onTertiaryContainer else colors.onSurfaceVariant,
                        )
                    }
                    RadioButton(selected = selected, onClick = null)
                }
            }
        }
    }
}

@Composable
internal fun commandChoiceLabel(choice: CommandPermission): String = stringResource(
    when (choice) {
        CommandPermission.RunIt -> R.string.cmdperm_run
        CommandPermission.AskFirst -> R.string.cmdperm_ask
    },
)

private fun commandChoiceIcon(choice: CommandPermission): ImageVector = when (choice) {
    CommandPermission.RunIt -> FeatherIcons.Terminal
    CommandPermission.AskFirst -> FeatherIcons.CheckSquare
}

/**
 * What the choice means on a phone, in four short pieces: why it exists, what Android still keeps
 * apart, what it does not, and (under the cards) where to change it later.
 */
@Composable
private fun CommandExplanation() {
    val colors = MaterialTheme.colorScheme
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = colors.surfaceContainerHigh),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                stringResource(R.string.cmdperm_explain_title),
                style = MaterialTheme.typography.titleMedium,
                color = colors.onSurface,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                stringResource(R.string.cmdperm_explain_body),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
            )
            ExplainRow(
                icon = Icons.Outlined.Shield,
                tint = colors.primary,
                label = stringResource(R.string.cmdperm_explain_safe_label),
                text = stringResource(R.string.cmdperm_explain_safe),
            )
            ExplainRow(
                icon = Icons.Filled.Warning,
                tint = colors.tertiary,
                label = stringResource(R.string.cmdperm_explain_risk_label),
                text = stringResource(R.string.cmdperm_explain_risk),
            )
        }
    }
}

@Composable
private fun ExplainRow(icon: ImageVector, tint: Color, label: String, text: String) {
    val colors = MaterialTheme.colorScheme
    Row(
        verticalAlignment = Alignment.Top,
        modifier = Modifier.semantics(mergeDescendants = true) {},
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.padding(top = 2.dp).size(20.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, style = MaterialTheme.typography.titleSmall, color = tint)
            Text(text, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
        }
    }
}

/**
 * The installed release has no presets (it predates `runtime.permissions`): there is no choice to
 * make yet, only the update that brings it.
 */
@Composable
internal fun CommandChoiceUnsupported(state: BuiltInHarnessState, onUpdate: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.cmdperm_unsupported), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
        // The update itself, once a check has found one. Until then the check is the Update
        // section's, right under this one; a second "Check for updates" here would only repeat it.
        val canUpdate = state.update != null && state.updateNeedsApp == null && !state.runtime.busy
        if (canUpdate) {
            Button(onClick = onUpdate) { Text(stringResource(R.string.runtime_update_button)) }
        }
    }
}

/**
 * Whether the release in question has the presets: the installed one, or during a first set-up the
 * one being downloaded.
 */
internal fun commandChoiceSupported(state: BuiltInHarnessState): Boolean =
    state.installed?.commandPermissions ?: state.release?.commandPermissions ?: false
