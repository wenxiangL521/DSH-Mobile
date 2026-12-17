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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.HourglassEmpty
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.labteto.dshmobile.R
import com.labteto.dshmobile.core.session.ConversationSnapshot
import com.labteto.dshmobile.core.team.AGENT_TEAM_PROJECTION
import com.labteto.dshmobile.core.team.AgentTeam
import com.labteto.dshmobile.core.team.TeamMemberRow
import com.labteto.dshmobile.core.team.TeamMemberStatus
import com.labteto.dshmobile.core.team.TeamRole
import com.labteto.dshmobile.core.team.TeamTask
import com.labteto.dshmobile.core.team.TeamTaskGroup
import com.labteto.dshmobile.core.team.groupTeamTasks
import com.labteto.dshmobile.core.team.parseAgentTeam
import com.labteto.dshmobile.core.team.teamMemberOwns
import com.labteto.dshmobile.core.team.teamTaskOwnerFallback
import com.labteto.dshmobile.core.team.withCatalogRoster
import com.labteto.dshmobile.core.team.teamMemberRows
import com.labteto.dshmobile.core.team.teamTaskBlockers
import com.labteto.dshmobile.core.team.teamTaskGroup
import com.labteto.dshmobile.core.team.teamTaskSectionStartsCollapsed
import com.labteto.dshmobile.core.team.teamTaskWaitingOn
import com.labteto.dshmobile.core.team.teamWriteOverlapTaskId
import com.labteto.dshmobile.core.wire.dto.SubagentListEntry
import com.labteto.dshmobile.ui.components.EmptyHero
import com.labteto.dshmobile.ui.components.StateDot
import com.labteto.dshmobile.ui.components.StateDotState
import com.labteto.dshmobile.ui.components.rememberDsHaptics

@Composable
internal fun rememberAgentTeam(
    conversation: ConversationSnapshot?,
    isChild: Boolean,
    leadId: String?,
    subagents: List<SubagentListEntry>,
): AgentTeam? {
    val raw = conversation?.projections?.get(AGENT_TEAM_PROJECTION)
    return remember(raw, isChild, leadId, subagents) {
        if (isChild) null else parseAgentTeam(raw)?.withCatalogRoster(leadId, subagents)
    }
}

@Composable
internal fun rememberTeamRows(
    team: AgentTeam,
    leadId: String?,
    leadRunning: Boolean,
    subagents: List<SubagentListEntry>,
): List<TeamMemberRow> = remember(team, leadId, leadRunning, subagents) {
    val children = subagents.filterIsInstance<SubagentListEntry.ChildContinuable>()
    val running = children.filter { subagentRunning(it) }.map { it.id }.toSet()
    teamMemberRows(
        team = team,
        currentSessionId = leadId,
        running = { id -> if (id == leadId) leadRunning else id in running },
        continuableLabels = children.associate { it.id to it.label },
    )
}

private const val TAB_MEMBERS = "members"
private const val TAB_TASKS = "tasks"

