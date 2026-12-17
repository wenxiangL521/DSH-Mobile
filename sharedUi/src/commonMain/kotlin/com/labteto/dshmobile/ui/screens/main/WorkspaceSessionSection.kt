package com.labteto.dshmobile.ui.screens.main

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.labteto.dshmobile.data.SessionRow
import com.labteto.dshmobile.shared.resources.Res
import com.labteto.dshmobile.shared.resources.chatlist_sessions_collapse
import com.labteto.dshmobile.shared.resources.chatlist_sessions_more
import com.labteto.dshmobile.shared.resources.chatlist_sessions_reorder_hint
import com.labteto.dshmobile.ui.components.localizedCount
import org.jetbrains.compose.resources.stringResource

/** Expansion is presentation only, independent of the harness's whole-project collapse preference. */
class WorkspaceExpansion(initial: Map<String, Int> = emptyMap()) {
    private val counts = mutableStateMapOf<String, Int>().apply { putAll(initial) }
    private fun key(host: String?, workspace: String) = "${host.orEmpty().length}:${host.orEmpty()}$workspace"
    fun requested(host: String?, workspace: String): Int = counts[key(host, workspace)] ?: 0
    private fun attentionKey(host: String?, workspace: String) = "attention:${key(host, workspace)}"
    fun attention(host: String?, workspace: String): Int = counts[attentionKey(host, workspace)] ?: 0
    fun observeAttention(host: String?, workspace: String, baseline: Int, total: Int = Int.MAX_VALUE) {
        val next = maxOf(attention(host, workspace), baseline).coerceAtMost(total)
        if (next != attention(host, workspace)) counts[attentionKey(host, workspace)] = next
    }
    fun showMore(host: String?, workspace: String, visible: Int) {
        counts[key(host, workspace)] = visible + WORKSPACE_PREVIEW_LIMIT
    }
    fun collapse(host: String?, workspace: String) {
        counts.remove(key(host, workspace))
        counts.remove(attentionKey(host, workspace))
    }
    fun retainForDrag(host: String?, workspace: String, visible: Int) {
        counts[key(host, workspace)] = maxOf(requested(host, workspace), visible)
    }

    companion object {
        val saver = Saver<WorkspaceExpansion, HashMap<String, Int>>(
            save = { HashMap(it.counts) },
            restore = { WorkspaceExpansion(it) },
        )
    }
}

@Composable
fun rememberWorkspaceExpansion(): WorkspaceExpansion = rememberSaveable(saver = WorkspaceExpansion.saver) {
    WorkspaceExpansion()
}

/** Production lazy section: keeps row/subagent rendering owned by the drawer, never copies it. */
fun LazyListScope.workspaceSessionItems(
    key: String,
    window: WorkspaceWindow,
    onMore: () -> Unit,
    onCollapse: () -> Unit,
    controlsEnabled: Boolean = true,
    renderRoot: LazyListScope.(SessionRow) -> Unit,
) {
    window.rows.forEach { renderRoot(it) }
    if (window.remaining > 0 || window.canCollapse) {
        item(key = workspaceControlsKey(key)) {
            Column {
                if (window.remaining > 0) {
                    TextButton(
                        onClick = onMore,
                        enabled = controlsEnabled,
                        modifier = Modifier.testTag("workspace-more-$key"),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        Text(stringResource(Res.string.chatlist_sessions_more, localizedCount(window.remaining)))
                    }
                    Text(
                        stringResource(Res.string.chatlist_sessions_reorder_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 12.dp),
                    )
                }
                if (window.canCollapse) {
                    TextButton(
                        onClick = onCollapse,
                        enabled = controlsEnabled,
                        modifier = Modifier.testTag("workspace-collapse-$key"),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        Text(stringResource(Res.string.chatlist_sessions_collapse))
                    }
                }
            }
        }
    }
}
