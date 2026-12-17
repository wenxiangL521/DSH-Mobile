package com.labteto.dshmobile.ui.screens.main

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import com.labteto.dshmobile.ui.components.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.labteto.dshmobile.core.session.ChatNode
import com.labteto.dshmobile.core.session.OtherNode
import com.labteto.dshmobile.core.session.ToolCallNode
import com.labteto.dshmobile.core.session.ToolResultNode
import com.labteto.dshmobile.ui.components.FeatherIcons
import com.labteto.dshmobile.ui.components.LocalFileOpener
import com.labteto.dshmobile.ui.components.clickableWithHold
import com.labteto.dshmobile.ui.components.localizedCount
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.pluralStringResource
import com.labteto.dshmobile.shared.resources.Res
import com.labteto.dshmobile.shared.resources.chat_changed_files
import com.labteto.dshmobile.shared.resources.hold_file_actions
import com.labteto.dshmobile.shared.resources.ink_chat_changed_this_session
import com.labteto.dshmobile.shared.resources.ink_chat_files_empty

/**
 * The files turn [turn] changed, in the order it first touched them.
 *
 * `workspace/changes` carries only `{turn}`: it is the harness saying "this turn's file changes
 * are settled", and the web client answers it by listing what the turn's write and edit calls
 * produced. Only calls whose result came back without an error count, so a refused or failed edit
 * does not show up as a change.
 */
fun changedFiles(nodes: List<ChatNode>, turn: Int): List<String> {
    val succeeded = nodes.asSequence()
        .filterIsInstance<ToolResultNode>()
        .filter { it.turn == turn && !it.isError }
        .mapTo(HashSet()) { it.callId }
    return nodes.asSequence()
        .filterIsInstance<ToolCallNode>()
        .filter { it.turn == turn && it.callId in succeeded }
        .filter { classifyTool(it.name).let { v -> v == ToolRowVariant.Write || v == ToolRowVariant.Edit } }
        .mapNotNull { call -> changedPath(call.arguments) }
        .distinct()
        .toList()
}

private fun changedPath(argumentsJson: String): String? {
    val arguments = runCatching { com.labteto.dshmobile.core.wire.WireJson.parseToJsonElement(argumentsJson).jsonObject }
        .getOrNull() ?: return null
    return listOf("file_path", "path")
        .firstNotNullOfOrNull { key -> (arguments[key] as? JsonPrimitive)?.takeIf { it.isString }?.content }
        ?.takeIf { it.isNotBlank() }
}

/** The `turn` a `workspace/changes` event closes, or null for a payload this build cannot read. */
fun changesTurn(data: kotlinx.serialization.json.JsonElement): Int? =
    ((data as? JsonObject)?.get("turn") as? JsonPrimitive)?.content?.toIntOrNull()

/**
 * "Changed 2 files", then one pill per file — behind a fold that starts closed.
 *
 * A turn that touched a dozen files used to end with a dozen pills stacked over the reply, which is
 * the one thing the reader is trying to read. The count is the part that belongs in the transcript;
 * the list is reference material, wanted only when the reader goes looking for it, so the row opens
 * on a tap. A pill opens the file in the workspace preview.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChangedFilesRow(
    nodes: List<ChatNode>,
    turn: Int,
    cwd: String?,
    onMention: ((String, Boolean) -> Unit)? = null,
) {
    val files = remember(nodes, turn) { changedFiles(nodes, turn) }
    if (files.isEmpty()) return
    val scheme = MaterialTheme.colorScheme
    val open = LocalFileOpener.current
    var held by remember(turn) { mutableStateOf<String?>(null) }
    // Closed by default, and remembered per turn so opening one turn's list does not open the next.
    var expanded by remember(turn) { mutableStateOf(false) }
    val holdLabel = stringResource(Res.string.hold_file_actions)
    val rotation by animateFloatAsState(
        targetValue = if (expanded) 90f else 0f,
        animationSpec = tween(180, easing = FastOutSlowInEasing),
        label = "changedFilesChevron",
    )
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = scheme.surfaceContainerLow,
        border = BorderStroke(1.dp, scheme.outlineVariant),
    ) {
        Column {
            // The padding sits inside the clickable so the whole header takes the tap, not just the
            // line of text in the middle of it.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 40.dp)
                    .clickable(role = Role.Button) { expanded = !expanded }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    FeatherIcons.ChevronRight,
                    contentDescription = null,
                    tint = scheme.onSurfaceVariant,
                    modifier = Modifier
                        .size(14.dp)
                        .graphicsLayer { rotationZ = rotation },
                )
                Icon(
                    FeatherIcons.Edit3,
                    contentDescription = null,
                    tint = scheme.primary,
                    modifier = Modifier.padding(start = 6.dp).size(14.dp),
                )
                Text(
                    pluralStringResource(Res.plurals.chat_changed_files, files.size, localizedCount(files.size)),
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 8.dp).weight(1f, fill = false),
                )
            }
            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut(),
            ) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    files.forEach { path ->
                        Surface(
                            shape = MaterialTheme.shapes.large,
                            color = scheme.surfaceContainerHighest,
                            border = BorderStroke(1.dp, scheme.outlineVariant),
                        ) {
                            Row(
                                Modifier
                                    .heightIn(min = 36.dp)
                                    .clickableWithHold(holdLabel, onHold = { held = path }, role = Role.Button) { open(path) }
                                    .padding(horizontal = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(FeatherIcons.FileText, null, Modifier.size(13.dp), tint = scheme.onSurfaceVariant)
                                Text(
                                    technicalDisplay(relativizeToCwd(path, cwd)),
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                    color = scheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(start = 6.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
    held?.let { path ->
        FileHoldMenu(
            path = mentionPath(path, cwd),
            folder = false,
            onMention = onMention,
            copyPath = path,
            onDismiss = { held = null },
        )
    }
}

/**
 * Every file the session changed, across its whole log, in first-touched order.
 *
 * The settled turns are the authority: `workspace/changes` says a turn's writes are final, and the
 * calls that produced them are listed from the turn's own events. A log that carries no such
 * marker — an older harness, a page that has not loaded back far enough — falls back to every
 * successful write or edit call, so the Files tab is never empty on a session that plainly wrote.
 */
