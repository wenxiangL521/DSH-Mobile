package com.labteto.dshmobile.ui.screens.main.commands

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.labteto.dshmobile.R
import com.labteto.dshmobile.core.wire.dto.CommandDescriptor
import com.labteto.dshmobile.core.wire.dto.SkillEntry
import com.labteto.dshmobile.ui.components.FeatherIcons
import com.labteto.dshmobile.ui.components.rememberDsHaptics
import com.labteto.dshmobile.ui.screens.main.GlyphTile

/** The /token under the cursor, when the draft is a slash line being typed. */
internal data class SlashQuery(val query: String)

internal fun activeSlash(text: String, cursor: Int): SlashQuery? {
    if (!text.startsWith("/")) return null
    val head = text.take(cursor.coerceIn(0, text.length))
    if (head.any { it.isWhitespace() }) return null
    if (text.length > head.length && !text[head.length].isWhitespace()) return null
    return SlashQuery(head.drop(1))
}

/** One row of the menu: a host command or a skill, both invoked as /name. */
internal sealed interface SlashRow {
    val name: String
    val description: String

    data class Command(val descriptor: CommandDescriptor) : SlashRow {
        override val name get() = descriptor.name
        override val description get() = descriptor.description
    }

    data class Skill(val entry: SkillEntry) : SlashRow {
        override val name get() = entry.name
        override val description get() = entry.description
    }
}

internal fun slashRows(query: String, commands: List<CommandDescriptor>, skills: List<SkillEntry>): List<SlashRow> {
    val q = query.lowercase()
    fun rank(name: String): Int = when {
        q.isEmpty() -> 0
        name.lowercase().startsWith(q) -> 0
        name.lowercase().contains(q) -> 1
        else -> -1
    }
    val rows = commands.map { SlashRow.Command(it) } + skills.map { SlashRow.Skill(it) }
    return rows.map { it to rank(it.name) }
        .filter { it.second >= 0 }
        .sortedBy { it.second }
        .map { it.first }
}

/** The / autocomplete above the composer, in the Material 3 menu surface. */
@Composable
internal fun SlashMenu(
    query: SlashQuery,
    commands: List<CommandDescriptor>,
    skills: List<SkillEntry>,
    onPick: (SlashRow) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val haptics = rememberDsHaptics()
    val rows = remember(query, commands, skills) { slashRows(query.query, commands, skills) }
    if (rows.isEmpty()) return
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp),
        shape = MaterialTheme.shapes.large,
        color = scheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, scheme.outlineVariant),
        tonalElevation = 2.dp,
        shadowElevation = 6.dp,
    ) {
        LazyColumn(
            Modifier.heightIn(max = 260.dp),
            contentPadding = PaddingValues(vertical = 4.dp),
        ) {
            itemsIndexed(rows, key = { _, row -> (if (row is SlashRow.Skill) "s:" else "c:") + row.name }) { index, row ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.small)
                        .clickable {
                            haptics.tap()
                            onPick(row)
                        }
                        .heightIn(min = 48.dp)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    GlyphTile(if (row is SlashRow.Skill) FeatherIcons.Zap else FeatherIcons.Terminal)
                    Column(Modifier.weight(1f)) {
                        Text(
                            "/${row.name}",
                            style = MaterialTheme.typography.bodyLarge,
                            color = scheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (row.description.isNotBlank()) {
                            Text(
                                row.description,
                                style = MaterialTheme.typography.labelSmall,
                                color = scheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    val trailing = when (row) {
                        is SlashRow.Command -> row.descriptor.input?.hint
                        is SlashRow.Skill -> stringResource(R.string.skills_title)
                    }
                    trailing?.let {
                        Spacer(Modifier.width(8.dp))
                        Text(
                            it,
                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                            color = scheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }
                if (index != rows.lastIndex) {
                    HorizontalDivider(
                        color = scheme.outlineVariant,
                        modifier = Modifier.padding(start = 44.dp),
                    )
                }
            }
        }
    }
}
