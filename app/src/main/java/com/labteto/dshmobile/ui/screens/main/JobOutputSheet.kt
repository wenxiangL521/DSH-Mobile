@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.labteto.dshmobile.ui.screens.main

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.labteto.dshmobile.R
import com.labteto.dshmobile.core.wire.dto.JobFollowFrame
import com.labteto.dshmobile.core.wire.dto.JobStatus
import com.labteto.dshmobile.core.wire.dto.JobView
import com.labteto.dshmobile.data.ActionOutcome
import com.labteto.dshmobile.data.SessionStore
import com.labteto.dshmobile.data.failureNotice
import com.labteto.dshmobile.ui.components.StateDot
import com.labteto.dshmobile.ui.components.formatDurationMs
import com.labteto.dshmobile.ui.components.rememberDsHaptics
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val MAX_OUTPUT_CHARS = 256 * 1024

/** One background job's output, followed live. */
@Composable
internal fun JobOutputSheet(job: JobView, store: SessionStore, canStop: Boolean, onDismiss: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    var current by remember(job.id) { mutableStateOf(job) }
    val lines = remember(job.id) { mutableStateListOf<String>() }
    val log = remember(job.id) { JobLog(lines, MAX_OUTPUT_CHARS) }
    var hostDropped by remember(job.id) { mutableStateOf(false) }
    var ended by remember(job.id) { mutableStateOf(false) }
    var stopProblem by remember(job.id) { mutableStateOf<String?>(null) }
    val stopFailedLabel = stringResource(R.string.details_failed_stop_job)

    LaunchedEffect(job.id) {
        try {
            store.followJob(job.id).collect { frame ->
                when (frame) {
                    is JobFollowFrame.Opened -> {
                        current = frame.job
                        if (frame.from > 0) hostDropped = true
                    }
                    is JobFollowFrame.Output -> {
                        if (frame.lossy || frame.chunks.any { it.gapBefore }) hostDropped = true
                        log.append(frame.chunks.joinToString("") { it.text })
                    }
                    is JobFollowFrame.Status -> current = frame.job
                    is JobFollowFrame.Unknown -> Unit
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
        }
        ended = true
    }

    val running = current.status == JobStatus.RUNNING || current.status == JobStatus.STOPPING
    var now by remember(job.id) { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(running) {
        while (running) {
            delay(1_000)
            now = System.currentTimeMillis()
        }
    }
    val elapsed = formatDurationMs((current.finishedAt ?: now) - current.startedAt)

    val listState = rememberLazyListState()
    var follow by remember(job.id) { mutableStateOf(true) }
    LaunchedEffect(listState) {
        snapshotFlow { listState.isScrollInProgress }.collect { scrolling ->
            if (!scrolling) follow = listState.atLogTail()
        }
    }
    LaunchedEffect(lines.size, follow) {
        if (follow && lines.isNotEmpty()) listState.requestScrollToItem(0)
    }
    val away by remember(listState) {
        derivedStateOf { !listState.atLogTail() }
    }

    MainModalSheet(
        title = current.label,
        subtitle = listOfNotNull(jobKindLabel(current.kind), jobStatusLabel(current.status), current.progress ?: current.detail)
            .joinToString(" · "),
        onDismiss = onDismiss,
        trailing = {
            if (canStop && current.status == JobStatus.RUNNING) {
                IconButton(
                    onClick = {
                        scope.launch {
                            val outcome = store.killJob(current.id, report = false)
                            stopProblem = (outcome as? ActionOutcome.Failed)?.let { failureNotice(stopFailedLabel, it.message) }
                        }
                    },
                ) {
                    Icon(
                        Icons.Filled.Stop,
                        contentDescription = stringResource(R.string.jobs_stop),
                        tint = scheme.error,
                    )
                }
            }
        },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            StateDot(jobStatusDot(current.status))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    jobStateText(current.status),
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurface,
                )
                Text(
                    elapsed,
                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                    color = scheme.onSurfaceVariant,
                )
            }
            JobStateTag(current.status)
        }
        stopProblem?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = scheme.error) }
        val lineCount = lines.size
        val removed = log.removedLines
        if (hostDropped || log.dropped) {
            Text(
                stringResource(R.string.jobs_output_dropped),
                style = MaterialTheme.typography.labelSmall,
                color = scheme.error,
            )
        }
        Text(
            stringResource(R.string.ink_files_output),
            style = MaterialTheme.typography.labelMedium,
            color = scheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp),
        )
        Box(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 120.dp, max = 420.dp)
                .clip(MaterialTheme.shapes.medium)
                .background(scheme.surfaceContainerHighest),
        ) {
            when {
                lineCount > 0 -> {
                    SelectionContainer {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxWidth(),
                            contentPadding = PaddingValues(16.dp),
                            reverseLayout = true,
                        ) {
                            items(count = lineCount, key = { index -> removed + (lineCount - 1 - index) }) { index ->
                                Text(
                                    lines.getOrNull(lineCount - 1 - index).orEmpty(),
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                    color = scheme.onSurface,
                                    softWrap = true,
                                )
                            }
                        }
                    }
                    if (away) {
                        Box(Modifier.align(Alignment.BottomEnd).padding(12.dp)) {
                            LatestPill(
                                onClick = {
                                    follow = true
                                    scope.launch { listState.animateScrollToItem(0) }
                                },
                            )
                        }
                    }
                }
                !ended -> Box(Modifier.padding(16.dp)) { OutputSkeleton() }
                else -> Text(
                    stringResource(R.string.jobs_output_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp),
                )
            }
        }
    }
}

