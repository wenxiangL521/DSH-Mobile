package com.labteto.dshmobile.ui.screens.runtime

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.labteto.dshmobile.R
import com.labteto.dshmobile.runtime.RuntimeAction
import com.labteto.dshmobile.runtime.RuntimeIssue
import com.labteto.dshmobile.runtime.SetupProgress
import com.labteto.dshmobile.runtime.SetupStep
import com.labteto.dshmobile.runtime.StepStatus
import com.labteto.dshmobile.runtime.TransferRate
import com.labteto.dshmobile.runtime.formatBytes
import com.labteto.dshmobile.runtime.runtimeActionLabel
import com.labteto.dshmobile.runtime.runtimeIssueText
import com.labteto.dshmobile.runtime.setupProgressDetail
import com.labteto.dshmobile.runtime.setupStepLabel
import com.labteto.dshmobile.ui.components.localizedCount
import kotlinx.coroutines.delay

// The pieces the built-in harness's card, set-up page and control page share, drawn with standard
// Material 3 components and MaterialTheme tokens.

/** Standard type role for logs and technical values; the family is the only thing M3 leaves open. */
@Composable
internal fun runtimeMonospace() = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)

/**
 * A Material 3 progress bar. [fraction] null is "working, nothing to measure yet": the standard
 * indeterminate indicator, which runs only while that is true. A known fraction follows the
 * engine's readings through a short tween so it glides between them rather than jumping.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun RuntimeProgressBar(fraction: Float?, modifier: Modifier = Modifier, height: Dp = 4.dp) {
    val colors = MaterialTheme.colorScheme
    val shown by androidx.compose.animation.core.animateFloatAsState(
        fraction?.coerceIn(0f, 1f) ?: 0f,
        tween(300),
        label = "runtimeProgress",
    )
    if (fraction == null) {
        LinearWavyProgressIndicator(
            modifier = modifier.fillMaxWidth().height(height),
            color = colors.primary,
            trackColor = colors.surfaceContainerHighest,
        )
    } else {
        LinearWavyProgressIndicator(
            progress = { shown },
            modifier = modifier.fillMaxWidth().height(height),
            color = colors.primary,
            trackColor = colors.surfaceContainerHighest,
        )
    }
}

/**
 * Download speed and time left, sampled from [progress] while it is a download, refreshed once a
 * second so the numbers can be read rather than flicker.
 */
@Composable
internal fun rememberTransferLine(progress: SetupProgress?): String? {
    val rate = remember { TransferRate() }
    var line by remember { mutableStateOf<Pair<Long, Long?>?>(null) }
    val downloading = progress != null && progress.step == SetupStep.Download && progress.bytesTotal > 0 && !progress.waitingForNetwork
    LaunchedEffect(progress?.bytesDone, downloading) {
        if (downloading) rate.add(System.currentTimeMillis(), progress!!.bytesDone) else {
            rate.clear()
            line = null
        }
    }
    LaunchedEffect(downloading) {
        while (downloading) {
            val speed = rate.bytesPerSecond()
            line = speed?.let { it to rate.secondsLeft(progress!!.bytesTotal) }
            delay(1000)
        }
    }
    val (speed, left) = line ?: return null
    val speedText = stringResource(R.string.runtime_progress_speed, formatBytes(speed))
    return if (left != null && left > 0) speedText + "  ·  " + timeLeftText(left) else speedText
}

@Composable
private fun timeLeftText(seconds: Long): String = when {
    seconds >= 90 -> stringResource(R.string.runtime_progress_minutes_left, localizedCount(((seconds + 30) / 60).toInt()))
    else -> stringResource(R.string.runtime_progress_seconds_left, localizedCount(seconds.toInt().coerceAtLeast(1)))
}

/**
 * One row of the step tracker. The active row shows its detail and a bar; a finished row settles
 * with a check; a failed row is marked in the error container colours.
 */
