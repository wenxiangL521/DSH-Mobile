@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class,
)

package com.labteto.dshmobile.ui.screens.main

import android.content.Context
import android.provider.DocumentsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import com.labteto.dshmobile.ui.components.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.labteto.dshmobile.R
import com.labteto.dshmobile.connection.HostConfig
import com.labteto.dshmobile.core.DshCore
import com.labteto.dshmobile.core.session.ChatNode
import com.labteto.dshmobile.core.session.ConversationSnapshot
import com.labteto.dshmobile.core.session.PlanModeNode
import com.labteto.dshmobile.core.session.QueueItem
import com.labteto.dshmobile.core.session.WorkflowNode
import com.labteto.dshmobile.core.session.effectiveWorkingDirectory
import com.labteto.dshmobile.core.usage.limitHit
import com.labteto.dshmobile.core.usage.routeLabel
import com.labteto.dshmobile.core.usage.tokensFromNodes
import com.labteto.dshmobile.core.wire.dto.AgentPresetListValue
import com.labteto.dshmobile.core.wire.dto.ContextBreakdownView
import com.labteto.dshmobile.core.wire.dto.ContextPressureView
import com.labteto.dshmobile.core.wire.dto.FULL_ACCESS_PRESET
import com.labteto.dshmobile.core.wire.dto.GoalPhase
import com.labteto.dshmobile.core.wire.dto.GoalSnapshot
import com.labteto.dshmobile.core.wire.dto.HostDescription
import com.labteto.dshmobile.core.wire.dto.JobStatus
import com.labteto.dshmobile.core.wire.dto.JobView
import com.labteto.dshmobile.core.wire.dto.PermissionSelect
import com.labteto.dshmobile.core.wire.dto.SessionModelsValue
import com.labteto.dshmobile.core.wire.dto.SessionStatsView
import com.labteto.dshmobile.core.wire.dto.SubagentListEntry
import com.labteto.dshmobile.core.wire.dto.TokenUsageView
import com.labteto.dshmobile.data.ActionOutcome
import com.labteto.dshmobile.distribution.rememberBuiltInHarnessVersion
import com.labteto.dshmobile.data.ArchiveOutcome
import com.labteto.dshmobile.data.CommandOutcome
import com.labteto.dshmobile.data.PermissionSwitchResult
import com.labteto.dshmobile.data.SessionRow
import com.labteto.dshmobile.data.SessionStore
import com.labteto.dshmobile.data.archiveStopDialogFor
import com.labteto.dshmobile.data.failureNotice
import com.labteto.dshmobile.data.knownArchiveActivity
import com.labteto.dshmobile.ui.components.ContextMeter
import com.labteto.dshmobile.ui.components.FeatherIcons
import com.labteto.dshmobile.ui.components.formatDurationMs
import com.labteto.dshmobile.ui.components.rememberCopier
import com.labteto.dshmobile.ui.components.rememberDsHaptics
import com.labteto.dshmobile.ui.components.rememberDsToast
import com.labteto.dshmobile.ui.LocalSessionStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.io.asSink
import kotlinx.io.buffered
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

/**
 * The session details panel: everything about the open session that is not the conversation.
 *
 * Drawn as an Ink side sheet — the full-height surface of design 13, with the rounded inner edge
 * and the little grabber that says it can be swiped away — rather than a second chat page. The
 * stack reads top to bottom as: what this session is (identity), how full its context is, what
 * model and permission it runs under, what the agent is doing (activity), and finally the host it
 * runs on. Cards that are actions (goal, plan mode, jobs, subagents) are single rows that expand in
 * place; the facts worth scanning never need a tap.
 */
