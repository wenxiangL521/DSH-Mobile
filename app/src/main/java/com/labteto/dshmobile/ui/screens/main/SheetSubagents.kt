@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.labteto.dshmobile.ui.screens.main

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.labteto.dshmobile.R
import com.labteto.dshmobile.core.session.ConversationSnapshot
import com.labteto.dshmobile.core.wire.dto.SubagentListEntry
import com.labteto.dshmobile.data.SessionStore
import com.labteto.dshmobile.ui.components.EmptyHero
import com.labteto.dshmobile.ui.components.FeatherIcons
import com.labteto.dshmobile.ui.components.LocalFileOpener
import com.labteto.dshmobile.ui.components.MascotMark
import com.labteto.dshmobile.ui.components.MascotState
import com.labteto.dshmobile.ui.components.rememberDsHaptics
import com.labteto.dshmobile.ui.media.LocalAttachmentScope
import kotlinx.coroutines.launch

/** The subagent catalog, with the selected child's transcript inline. */
@Composable
internal fun SubagentsSheet(
    store: SessionStore,
    entries: List<SubagentListEntry>,
    conversation: ConversationSnapshot?,
    mode: String?,
    workStepDisplay: com.labteto.dshmobile.connection.WorkStepDisplay,
    onDismiss: () -> Unit,
) {
    DisposableEffect(store) { onDispose { store.closeSubagentTranscript() } }
    var childPanel by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val scheme = MaterialTheme.colorScheme
    val haptics = rememberDsHaptics()
    val childId = conversation?.sessionId
    val connection by store.connectionState.collectAsStateWithLifecycle()
    LaunchedEffect(connection.phase) {
        if (connection.phase == com.labteto.dshmobile.connection.ConnectionPhase.CONNECTED && childId != null) {
            store.openSubagentTranscript(childId)
        }
    }
    var draft by remember(childId) { mutableStateOf("") }
    var sending by remember(childId) { mutableStateOf(false) }
    var delivery by remember(childId) { mutableStateOf("queue") }
    val queueOperation = remember(childId) { androidx.compose.runtime.mutableStateOf(false) }
    val childRunning = entries
        .firstOrNull { subagentId(it) == childId }
        ?.let { subagentRunning(it) } == true
    fun sendChild() {
        val text = draft
        val id = childId
        if (text.isBlank() || id == null || sending || queueOperation.value) return
        sending = true
        scope.launch {
            try {
                if (store.promptSubagent(id, text, promptDelivery(delivery, childRunning)) && draft == text) draft = ""
            } finally {
                sending = false
            }
        }
    }
    val queues by store.sessionQueues.collectAsStateWithLifecycle()
    val selectedInList = entries.any { subagentId(it) == childId }

    if (childPanel && childId != null) {
        WorkspacePanels(
            store,
            store.panels.get(ComposerKey(store.activeHostKey.orEmpty(), childId)),
            onDismiss = { childPanel = false },
        )
        return
    }

    MainModalSheet(
        title = stringResource(R.string.subagents_title),
        subtitle = entries.size.takeIf { it > 0 }?.toString(),
        onDismiss = onDismiss,
    ) {
        Column(
            modifier = Modifier
                .heightIn(max = 560.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (entries.isEmpty()) {
                EmptyHero(
                    headline = stringResource(R.string.subagents_empty),
                    subtitle = null,
                )
            }
            entries.forEach { entry ->
                val id = subagentId(entry)
                val selected = id != null && id == childId
                SubagentCard(
                    entry = entry,
                    selected = selected,
                    onClick = {
                        if (id != null) {
                            haptics.selection()
                            scope.launch { store.openSubagentTranscript(id) }
                        }
                    },
                ) {
                    if (selected && conversation != null) {
                        ChildBody(
                            child = conversation,
                            store = store,
                            mode = mode,
                            workStepDisplay = workStepDisplay,
                            running = childRunning,
                            draft = draft,
                            onDraftChange = { draft = it },
                            sending = sending,
                            delivery = delivery,
                            onDeliveryChange = {
                                haptics.selection()
                                delivery = it
                            },
                            queueOperation = queueOperation,
                            queues = queues[conversation.sessionId].orEmpty(),
                            sendChild = {
                                haptics.confirm()
                                sendChild()
                            },
                            onOpenWorkspace = { childPanel = true },
                            onInterrupt = {
                                childId?.let { cid -> scope.launch { store.interruptSubagent(cid) } }
                            },
                        )
                    }
                }
            }
            if (conversation != null && !selectedInList) {
                Column(Modifier.padding(top = 12.dp)) {
                    ChildBody(
                        child = conversation,
                        store = store,
                        mode = mode,
                        workStepDisplay = workStepDisplay,
                        running = childRunning,
                        draft = draft,
                        onDraftChange = { draft = it },
                        sending = sending,
                        delivery = delivery,
                        onDeliveryChange = {
                            haptics.selection()
                            delivery = it
                        },
                        queueOperation = queueOperation,
                        queues = queues[conversation.sessionId].orEmpty(),
                        sendChild = {
                            haptics.confirm()
                            sendChild()
                        },
                        onOpenWorkspace = { childPanel = true },
                        onInterrupt = {
                            childId?.let { cid -> scope.launch { store.interruptSubagent(cid) } }
                        },
                    )
                }
            }
        }
    }
}

/** One child as a card: mascot avatar, name, state line, mode tag, and the accordion chevron. */
@Composable
private fun SubagentCard(
    entry: SubagentListEntry,
    selected: Boolean,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val running = subagentRunning(entry)
    val rotation by animateFloatAsState(
        targetValue = if (selected) 180f else 0f,
        animationSpec = tween(200),
        label = "subagentChevron",
    )
    val modeLabel = when (entry) {
        is SubagentListEntry.ChildOneShot -> stringResource(R.string.subagents_oneshot)
        is SubagentListEntry.ChildExternal -> stringResource(R.string.alpha2_external)
        is SubagentListEntry.ChildContinuable -> stringResource(R.string.subagents_continuable)
        else -> null
    }
    val external = !subagentOpenable(entry)
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = scheme.surfaceContainerLow,
        border = BorderStroke(1.dp, if (selected) scheme.primary else scheme.outlineVariant),
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = !external, role = Role.Button, onClick = onClick)
                    .heightIn(min = 64.dp)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                MascotMark(
                    size = 30.dp,
                    state = if (running) MascotState.Working else MascotState.Idle,
                )
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        subagentLabel(entry) ?: subagentId(entry).orEmpty(),
                        style = MaterialTheme.typography.titleMedium,
                        color = scheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        stringResource(if (running) R.string.subagents_running else R.string.subagents_inactive),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (running) scheme.primary else scheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
                modeLabel?.let {
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = scheme.surfaceContainerHighest,
                    ) {
                        Text(
                            it,
                            style = MaterialTheme.typography.labelSmall,
                            color = scheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                }
                if (!external) {
                    Icon(
                        Icons.Filled.KeyboardArrowDown,
                        contentDescription = stringResource(if (selected) R.string.ux_b_expanded else R.string.ux_b_collapsed),
                        tint = scheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp).graphicsLayer { rotationZ = rotation },
                    )
                }
            }
            AnimatedVisibility(
                visible = selected,
                enter = expandVertically(tween(220)) + fadeIn(tween(180)),
                exit = shrinkVertically(tween(220)) + fadeOut(tween(120)),
            ) {
                Column(Modifier.padding(bottom = 12.dp)) { content() }
            }
        }
    }
}