fun sessionChangedFiles(nodes: List<ChatNode>): List<String> {
    val settledTurns = nodes.asSequence()
        .filterIsInstance<OtherNode>()
        .filter { it.type == "workspace/changes" }
        .mapNotNull { changesTurn(it.data) }
        .distinct()
        .toList()
    val settled = settledTurns.flatMap { changedFiles(nodes, it) }
    if (settled.isNotEmpty()) return settled.distinct()
    val succeeded = nodes.filterIsInstance<ToolResultNode>().filter { !it.isError }.mapTo(HashSet()) { it.callId }
    return nodes.asSequence()
        .filterIsInstance<ToolCallNode>()
        .filter { it.callId in succeeded }
        .filter { classifyTool(it.name).let { v -> v == ToolRowVariant.Write || v == ToolRowVariant.Edit } }
        .mapNotNull { changedPath(it.arguments) }
        .distinct()
        .toList()
}

/**
 * The Files view of a session: the files its turns touched, as one card.
 *
 * The mock's chat tab strip counts them (`Files · 3`) and this list is what that count opens — not
 * the workspace browser, which is a different screen over the chat. A file opens the preview panel
 * through the same opener the transcript's changed-files pills use, so the two entry points land in
 * the same place.
 */
@Composable
fun SessionFilesTab(
    files: List<String>,
    cwd: String?,
    listState: LazyListState,
    modifier: Modifier = Modifier,
    /** Extra room at each side, so a wide pane keeps the list to a reading width. */
    gutter: Dp = 0.dp,
) {
    val scheme = MaterialTheme.colorScheme
    if (files.isEmpty()) {
        Column(
            modifier = modifier.fillMaxSize().padding(32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                FeatherIcons.Edit3,
                contentDescription = null,
                tint = scheme.outline,
                modifier = Modifier.size(28.dp),
            )
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(Res.string.ink_chat_files_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant,
            )
        }
        return
    }
    val open = LocalFileOpener.current
    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp + gutter, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "files-card") {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                color = scheme.surfaceContainerLow,
                border = BorderStroke(1.dp, scheme.outlineVariant),
            ) {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            stringResource(Res.string.ink_chat_changed_this_session).uppercase(),
                            style = MaterialTheme.typography.labelMedium,
                            color = scheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            files.size.toString(),
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            color = scheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                    files.forEachIndexed { index, path ->
                        if (index > 0) {
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 14.dp),
                                thickness = 1.dp,
                                color = scheme.outlineVariant,
                            )
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 44.dp)
                                .clickable(role = Role.Button) { open(path) }
                                .padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                FeatherIcons.FileText,
                                contentDescription = null,
                                tint = scheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                technicalDisplay(relativizeToCwd(path, cwd)),
                                style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                                color = scheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Icon(
                                FeatherIcons.ChevronRight,
                                contentDescription = null,
                                tint = scheme.onSurfaceVariant,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                }
            }
        }
    }
}
