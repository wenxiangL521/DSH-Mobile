package com.labteto.dshmobile.ui.screens.runtime

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.labteto.dshmobile.R
import com.labteto.dshmobile.runtime.BuiltInCard
import com.labteto.dshmobile.runtime.BuiltInCardPhase
import com.labteto.dshmobile.runtime.BuiltInHarnessState
import com.labteto.dshmobile.runtime.RuntimeAction
import com.labteto.dshmobile.runtime.formatBytes
import com.labteto.dshmobile.runtime.setupProgressDetail
import com.labteto.dshmobile.runtime.setupStepLabel
import com.labteto.dshmobile.ui.components.rememberDsHaptics
import com.labteto.dshmobile.ui.screens.main.technicalDisplay

/**
 * The built-in harness on the Connect screen's "This phone" mode: one state, one obvious action.
 *
 * A standard Material 3 Card whose body cross-fades from one state to the next with the screen's
 * own transitions, so a start reads as the same card changing rather than a new one replacing it.
 * A set-up in progress is a compact step and progress bar; tapping it opens the set-up page on that
 * step.
 */
@Composable
internal fun BuiltInHarnessCard(
    card: BuiltInCard,
    builtIn: BuiltInHarnessState,
    port: Int,
    onAction: (RuntimeAction) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val haptics = rememberDsHaptics()
    val busy = card.phase == BuiltInCardPhase.SettingUp || card.phase == BuiltInCardPhase.Starting ||
        card.phase == BuiltInCardPhase.Stopping || card.phase == BuiltInCardPhase.Updating
    val statusColor = when (card.phase) {
        BuiltInCardPhase.NotSetUp, BuiltInCardPhase.Stopped -> colors.outline
        BuiltInCardPhase.SettingUp, BuiltInCardPhase.Starting, BuiltInCardPhase.Stopping, BuiltInCardPhase.Updating -> colors.primary
        BuiltInCardPhase.Running -> if (card.signedOut) colors.tertiary else colors.primary
        BuiltInCardPhase.Failed -> colors.error
    }
    val installed = builtIn.installed
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = colors.surfaceBright),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (busy) {
                    CircularProgressIndicator(Modifier.size(16.dp), color = statusColor, strokeWidth = 2.dp)
                } else {
                    Surface(Modifier.size(10.dp), shape = CircleShape, color = statusColor) {}
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            stringResource(R.string.runtime_card_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.onSurface,
                            modifier = Modifier.weight(1f, fill = false).semantics { heading() },
                        )
                        Spacer(Modifier.width(8.dp))
                        BetaBadge()
                    }
                    Text(
                        if (installed != null) {
                            stringResource(
                                R.string.runtime_card_address,
                                port.toString(),
                                technicalDisplay(installed.harnessVersion),
                            )
                        } else {
                            technicalDisplay("127.0.0.1:" + port)
                        },
                        style = runtimeMonospace(),
                        color = colors.onSurfaceVariant,
                    )
                }
                AnimatedVisibility(card.updateAvailable, enter = fadeIn(), exit = fadeOut()) {
                    UpdateBadge(onClick = {
                        haptics.tap()
                        onAction(RuntimeAction.OpenControls)
                    })
                }
            }

            AnimatedContent(
                targetState = card.bodyKey(),
                transitionSpec = {
                    fadeIn() togetherWith fadeOut() using SizeTransform(clip = false)
                },
                contentAlignment = Alignment.TopStart,
                label = "builtInBody",
            ) { key ->
                // The key only decides when to cross-fade; the content reads the live card, so progress
                // inside one state never restarts the fade.
                // The buttons belong to the state they act on, so they cross-fade with its words: a
                // Start must not appear while "Stopping the harness" is still fading out.
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    CardBody(phase = key.phase, card = card, builtIn = builtIn, port = port, onAction = onAction)
                    if (key.phase == card.phase && card.phase != BuiltInCardPhase.SettingUp && (card.primary != null || card.secondary != null)) {
                        RuntimeActionRow(primary = card.primary, secondary = card.secondary, issue = card.issue, onAction = { action ->
                            haptics.tap()
                            onAction(action)
                        })
                    }
                }
            }
        }
    }
}

/** What decides a cross-fade of the card's body: the phase and the sentence it shows. */
private data class BodyKey(val phase: BuiltInCardPhase, val detail: Any?)

private fun BuiltInCard.bodyKey() = BodyKey(
    phase,
    when (phase) {
        BuiltInCardPhase.Failed -> issue?.kind
        BuiltInCardPhase.Running -> connected to signedOut
        else -> null
    },
)