@Composable
fun DetailsPanel(
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenAutomations: () -> Unit = {},
    /**
     * Show a subagent child's transcript. That transcript is the chat screen's sheet, not the
     * panel's, so the host of this panel closes it and opens the sheet on that child.
     */
    onOpenSubagent: (String) -> Unit = {},
    /** Open another session, such as the fork just made. Runs outside the panel, which is closing. */
    onOpenSession: (String) -> Unit = {},
    /**
     * True when the panel is a pane docked beside the chat rather than a sheet over it: square
     * edges, and no grabber, because a docked pane is closed with its button and is not dragged.
     */
    docked: Boolean = false,
) {
    // Back is handled by MainScreen, which drags the panel closed with the predictive back gesture.
    val store = LocalSessionStore.current
    val automationAvailable by store.automationAvailable.collectAsStateWithLifecycle()
    val colors = MaterialTheme.colorScheme
    val haptics = rememberDsHaptics()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val toast = rememberDsToast()

    val conversation by store.currentConversation.collectAsState()
    val jobs by store.jobs.collectAsState()
    val jobControls by store.jobControls.collectAsState()
    val hostInfo by store.hostInfo.collectAsState()
    val subagents by store.subagents.collectAsState()
    val sessions by store.sessions.collectAsState()
    val currentSessionId by store.currentSessionId.collectAsState()
    val stats by store.sessionStats.collectAsState()
    val usage by store.tokenUsage.collectAsState()
    val breakdown by store.contextBreakdown.collectAsState()
    val pressure by store.contextPressure.collectAsState()
    val models by store.models.collectAsState()
    val agentPresets by store.agentPresets.collectAsState()
    val currentSubagent by store.currentSubagent.collectAsState()
    val connection by store.connectionState.collectAsStateWithLifecycle()
    val quota by store.quotaStatus.collectAsStateWithLifecycle()
    val quotaSelection by store.modelSelection.collectAsStateWithLifecycle()
    val quotaProvider = store.quotaProvider()
    var quotaExpanded by remember { mutableStateOf(false) }
    val quotaNow = rememberQuotaClock(store, Triple(currentSessionId, quotaProvider, quotaSelection), quotaExpanded)
    val permissions by store.permissions.collectAsStateWithLifecycle()
    val pendingPermission by store.pendingPermission.collectAsStateWithLifecycle()
    val current = sessions.firstOrNull { it.sessionId == currentSessionId }
    // A subagent child is readable here but not writable: rename, model, preset, `goals/*` and
    // `/plan` all resolve the ordinary agent behind the session and come back `session/agent-busy`.
    // The flow is what `openSession` settles from the row; the row field covers a child opened
    // before that lands.
    val subagentChild = currentSubagent != null || current?.subagent != null
    // Plan mode as the host last reported it. The switch shows the reader's own request until this
    // agrees with it, so a tap moves the switch at once instead of waiting on the round trip.
    val planObserved = remember(conversation) { conversation?.let { parsePlanActive(it) } }

    // This panel owns its own sheets rather than reaching back into ChatScreen's: it is reachable
    // on its own on a phone, where the chat surface is not even composed behind it.
    var sheet by remember { mutableStateOf<DetailsSheet?>(null) }
    var openJob by remember { mutableStateOf<JobView?>(null) }
    var archiveBusy by remember { mutableStateOf<com.labteto.dshmobile.data.ArchiveOutcome.Busy?>(null) }
    var archiveConfirm by remember { mutableStateOf(false) }
    var permissionConfirm by remember { mutableStateOf<String?>(null) }
    // A fork that was made and is waiting on the reader to say whether to open it.
    var forkedId by remember { mutableStateOf<String?>(null) }
    var forkBusy by remember { mutableStateOf(false) }
    var exportBusy by remember { mutableStateOf(false) }
    // The plan switch's requested position, held until the host's own state agrees with it.
    var pendingPlan by remember { mutableStateOf<Boolean?>(null) }
    var planRequest by remember { mutableIntStateOf(0) }

    val savedLabel = stringResource(R.string.chat_export_saved)
    val failedLabel = stringResource(R.string.chat_export_failed)
    val renameFailedLabel = stringResource(R.string.details_failed_rename)
    val forkFailedLabel = stringResource(R.string.details_failed_fork)
    val archiveFailedLabel = stringResource(R.string.details_failed_archive)
    val archivedLabel = stringResource(R.string.details_archived)
    val stopJobFailedLabel = stringResource(R.string.details_failed_stop_job)
    val queueFailedLabel = stringResource(R.string.details_failed_queue_remove)
    val goalFailedLabel = stringResource(R.string.details_failed_goal)
    val planFailedLabel = stringResource(R.string.details_failed_plan)

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        exportBusy = true
        scope.launch {
            try {
                val outcome = try {
                    // Closing the buffered sink flushes it, then closes the file.
                    context.contentResolver.openOutputStream(uri)?.asSink()?.buffered()?.use { sink ->
                        store.exportSessionTo(sink, includeDescendants = true, report = false)
                    } ?: ActionOutcome.Failed()
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (failure: Exception) {
                    ActionOutcome.Failed(failure.message)
                }
                if (outcome is ActionOutcome.Failed) {
                    // A failed save leaves an empty file at the place they picked; take it back.
                    runCatching { DocumentsContract.deleteDocument(context.contentResolver, uri) }
                    toast.second(failureNotice(failedLabel, outcome.message))
                } else {
                    toast.second(savedLabel)
                }
            } finally {
                exportBusy = false
            }
        }
    }

    val commandFailedLabel = stringResource(R.string.err_command_failed)
    val commandUnknownLabel = stringResource(R.string.err_command_unknown)
    val permissionUnconfirmedLabel = stringResource(R.string.permission_unconfirmed)

    /** Say so when an action came back refused; the success shows itself in the panel. */
    fun sayIfFailed(label: String, outcome: ActionOutcome<*>) {
        if (outcome is ActionOutcome.Failed) toast.second(failureNotice(label, outcome.message))
    }

    /** Archiving can finish, ask to stop running work first, or fail; each says so out loud. */
    fun sayArchive(outcome: ArchiveOutcome) {
        when (outcome) {
            ArchiveOutcome.Archived -> toast.second(archivedLabel)
            is ArchiveOutcome.Busy -> archiveBusy = outcome
            ArchiveOutcome.Failed -> toast.second(archiveFailedLabel)
        }
    }

    // Let go of the plan request as soon as the host reports the position that was asked for.
    LaunchedEffect(planObserved, pendingPlan) {
        if (planPendingSettled(planObserved, pendingPlan)) pendingPlan = null
    }

    /** Switch the preset and say so if it failed or went unconfirmed; the card shows the rest. */
    fun switchPermission(value: String) {
        scope.launch {
            val notice = when (val result = store.setPermissionPreset(value)) {
                is PermissionSwitchResult.Unconfirmed -> permissionUnconfirmedLabel
                is PermissionSwitchResult.Failed -> when (val outcome = result.outcome) {
                    is CommandOutcome.Failed -> commandFailedLabel.format(outcome.message)
                    is CommandOutcome.Unknown -> commandUnknownLabel.format(outcome.line)
                    is CommandOutcome.Ok -> null
                }
                else -> null
            }
            notice?.let { toast.second(it) }
        }
    }

    /** Apply a permission preset, gating full access behind its acknowledgement dialog. */
    fun pickPermission(value: String) {
        if (value == FULL_ACCESS_PRESET) {
            permissionConfirm = value
        } else {
            haptics.confirm()
            switchPermission(value)
        }
    }

    Box(modifier.fillMaxHeight()) {
        // The sheet face: the rounded inner edge and hairline are the panel's whole chrome, since
        // MainScreen owns the slide and the scrim behind it.
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = colors.surfaceContainer,
            shape = if (docked) androidx.compose.ui.graphics.RectangleShape else RoundedCornerShape(topStart = 28.dp, bottomStart = 28.dp),
        ) {
            Row(Modifier.fillMaxSize()) {
                    // The rule on the chat side of the panel, drawn as a 1dp bar so it can sit on the
                    // rounded edge without a border on the other three sides.
                    Box(
                        Modifier
                            .fillMaxHeight()
                            .width(1.dp)
                            .background(colors.outline),
                    )
                    Column(
                        Modifier
                            .fillMaxHeight()
                            .weight(1f)
                            .safeDrawingPadding(),
                    ) {
                        // A grabber reads as "this edge moves"; the panel closes by dragging toward
                        // the chat, which is the same gesture family as a sheet pulled down. A docked
                        // pane does not move, so it does not promise to.
                        if (!docked) Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp),
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            Box(
                                Modifier
                                    .width(40.dp)
                                    .height(4.dp)
                                    .clip(CircleShape)
                                    .background(colors.outlineVariant),
                            )
                        }
                        HeaderRow(onClose = {
                            haptics.tap()
                            onClose()
                        })

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .verticalScroll(rememberScrollState())
                                .padding(
                                    start = 16.dp,
                                    end = 16.dp,
                                    bottom = 24.dp,
                                ),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            val present = current?.copy(
                                cwd = effectiveWorkingDirectory(conversation?.projections, current.cwd),
                            )
                            if (present == null) {
                                Text(
                                    stringResource(R.string.chat_details_empty),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.onSurfaceVariant,
                                    modifier = Modifier.padding(top = 12.dp),
                                )
                            } else {
                                SessionCard(
                                    session = present,
                                    models = models,
                                    presets = agentPresets,
                                    host = connection.host,
                                    subagentChild = subagentChild,
                                    forkBusy = forkBusy,
                                    exportBusy = exportBusy,
                                    onRename = { title ->
                                        scope.launch {
                                            val sid = currentSessionId ?: return@launch
                                            sayIfFailed(renameFailedLabel, store.renameSession(sid, title, report = false))
                                        }
                                    },
                                    onFork = {
                                        val sid = currentSessionId
                                        if (sid != null && !forkBusy) {
                                            forkBusy = true
                                            scope.launch {
                                                try {
                                                    when (val outcome = store.forkSession(sid, report = false)) {
                                                        is ActionOutcome.Done -> forkedId = outcome.value
                                                        is ActionOutcome.Failed ->
                                                            toast.second(failureNotice(forkFailedLabel, outcome.message))
                                                    }
                                                } finally {
                                                    forkBusy = false
                                                }
                                            }
                                        }
                                    },
                                    onArchive = {
                                        // Work already known to be running goes straight to "Stop and
                                        // archive"; otherwise the plain confirm, and the host still has its say.
                                        val stop = currentSessionId?.let {
                                            archiveStopDialogFor(it, knownArchiveActivity(current?.running == true, jobs, subagents))
                                        }
                                        if (stop != null) archiveBusy = stop else archiveConfirm = true
                                    },
                                    onExport = { exportLauncher.launch("dsh-session-${currentSessionId.orEmpty()}.zip") },
                                )

                                val conv = conversation
                                if (conv != null) {
                                    ContextCard(breakdown, pressure, usage, stats)

                                    UsageCard(
                                        quota, quotaProvider, quotaNow,
                                        route = routeLabel(models, store.quotaSelection()),
                                        tokens = remember(conv.nodes, usage) { usage ?: tokensFromNodes(conv.nodes) },
                                        limit = remember(conv.nodes) { limitHit(conv.nodes) },
                                        onExpanded = { quotaExpanded = it },
                                        onRefresh = { scope.launch { store.refreshQuota(quotaExpanded, recheck = true) } },
                                    )
                                    PanelSection(stringResource(R.string.ink_panel_model_permission))
                                    ModelPermissionCard(
                                        models = models,
                                        presets = agentPresets,
                                        session = present,
                                        permissions = permissions,
                                        pendingPermission = pendingPermission,
                                        subagentChild = subagentChild,
                                        onOpenModels = {
                                            haptics.tap()
                                            sheet = DetailsSheet.Models
                                        },
                                        onOpenPermission = {
                                            haptics.tap()
                                            sheet = DetailsSheet.Permission
                                        },
                                        onOpenPresets = {
                                            haptics.tap()
                                            scope.launch { store.refreshAgentPresets() }
                                            sheet = DetailsSheet.Presets
                                        },
                                    )

                                    PanelSection(stringResource(R.string.details_section_activity))
                                    ActivityGroup(
                                        conversation = conv,
                                        store = store,
                                        jobs = jobs,
                                        jobControls = jobControls,
                                        subagents = subagents,
                                        subagentChild = subagentChild,
                                        planObserved = planObserved,
                                        planPending = pendingPlan,
                                        onOpenJob = { job -> openJob = job },
                                        onOpenSubagent = onOpenSubagent,
                                        onStopJob = { job ->
                                            scope.launch {
                                                sayIfFailed(stopJobFailedLabel, store.killJob(job.id, report = false))
                                            }
                                        },
                                        onTogglePlan = { next ->
                                            // One request at a time: a second tap while the first is in
                                            // flight would race it and leave the switch guessing.
                                            if (pendingPlan == null) {
                                                pendingPlan = next
                                                planRequest += 1
                                                val mine = planRequest
                                                scope.launch {
                                                    when (val outcome = store.runCommand(if (next) "/plan" else "/plan off", report = false)) {
                                                        is CommandOutcome.Ok -> {
                                                            outcome.text?.takeIf { it.isNotBlank() }?.let { toast.second(it) }
                                                            // The host's own state is what the switch shows; give it
                                                            // a moment to say so before the request is let go.
                                                            delay(PLAN_SETTLE_MS)
                                                            if (planRequest == mine) pendingPlan = null
                                                        }
                                                        is CommandOutcome.Failed -> {
                                                            if (planRequest == mine) pendingPlan = null
                                                            toast.second(failureNotice(planFailedLabel, outcome.message))
                                                        }
                                                        is CommandOutcome.Unknown -> {
                                                            if (planRequest == mine) pendingPlan = null
                                                            toast.second(commandUnknownLabel.format(outcome.line))
                                                        }
                                                    }
                                                }
                                            }
                                        },
                                        onRemoveQueued = { item ->
                                            scope.launch {
                                                sayIfFailed(queueFailedLabel, store.updateQueueOutcome(item.id, "remove", report = false))
                                            }
                                        },
                                        onGoalFailed = { message -> toast.second(failureNotice(goalFailedLabel, message)) },
                                    )
                                }

                                PanelSection(stringResource(R.string.details_section_host))
                                HostCard(hostInfo, connection.host, models)
                                if (automationAvailable != false) {
                                    AutomationsCard(onClick = onOpenAutomations)
                                }
                                // Plugin add-ons over this chat: hidden here, or shown again.
                                com.labteto.dshmobile.ui.addons.UiAddonsHereCard(currentSessionId)
                            }
                        }
                    }
                }
            }
            M3ToastHost(toast, modifier = Modifier.fillMaxWidth())
        }

    when (sheet) {
        DetailsSheet.Models -> ModelsSheet(models = models, store = store, onDismiss = { sheet = null })
        DetailsSheet.Permission -> permissions?.let { select ->
            PermissionMenu(
                select = select,
                current = (pendingPermission ?: select.currentValue),
                onDismiss = { sheet = null },
                onPick = { value ->
                    sheet = null
                    pickPermission(value)
                },
            )
        }
        DetailsSheet.Presets -> PresetsSheet(
            presets = agentPresets,
            currentPreset = current?.agentPreset,
            sessionBlank = current?.blank ?: false,
            store = store,
            onDismiss = { sheet = null },
        )
        null -> Unit
    }

    permissionConfirm?.let { target ->
        FullAccessConfirmDialog(
            onDismiss = { permissionConfirm = null },
            onConfirm = {
                permissionConfirm = null
                haptics.confirm()
                switchPermission(target)
            },
        )
    }

    openJob?.let { job ->
        // The live row, so the sheet's stop button agrees with the card once the job settles.
        JobOutputSheet(
            job = jobs.firstOrNull { it.id == job.id } ?: job,
            store = store,
            canStop = jobControls,
            onDismiss = { openJob = null },
        )
    }

    if (archiveConfirm) {
        ConfirmDialog(
            title = stringResource(R.string.chatlist_session_archive),
            body = current?.let { displaySessionTitle(it) }.orEmpty(),
            confirmLabel = stringResource(R.string.common_archive),
            onDismiss = { archiveConfirm = false },
            onConfirm = {
                archiveConfirm = false
                haptics.tap()
                scope.launch {
                    val sid = currentSessionId ?: return@launch
                    sayArchive(store.archiveSession(sid, report = false))
                }
            },
        )
    }

    archiveBusy?.let { busy ->
        ArchiveBusyDialog(
            busy = busy,
            onDismiss = { archiveBusy = null },
            onConfirm = {
                archiveBusy = null
                haptics.tap()
                scope.launch { sayArchive(store.archiveSession(busy.sessionId, stopActivity = true, report = false)) }
            },
        )
    }

    forkedId?.let { id ->
        ForkDoneDialog(
            onDismiss = { forkedId = null },
            onOpen = {
                forkedId = null
                haptics.confirm()
                onOpenSession(id)
            },
        )
    }
}

