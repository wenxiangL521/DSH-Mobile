@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.labteto.dshmobile.ui.screens.main

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Image
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.labteto.dshmobile.R
import com.labteto.dshmobile.connection.DELIVERY_QUEUE
import com.labteto.dshmobile.connection.DELIVERY_STEER
import com.labteto.dshmobile.core.wire.dto.CommandDescriptor
import com.labteto.dshmobile.core.wire.dto.SkillEntry
import com.labteto.dshmobile.ui.components.FeatherIcons
import com.labteto.dshmobile.ui.components.rememberDsHaptics
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.Check
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role

/** The two catalogs this sheet can show. */
private enum class SheetCatalog(val key: String) {
    Commands("commands"),
    Skills("skills"),
    ;

    companion object {
        fun of(key: String): SheetCatalog = entries.firstOrNull { it.key == key } ?: Commands
    }
}

/**
 * The `+` sheet: everything you can add to a message that is not the message.
 */
@Composable
internal fun CommandSheet(
    commands: List<CommandDescriptor>,
    commandsAvailable: Boolean,
    skills: List<SkillEntry>,
    mode: String,
    running: Boolean,
    canAttach: Boolean,
    fileAttachEnabled: Boolean = true,
    onModeChange: (String) -> Unit,
    onAttach: () -> Unit,
    onAttachFile: () -> Unit,
    onRunCommand: (String) -> Unit,
    onPrefillDraft: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val haptics = rememberDsHaptics()
    var query by remember { mutableStateOf("") }
    var tab by remember { mutableStateOf(SheetCatalog.Commands) }
    val filteredCommands = remember(commands, query) { commands.filterByQuery(query) { it.name to it.description } }
    val filteredSkills = remember(skills, query) { skills.filterByQuery(query) { it.name to it.description } }
    val searchable = commands.size + skills.size > 12
    val active = if (tab == SheetCatalog.Skills && skills.isEmpty()) SheetCatalog.Commands else tab

    MainModalSheet(
        title = stringResource(R.string.chat_composer_commands),
        onDismiss = onDismiss,
    ) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val commandsLabel = stringResource(R.string.chat_composer_commands)
            val skillsLabel = stringResource(R.string.skills_title)
            val tabs = listOfNotNull(
                SheetCatalog.Commands to "$commandsLabel (${filteredCommands.size})",
                if (skills.isEmpty()) null else SheetCatalog.Skills to "$skillsLabel (${filteredSkills.size})",
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                tabs.forEach { (catalog, label) ->
                    val selected = active == catalog
                    Surface(
                        onClick = { tab = catalog },
                        modifier = Modifier.weight(1f).heightIn(min = 44.dp),
                        shape = RoundedCornerShape(22.dp),
                        color = if (selected) scheme.primaryContainer else scheme.surfaceBright,
                        contentColor = if (selected) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            if (selected) {
                                Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                            }
                            Text(
                                label,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.titleSmall,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            )
                        }
                    }
                }
            }

            if (searchable) {
                MainSheetSearch(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = stringResource(R.string.common_search),
                )
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                when (active) {
                    SheetCatalog.Commands -> when {
                        !commandsAvailable -> item {
                            SheetEmptyText(stringResource(R.string.chat_commands_unavailable))
                        }
                        filteredCommands.isEmpty() -> item {
                            SheetEmptyText(
                                if (query.isBlank()) {
                                    stringResource(R.string.chat_commands_empty)
                                } else {
                                    stringResource(R.string.command_popup_no_matches)
                                },
                            )
                        }
                        else -> items(filteredCommands, key = { "c:" + it.name }) { command ->
                            CommandCard {
                                SheetRow(
                                    leading = { GlyphTile(FeatherIcons.Terminal) },
                                    title = command.line,
                                    subtitle = listOfNotNull(
                                        localizedCommandLabel(command.name),
                                        command.description.takeIf { it.isNotBlank() },
                                    ).joinToString(" · "),
                                    trailing = command.input?.hint,
                                    onClick = {
                                        onDismiss()
                                        if (command.input == null) {
                                            onRunCommand(command.line)
                                        } else {
                                            onPrefillDraft(command.draftPrefix)
                                        }
                                    },
                                )
                            }
                        }
                    }

                    SheetCatalog.Skills -> if (filteredSkills.isEmpty()) {
                        item { SheetEmptyText(stringResource(R.string.command_popup_no_matches)) }
                    } else {
                        items(filteredSkills, key = { "s:" + it.name }) { skill ->
                            CommandCard {
                                SheetRow(
                                    leading = { GlyphTile(FeatherIcons.Zap) },
                                    title = "/${skill.name}",
                                    subtitle = skill.description.ifBlank { null },
                                    trailing = if (!skill.modelInvocable) {
                                        stringResource(R.string.skills_user_only)
                                    } else {
                                        null
                                    },
                                    onClick = {
                                        onDismiss()
                                        onPrefillDraft("/${skill.name} ")
                                    },
                                )
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilledTonalIconButton(
                    onClick = {
                        onDismiss()
                        onAttach()
                    },
                    enabled = canAttach,
                    modifier = Modifier.size(40.dp),
                ) {
                    Icon(
                        Icons.Filled.Image,
                        contentDescription = stringResource(R.string.chat_composer_attach),
                    )
                }
                FilledTonalIconButton(
                    onClick = {
                        onDismiss()
                        onAttachFile()
                    },
                    enabled = canAttach && fileAttachEnabled,
                    modifier = Modifier.size(40.dp),
                ) {
                    Icon(
                        Icons.Filled.AttachFile,
                        contentDescription = stringResource(R.string.chat_composer_attach_file),
                    )
                }
                Spacer(Modifier.weight(1f))
                val modeOptions = listOf(
                    DELIVERY_QUEUE to stringResource(R.string.chat_composer_queue),
                    DELIVERY_STEER to stringResource(R.string.chat_composer_steer),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    val activeMode = if (mode == DELIVERY_STEER) DELIVERY_STEER else DELIVERY_QUEUE
                    modeOptions.forEach { (key, label) ->
                        val selected = activeMode == key
                        Surface(
                            onClick = { onModeChange(key) },
                            modifier = Modifier.heightIn(min = 40.dp),
                            shape = CircleShape,
                            color = if (selected) scheme.primaryContainer else scheme.surfaceBright,
                            contentColor = if (selected) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
                        ) {
                            Text(
                                label,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            )
                        }
                    }
                }
            }
            if (!canAttach) {
                Text(
                    stringResource(R.string.err_attachment_failed),
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.error,
                )
            } else if (!fileAttachEnabled) {
                Text(
                    stringResource(R.string.err_file_subagent_unsupported),
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.error,
                )
            }
            Text(
                stringResource(
                    when {
                        !running && mode == DELIVERY_STEER -> R.string.chat_composer_steer_idle
                        mode == DELIVERY_STEER -> R.string.chat_composer_mode_steer_hint
                        else -> R.string.chat_composer_mode_queue_hint
                    },
                ),
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant,
            )
            if (running) {
                Text(
                    stringResource(R.string.hold_send_tip),
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** One command or skill as a white SmartSidebar card. */
@Composable
private fun CommandCard(content: @Composable () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceBright,
    ) { content() }
}

/** A one-line "there is nothing here, and why" note, in the sheet's quiet register. */
@Composable
private fun SheetEmptyText(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 4.dp, top = 4.dp, bottom = 4.dp),
    )
}

/** A Material 3 tonalglyph tile that leads a sheet row. */
@Composable
internal fun GlyphTile(icon: androidx.compose.ui.graphics.vector.ImageVector) {
    Surface(
        modifier = Modifier.size(40.dp),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                icon,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
    }
}

/** Case-insensitive contains over a row's name and description. */
private inline fun <T> List<T>.filterByQuery(query: String, selector: (T) -> Pair<String, String>): List<T> {
    val needle = query.trim().lowercase()
    if (needle.isEmpty()) return this
    return filter { item ->
        val (name, description) = selector(item)
        fuzzyContains(name, needle) || description.lowercase().contains(needle)
    }
}

/** The app's own label for the four commands it gives bespoke UI, or null for host-defined ones. */
@Composable
private fun localizedCommandLabel(name: String): String? = when (name) {
    "goal" -> stringResource(R.string.goal_title)
    "plan" -> stringResource(R.string.plan_mode_title)
    "export" -> stringResource(R.string.chat_export)
    "feedback" -> stringResource(R.string.feedback_send)
    else -> null
}
