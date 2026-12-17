package com.labteto.dshmobile.ui.components

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.labteto.dshmobile.shared.resources.Res
import com.labteto.dshmobile.shared.resources.chat_thinking
import com.labteto.dshmobile.shared.resources.chat_thought_process
import org.jetbrains.compose.resources.stringResource

/** Reasoning stays quiet and compact, independently of how many lines it contains. */
@Composable
fun ThinkingPanel(
    text: String,
    streaming: Boolean,
    expanded: Boolean,
    onToggle: () -> Unit,
    content: (@Composable () -> Unit)? = null,
    /** First line of the thought, shown beside the title while the row is closed; null shows none. */
    preview: String? = null,
) {
    if (text.isBlank() && !streaming) return
    val scheme = MaterialTheme.colorScheme
    val haptics = rememberDsHaptics()
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = scheme.surfaceContainerLow,
        border = BorderStroke(1.dp, scheme.outlineVariant),
    ) {
        Column {
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 40.dp)
                    .clickable(role = Role.Button) {
                        haptics.tap()
                        onToggle()
                    }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(FeatherIcons.Layers, null, Modifier.size(15.dp), tint = scheme.onSurfaceVariant)
                Text(
                    stringResource(if (streaming) Res.string.chat_thinking else Res.string.chat_thought_process),
                    style = MaterialTheme.typography.bodyLarge,
                    color = scheme.onSurfaceVariant,
                    maxLines = if (preview == null) Int.MAX_VALUE else 1,
                    modifier = if (preview == null) Modifier.weight(1f) else Modifier,
                )
                if (preview != null) {
                    Text(
                        preview,
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }
                if (streaming) StateDot(StateDotState.Running, size = 6.dp)
                Icon(
                    FeatherIcons.ChevronRight,
                    null,
                    Modifier
                        .size(14.dp)
                        .graphicsLayer { rotationZ = if (expanded) 90f else 0f },
                    tint = scheme.onSurfaceVariant,
                )
            }
            if (expanded) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(max = 240.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                ) {
                    // Selectable text rather than full-size reply markdown: this is reasoning, not the answer.
                    if (content != null) content() else androidx.compose.foundation.text.selection.SelectionContainer {
                        Text(text.trimEnd(), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, softWrap = true)
                    }
                }
            }
        }
    }
}