/** The fork exists. Whether to go there is the reader's call; the panel stays put if they decline. */
@Composable
private fun ForkDoneDialog(onDismiss: () -> Unit, onOpen: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.details_fork_done_title), style = MaterialTheme.typography.titleLarge) },
        text = {
            Text(
                stringResource(R.string.details_fork_done_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        confirmButton = {
            Button(onClick = onOpen) { Text(stringResource(R.string.details_fork_open)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.details_fork_stay)) }
        },
    )
}

/** How long the plan switch holds the reader's request while the host's own state catches up. */
private const val PLAN_SETTLE_MS = 4_000L

/** Which picker, if any, is open over the details panel. */
private enum class DetailsSheet { Models, Permission, Presets }

// ---------------------------------------------------------------------------
// Chrome
// ---------------------------------------------------------------------------

@Composable
private fun HeaderRow(onClose: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 4.dp, top = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(R.string.chat_details_title),
            style = MaterialTheme.typography.headlineMediumEmphasized,
            color = colors.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        PanelIconButton(onClick = onClose) {
            Icon(
                Icons.Filled.Close,
                contentDescription = stringResource(R.string.common_close),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** A section label between groups of cards. */
@Composable
private fun PanelSection(title: String) {
    Text(
        title.uppercase(),
        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 4.dp, top = 6.dp),
    )
}

/**
 * A card that holds rows instead of blocks: no inner padding and hairlines between the rows, like
 * the design's `.card.tight`. The rows own their own 56dp rhythm.
 */
@Composable
private fun PanelGroup(content: @Composable ColumnScope.() -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(colors.surfaceBright)
            .padding(horizontal = 12.dp),
        content = content,
    )
}

@Composable
private fun RowDivider() {
    HorizontalDivider(
        thickness = 0.5.dp,
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
    )
}

/** An expressive pill tag: model, preset or status, carrying an optional tonal wash. */
@Composable
private fun TagChip(text: String, accent: Boolean = false, warn: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    val fill = when {
        warn -> colors.tertiaryContainer
        accent -> colors.primaryContainer
        else -> colors.surfaceContainerHighest
    }
    val content = when {
        warn -> colors.onTertiaryContainer
        accent -> colors.onPrimaryContainer
        else -> colors.onSurfaceVariant
    }
    Surface(
        modifier = Modifier.height(28.dp),
        shape = CircleShape,
        color = fill,
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = content,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private enum class PanelIconTone { Primary, Secondary, Tertiary }

@Composable
private fun PanelIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerHighest,
    contentColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    content: @Composable () -> Unit,
) {
    FilledTonalIconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier,
        shapes = IconButtonDefaults.shapes(
            shape = IconButtonDefaults.smallRoundShape,
            pressedShape = IconButtonDefaults.smallPressedShape,
        ),
        colors = IconButtonDefaults.filledTonalIconButtonColors(
            containerColor = containerColor,
            contentColor = contentColor,
        ),
    ) { content() }
}

@Composable
private fun PanelIconBadge(icon: ImageVector, tone: PanelIconTone = PanelIconTone.Primary, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val (container, content) = when (tone) {
        PanelIconTone.Primary -> colors.primaryContainer to colors.onPrimaryContainer
        PanelIconTone.Secondary -> colors.secondaryContainer to colors.onSecondaryContainer
        PanelIconTone.Tertiary -> colors.tertiaryContainer to colors.onTertiaryContainer
    }
    Box(
        modifier = modifier.size(36.dp).clip(CircleShape).background(container),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(19.dp), tint = content)
    }
}