@Composable
internal fun SetupStepRow(
    step: SetupStep,
    status: StepStatus,
    index: Int,
    progress: SetupProgress?,
    transferLine: String?,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val label = setupStepLabel(step)
    val active = status == StepStatus.Active
    val labelColor by animateColorAsState(
        when (status) {
            StepStatus.Pending -> colors.onSurfaceVariant
            StepStatus.Failed -> colors.error
            else -> colors.onSurface
        },
        tween(200),
        label = "stepLabel",
    )
    val detail = if (active && progress != null) setupProgressDetail(progress) else null
    val stateText = when (status) {
        StepStatus.Done -> stringResource(R.string.runtime_step_done)
        StepStatus.Active -> stringResource(R.string.runtime_step_active)
        StepStatus.Failed -> stringResource(R.string.runtime_step_failed)
        StepStatus.Pending -> stringResource(R.string.runtime_step_pending)
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {
                stateDescription = stateText
                if (active) liveRegion = LiveRegionMode.Polite
            },
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        StepMarker(status = status, number = index + 1, modifier = Modifier.padding(top = 1.dp))
        // Not spaced: a hidden detail must not leave a gap under the label.
        Column(Modifier.weight(1f).padding(top = 2.dp)) {
            Text(
                label,
                style = if (active) MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
                else MaterialTheme.typography.bodyMedium,
                color = labelColor,
            )
            AnimatedVisibility(
                visible = active,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically(),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                    if (progress != null && (progress.step == SetupStep.Download || progress.step == SetupStep.Unpack)) {
                        RuntimeProgressBar(progress.fraction)
                    }
                    if (detail != null) {
                        Text(
                            detail,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (progress?.waitingForNetwork == true) colors.tertiary else colors.onSurfaceVariant,
                        )
                    }
                    if (transferLine != null) {
                        Text(transferLine, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

/** The circle at the start of a step row: a number, a mark when done, or a warning when failed. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StepMarker(status: StepStatus, number: Int, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val container = when (status) {
        StepStatus.Done -> colors.primaryContainer
        StepStatus.Failed -> colors.errorContainer
        StepStatus.Active -> colors.secondaryContainer
        StepStatus.Pending -> colors.surfaceVariant
    }
    val content = when (status) {
        StepStatus.Done -> colors.onPrimaryContainer
        StepStatus.Failed -> colors.onErrorContainer
        StepStatus.Active -> colors.onSecondaryContainer
        StepStatus.Pending -> colors.onSurfaceVariant
    }
    Surface(
        modifier = modifier.size(24.dp).clearAndSetSemantics { },
        shape = CircleShape,
        color = container,
        contentColor = content,
    ) {
        androidx.compose.foundation.layout.Box(contentAlignment = Alignment.Center) {
            when (status) {
                StepStatus.Done -> Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(14.dp))
                StepStatus.Failed -> Icon(Icons.Filled.Warning, contentDescription = null, modifier = Modifier.size(14.dp))
                else -> Text(localizedCount(number), style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

/**
 * What went wrong and what fixes it: the sentence, the harness output when a start failed (a code
 * block, never translated), and the fix as buttons.
 */
@Composable
internal fun RuntimeIssueBlock(
    issue: RuntimeIssue,
    onAction: (RuntimeAction) -> Unit,
    modifier: Modifier = Modifier,
    showActions: Boolean = true,
    showLog: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = colors.errorContainer, contentColor = colors.onErrorContainer),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Icon(Icons.Filled.Warning, contentDescription = null, tint = colors.error, modifier = Modifier.padding(top = 1.dp).size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    runtimeIssueText(issue),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onErrorContainer,
                    modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            if (showLog && issue.logTail.isNotBlank()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.small,
                    color = colors.surfaceContainerHighest,
                    contentColor = colors.onSurface,
                ) {
                    Text(
                        issue.logTail.trim().lines().takeLast(8).joinToString("\n"),
                        style = runtimeMonospace(),
                        color = colors.onSurface,
                        maxLines = 8,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }
            if (showActions && (issue.fix != null || issue.second != null)) {
                RuntimeActionRow(primary = issue.fix, secondary = issue.second, issue = issue, onAction = onAction)
            }
        }
    }
}

/** A primary and a quieter secondary action, wrapping onto a second line when the labels are long. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RuntimeActionRow(
    primary: RuntimeAction?,
    secondary: RuntimeAction?,
    issue: RuntimeIssue?,
    onAction: (RuntimeAction) -> Unit,
    enabled: Boolean = true,
) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (primary != null) {
            if (primary == RuntimeAction.Stop) {
                OutlinedButton(
                    onClick = { onAction(primary) },
                    enabled = enabled,
                ) {
                    Text(runtimeActionLabel(primary, issue), textAlign = TextAlign.Center)
                }
            } else {
                Button(
                    onClick = { onAction(primary) },
                    enabled = enabled,
                ) {
                    Text(runtimeActionLabel(primary, issue), textAlign = TextAlign.Center)
                }
            }
        }
        if (secondary != null) {
            OutlinedButton(
                onClick = { onAction(secondary) },
                enabled = enabled,
            ) {
                Text(runtimeActionLabel(secondary, issue), textAlign = TextAlign.Center)
            }
        }
    }
}

/** The small tonal button that says a newer runtime is available. */
@Composable
internal fun UpdateBadge(onClick: () -> Unit, modifier: Modifier = Modifier) {
    FilledTonalButton(
        onClick = onClick,
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Text(
            stringResource(R.string.runtime_card_update),
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** "Beta" next to the built-in harness's name: a quiet M3 tonal label, not a control. */
@Composable
internal fun BetaBadge(modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
    ) {
        Text(
            stringResource(R.string.runtime_beta_badge),
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
        )
    }
}

/**
 * A standard Material 3 section: a heading above one filled Card. The Card column has vertical
 * padding only so ListItems keep their standard 16dp horizontal inset; plain content adds its own
 * 16dp horizontal padding.
 */
@Composable
internal fun RuntimeSection(
    title: String,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier.fillMaxWidth()) {
        Text(
            title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(start = 4.dp, end = 4.dp, bottom = 8.dp).semantics { heading() },
        )
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
        ) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), content = content)
        }
    }
}

/** A standard Material 3 settings row with a trailing switch driven by the whole row. */
@Composable
internal fun RuntimeSwitchRow(
    title: String,
    checked: Boolean,
    supporting: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.bodyLarge,
                color = if (enabled) colors.onSurface else colors.onSurface.copy(alpha = 0.38f),
            )
            Text(
                supporting,
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
        Switch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}

/** A standard Material 3 dialog with a title, scrollable body and text/tonal action buttons. */
@Composable
internal fun RuntimeAlertDialog(
    title: String,
    onDismissRequest: () -> Unit,
    confirmText: String,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier,
    dismissText: String? = null,
    confirmEnabled: Boolean = true,
    danger: Boolean = false,
    body: @Composable ColumnScope.() -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        containerColor = colors.surfaceContainerLowest,
        title = { Text(title, style = MaterialTheme.typography.headlineSmall) },
        text = {
            Column(
                modifier = Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                content = body,
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                enabled = confirmEnabled,
                colors = if (danger) {
                    ButtonDefaults.buttonColors(containerColor = colors.error, contentColor = colors.onError)
                } else {
                    ButtonDefaults.buttonColors()
                },
            ) { Text(confirmText) }
        },
        dismissButton = {
            if (dismissText != null) {
                TextButton(onClick = onDismissRequest) { Text(dismissText) }
            }
        },
    )
}
