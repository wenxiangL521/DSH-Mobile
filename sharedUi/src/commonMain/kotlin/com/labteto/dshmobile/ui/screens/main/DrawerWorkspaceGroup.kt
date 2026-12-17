package com.labteto.dshmobile.ui.screens.main

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.labteto.dshmobile.data.SessionRow
import com.labteto.dshmobile.shared.resources.Res
import com.labteto.dshmobile.shared.resources.chatlist_move_down
import com.labteto.dshmobile.shared.resources.chatlist_move_up
import com.labteto.dshmobile.shared.resources.chatlist_project_collapse
import com.labteto.dshmobile.shared.resources.chatlist_project_expand
import com.labteto.dshmobile.ui.components.DsIcons
import com.labteto.dshmobile.ui.components.rememberDsHaptics
import org.jetbrains.compose.resources.stringResource

/**
 * The "By project" list: projects in the harness's workspace order, each under a header that folds,
 * with its own sessions in the workspace's manual order. The sessions that belong to no workspace are
 * the last group.
 */
internal fun LazyListScope.workspaceGroups(
    blocks: List<SessionBlock>,
    passes: (SessionRow) -> Boolean,
    otherName: String,
    isCollapsed: (blockKey: String) -> Boolean,
    onCollapse: (blockKey: String, collapsed: Boolean) -> Unit,
    reorder: ReorderState,
    projectsDraggable: Boolean,
    onStep: (group: String, order: List<String>, id: String, step: Int) -> Boolean,
    compactWindows: Map<String, WorkspaceWindow>,
    onShowMore: (blockKey: String, shown: Int) -> Unit,
    onShowLess: (blockKey: String) -> Unit,
    rows: LazyListScope.(root: SessionRow, block: SessionBlock) -> Unit,
) {
    blocks.forEach { block ->
        val passing = block.roots.filter(passes)
        if (passing.isEmpty()) return@forEach
        val title = block.workspace?.let { it.title.ifBlank { basename(it.path) } } ?: otherName
        val collapsed = isCollapsed(block.key)
        val heldProject = reorder.groupKey == PROJECTS_GROUP && reorder.draggedId == block.key
        item(key = projectKey(block.key)) {
            val workspaceBlocks = blocks.filter { !it.isOther }
            val order = workspaceBlocks.map { it.key }
            val at = order.indexOf(block.key)
            ProjectHeader(
                title = title,
                count = passing.size,
                collapsed = collapsed,
                onToggle = { onCollapse(block.key, !collapsed) },
                reorder = reorder,
                blockKey = block.key,
                modifier = if (heldProject) Modifier else Modifier.animateItem(fadeInSpec = null, fadeOutSpec = null),
                drag = if (projectsDraggable && !block.isOther && at >= 0) {
                    RowDrag(
                        onPickUp = { reorder.start(block.key, PROJECTS_GROUP, order) },
                        canMoveUp = at > 0,
                        canMoveDown = at < order.lastIndex,
                        onStep = { step -> onStep(PROJECTS_GROUP, order, block.key, step) },
                    )
                } else {
                    null
                },
            )
        }
        if (!collapsed && !heldProject) {
            val window = compactWindows[block.key]
            if (window == null) {
                passing.forEach { root -> rows(root, block) }
            } else {
                workspaceSessionItems(
                    key = block.key,
                    window = window,
                    onMore = { onShowMore(block.key, window.rows.size) },
                    onCollapse = { onShowLess(block.key) },
                    controlsEnabled = !reorder.active,
                ) { root -> rows(root, block) }
            }
        }
    }
}

/**
 * A project header in the "By project" list: a fold chevron, the project's name and how many sessions
 * it shows. A tap folds it. When projects can be reordered ([drag] non-null) a hold lifts it and the
 * same touch drags it. A screen reader gets "Move up" and "Move down" on the header.
 */
@Composable
internal fun ProjectHeader(
    title: String,
    count: Int,
    collapsed: Boolean,
    onToggle: () -> Unit,
    reorder: ReorderState,
    blockKey: String,
    drag: RowDrag?,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val haptics = rememberDsHaptics()
    val chevron by animateFloatAsState(
        targetValue = if (collapsed) 0f else 90f,
        animationSpec = tween(180, easing = FastOutSlowInEasing),
        label = "projectChevron",
    )
    val moveUp = stringResource(Res.string.chatlist_move_up)
    val moveDown = stringResource(Res.string.chatlist_move_down)
    val toggleLabel = stringResource(if (collapsed) Res.string.chatlist_project_expand else Res.string.chatlist_project_collapse, title)
    val held = drag != null && reorder.draggedId == blockKey && reorder.groupKey == PROJECTS_GROUP
    val shape = MaterialTheme.shapes.large
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 4.dp, start = 4.dp, end = 4.dp)
            .reorderPresentation(reorder, if (drag != null) blockKey else null, blockKey)
            .clip(shape)
            .background(if (held) scheme.surfaceContainerHigh else androidx.compose.ui.graphics.Color.Transparent)
            .then(if (held) Modifier.border(1.dp, scheme.outline, shape) else Modifier),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .clickable(role = Role.Button, onClickLabel = toggleLabel) {
                    haptics.tap()
                    onToggle()
                }
                .then(if (drag != null) Modifier.reorderOnLongPress(reorder, drag.onPickUp) else Modifier)
                .semantics {
                    if (drag != null) {
                        customActions = buildList {
                            if (drag.canMoveUp) add(CustomAccessibilityAction(moveUp) { drag.onStep(-1) })
                            if (drag.canMoveDown) add(CustomAccessibilityAction(moveDown) { drag.onStep(1) })
                        }
                    }
                }
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                DsIcons.ChevronRight,
                contentDescription = null,
                tint = scheme.onSurfaceVariant,
                modifier = Modifier
                    .size(18.dp)
                    .graphicsLayer { rotationZ = chevron },
            )
            Text(
                title,
                style = MaterialTheme.typography.labelLarge,
                color = scheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            Surface(
                shape = CircleShape,
                color = scheme.surfaceContainerHighest,
                contentColor = scheme.onSurfaceVariant,
            ) {
                Text(
                    count.toString(),
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
        }
    }
}

/** A date group heading: the quiet section label over the rows of one day. */
@Composable
internal fun DateHeading(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = 4.dp),
    )
}