/** The team sheet: members and the shared task board, one at a time under a segmented control. */
@Composable
internal fun AgentTeamSheet(
    team: AgentTeam,
    rows: List<TeamMemberRow>,
    onOpenTeammate: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    var tab by rememberSaveable { mutableStateOf(if (team.tasks.isNotEmpty()) TAB_TASKS else TAB_MEMBERS) }
    MainModalSheet(
        title = stringResource(R.string.team_title),
        onDismiss = onDismiss,
        trailing = {
            Surface(
                shape = MaterialTheme.shapes.small,
                color = scheme.primaryContainer,
            ) {
                Text(
                    stringResource(R.string.team_beta_badge),
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
        },
    ) {
        Column(
            modifier = Modifier
                .heightIn(max = 560.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            team.failure?.let { TeamFailureNote(it) }
            val tabs = listOf(
                TAB_MEMBERS to stringResource(R.string.team_tab_members, team.members.size),
                TAB_TASKS to stringResource(R.string.team_tab_tasks, team.tasks.size),
            )
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                tabs.forEachIndexed { index, (key, label) ->
                    SegmentedButton(
                        selected = tab == key,
                        onClick = { tab = key },
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = tabs.size),
                        label = { Text(label, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                    )
                }
            }
            when (tab) {
                TAB_MEMBERS -> MembersTab(team, rows, onOpenTeammate)
                else -> TasksTab(team, rows, onOpenTeammate)
            }
            Text(
                stringResource(R.string.team_read_only_note),
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

/** A rejected persisted Team record: the host keeps showing the last valid roster and tasks. */
@Composable
private fun TeamFailureNote(message: String) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = scheme.errorContainer,
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(Icons.Outlined.ErrorOutline, contentDescription = null, tint = scheme.error, modifier = Modifier.size(18.dp))
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(stringResource(R.string.team_failure), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurface)
                Text(technicalDisplay(message), style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun MembersTab(team: AgentTeam, rows: List<TeamMemberRow>, onOpenTeammate: (String) -> Unit) {
    val haptics = rememberDsHaptics()
    rows.forEach { row ->
        MemberCard(row) {
            haptics.selection()
            onOpenTeammate(row.member.id)
        }
    }
    if (team.teammates.isEmpty()) {
        EmptyHero(
            headline = stringResource(R.string.team_members_empty_title),
            subtitle = stringResource(R.string.team_members_empty_body),
        )
    }
}

@Composable
private fun MemberStatusIcon(status: TeamMemberStatus) {
    val scheme = MaterialTheme.colorScheme
    Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
        when (status) {
            TeamMemberStatus.RUNNING -> StateDot(StateDotState.Running, size = 12.dp)
            TeamMemberStatus.INACTIVE -> Icon(Icons.Outlined.Person, null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
            TeamMemberStatus.PROVISIONING -> Icon(Icons.Outlined.HourglassEmpty, null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
            TeamMemberStatus.FAILED -> Icon(Icons.Outlined.ErrorOutline, null, tint = scheme.error, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun memberStatusLabel(status: TeamMemberStatus): String = stringResource(
    when (status) {
        TeamMemberStatus.RUNNING -> R.string.team_member_running
        TeamMemberStatus.INACTIVE -> R.string.team_member_idle
        TeamMemberStatus.PROVISIONING -> R.string.team_member_starting
        TeamMemberStatus.FAILED -> R.string.team_member_failed
    },
)

@Composable
private fun memberName(row: TeamMemberRow): String =
    if (row.member.role == TeamRole.LEAD) stringResource(R.string.team_lead) else technicalDisplay(row.member.name)

@Composable
private fun MemberCard(row: TeamMemberRow, onOpen: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val openLabel = stringResource(R.string.team_open_chat)
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = scheme.surfaceContainerLow,
        border = BorderStroke(1.dp, scheme.outlineVariant),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(enabled = row.openable, role = Role.Button, onClickLabel = openLabel, onClick = onOpen)
                .heightIn(min = 64.dp)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            MemberStatusIcon(row.status)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        memberName(row),
                        style = MaterialTheme.typography.titleMedium,
                        color = scheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (row.isCurrent) {
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = scheme.secondaryContainer,
                        ) {
                            Text(
                                stringResource(R.string.team_this_chat),
                                style = MaterialTheme.typography.labelSmall,
                                color = scheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
                val status = memberStatusLabel(row.status)
                Text(
                    if (row.openTasks > 0) stringResource(R.string.team_member_status_tasks, status, row.openTasks) else status,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (row.status == TeamMemberStatus.RUNNING) scheme.primary else scheme.onSurfaceVariant,
                )
                row.description?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 3, overflow = TextOverflow.Ellipsis)
                }
                row.member.error?.let {
                    Text(technicalDisplay(it), style = MaterialTheme.typography.labelSmall, color = scheme.error, maxLines = 4, overflow = TextOverflow.Ellipsis)
                }
            }
            if (row.openable) {
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = scheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
private fun TasksTab(team: AgentTeam, rows: List<TeamMemberRow>, onOpenTeammate: (String) -> Unit) {
    if (team.tasks.isEmpty()) {
        EmptyHero(
            headline = stringResource(R.string.team_tasks_empty_title),
            subtitle = stringResource(R.string.team_tasks_empty_body),
        )
        return
    }
    val collapsed = remember { mutableStateMapOf<TeamTaskGroup, Boolean>() }
    var openTask by rememberSaveable { mutableStateOf<String?>(null) }
    val haptics = rememberDsHaptics()
    groupTeamTasks(team.tasks).forEach { section ->
        val isCollapsed = collapsed[section.group] ?: teamTaskSectionStartsCollapsed(section.group)
        TaskSectionHeader(section.group, section.tasks.size, expanded = !isCollapsed) {
            haptics.selection()
            collapsed[section.group] = !isCollapsed
        }
        AnimatedVisibility(
            visible = !isCollapsed,
            enter = expandVertically(tween(220)) + fadeIn(tween(180)),
            exit = shrinkVertically(tween(220)) + fadeOut(tween(120)),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                section.tasks.forEach { task ->
                    TaskCard(
                        task = task,
                        team = team,
                        rows = rows,
                        expanded = openTask == task.id,
                        onToggle = {
                            haptics.selection()
                            openTask = if (openTask == task.id) null else task.id
                        },
                        onOpenTeammate = onOpenTeammate,
                    )
                }
            }
        }
    }
}

@Composable
private fun taskGroupLabel(group: TeamTaskGroup): String = stringResource(
    when (group) {
        TeamTaskGroup.IN_PROGRESS -> R.string.team_group_in_progress
        TeamTaskGroup.READY -> R.string.team_group_ready
        TeamTaskGroup.BLOCKED -> R.string.team_group_waiting
        TeamTaskGroup.OTHER -> R.string.team_group_other
        TeamTaskGroup.COMPLETED -> R.string.team_group_done
    },
)

@Composable
private fun TaskStateIcon(group: TeamTaskGroup, size: androidx.compose.ui.unit.Dp = 20.dp) {
    val scheme = MaterialTheme.colorScheme
    Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
        when (group) {
            TeamTaskGroup.IN_PROGRESS -> StateDot(StateDotState.Running, size = 12.dp)
            else -> {
                val (icon, tint) = taskIcon(group, scheme.onSurfaceVariant, scheme.tertiary, scheme.primary)
                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(size))
            }
        }
    }
}

private fun taskIcon(group: TeamTaskGroup, idle: Color, warn: Color, done: Color): Pair<ImageVector, Color> = when (group) {
    TeamTaskGroup.READY -> Icons.Outlined.RadioButtonUnchecked to idle
    TeamTaskGroup.BLOCKED -> Icons.Outlined.HourglassEmpty to warn
    TeamTaskGroup.COMPLETED -> Icons.Outlined.CheckCircle to done
    TeamTaskGroup.OTHER, TeamTaskGroup.IN_PROGRESS -> Icons.AutoMirrored.Outlined.HelpOutline to idle
}

@Composable
private fun TaskSectionHeader(group: TeamTaskGroup, count: Int, expanded: Boolean, onToggle: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val rotation by animateFloatAsState(if (expanded) 180f else 0f, tween(200), label = "teamSectionChevron")
    val stateWord = stringResource(if (expanded) R.string.ux_b_expanded else R.string.ux_b_collapsed)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(MaterialTheme.shapes.small)
            .clickable(role = Role.Button, onClick = onToggle)
            .semantics(mergeDescendants = true) {
                heading()
                stateDescription = stateWord
            }
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        TaskStateIcon(group, size = 18.dp)
        Text(
            taskGroupLabel(group),
            style = MaterialTheme.typography.titleSmall,
            color = scheme.onSurfaceVariant,
            modifier = Modifier.weight(1f, fill = false),
        )
        Surface(
            shape = MaterialTheme.shapes.small,
            color = scheme.surfaceContainerHighest,
        ) {
            Text(
                count.toString(),
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
            )
        }
        Box(Modifier.weight(1f))
        Icon(
            Icons.Filled.KeyboardArrowDown,
            contentDescription = null,
            tint = scheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp).graphicsLayer { rotationZ = rotation },
        )
    }
}

@Composable
private fun TaskCard(
    task: TeamTask,
    team: AgentTeam,
    rows: List<TeamMemberRow>,
    expanded: Boolean,
    onToggle: () -> Unit,
    onOpenTeammate: (String) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val group = teamTaskGroup(task)
    val owner = rows.firstOrNull { teamMemberOwns(it.member, task) }
    val ownerLabel = owner?.let { memberName(it) } ?: teamTaskOwnerFallback(task)?.let { technicalDisplay(it) }
    val waitingOn = teamTaskWaitingOn(task, team.tasks)
    val rotation by animateFloatAsState(if (expanded) 180f else 0f, tween(200), label = "teamTaskChevron")
    val stateWord = stringResource(if (expanded) R.string.ux_b_expanded else R.string.ux_b_collapsed)
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = scheme.surfaceContainerLow,
        border = BorderStroke(1.dp, if (expanded) scheme.primary else scheme.outlineVariant),
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(role = Role.Button, onClick = onToggle)
                    .semantics { stateDescription = stateWord }
                    .heightIn(min = 56.dp)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                TaskStateIcon(group)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        task.subject.ifBlank { technicalDisplay(task.id) },
                        style = MaterialTheme.typography.titleMedium,
                        color = scheme.onSurface,
                        maxLines = if (expanded) Int.MAX_VALUE else 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        stringResource(
                            R.string.team_task_state_line,
                            taskGroupLabel(group),
                            ownerLabel ?: stringResource(R.string.team_task_unassigned),
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                    if (waitingOn.isNotEmpty()) {
                        Text(
                            stringResource(
                                R.string.team_task_waiting_on,
                                waitingOn.joinToString(", ") { it.subject ?: technicalDisplay(it.id) },
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.tertiary,
                            maxLines = if (expanded) Int.MAX_VALUE else 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Icon(
                    Icons.Filled.KeyboardArrowDown,
                    contentDescription = null,
                    tint = scheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp).graphicsLayer { rotationZ = rotation },
                )
            }
            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically(tween(220)) + fadeIn(tween(180)),
                exit = shrinkVertically(tween(220)) + fadeOut(tween(120)),
            ) {
                TaskDetail(task, team, owner, onOpenTeammate)
            }
        }
    }
}

@Composable
private fun TaskDetail(task: TeamTask, team: AgentTeam, owner: TeamMemberRow?, onOpenTeammate: (String) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val haptics = rememberDsHaptics()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            task.description.ifBlank { stringResource(R.string.team_task_no_details) },
            style = MaterialTheme.typography.bodyMedium,
            color = if (task.description.isBlank()) scheme.onSurfaceVariant else scheme.onSurface,
        )
        val blockers = teamTaskBlockers(task, team.tasks)
        if (blockers.isNotEmpty()) {
            DetailLabel(stringResource(R.string.team_task_depends_on))
            blockers.forEach { blocker ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val (icon, tint) = taskIcon(
                        if (blocker.done) TeamTaskGroup.COMPLETED else TeamTaskGroup.BLOCKED,
                        scheme.onSurfaceVariant, scheme.tertiary, scheme.primary,
                    )
                    Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
                    Text(
                        stringResource(
                            if (blocker.done) R.string.team_task_dependency_done else R.string.team_task_dependency_open,
                            blocker.subject ?: technicalDisplay(blocker.id),
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
            }
        }
        if (task.writeScopes.isNotEmpty()) {
            DetailLabel(stringResource(R.string.team_task_files))
            Text(
                task.writeScopes.joinToString("\n") { technicalDisplay(it) },
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
        }
        task.writeScopeWarnings.forEach { warning ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Outlined.WarningAmber, contentDescription = null, tint = scheme.tertiary, modifier = Modifier.size(16.dp))
                val other = teamWriteOverlapTaskId(warning)
                val otherLabel = other?.let { id -> team.tasks.firstOrNull { it.id == id }?.subject?.takeIf { it.isNotBlank() } ?: technicalDisplay(id) }
                Text(
                    if (otherLabel != null) stringResource(R.string.team_task_overlap, otherLabel) else technicalDisplay(warning),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.tertiary,
                )
            }
        }
        Text(
            technicalDisplay(task.id),
            style = MaterialTheme.typography.labelSmall,
            color = scheme.onSurfaceVariant,
        )
        when {
            owner == null -> Unit
            owner.isCurrent -> Text(
                stringResource(R.string.team_task_in_this_chat),
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
            owner.openable -> OutlinedButton(
                onClick = {
                    haptics.tap()
                    onOpenTeammate(owner.member.id)
                },
            ) {
                Text(stringResource(R.string.team_task_open_owner, memberName(owner)))
            }
            else -> Unit
        }
    }
}

@Composable
private fun DetailLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 4.dp),
    )
}