@Composable
private fun CardBody(
    phase: BuiltInCardPhase,
    card: BuiltInCard,
    builtIn: BuiltInHarnessState,
    port: Int,
    onAction: (RuntimeAction) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        when (phase) {
            BuiltInCardPhase.NotSetUp -> {
                Text(
                    stringResource(R.string.runtime_card_intro),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                )
                builtIn.release?.let { release ->
                    Text(
                        stringResource(R.string.runtime_card_sizes, formatBytes(release.downloadBytes), formatBytes(release.unpackedBytes)),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                }
            }
            BuiltInCardPhase.SettingUp -> SettingUpBody(card, onOpen = { onAction(RuntimeAction.ShowProgress) })
            BuiltInCardPhase.Stopped -> Text(
                stringResource(R.string.runtime_card_stopped),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
            )
            BuiltInCardPhase.Starting -> Text(
                stringResource(R.string.runtime_card_starting),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
            )
            BuiltInCardPhase.Stopping -> Text(
                stringResource(R.string.runtime_card_stopping),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
            )
            BuiltInCardPhase.Running -> {
                when {
                    card.connected -> Text(
                        stringResource(R.string.common_connected),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.primary,
                    )
                    card.signedOut -> Text(
                        stringResource(R.string.runtime_card_signed_out),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.tertiary,
                    )
                    else -> Text(
                        stringResource(R.string.runtime_card_running, port.toString()),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.primary,
                    )
                }
                if (card.rolledBack) {
                    Text(
                        stringResource(R.string.runtime_card_rolled_back),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                }
                // Whether it can answer yet: asked of the harness itself once the app is signed in.
                com.labteto.dshmobile.ui.screens.models.BuiltInModelsHint(
                    port = port,
                    signedIn = !card.signedOut,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            BuiltInCardPhase.Updating -> {
                val progress = card.progress
                Text(
                    stringResource(R.string.runtime_card_updating),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                )
                RuntimeProgressBar(progress?.fraction)
            }
            BuiltInCardPhase.Failed -> card.issue?.let { issue ->
                RuntimeIssueBlock(issue = issue, onAction = onAction, showActions = false)
            }
        }
    }
}

/** The compact form of the set-up: the step, a bar and the numbers; the whole block opens the page. */
@Composable
private fun SettingUpBody(card: BuiltInCard, onOpen: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val progress = card.progress
    val label = stringResource(R.string.runtime_action_show_progress_label)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .clickable(role = Role.Button, onClickLabel = label, onClick = onOpen)
            .padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                progress?.let { setupStepLabel(it.step) } ?: stringResource(R.string.runtime_card_setting_up),
                style = MaterialTheme.typography.bodyLarge,
                color = colors.onSurface,
                modifier = Modifier.weight(1f),
            )
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = colors.onSurfaceVariant,
                modifier = Modifier.size(24.dp),
            )
        }
        // Waiting for the network holds the bar where the download stopped.
        RuntimeProgressBar(progress?.fraction)
        if (progress != null) {
            Text(
                setupProgressDetail(progress),
                style = MaterialTheme.typography.bodySmall,
                color = if (progress.waitingForNetwork) colors.tertiary else colors.onSurfaceVariant,
            )
        }
    }
}

/**
 * "Use Termux instead": the Termux card, behind one disclosure row. Open from the start for anyone
 * who already uses Termux from this app (see `termuxSectionStartsOpen`).
 */
@Composable
internal fun TermuxDisclosure(open: Boolean, onToggle: () -> Unit, content: @Composable () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val haptics = rememberDsHaptics()
    val rotation by animateFloatAsState(if (open) 180f else 0f, tween(200), label = "termuxChevron")
    val expanded = stringResource(R.string.runtime_state_expanded)
    val collapsed = stringResource(R.string.runtime_state_collapsed)
    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.small)
                .clickable(role = Role.Button) {
                    haptics.tap()
                    onToggle()
                }
                .heightIn(min = 48.dp)
                .padding(horizontal = 8.dp)
                .semantics { stateDescription = if (open) expanded else collapsed },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(R.string.runtime_use_termux),
                style = MaterialTheme.typography.bodyLarge,
                color = colors.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            Icon(
                Icons.Filled.ExpandMore,
                contentDescription = null,
                tint = colors.onSurfaceVariant,
                modifier = Modifier.size(24.dp).rotate(rotation),
            )
        }
        AnimatedVisibility(
            visible = open,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically(),
        ) {
            Column(Modifier.padding(top = 8.dp)) { content() }
        }
    }
}
