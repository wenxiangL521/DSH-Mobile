@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.labteto.dshmobile.ui.screens.main

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.labteto.dshmobile.shared.resources.Res
import com.labteto.dshmobile.shared.resources.archive_activity_job
import com.labteto.dshmobile.shared.resources.archive_activity_more
import com.labteto.dshmobile.shared.resources.archive_activity_schedule
import com.labteto.dshmobile.shared.resources.archive_activity_subagent
import com.labteto.dshmobile.shared.resources.archive_activity_turn
import com.labteto.dshmobile.shared.resources.archive_busy_after
import com.labteto.dshmobile.shared.resources.archive_busy_body
import com.labteto.dshmobile.shared.resources.archive_busy_confirm
import com.labteto.dshmobile.shared.resources.archive_busy_title
import com.labteto.dshmobile.shared.resources.common_cancel
import com.labteto.dshmobile.shared.resources.common_close
import com.labteto.dshmobile.shared.resources.common_save
import com.labteto.dshmobile.ui.components.localizedCount
import org.jetbrains.compose.resources.stringResource

/** A general Material 3 dialog shell whose body is a scrolling column of rows. */
@Composable
internal fun PickerDialog(
    title: String,
    onDismiss: () -> Unit,
    showClose: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(28.dp),
        containerColor = scheme.surfaceContainerLowest,
        titleContentColor = scheme.onSurface,
        textContentColor = scheme.onSurfaceVariant,
        title = {
            Text(
                title,
                style = MaterialTheme.typography.titleLargeEmphasized,
                color = scheme.onSurface,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                content = content,
            )
        },
        confirmButton = {
            if (showClose) {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(Res.string.common_close))
                }
            }
        },
    )
}

/** A single-field rename dialog, shared by the session and workspace rename paths. */
@Composable
fun RenameDialog(
    initial: String,
    title: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
    multiline: Boolean = false,
) {
    var text by remember(initial) { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                title,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
        },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = !multiline,
                minLines = if (multiline) 3 else 1,
                placeholder = {
                    Text(title, style = MaterialTheme.typography.bodyLarge)
                },
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(Res.string.common_cancel))
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(text.trim()) },
                enabled = text.isNotBlank(),
            ) {
                Text(stringResource(Res.string.common_save))
            }
        },
    )
}

/** A destructive confirmation with an explanatory body. */
@Composable
fun ConfirmDialog(
    title: String,
    body: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                title,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
        },
        text = {
            Text(
                body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(Res.string.common_cancel))
            }
        },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
            ) {
                Text(confirmLabel)
            }
        },
    )
}

/**
 * "Stop and archive": the session has work running, so archiving stops it first.
 *
 * Opened two ways: straight from Archive when the app already knows work is running, or after the
 * host refused a plain archive as `workspace/session-active`. Either way it lists the work, says
 * the stopped work will not resume by itself, and confirming archives with `stopActivity`.
 */
@Composable
fun ArchiveBusyDialog(
    busy: com.labteto.dshmobile.data.ArchiveOutcome.Busy,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(Res.string.archive_busy_title),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    stringResource(Res.string.archive_busy_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (busy.activity.isNotEmpty()) ArchiveActivityList(busy.activity)
                Text(
                    stringResource(Res.string.archive_busy_after),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(Res.string.common_cancel))
            }
        },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
            ) {
                Text(stringResource(Res.string.archive_busy_confirm))
            }
        },
    )
}

/** Longest stretch of an activity label shown; a job's command line can run to kilobytes. */
private const val ARCHIVE_LABEL_CHARS = 160

/** Items listed under one kind before the rest are counted instead. */
private const val ARCHIVE_ITEMS_SHOWN = 4

/**
 * The running work, one block per kind. The host's own label goes under the kind in the monospace
 * style commands use elsewhere; a kind or an item with no label is shown without one.
 */
@Composable
private fun ArchiveActivityList(activity: List<com.labteto.dshmobile.core.wire.dto.SessionActivity>) {
    val scheme = MaterialTheme.colorScheme
    // Commands read left to right whatever the interface language is.
    val commandStyle = MaterialTheme.typography.bodySmall.copy(
        fontFamily = FontFamily.Monospace,
        textDirection = TextDirection.Ltr,
    )
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = scheme.surfaceContainerHighest,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            activity.forEach { entry ->
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        when (entry.kind) {
                            "turn" -> stringResource(Res.string.archive_activity_turn)
                            "subagent" -> stringResource(Res.string.archive_activity_subagent)
                            "job" -> stringResource(Res.string.archive_activity_job)
                            "schedule" -> stringResource(Res.string.archive_activity_schedule)
                            // A family this build does not know: the host's own word beats saying nothing.
                            else -> entry.kind
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurface,
                    )
                    val labelled = entry.items.mapNotNull { it.label?.trim()?.takeIf(String::isNotEmpty) }
                    labelled.take(ARCHIVE_ITEMS_SHOWN).forEach { label ->
                        Text(
                            label.take(ARCHIVE_LABEL_CHARS),
                            style = commandStyle,
                            color = scheme.onSurfaceVariant,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    val hidden = labelled.size - ARCHIVE_ITEMS_SHOWN
                    if (hidden > 0) {
                        Text(
                            stringResource(Res.string.archive_activity_more, localizedCount(hidden)),
                            style = MaterialTheme.typography.labelSmall,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}
