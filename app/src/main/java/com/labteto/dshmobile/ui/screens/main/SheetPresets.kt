package com.labteto.dshmobile.ui.screens.main

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.labteto.dshmobile.R
import com.labteto.dshmobile.core.wire.dto.AgentPresetEntry
import com.labteto.dshmobile.core.wire.dto.AgentPresetListValue
import com.labteto.dshmobile.core.wire.dto.AgentPresetTrust
import com.labteto.dshmobile.data.SessionStore
import com.labteto.dshmobile.ui.components.rememberDsHaptics
import kotlinx.coroutines.launch

/**
 * The agent-preset picker. A preset determines which tools an agent has, so the harness pins it
 * for the life of a session and refuses a change once work has started.
 */
@Composable
internal fun PresetsSheet(
    presets: AgentPresetListValue?,
    currentPreset: String?,
    sessionBlank: Boolean,
    store: SessionStore,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val scheme = MaterialTheme.colorScheme
    val haptics = rememberDsHaptics()
    val viewable by store.presetCompositionAvailable.collectAsStateWithLifecycle()
    var viewing by remember { mutableStateOf<AgentPresetEntry?>(null) }
    val current = viewing
    if (current != null) {
        PresetCompositionPage(current, store, onClose = { viewing = null })
        return
    }
    MainModalSheet(
        title = stringResource(R.string.presets_title),
        subtitle = if (sessionBlank) null else stringResource(R.string.presets_locked),
        onDismiss = onDismiss,
    ) {
        val entries = presets?.presets.orEmpty()
        if (entries.isEmpty()) {
            Text(
                stringResource(R.string.presets_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant,
            )
            return@MainModalSheet
        }
        Column(
            modifier = Modifier
                .heightIn(max = 420.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            entries.forEach { entry ->
                val selected = entry.id == currentPreset
                val selectable = sessionBlank && entry.broken == null
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(
                        containerColor = if (selected) scheme.secondaryContainer else scheme.surfaceContainerLow,
                    ),
                    border = BorderStroke(
                        1.dp,
                        if (selected) scheme.primary else scheme.outlineVariant,
                    ),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = selectable) {
                                haptics.selection()
                                scope.launch {
                                    if (store.selectAgentPreset(entry.id)) onDismiss()
                                }
                            }
                            .heightIn(min = 60.dp)
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    entry.displayName(),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = when {
                                        selected -> scheme.primary
                                        selectable -> scheme.onSurface
                                        else -> scheme.onSurfaceVariant
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                                when (entry.trust) {
                                    AgentPresetTrust.SYSTEM -> R.string.presets_system
                                    AgentPresetTrust.USER -> R.string.presets_user
                                    AgentPresetTrust.UNKNOWN -> null
                                }?.let { trustLabel ->
                                    Spacer(Modifier.width(8.dp))
                                    PresetBadge(stringResource(trustLabel))
                                }
                                if (entry.isDefault) {
                                    Spacer(Modifier.width(4.dp))
                                    PresetBadge(stringResource(R.string.presets_default))
                                }
                            }
                            entry.displayDescription()?.let {
                                Text(
                                    it,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = scheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            entry.broken?.let {
                                Text(
                                    stringResource(R.string.presets_broken, it),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = scheme.error,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (viewable != false) {
                                TextButton(
                                    onClick = { viewing = entry },
                                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                    modifier = Modifier.heightIn(min = 40.dp),
                                ) {
                                    Text(
                                        stringResource(R.string.preset_comp_open),
                                        style = MaterialTheme.typography.labelLarge,
                                    )
                                }
                            }
                        }
                        if (selected) {
                            Spacer(Modifier.width(8.dp))
                            Icon(
                                Icons.Filled.Check,
                                contentDescription = stringResource(R.string.presets_current),
                                tint = scheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PresetBadge(text: String) {
    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
        )
    }
}
