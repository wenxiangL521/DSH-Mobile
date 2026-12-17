package com.labteto.dshmobile.ui.screens.main

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import com.labteto.dshmobile.R
import com.labteto.dshmobile.core.preset.PresetComposition
import com.labteto.dshmobile.core.preset.PresetEntry
import com.labteto.dshmobile.core.preset.PresetEntryState
import com.labteto.dshmobile.core.preset.parsePresetComposition
import com.labteto.dshmobile.core.wire.RpcResult
import com.labteto.dshmobile.core.wire.dto.AgentPresetDocument
import com.labteto.dshmobile.core.wire.dto.AgentPresetEntry
import com.labteto.dshmobile.data.HarnessFeature
import com.labteto.dshmobile.data.SessionStore
import com.labteto.dshmobile.ui.components.rememberCopier
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private sealed interface CompositionLoad {
    data object Loading : CompositionLoad
    data class Failed(val message: String) : CompositionLoad
    data object Missing : CompositionLoad
    data object Unsupported : CompositionLoad
    data class Ready(val document: AgentPresetDocument, val composition: PresetComposition) : CompositionLoad
}

/** What one preset is made of, read only. */
@Composable
internal fun PresetCompositionPage(
    entry: AgentPresetEntry,
    store: SessionStore,
    onClose: () -> Unit,
) {
    val offline = stringResource(R.string.common_offline)
    var attempt by remember { mutableIntStateOf(0) }
    var load by remember(entry.id) { mutableStateOf<CompositionLoad>(CompositionLoad.Loading) }
    LaunchedEffect(entry.id, attempt) {
        load = CompositionLoad.Loading
        val api = store.apiForHost(store.activeHostKey)
        if (api == null) {
            load = CompositionLoad.Failed(offline)
            return@LaunchedEffect
        }
        load = when (val result = store.featureCall(HarnessFeature.PRESET_COMPOSITION, api) { api.agentPresetRead(entry.id) }) {
            is RpcResult.Ok -> {
                val composition = withContext(Dispatchers.Default) { parsePresetComposition(result.value.content) }
                CompositionLoad.Ready(result.value, composition)
            }
            is RpcResult.Err -> when {
                store.presetCompositionAvailable.value == false -> CompositionLoad.Unsupported
                result.error.code == "agent-preset/not-found" -> CompositionLoad.Missing
                else -> CompositionLoad.Failed(result.error.message)
            }
        }
    }
    val copy = rememberCopier()
    val current = load
    FeaturePage(
        title = entry.displayName(),
        subtitle = stringResource(R.string.preset_comp_subtitle),
        onClose = onClose,
        onRefresh = { attempt++ },
    ) {
        when (current) {
            CompositionLoad.Loading -> {
                FeatureProgress()
                Text(
                    stringResource(R.string.preset_comp_loading),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            CompositionLoad.Missing -> Notice(stringResource(R.string.preset_comp_missing))
            CompositionLoad.Unsupported -> Notice(stringResource(R.string.preset_comp_unsupported))
            is CompositionLoad.Failed -> {
                Notice(stringResource(R.string.preset_comp_failed, current.message))
                FeatureAction(stringResource(R.string.preset_comp_retry)) { attempt++ }
            }
            is CompositionLoad.Ready -> CompositionBody(entry, current, onCopyAll = { copy(current.document.content) })
        }
    }
}

@Composable
private fun Notice(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CompositionBody(entry: AgentPresetEntry, ready: CompositionLoad.Ready, onCopyAll: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val entries = ready.composition.entries
    val counts = remember(ready.composition) {
        Triple(
            entries.size,
            entries.count { it.state is PresetEntryState.Conditional },
            entries.count { it.state is PresetEntryState.Disabled },
        )
    }
    Card(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ready.document.description?.takeIf { it.isNotBlank() }?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
            }
            Text(
                technicalDisplay(entry.id),
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                color = scheme.onSurfaceVariant,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PresetPill(stringResource(R.string.preset_comp_plugins, counts.first))
                if (counts.second > 0) PresetPill(stringResource(R.string.preset_comp_conditional, counts.second))
                if (counts.third > 0) PresetPill(stringResource(R.string.preset_comp_off, counts.third))
            }
        }
    }
    FeatureAction(stringResource(R.string.preset_comp_copy_all), onClick = onCopyAll)
    if (entries.isEmpty()) {
        Text(
            stringResource(R.string.preset_comp_empty),
            style = MaterialTheme.typography.bodyMedium,
            color = scheme.onSurfaceVariant,
        )
        if (ready.composition.preamble.isNotBlank()) YamlBlock(ready.composition.preamble)
        return
    }
    Text(
        stringResource(R.string.preset_comp_raw),
        style = MaterialTheme.typography.labelMedium,
        color = scheme.onSurfaceVariant,
        modifier = Modifier.semantics { heading() },
    )
    entries.forEachIndexed { index, row -> EntryCard(index, row) }
    if (ready.composition.preamble.isNotBlank()) YamlBlock(ready.composition.preamble)
}

@Composable
private fun PresetPill(text: String, warn: Boolean = false) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        shape = MaterialTheme.shapes.small,
        color = if (warn) scheme.tertiaryContainer else scheme.secondaryContainer,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelSmall,
            color = if (warn) scheme.onTertiaryContainer else scheme.onSecondaryContainer,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EntryCard(index: Int, row: PresetEntry) {
    val scheme = MaterialTheme.colorScheme
    var expanded by remember(row.text) { mutableStateOf(false) }
    val title = row.id ?: row.module ?: stringResource(R.string.preset_comp_entry_unnamed, index + 1)
    Card(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    technicalDisplay(title),
                    style = MaterialTheme.typography.titleMedium,
                    color = scheme.onSurface,
                )
                PresetPill(
                    text = stringResource(
                        when (row.state) {
                            PresetEntryState.Enabled -> R.string.preset_comp_always_on
                            PresetEntryState.Disabled -> R.string.preset_comp_state_off
                            is PresetEntryState.Conditional -> R.string.preset_comp_state_conditional
                        },
                    ),
                    warn = row.state !is PresetEntryState.Enabled,
                )
            }
            row.module?.takeIf { it != title }?.let { module ->
                Text(
                    technicalDisplay(module),
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace, textDirection = TextDirection.Ltr),
                    color = scheme.onSurfaceVariant,
                )
            }
            (row.state as? PresetEntryState.Conditional)?.let {
                Text(
                    stringResource(R.string.preset_comp_condition, technicalDisplay(it.expression)),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            }
            TextButton(
                onClick = { expanded = !expanded },
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
            ) {
                Text(stringResource(R.string.preset_comp_settings), style = MaterialTheme.typography.labelLarge)
                Icon(
                    if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = null,
                    modifier = Modifier.padding(start = 4.dp),
                )
            }
            if (expanded) {
                YamlBlock(row.text, Modifier.padding(start = 16.dp))
            }
        }
    }
}

/** The YAML as written: the start of a long one with "Show all", and Copy. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun YamlBlock(text: String, modifier: Modifier = Modifier) {
    var showAll by remember(text) { mutableStateOf(false) }
    val copy = rememberCopier()
    val shown = if (showAll) text else clipPreview(text)
    val clipped = !showAll && shown.length != text.length
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TextButton(onClick = { copy(text) }) {
                Text(stringResource(R.string.common_copy))
            }
            if (clipped) {
                TextButton(onClick = { showAll = true }) {
                    Text(stringResource(R.string.work_steps_show_all))
                }
            }
        }
        Surface(
            shape = MaterialTheme.shapes.small,
            color = MaterialTheme.colorScheme.surfaceContainerHighest,
            modifier = Modifier.fillMaxWidth(),
        ) {
            SelectionContainer {
                Text(
                    shown,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace, textDirection = TextDirection.Ltr),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(12.dp),
                )
            }
        }
    }
}
