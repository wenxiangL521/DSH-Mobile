package com.labteto.dshmobile.ui.screens.main

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.labteto.dshmobile.R
import com.labteto.dshmobile.data.SessionRow
import com.labteto.dshmobile.data.SessionStore
import com.labteto.dshmobile.ui.components.EmptyHero
import com.labteto.dshmobile.ui.components.mascotPainter
import com.labteto.dshmobile.ui.components.relativeTime
import com.labteto.dshmobile.ui.components.rememberDsHaptics
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** The archive: every session the reader has put away, searchable, reachable only by restoring one. */
@Composable
internal fun ArchivedSessions(store: SessionStore) {
    val sessions by store.sessions.collectAsStateWithLifecycle()
    val archived by store.archivedSessionIds.collectAsStateWithLifecycle()
    val workspaces by store.workspaces.collectAsStateWithLifecycle()
    var query by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf<String?>(null) }
    var failed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val haptics = rememberDsHaptics()
    val scheme = MaterialTheme.colorScheme
    LaunchedEffect(store.activeHostKey, archived) { store.refreshSessions() }

    MainSheetSearch(query, { query = it }, stringResource(R.string.ink_files_archived_search))

    val rows = sessions
        .filter { it.sessionId in archived }
        .filter { query.isBlank() || it.title.orEmpty().contains(query, true) || it.cwd.orEmpty().contains(query, true) }
        .sortedByDescending { it.updatedAt }

    if (failed) {
        Text(stringResource(R.string.chatlist_restore_failed), style = MaterialTheme.typography.bodyMedium, color = scheme.error)
    }
    if (rows.isEmpty()) {
        EmptyHero(
            headline = stringResource(if (query.isBlank()) R.string.chatlist_archived_none else R.string.archived_empty),
            subtitle = null,
            showPreview = false,
        )
        return
    }

    Text(
        stringResource(R.string.archived_count, rows.size),
        style = MaterialTheme.typography.labelMedium,
        color = scheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 4.dp),
    )

    val locale = LocalConfiguration.current.locales[0]
    val groups = archiveGroups(
        rows = rows,
        locale = locale,
        thisWeek = stringResource(R.string.ink_files_this_week),
        thisMonth = stringResource(R.string.ink_files_this_month),
    )
    groups.forEach { group ->
        Text(
            group.label,
            style = MaterialTheme.typography.labelMedium,
            color = scheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 4.dp, top = 12.dp),
        )
        group.rows.forEachIndexed { index, row ->
            if (index > 0) HorizontalDivider(color = scheme.outlineVariant)
            ArchiveRow(
                session = row,
                folder = workspaces.firstOrNull { row.sessionId in it.sessionIds }?.title?.ifBlank { null }
                    ?: row.cwd?.let { basenameOf(it) },
                busy = busy == row.sessionId,
                enabled = busy == null,
                onRestore = {
                    busy = row.sessionId
                    failed = false
                    scope.launch {
                        try {
                            val restored = store.unarchiveSession(row.sessionId)
                            failed = !restored
                            if (restored) haptics.confirm() else haptics.reject()
                        } finally { busy = null }
                    }
                },
            )
        }
    }
}

@Composable
private fun ArchiveRow(
    session: SessionRow,
    folder: String?,
    busy: Boolean,
    enabled: Boolean,
    onRestore: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .padding(horizontal = 4.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        StaticMascot(30.dp)
        Column(Modifier.weight(1f)) {
            Text(
                session.title?.takeIf { it.isNotBlank() } ?: session.sessionId,
                style = MaterialTheme.typography.titleMedium,
                color = scheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                listOfNotNull(
                    relativeTime(session.updatedAt),
                    folder?.let { technicalDisplay(it) },
                ).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
            if (busy) {
                CircularProgressIndicator(Modifier.size(20.dp), color = scheme.primary, strokeWidth = 2.dp)
            } else {
                IconButton(onClick = onRestore, enabled = enabled) {
                    Icon(
                        Icons.Outlined.Restore,
                        contentDescription = stringResource(R.string.archived_restore),
                        tint = scheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

private data class ArchiveGroup(val label: String, val rows: List<SessionRow>)

private fun archiveGroups(
    rows: List<SessionRow>,
    locale: Locale,
    thisWeek: String,
    thisMonth: String,
): List<ArchiveGroup> {
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)
    val weekStart = today.minusDays(7)
    val monthFormatter = DateTimeFormatter.ofPattern("LLLL yyyy", locale)
    val groups = LinkedHashMap<String, MutableList<SessionRow>>()
    rows.forEach { row ->
        val date = runCatching { Instant.ofEpochMilli(row.updatedAt).atZone(zone).toLocalDate() }.getOrNull()
        val label = when {
            date == null -> thisMonth
            !date.isBefore(weekStart) && !date.isAfter(today) -> thisWeek
            YearMonth.from(date) == YearMonth.from(today) -> thisMonth
            else -> monthFormatter.format(date)
        }
        groups.getOrPut(label) { mutableListOf() }.add(row)
    }
    return groups.map { (label, entries) -> ArchiveGroup(label, entries) }
}

@Composable
private fun StaticMascot(size: androidx.compose.ui.unit.Dp) {
    val scheme = MaterialTheme.colorScheme
    Image(
        painter = mascotPainter(),
        contentDescription = null,
        colorFilter = ColorFilter.tint(scheme.onSurfaceVariant),
        modifier = Modifier.size(size * 0.82f).alpha(0.8f),
    )
}

private fun basenameOf(path: String): String =
    path.trimEnd('/', '\\').substringAfterLast('/').substringAfterLast('\\').ifBlank { path }