// ---------------------------------------------------------------------------
// Session identity
// ---------------------------------------------------------------------------

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SessionCard(
    session: SessionRow,
    models: SessionModelsValue?,
    presets: AgentPresetListValue?,
    host: HostConfig?,
    /** A subagent child, whose rename, model and preset writes the host refuses. */
    subagentChild: Boolean = false,
    /** A fork is on its way; the button waits instead of starting a second copy. */
    forkBusy: Boolean = false,
    /** A save is in progress, so a second tap does not start another. */
    exportBusy: Boolean = false,
    onRename: (String) -> Unit,
    onFork: () -> Unit,
    onArchive: () -> Unit,
    onExport: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val haptics = rememberDsHaptics()
    val copy = rememberCopier()
    var renaming by remember(session.sessionId) { mutableStateOf(false) }
    val modeLabel = when {
        host == null -> null
        host.isRelay -> stringResource(R.string.connect_mode_relay)
        host.isLoopback -> stringResource(R.string.connect_mode_loopback)
        else -> stringResource(R.string.connect_mode_lan)
    }
    val address = host?.displayAddress
    val identityLine = listOfNotNull(modeLabel, address).joinToString(" · ")
    val builtInVersion = rememberBuiltInHarnessVersion()
    val protocolVersion = if (host?.isLoopback == true) builtInVersion ?: DshCore.PROTOCOL_BASELINE else DshCore.PROTOCOL_BASELINE
    val modelName = modelDisplayName(models)
    val presetLabel = session.agentPreset?.let { agentPresetLabel(it, presets) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = colors.surfaceBright),
        shape = RoundedCornerShape(22.dp),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.Top) {
            Box(
                Modifier.size(40.dp).clip(CircleShape).background(colors.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(FeatherIcons.Cpu, contentDescription = null, modifier = Modifier.size(20.dp), tint = colors.onPrimaryContainer)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                // The one thing on this panel that must never be cut short without an ellipsis.
                Text(
                    session.title ?: session.cwd?.let { technicalDisplay(basename(it)) }
                        ?: technicalDisplay(session.sessionId),
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.onSurface,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
                if (identityLine.isNotEmpty()) {
                    Text(
                        technicalDisplay(identityLine),
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    stringResource(R.string.connect_protocol_baseline, protocolVersion),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
        // Where it lives. The full path wraps rather than clipping: it is the fact that tells two
        // same-named projects apart.
        session.cwd?.let { cwd ->
            Row(verticalAlignment = Alignment.Top) {
                Icon(
                    FeatherIcons.Folder,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp).padding(top = 2.dp),
                    tint = colors.onSurfaceVariant,
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    technicalDisplay(cwd),
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                    color = colors.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        // The model and the preset are the two things about a session people most often come here
        // to check. They are restated here as tags; the rows below are where they are changed.
        if (modelName != null || presetLabel != null) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                modelName?.let { TagChip(it, accent = true) }
                presetLabel?.let { TagChip(it) }
                if (session.pendingInteraction != null) {
                    TagChip(stringResource(R.string.chatlist_needs_action), warn = true)
                }
            }
        }
        // Actions: the three that change the session, then Export, which saves it to the phone, and
        // Copy ID, so another session or agent can be pointed at this one. One flow row of equal
        // buttons, so a narrow panel wraps a button rather than squeezing it to its icon, and Export
        // never sits alone on a line of its own.
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            // A child's title belongs to the harness that spawned it; `session/rename` resolves the
            // ordinary agent and is refused, so the button could only raise the error banner.
            if (!subagentChild) {
                OutlinedButton(onClick = {
                    haptics.tap()
                    renaming = true
                }, shape = RoundedCornerShape(22.dp), border = BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.55f))) {
                    Icon(FeatherIcons.Edit3, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.common_rename))
                }
            }
            OutlinedButton(onClick = onFork, enabled = !forkBusy, shape = RoundedCornerShape(22.dp), border = BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.55f))) {
                Icon(FeatherIcons.GitBranch, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.chatlist_session_fork))
            }
            OutlinedButton(onClick = onArchive, shape = RoundedCornerShape(22.dp), border = BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.55f))) {
                Icon(FeatherIcons.Archive, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.common_archive))
            }
            OutlinedButton(onClick = onExport, enabled = !exportBusy, shape = RoundedCornerShape(22.dp), border = BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.55f))) {
                Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.chat_export))
            }
            OutlinedButton(onClick = { copy(session.sessionId) }, shape = RoundedCornerShape(22.dp), border = BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.55f))) {
                Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.details_copy_session_id))
            }
        }
        }
    }
    // The button is gone for a child, and the dialog is the same refused write reached by another
    // path, so it stays closed there too.
    if (renaming && !subagentChild) {
        RenameDialog(
            initial = session.title.orEmpty(),
            title = stringResource(R.string.chatlist_session_rename),
            onDismiss = { renaming = false },
            onConfirm = {
                onRename(it)
                renaming = false
            },
        )
    }
}