/** True while the log shows its newest line: the reversed list is at rest on index 0. */
private fun LazyListState.atLogTail(): Boolean =
    firstVisibleItemIndex == 0 && firstVisibleItemScrollOffset == 0

/** "Jump to latest", for a reader who scrolled up to read something while the job went on. */
@Composable
private fun LatestPill(onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val haptics = rememberDsHaptics()
    val label = stringResource(R.string.chat_jump_latest)
    Surface(
        onClick = {
            haptics.tap()
            onClick()
        },
        shape = MaterialTheme.shapes.extraLarge,
        color = scheme.surfaceContainerHigh,
        tonalElevation = 3.dp,
        shadowElevation = 6.dp,
    ) {
        Row(
            modifier = Modifier
                .heightIn(min = 48.dp)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(label, style = MaterialTheme.typography.labelLarge, color = scheme.onSurface, maxLines = 1)
            Icon(
                Icons.Filled.ArrowDownward,
                contentDescription = null,
                tint = scheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun jobStateText(status: JobStatus): String =
    jobStatusLabel(status) ?: stringResource(R.string.common_unavailable)

/** State tag: primary while running/settled cleanly, error when failed, neutral when killed. */
@Composable
private fun JobStateTag(status: JobStatus) {
    val scheme = MaterialTheme.colorScheme
    val (foreground, background) = when (status) {
        JobStatus.RUNNING, JobStatus.COMPLETED -> scheme.primary to scheme.primaryContainer
        JobStatus.STOPPING -> scheme.tertiary to scheme.tertiaryContainer
        JobStatus.FAILED -> scheme.error to scheme.errorContainer
        JobStatus.KILLED, JobStatus.UNKNOWN -> scheme.onSurfaceVariant to scheme.surfaceContainerHighest
    }
    val label = when (status) {
        JobStatus.RUNNING -> stringResource(R.string.jobs_running)
        JobStatus.STOPPING -> stringResource(R.string.jobs_stopping)
        JobStatus.COMPLETED -> stringResource(R.string.jobs_completed)
        JobStatus.FAILED -> stringResource(R.string.jobs_failed)
        JobStatus.KILLED -> stringResource(R.string.jobs_killed)
        JobStatus.UNKNOWN -> stringResource(R.string.common_unavailable)
    }
    Surface(
        shape = MaterialTheme.shapes.small,
        color = background,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = foreground,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
        )
    }
}

/** Placeholder log lines while the first frame is still on the wire. */
@Composable
private fun OutputSkeleton() {
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        repeat(5) { index ->
            Box(
                Modifier
                    .fillMaxWidth(if (index % 2 == 0) 0.72f else 0.45f)
                    .height(10.dp)
                    .clip(MaterialTheme.shapes.small)
                    .background(scheme.surfaceVariant),
            )
        }
    }
}