/** The opened child: transcript, delivery choice, follow-up composer and its queue. */
@Composable
private fun ChildBody(
    child: ConversationSnapshot,
    store: SessionStore,
    mode: String?,
    workStepDisplay: com.labteto.dshmobile.connection.WorkStepDisplay,
    running: Boolean,
    draft: String,
    onDraftChange: (String) -> Unit,
    sending: Boolean,
    delivery: String,
    onDeliveryChange: (String) -> Unit,
    queueOperation: androidx.compose.runtime.MutableState<Boolean>,
    queues: List<com.labteto.dshmobile.core.session.QueueItem>,
    sendChild: () -> Unit,
    onOpenWorkspace: () -> Unit,
    onInterrupt: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val childId = child.sessionId
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (child.nodes.isEmpty()) {
            Text(
                stringResource(R.string.common_loading),
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant,
            )
        } else {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                color = scheme.surfaceContainerLowest,
                border = BorderStroke(1.dp, scheme.outlineVariant),
            ) {
                Column(
                    Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    CompositionLocalProvider(
                        LocalAttachmentScope provides (store.activeHostKey.orEmpty() to child.sessionId),
                        LocalFileOpener provides { path ->
                            store.panels.get(ComposerKey(store.activeHostKey.orEmpty(), child.sessionId)).open(path)
                            onOpenWorkspace()
                        },
                    ) {
                        val policy = workStepPolicyFor(workStepDisplay)
                        val taps = remember(childId, workStepDisplay) { RowDisclosureMemory() }
                        val openFrom = remember(child.nodes, policy) {
                            if (policy.rowsStartOpen) {
                                child.nodes.filterIsInstance<com.labteto.dshmobile.core.session.ToolCallNode>()
                                    .takeLast(CHILD_OPEN_ROWS).firstOrNull()?.seq ?: Long.MAX_VALUE
                            } else Long.MIN_VALUE
                        }
                        val childContext = ChatNodeContext(
                            child.nodes,
                            child.running,
                            null,
                            onOpenSubagent = {},
                            onBranchFrom = {},
                            onFeedback = { _, _ -> },
                            presentation = WorkStepPresentation(policy, taps, openFrom),
                        )
                        child.nodes.forEach { node -> ChatNodeItem(node, childContext) }
                    }
                }
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (mode == "continuable") {
                val options = listOf(
                    "queue" to stringResource(R.string.chat_queue_placement_queued),
                    "steer" to stringResource(R.string.chat_queue_placement_steering),
                )
                SingleChoiceSegmentedButtonRow {
                    options.forEachIndexed { index, (key, label) ->
                        SegmentedButton(
                            selected = delivery == key,
                            onClick = { onDeliveryChange(key) },
                            enabled = !sending && !queueOperation.value,
                            shape = SegmentedButtonDefaults.itemShape(index = index, count = options.size),
                            label = { Text(label, maxLines = 1) },
                        )
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            OutlinedButton(onClick = onOpenWorkspace) {
                Icon(FeatherIcons.Folder, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.panel_workspace))
            }
        }
        if (mode == "continuable" && delivery == "steer" && !running) {
            Text(
                stringResource(R.string.chat_composer_steer_idle),
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant,
            )
        }
        if (mode == "continuable") {
            QueueDock(
                queues,
                store,
                sessionId = childId,
                running = running,
                blocked = sending,
                operationState = queueOperation,
            )
            FollowUpComposer(
                draft = draft,
                onDraftChange = onDraftChange,
                placeholder = stringResource(R.string.ink_panel_subagent_followup),
                enabled = !sending && !queueOperation.value,
                running = running,
                onSend = sendChild,
                onInterrupt = onInterrupt,
            )
        } else {
            Text(
                stringResource(R.string.subagents_readonly),
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant,
            )
        }
    }
}

/** The follow-up box of the child transcript. */
@Composable
private fun FollowUpComposer(
    draft: String,
    onDraftChange: (String) -> Unit,
    placeholder: String,
    enabled: Boolean,
    running: Boolean,
    onSend: () -> Unit,
    onInterrupt: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val haptics = rememberDsHaptics()
    val canSend = draft.isNotBlank() && enabled
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = scheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, scheme.outlineVariant),
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = draft,
                onValueChange = onDraftChange,
                enabled = enabled,
                modifier = Modifier
                    .weight(1f)
                    .onPreviewKeyEvent { event ->
                        if (event.key == Key.Enter && (event.isCtrlPressed || event.isMetaPressed)) {
                            if (event.type == KeyEventType.KeyUp) onSend()
                            true
                        } else {
                            false
                        }
                    },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { onSend() }),
                placeholder = { Text(placeholder, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant) },
                textStyle = MaterialTheme.typography.bodyMedium,
                shape = MaterialTheme.shapes.large,
            )
            if (running) {
                OutlinedButton(
                    onClick = {
                        haptics.reject()
                        onInterrupt()
                    },
                    enabled = enabled,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = scheme.error),
                ) {
                    Text(stringResource(R.string.subagents_interrupt))
                }
            }
            SendDisc(enabled = canSend, onClick = onSend)
        }
    }
}

@Composable
private fun SendDisc(enabled: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val haptics = rememberDsHaptics()
    FilledIconButton(
        onClick = {
            haptics.confirm()
            onClick()
        },
        enabled = enabled,
        modifier = Modifier.size(44.dp),
        colors = IconButtonDefaults.filledIconButtonColors(
            containerColor = scheme.primary,
            contentColor = scheme.onPrimary,
        ),
    ) {
        Icon(
            Icons.Filled.ArrowUpward,
            contentDescription = stringResource(R.string.chat_composer_send),
            modifier = Modifier.size(20.dp),
        )
    }
}