@Composable
private fun ContextCard(
    breakdown: ContextBreakdownView?,
    pressure: ContextPressureView?,
    usage: TokenUsageView?,
    stats: SessionStatsView?,
) {
    val colors = MaterialTheme.colorScheme
    if (breakdown == null && pressure == null && usage == null && stats == null) return
    val percent = pressure?.usedRatio?.let { "${(it * 100).toInt()}%" }
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = colors.surfaceBright),
        shape = RoundedCornerShape(22.dp),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PanelIconBadge(FeatherIcons.Layers, PanelIconTone.Primary)
            Spacer(Modifier.width(10.dp))
            Text(
                stringResource(R.string.chat_context_title),
                style = MaterialTheme.typography.titleSmallEmphasized,
                color = colors.onSurface,
                modifier = Modifier.weight(1f),
            )
            percent?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                    color = colors.onSurface,
                    maxLines = 1,
                )
            }
        }
        ContextMeter(breakdown, pressure, Modifier.fillMaxWidth(), barWidth = null)
        if (breakdown != null && breakdown.total > 0) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                // The bar's three slices are the shared ContextMeter's own palette; the legend has to
                // name the same colours, so it reads them from the same primitives rather than
                // inventing nearby tokens that would drift from the bar.
                LegendDot(stringResource(R.string.chat_context_system), colors.onSurfaceVariant)
                LegendDot(stringResource(R.string.chat_context_tools), colors.primary)
                LegendDot(stringResource(R.string.chat_context_messages), colors.secondary)
            }
        }
        // Token totals and the cache hit rate live in the Usage card below; saying them twice in one panel is noise.
        val meta = buildList {
            stats?.let {
                add(stringResource(R.string.chat_stats_timing, formatDurationMs(it.llmMs), formatDurationMs(it.toolMs)))
            }
        }
        if (meta.isNotEmpty()) {
            Text(
                meta.joinToString(" · "),
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                color = colors.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        }
    }
}

@Composable
private fun LegendDot(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(color),
        )
        Spacer(Modifier.width(4.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
    }
}

// ---------------------------------------------------------------------------
// Model & permission
// ---------------------------------------------------------------------------

@Composable
private fun ModelPermissionCard(
    models: SessionModelsValue?,
    presets: AgentPresetListValue?,
    session: SessionRow,
    permissions: PermissionSelect?,
    pendingPermission: String?,
    subagentChild: Boolean,
    onOpenModels: () -> Unit,
    onOpenPermission: () -> Unit,
    onOpenPresets: () -> Unit,
) {
    val modelName = modelDisplayName(models)
    val effortName = effortDisplayName(models)
    val permissionValue = permissions?.let { select ->
        val effective = pendingPermission ?: select.currentValue
        permissionPresetLabel(effective, select.current?.name)
    }
    val permissionHint = permissions?.let { select ->
        val effective = pendingPermission ?: select.currentValue
        val option = select.selectable.firstOrNull { it.value == effective }
        // The app's own words for the presets it owns, as in the permission sheet.
        permissionPresetDescription(effective, option?.name)
            ?: option?.description
            ?: panelPermissionDescription(effective)
    }
    val presetLabel = session.agentPreset?.let { agentPresetLabel(it, presets) }
    val presetSelectable = !subagentChild && session.blank

    PanelGroup {
        PanelRow(
            icon = FeatherIcons.Cpu,
            tone = PanelIconTone.Primary,
            title = stringResource(R.string.chat_model_label),
            subtitle = if (models != null && effortName == null) {
                stringResource(R.string.ink_panel_effort_default)
            } else {
                null
            },
            value = listOfNotNull(modelName, effortName).joinToString(" · ").ifEmpty { null }
                // Until the catalog arrives there is nothing to pick from, so the row says so.
                ?: if (models == null) stringResource(R.string.common_loading) else null,
            // A child runs on the model its parent gave it; `session/selectModel` resolves the
            // ordinary agent and is refused, so the row degrades to a fact. So does a row with no
            // catalog yet: its sheet would only say "Loading" for as long as the catalog is missing.
            onClick = if (subagentChild || models == null) null else onOpenModels,
        )
        if (permissions != null) {
            RowDivider()
            PanelRow(
                icon = Icons.Filled.Lock,
                tone = PanelIconTone.Tertiary,
                title = stringResource(R.string.permission_preset),
                subtitle = permissionHint,
                value = permissionValue,
                // `/permission` resolves the ordinary agent behind the session and is refused for a
                // child, which is why the row is inert there.
                onClick = if (subagentChild) null else onOpenPermission,
            )
        }
        if (presetLabel != null) {
            RowDivider()
            PanelRow(
                icon = FeatherIcons.Users,
                tone = PanelIconTone.Secondary,
                title = stringResource(R.string.details_preset_label),
                subtitle = if (presetSelectable) null else stringResource(R.string.presets_locked),
                value = presetLabel,
                onClick = if (presetSelectable) onOpenPresets else null,
            )
        }
    }
}

