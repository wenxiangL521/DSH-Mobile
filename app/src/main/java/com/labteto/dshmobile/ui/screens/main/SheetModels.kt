@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.labteto.dshmobile.ui.screens.main

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.labteto.dshmobile.R
import com.labteto.dshmobile.core.wire.dto.ModelCatalogModel
import com.labteto.dshmobile.core.wire.dto.SessionModelsValue
import com.labteto.dshmobile.data.ActionOutcome
import com.labteto.dshmobile.data.SessionStore
import com.labteto.dshmobile.data.failureNotice
import com.labteto.dshmobile.ui.components.rememberDsHaptics
import kotlinx.coroutines.launch

/** Model picker, grouped by provider. */
@Composable
internal fun ModelsSheet(
    models: SessionModelsValue?,
    store: SessionStore,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val scheme = MaterialTheme.colorScheme
    val haptics = rememberDsHaptics()
    var query by remember { mutableStateOf("") }
    var pendingKey by remember { mutableStateOf<String?>(null) }
    var failure by remember { mutableStateOf<String?>(null) }
    val switchFailedLabel = stringResource(R.string.models_switch_failed)
    fun choose(provider: String, model: String, effort: String?) {
        if (pendingKey != null) return
        pendingKey = "$provider/$model"
        failure = null
        scope.launch {
            try {
                val outcome = store.selectModel(provider, model, effort, report = false)
                if (outcome is ActionOutcome.Failed) failure = failureNotice(switchFailedLabel, outcome.message)
            } finally {
                pendingKey = null
            }
        }
    }
    MainModalSheet(
        title = stringResource(R.string.ink_panel_model_title),
        onDismiss = onDismiss,
    ) {
        if (models == null) {
            Text(stringResource(R.string.common_loading), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
            return@MainModalSheet
        }
        if (models.groups.sumOf { it.models.size } > 4) MainSheetSearch(query, { query = it }, stringResource(R.string.common_search))
        if (models.groups.none { it.models.isNotEmpty() }) {
            com.labteto.dshmobile.ui.screens.models.ModelsPickerEntry(onOpened = onDismiss)
        } else if (models.groups.none { group -> group.models.any { modelSearchMatches(query, "${group.id} ${group.name} ${it.id} ${it.name}") } }) {
            Text(stringResource(R.string.ux_b_no_models), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
        }
        val current = models.current
        if (!models.routable) {
            Text(
                stringResource(R.string.models_unroutable),
                style = MaterialTheme.typography.bodySmall,
                color = scheme.error,
            )
        }
        failure?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = scheme.error)
        }
        Column(
            modifier = Modifier
                .heightIn(max = 440.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val multiProvider = models.groups.count { group -> group.models.any { modelSearchMatches(query, "${group.id} ${group.name} ${it.id} ${it.name}") } } > 1
            models.groups.forEach { group ->
                val matching = group.models.filter { modelSearchMatches(query, "${group.id} ${group.name} ${it.id} ${it.name}") }
                if (matching.isEmpty()) return@forEach
                if (multiProvider) {
                    Text(
                        group.name,
                        style = MaterialTheme.typography.labelMedium,
                        color = scheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 4.dp, top = 8.dp, bottom = 4.dp),
                    )
                }
                matching.forEach { model ->
                    val isCurrent = current.provider == group.id && current.model == model.id
                    val effectiveEffort = current.reasoningEffort ?: model.reasoning?.defaultEffort
                    val switching = pendingKey == "${group.id}/${model.id}"
                    ModelCard(
                        model = model,
                        selected = isCurrent,
                        selectedEffort = effectiveEffort.takeIf { isCurrent },
                        providerName = group.name,
                        busy = pendingKey != null,
                        switching = switching,
                        onSelect = {
                            if (modelPickAllowed(isCurrent, pendingKey != null)) {
                                haptics.selection()
                                choose(group.id, model.id, model.reasoning?.defaultEffort)
                            }
                        },
                        onSelectEffort = { effort ->
                            if (effortPickAllowed(effort, effectiveEffort, pendingKey != null)) {
                                haptics.selection()
                                choose(group.id, model.id, effort)
                            }
                        },
                    )
                }
            }
            models.failures.forEach { failure ->
                Text(
                    stringResource(R.string.err_model_unavailable, "${failure.name}: ${failure.message}"),
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.error,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun ModelCard(
    model: ModelCatalogModel,
    selected: Boolean,
    selectedEffort: String?,
    providerName: String,
    busy: Boolean,
    switching: Boolean,
    onSelect: () -> Unit,
    onSelectEffort: (String) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val efforts = model.reasoning?.efforts.orEmpty()
    val container by animateColorAsState(
        targetValue = if (selected) scheme.secondaryContainer else scheme.surfaceContainerLow,
        animationSpec = tween(180),
        label = "modelCardFill",
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) scheme.primary else scheme.outlineVariant,
        animationSpec = tween(180),
        label = "modelCardStroke",
    )
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = container),
        border = BorderStroke(1.dp, borderColor),
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .selectable(selected = selected, enabled = !busy, role = Role.RadioButton, onClick = onSelect)
                    .heightIn(min = 60.dp)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        model.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = scheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        modelDescription(model, selected, providerName),
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.width(8.dp))
                if (switching) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        strokeWidth = 2.dp,
                        color = scheme.primary,
                    )
                } else {
                    RadioButton(selected = selected, onClick = null, enabled = !busy)
                }
            }
            if (selected && efforts.isNotEmpty()) {
                Column(
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        stringResource(R.string.models_reasoning_effort).uppercase(),
                        style = MaterialTheme.typography.labelMedium,
                        color = scheme.onSurfaceVariant,
                    )
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        efforts.forEachIndexed { index, effort ->
                            SegmentedButton(
                                selected = effort.id == selectedEffort,
                                onClick = { onSelectEffort(effort.id) },
                                enabled = !busy,
                                shape = SegmentedButtonDefaults.itemShape(index = index, count = efforts.size),
                                label = { Text(effort.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun modelDescription(model: ModelCatalogModel, selected: Boolean, providerName: String): String {
    model.description?.takeIf { it.isNotBlank() }?.let { return it }
    return if (selected) stringResource(R.string.ink_panel_model_default)
    else stringResource(R.string.ink_panel_model_available, providerName)
}

internal fun modelPickAllowed(isCurrent: Boolean, busy: Boolean): Boolean = !isCurrent && !busy

internal fun effortPickAllowed(picked: String, inForce: String?, busy: Boolean): Boolean =
    !busy && picked != inForce

internal fun modelSearchMatches(query: String, text: String): Boolean = query.lowercase().split(Regex("\\s+")).all { word ->
    var index = 0
    text.lowercase().forEach { if (index < word.length && it == word[index]) index++ }
    index == word.length
}
