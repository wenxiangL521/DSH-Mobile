@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.labteto.dshmobile.ui.screens.main.preview

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.labteto.dshmobile.R
import com.labteto.dshmobile.ui.components.FeatherIcons
import com.labteto.dshmobile.ui.components.MenuItem
import com.labteto.dshmobile.ui.screens.main.PreviewTab
import com.labteto.dshmobile.ui.screens.main.technicalDisplay

/** The glyph that stands for a kind of file. */
internal fun kindIcon(kind: PreviewKind?): ImageVector = when (kind) {
    PreviewKind.Image, PreviewKind.Svg -> FeatherIcons.Image
    PreviewKind.Code, PreviewKind.Html, PreviewKind.Json, PreviewKind.Notebook -> FeatherIcons.Code
    PreviewKind.Table -> PreviewIcons.Grid
    PreviewKind.Video -> PreviewIcons.Film
    PreviewKind.Audio -> PreviewIcons.Music
    PreviewKind.Archive -> FeatherIcons.Archive
    PreviewKind.Font -> PreviewIcons.Type
    PreviewKind.Binary -> PreviewIcons.File
    else -> FeatherIcons.FileText
}

/**
 * Who the file is: a tile with its kind's glyph; the name, with a badge for its type; the folder it
 * is in, muted and cut from the left so the end of the path (the part that tells folders apart)
 * stays visible; and a line of facts (size, then whatever the renderer learned: pixels, pages, time).
 */
@Composable
internal fun FileIdentity(tab: PreviewTab, modifier: Modifier = Modifier, showFolder: Boolean = true) {
    val colors = MaterialTheme.colorScheme
    val type = tab.type ?: typeFromName(tab.path)
    val (folder, name) = splitPath(tab.path)
    val facts = listOfNotNull(tab.stat?.bytes?.let { formatBytes(it) }, tab.detail).joinToString(" · ")
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(
            Modifier.size(40.dp).clip(MaterialTheme.shapes.medium).background(colors.surfaceContainerHigh),
            contentAlignment = Alignment.Center,
        ) {
            Icon(kindIcon(type?.kind), contentDescription = null, tint = colors.onSurfaceVariant, modifier = Modifier.size(20.dp))
        }
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    technicalDisplay(name.ifEmpty { tab.path }),
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                type?.let {
                    Surface(
                        shape = CircleShape,
                        color = colors.surfaceContainerHigh,
                    ) {
                        Text(
                            it.label ?: stringResource(
                                if (it.kind == PreviewKind.Binary) R.string.preview_kind_binary else R.string.preview_kind_text,
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            maxLines = 1,
                        )
                    }
                }
            }
            if (showFolder && folder.isNotEmpty()) {
                StartEllipsisText(folder, MaterialTheme.typography.labelSmall.copy(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace), colors.onSurfaceVariant)
            }
            if (facts.isNotEmpty()) {
                Text(
                    facts,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** One line of text that, when it is too long, loses its start instead of its end. */
@Composable
internal fun StartEllipsisText(text: String, style: TextStyle, color: Color, modifier: Modifier = Modifier) {
    val measurer = rememberTextMeasurer()
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val available = constraints.maxWidth
        val shown = remember(text, style, available) {
            ellipsizeStart(text) { candidate ->
                measurer.measure(candidate, style, softWrap = false, maxLines = 1).size.width <= available
            }
        }
        Text(technicalDisplay(shown), style = style, color = color, maxLines = 1, softWrap = false)
    }
}

/** What the header and the viewer's bar can do to the file as a whole. */
internal class FileCommands(
    /** Copies the loaded text; null for a kind with no text. */
    val onCopy: (() -> Unit)?,
    val onCopyPath: () -> Unit,
    val onRefresh: () -> Unit,
    val onClose: () -> Unit,
)

/**
 * The quick-look header: identity, then one row of actions. "Full preview" is the main one; copy
 * (for text) and save sit beside it as icon buttons, and the rest (refresh, copy the path, close the
 * file) are behind the overflow so the row never outgrows a narrow phone.
 */
@Composable
internal fun PreviewHeader(
    tab: PreviewTab,
    actions: PreviewActions,
    commands: FileCommands,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        FileIdentity(tab)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Button(
                onClick = { actions.onOpenFull?.invoke() },
                modifier = Modifier.weight(1f),
                enabled = tab.stat != null && actions.onOpenFull != null,
            ) {
                Icon(PreviewIcons.Expand, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.preview_open_full))
            }
            commands.onCopy?.let { copy ->
                IconButton(onClick = copy, enabled = tab.text != null) {
                    Icon(Icons.Outlined.ContentCopy, contentDescription = stringResource(R.string.ink_files_copy_contents))
                }
            }
            IconButton(onClick = actions.onSave, enabled = actions.canSave && !actions.saving) {
                Icon(PreviewIcons.Download, contentDescription = stringResource(R.string.preview_save_copy))
            }
            FileMenu(commands, includeClose = true, tint = colors.onSurfaceVariant)
        }
        if (actions.saving) {
            LinearProgressIndicator(Modifier.fillMaxWidth(), color = colors.primary, trackColor = colors.outlineVariant)
        }
    }
}

/** The overflow menu: refresh, copy the path, and, in the quick look, close the file. */
@Composable
internal fun FileMenu(
    commands: FileCommands,
    includeClose: Boolean,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    val items = buildList {
        add(MenuItem(stringResource(R.string.preview_refresh), FeatherIcons.RefreshCw, onClick = commands.onRefresh))
        add(MenuItem(stringResource(R.string.preview_copy_path), Icons.Outlined.ContentCopy, onClick = commands.onCopyPath))
        if (includeClose) add(MenuItem(stringResource(R.string.common_close), Icons.Filled.Close, onClick = commands.onClose))
    }
    var expanded by remember { mutableStateOf(false) }
    Box(modifier) {
        IconButton(onClick = { expanded = true }) {
            Icon(
                PreviewIcons.MoreVertical,
                contentDescription = stringResource(R.string.preview_more_actions),
                tint = tint,
            )
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            items.forEach { item ->
                val icon = item.icon
                val leading: (@Composable () -> Unit)? = if (icon != null) {
                    { Icon(icon, contentDescription = null) }
                } else null
                DropdownMenuItem(
                    text = { Text(item.text) },
                    leadingIcon = leading,
                    onClick = {
                        expanded = false
                        item.onClick()
                    },
                )
            }
        }
    }
}