/** One 56dp row of a [PanelGroup]: icon, title, a secondary line and an optional value. */
@Composable
private fun PanelRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    value: String? = null,
    onClick: (() -> Unit)? = null,
    tone: PanelIconTone = PanelIconTone.Primary,
) {
    val colors = MaterialTheme.colorScheme
    val haptics = rememberDsHaptics()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .then(
                if (onClick != null) {
                    Modifier.clickable(role = Role.Button) {
                        haptics.tap()
                        onClick()
                    }
                } else {
                    Modifier
                },
            )
            .heightIn(min = 56.dp)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PanelIconBadge(icon, tone)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                title,
                style = MaterialTheme.typography.titleSmallEmphasized,
                color = if (onClick != null) colors.onSurface else colors.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle != null) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        value?.let {
            Surface(
                shape = CircleShape,
                color = colors.surfaceContainerHighest,
                modifier = Modifier.widthIn(max = 150.dp),
            ) {
                Text(
                    it,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                )
            }
        }
        if (onClick != null) {
            Icon(
                Icons.Filled.KeyboardArrowDown,
                contentDescription = null,
                modifier = Modifier.size(18.dp).graphicsLayer { rotationZ = -90f },
                tint = colors.onSurfaceVariant,
            )
        }
    }
}

// ---------------------------------------------------------------------------
// Activity
// ---------------------------------------------------------------------------

@Composable
private fun ActivityGroup(
    conversation: ConversationSnapshot,
    store: SessionStore,
    jobs: List<JobView>,
    jobControls: Boolean,
    subagents: List<SubagentListEntry>,
    subagentChild: Boolean,
    /** Plan mode as the host reports it, or null when the host has not said. */
    planObserved: Boolean?,
    /** The position the reader asked for and the host has not confirmed yet. */
    planPending: Boolean?,
    onOpenJob: (JobView) -> Unit,
    onOpenSubagent: (String) -> Unit,
    onStopJob: (JobView) -> Unit,
    onTogglePlan: (Boolean) -> Unit,
    onRemoveQueued: (QueueItem) -> Unit,
    onGoalFailed: (String?) -> Unit,
) {
    val goal = parseGoal(conversation.projections["goal"])
    val workflows = remember(conversation.nodes) { parseWorkflows(conversation.nodes) }
    PanelGroup {
        var any = false
        // Goal and plan mode are writes on the harness side (`goals/*`, `/plan`), and a child's
        // agent belongs to its parent, so they are facts-only rows for a subagent child.
        if (!subagentChild) {
            GoalRow(goal, store, onFailed = onGoalFailed)
            any = true
            if (planObserved != null) {
                RowDivider()
                PlanModeRow(
                    active = planSwitchChecked(planObserved, planPending),
                    busy = planPending != null,
                    onToggle = onTogglePlan,
                )
            }
        }
        if (any) RowDivider()
        JobsRow(jobs, jobControls, onOpenJob, onStopJob)
        RowDivider()
        SubagentsRow(subagents, onOpenSubagent)
        if (conversation.queue.isNotEmpty()) {
            RowDivider()
            QueueRow(conversation.queue, onRemoveQueued)
        }
        if (workflows.isNotEmpty()) {
            RowDivider()
            WorkflowRow(workflows)
        }
    }
}

/**
 * The row frame shared by the activity items.
 *
 * Tapping the row does whatever the row is for — expand for a list, toggle for the plan switch —
 * and the trailing chevron is what says a list is in there. [trailing] is for a control the row
 * itself owns; a switch placed there does not also fire [onClick] (the switch consumes the tap).
 */
@Composable
private fun ActivityRow(
    icon: ImageVector,
    iconTint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    tone: PanelIconTone = PanelIconTone.Primary,
    title: String,
    subtitle: String?,
    clickable: Boolean,
    expandable: Boolean = false,
    expanded: Boolean = false,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    content: (@Composable ColumnScope.() -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val haptics = rememberDsHaptics()
    val rotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = tween(200),
        label = "activityChevron",
    )
    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .then(
                    if (clickable && onClick != null) {
                        Modifier.clickable(role = Role.Button) {
                            haptics.tap()
                            onClick()
                        }
                    } else {
                        Modifier
                    },
                )
                .heightIn(min = 56.dp)
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            PanelIconBadge(icon, tone)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                // A row with nothing behind it reads as a fact, the way a model row that cannot be
                // changed does: quieter title, no chevron.
                val tappable = clickable && onClick != null
                Text(
                    title,
                    style = MaterialTheme.typography.titleSmallEmphasized,
                    color = if (tappable || trailing != null) colors.onSurface else colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (subtitle != null) {
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (tappable || trailing != null) colors.onSurfaceVariant else colors.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (trailing != null) trailing()
            if (expandable) {
                Icon(
                    Icons.Filled.KeyboardArrowDown,
                    contentDescription = stringResource(
                        if (expanded) R.string.ux_b_expanded else R.string.ux_b_collapsed,
                    ),
                    modifier = Modifier.size(18.dp).graphicsLayer { rotationZ = rotation },
                    tint = colors.onSurfaceVariant,
                )
            }
        }
        if (expandable && content != null) {
            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically(tween(200)) + fadeIn(tween(200)),
                exit = shrinkVertically(tween(200)) + fadeOut(tween(200)),
            ) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(start = 48.dp, end = 4.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) { content() }
            }
        }
    }
}

@Composable
private fun GoalRow(goal: GoalSnapshot?, store: SessionStore, onFailed: (String?) -> Unit) {
    val colors = MaterialTheme.colorScheme
    var expanded by remember(goal?.revision) { mutableStateOf(false) }
    val phase = goal?.phase?.let { goalPhaseLabel(it) }
    val meta = goal?.let { snapshot ->
        buildList {
            add(phase.orEmpty())
            if (snapshot.maxGoalRounds > 0) {
                add(stringResource(R.string.goal_max_rounds, snapshot.maxGoalRounds.toString()))
            }
        }.filter { it.isNotBlank() }.joinToString(" · ")
    }
    ActivityRow(
        icon = FeatherIcons.Target,
        iconTint = if (goal != null) colors.primary else colors.onSurfaceVariant,
        tone = PanelIconTone.Primary,
        title = stringResource(R.string.goal_title),
        subtitle = meta ?: stringResource(R.string.goal_none),
        clickable = goal != null,
        expandable = goal != null,
        expanded = expanded,
        onClick = if (goal != null) ({ expanded = !expanded }) else null,
    ) {
        if (goal != null) {
            Text(
                goal.objective,
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = GoalTextMaxHeight)
                    .verticalScroll(rememberScrollState()),
            )
            goal.blockedReason?.let {
                Text(
                    stringResource(R.string.goal_blocked_reason, it.message),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.tertiary,
                )
            }
            // The verbs sit right under the objective. They used to be a second collapsed bar
            // inside this row, so Pause, Edit and Clear were two taps down and read as missing.
            GoalActions(goal, store, onFailed = onFailed)
        }
    }
}

@Composable
private fun PlanModeRow(active: Boolean, busy: Boolean, onToggle: (Boolean) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val haptics = rememberDsHaptics()
    ActivityRow(
        icon = FeatherIcons.Map,
        tone = PanelIconTone.Secondary,
        title = stringResource(R.string.plan_mode_title),
        subtitle = stringResource(R.string.plan_mode_hint),
        clickable = !busy,
        trailing = {
            Switch(
                checked = active,
                enabled = !busy,
                onCheckedChange = {
                    haptics.toggle(it)
                    onToggle(it)
                },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = colors.onPrimary,
                    checkedTrackColor = colors.primary,
                    checkedBorderColor = colors.primary,
                    uncheckedThumbColor = colors.onSurfaceVariant,
                    uncheckedTrackColor = colors.outlineVariant,
                    uncheckedBorderColor = colors.outlineVariant,
                ),
                thumbContent = {
                    Icon(
                        if (active) Icons.Filled.Check else Icons.Filled.Close,
                        contentDescription = null,
                        modifier = Modifier.size(SwitchDefaults.IconSize),
                    )
                },
            )
        },
        // The whole row is the switch's target as well: a 56dp row is easier to hit than the
        // 52x32 control inside it, and either one reads as the same action.
        onClick = {
            haptics.toggle(!active)
            onToggle(!active)
        },
    )
}

@Composable
private fun JobsRow(
    jobs: List<JobView>,
    controls: Boolean,
    onOpen: (JobView) -> Unit,
    onStop: (JobView) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val running = jobs.count { it.finishedAt == null }
    var expanded by remember { mutableStateOf(false) }
    ActivityRow(
        icon = FeatherIcons.Cpu,
        tone = PanelIconTone.Tertiary,
        title = stringResource(R.string.jobs_title),
        subtitle = when {
            jobs.isEmpty() -> stringResource(R.string.jobs_empty)
            running > 0 -> stringResource(R.string.jobs_running)
            else -> jobs.size.toString()
        },
        clickable = jobs.isNotEmpty(),
        expandable = jobs.isNotEmpty(),
        expanded = expanded,
        onClick = if (jobs.isNotEmpty()) ({ expanded = !expanded }) else null,
        trailing = if (running > 0) {
            { Box(Modifier.size(8.dp).clip(CircleShape).background(colors.primary)) }
        } else {
            null
        },
    ) {
        // A running job's elapsed time has to be driven by a ticker; reading the clock inside a
        // composable that never recomposes leaves the timer frozen at its first value.
        var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
        LaunchedEffect(running > 0) {
            while (running > 0) {
                delay(1_000)
                now = System.currentTimeMillis()
            }
        }
        jobs.forEach { job ->
            Row(
                modifier = if (controls) {
                    Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.small)
                        .clickable(role = Role.Button) { onOpen(job) }
                } else {
                    Modifier.fillMaxWidth()
                },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(
                            when (job.status) {
                                JobStatus.RUNNING, JobStatus.STOPPING -> colors.primary
                                JobStatus.FAILED -> colors.error
                                else -> colors.onSurfaceVariant
                            },
                        ),
                )
                Column(Modifier.weight(1f)) {
                    Text(
                        job.label,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        (job.progress ?: job.detail)?.let { "${jobKindLabel(job.kind)} · $it" } ?: jobKindLabel(job.kind),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    formatDurationMs((job.finishedAt ?: now) - job.startedAt),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant,
                )
                if (controls && job.status == JobStatus.RUNNING) {
                    PanelIconButton(onClick = { onStop(job) }) {
                        Icon(
                            Icons.Filled.Stop,
                            contentDescription = stringResource(R.string.jobs_stop),
                            tint = colors.onSurfaceVariant,
                        )
                    }
                }
                // The row opens the job's output, so it says so the way the other openable rows do.
                if (controls) {
                    Icon(
                        Icons.Filled.KeyboardArrowDown,
                        contentDescription = stringResource(R.string.details_open_output),
                        modifier = Modifier.size(16.dp).graphicsLayer { rotationZ = -90f },
                        tint = colors.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun SubagentsRow(subagents: List<SubagentListEntry>, onOpen: (String) -> Unit) {
    val colors = MaterialTheme.colorScheme
    var expanded by remember { mutableStateOf(false) }
    val running = subagents.count { subagentRunning(it) }
    ActivityRow(
        icon = FeatherIcons.Users,
        tone = PanelIconTone.Primary,
        title = stringResource(R.string.subagents_title),
        subtitle = when {
            subagents.isEmpty() -> stringResource(R.string.subagents_empty)
            running > 0 -> stringResource(R.string.subagents_running)
            else -> subagents.size.toString()
        },
        clickable = subagents.isNotEmpty(),
        expandable = subagents.isNotEmpty(),
        expanded = expanded,
        onClick = if (subagents.isNotEmpty()) ({ expanded = !expanded }) else null,
        trailing = if (running > 0) {
            { Box(Modifier.size(8.dp).clip(CircleShape).background(colors.primary)) }
        } else {
            null
        },
    ) {
        subagents.forEach { entry ->
            val id = subagentId(entry)
            // Only a child with a transcript on this phone can be opened. An external one has no
            // local session to read, and a diagnostic is a note, so those rows are plain facts.
            val openable = id != null && subagentOpenable(entry)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.small)
                    .then(
                        if (openable && id != null) {
                            Modifier.clickable(role = Role.Button) { onOpen(id) }
                        } else {
                            Modifier
                        },
                    )
                    .padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    Modifier.size(30.dp).clip(CircleShape).background(colors.secondaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(FeatherIcons.Users, contentDescription = null, modifier = Modifier.size(16.dp), tint = colors.onSecondaryContainer)
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        subagentLabel(entry) ?: id.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        stringResource(
                            if (subagentRunning(entry)) R.string.subagents_running
                            else R.string.subagents_inactive,
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onSurfaceVariant,
                    )
                }
                if (openable) {
                    Icon(
                        Icons.Filled.KeyboardArrowDown,
                        contentDescription = stringResource(R.string.ink_panel_open_session),
                        modifier = Modifier.size(16.dp).graphicsLayer { rotationZ = -90f },
                        tint = colors.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun QueueRow(queue: List<QueueItem>, onRemove: (QueueItem) -> Unit) {
    val colors = MaterialTheme.colorScheme
    var expanded by remember { mutableStateOf(false) }
    ActivityRow(
        icon = FeatherIcons.List,
        tone = PanelIconTone.Tertiary,
        title = stringResource(R.string.chat_queue_title),
        subtitle = queue.size.toString(),
        clickable = true,
        expandable = true,
        expanded = expanded,
        onClick = { expanded = !expanded },
    ) {
        queue.forEach { item ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        item.previewText,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(item.placement, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                }
                TextButton(onClick = { onRemove(item) }) {
                    Text(stringResource(R.string.common_remove))
                }
            }
        }
    }
}

@Composable
private fun WorkflowRow(workflows: List<WorkflowView>) {
    val colors = MaterialTheme.colorScheme
    var expanded by remember { mutableStateOf(false) }
    ActivityRow(
        icon = FeatherIcons.Activity,
        tone = PanelIconTone.Secondary,
        title = stringResource(R.string.workflow_title),
        subtitle = workflows.size.toString(),
        clickable = true,
        expandable = true,
        expanded = expanded,
        onClick = { expanded = !expanded },
    ) {
        workflows.forEach { workflow ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        workflow.name,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        stringResource(R.string.workflow_members, workflow.members),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onSurfaceVariant,
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = if (workflow.status == WorkflowStatus.Failed) colors.tertiaryContainer else colors.secondaryContainer,
                ) {
                    Text(
                        stringResource(
                            when (workflow.status) {
                                WorkflowStatus.Running -> R.string.workflow_running
                                WorkflowStatus.Completed -> R.string.workflow_completed
                                WorkflowStatus.Failed -> R.string.workflow_failed
                            },
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (workflow.status == WorkflowStatus.Failed) colors.onTertiaryContainer else colors.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Host
// ---------------------------------------------------------------------------

@Composable
private fun HostCard(hostInfo: HostDescription?, host: HostConfig?, models: SessionModelsValue?) {
    val colors = MaterialTheme.colorScheme
    val builtInVersion = rememberBuiltInHarnessVersion()
    val protocolVersion = if (host?.isLoopback == true) builtInVersion ?: DshCore.PROTOCOL_BASELINE else DshCore.PROTOCOL_BASELINE
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = colors.surfaceBright),
        shape = RoundedCornerShape(22.dp),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PanelIconBadge(FeatherIcons.Server, PanelIconTone.Secondary)
            Spacer(Modifier.width(10.dp))
            Text(
                host?.name ?: stringResource(R.string.details_section_host),
                style = MaterialTheme.typography.titleSmallEmphasized,
                color = colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            host?.let {
                Text(
                    technicalDisplay(it.displayAddress),
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        hostInfo?.home?.takeIf { it.isNotBlank() }?.let { home ->
            Text(
                stringResource(R.string.connect_harness_home, technicalDisplay(home)),
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                color = colors.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            stringResource(R.string.connect_protocol_baseline, protocolVersion),
            style = MaterialTheme.typography.labelSmall,
            color = colors.onSurfaceVariant,
        )
        // The model the host is serving is a host fact too: it says what the next session will run.
        modelDisplayName(models)?.let { name ->
            Text(name, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        }
    }
}

@Composable
private fun AutomationsCard(onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val haptics = rememberDsHaptics()
    Surface(
        onClick = {
            haptics.tap()
            onClick()
        },
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = colors.surfaceBright,
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            PanelIconBadge(FeatherIcons.Zap, PanelIconTone.Tertiary)
            Text(
                stringResource(R.string.harness_automations),
                style = MaterialTheme.typography.titleSmallEmphasized,
                color = colors.onSurface,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Icon(
                Icons.Filled.KeyboardArrowDown,
                contentDescription = null,
                modifier = Modifier.size(18.dp).graphicsLayer { rotationZ = -90f },
                tint = colors.onSurfaceVariant,
            )
        }
    }
}

// ---------------------------------------------------------------------------
// Presentation helpers
// ---------------------------------------------------------------------------

/** The selected model's display name, looked up in the catalog; falls back to the wire id. */
@Composable
private fun modelDisplayName(models: SessionModelsValue?): String? {
    val current = models?.current ?: return null
    val group = models.groups.firstOrNull { it.id == current.provider }
    return group?.models?.firstOrNull { it.id == current.model }?.name
        ?: current.model.takeIf { it.isNotBlank() }
}

/** The effort name shown beside the model, in the model's own wording, or null when it has none. */
@Composable
private fun effortDisplayName(models: SessionModelsValue?): String? {
    val current = models?.current ?: return null
    val group = models.groups.firstOrNull { it.id == current.provider } ?: return current.reasoningEffort
    val model = group.models.firstOrNull { it.id == current.model } ?: return current.reasoningEffort
    // As in the picker and the top-bar chip: an explicit effort wins, and a selection that carries
    // none falls back to the model's adapter default instead of reading as "no tier".
    val effort = current.reasoningEffort ?: model.reasoning?.defaultEffort ?: return null
    return model.reasoning?.efforts?.firstOrNull { it.id == effort }?.name ?: effort
}

/** A short description for a preset the harness did not describe itself. */
@Composable
private fun panelPermissionDescription(value: String): String? = when (value) {
    "read-only", "read", "readonly" -> stringResource(R.string.ink_panel_permission_readonly_desc)
    FULL_ACCESS_PRESET -> stringResource(R.string.ink_panel_permission_full_desc)
    "workspace-write", "workspace", "write" -> stringResource(R.string.ink_panel_permission_workspace_desc)
    else -> null
}

// ---------------------------------------------------------------------------
// Parsing helpers local to the panel
// ---------------------------------------------------------------------------

/** Plan mode: the projection when present, otherwise the last `plan/mode` event seen. */
private fun parsePlanActive(conversation: ConversationSnapshot): Boolean? {
    val fromProjection = conversation.projections["plan"]?.let { element ->
        runCatching {
            val obj = element as? JsonObject ?: return@runCatching null
            obj["active"]?.jsonPrimitive?.booleanOrNull
                ?: obj["active"]?.jsonPrimitive?.contentOrNull?.toBooleanStrictOrNull()
        }.getOrNull()
    }
    return fromProjection
        ?: conversation.nodes.filterIsInstance<PlanModeNode>().lastOrNull()?.active
}

internal enum class WorkflowStatus { Running, Completed, Failed }

internal data class WorkflowView(
    val runId: String,
    val name: String,
    val status: WorkflowStatus,
    val members: Int,
)

private class WorkflowBuilder(val runId: String) {
    var name: String = ""
    val memberSeqs = mutableSetOf<String>()
    var status: WorkflowStatus? = null
    var failed = false
}

/** Fold the workflow event family into one row per run. */
internal fun parseWorkflows(nodes: List<ChatNode>): List<WorkflowView> {
    val builders = linkedMapOf<String, WorkflowBuilder>()
    for (node in nodes) {
        if (node !is WorkflowNode) continue
        val data = node.data as? JsonObject ?: continue
        val runId = data["runId"].asString() ?: continue
        val builder = builders.getOrPut(runId) { WorkflowBuilder(runId) }
        when (node.kind) {
            "tool-workflow/run-start" -> data["name"].asString()?.let { builder.name = it }
            "tool-workflow/agent-start" -> data["seq"].asString()?.let { builder.memberSeqs.add(it) }
            "tool-workflow/agent-end" -> {
                val outcome = data["outcome"].asString()
                if (outcome == "failed" || outcome == "cancelled") builder.failed = true
            }
            "tool-workflow/run-end" -> {
                val stop = data["stopReason"].asString()
                builder.status = if (stop == "completed") WorkflowStatus.Completed else WorkflowStatus.Failed
            }
        }
    }
    return builders.values.map { builder ->
        WorkflowView(
            runId = builder.runId,
            name = builder.name.ifBlank { builder.runId },
            status = builder.status ?: if (builder.failed) WorkflowStatus.Failed else WorkflowStatus.Running,
            members = builder.memberSeqs.size,
        )
    }
}
