package com.labteto.dshmobile.ui.screens.main

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import com.labteto.dshmobile.ui.components.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.labteto.dshmobile.shared.resources.Res
import com.labteto.dshmobile.shared.resources.common_cancel
import com.labteto.dshmobile.shared.resources.common_close
import com.labteto.dshmobile.shared.resources.common_ok
import com.labteto.dshmobile.shared.resources.ink_panel_permission_full_desc
import com.labteto.dshmobile.shared.resources.ink_panel_permission_readonly_desc
import com.labteto.dshmobile.shared.resources.ink_panel_permission_workspace_desc
import com.labteto.dshmobile.shared.resources.permission_confirm_ack
import com.labteto.dshmobile.shared.resources.permission_confirm_body
import com.labteto.dshmobile.shared.resources.permission_confirm_title
import com.labteto.dshmobile.shared.resources.permission_custom_hint
import com.labteto.dshmobile.shared.resources.permission_preset
import com.labteto.dshmobile.shared.resources.permission_preset_auto_desc
import com.labteto.dshmobile.ui.components.DsIcons
import com.labteto.dshmobile.core.wire.dto.FULL_ACCESS_PRESET
import com.labteto.dshmobile.core.wire.dto.PermissionSelect
import com.labteto.dshmobile.core.wire.dto.PresetOption
import com.labteto.dshmobile.ui.components.DS_SHEET_CLOSE_TAG
import com.labteto.dshmobile.ui.components.FeatherIcons
import com.labteto.dshmobile.ui.components.rememberDsHaptics
import kotlinx.coroutines.launch

/**
 * The permission-preset picker (design 14's permission block).
 *
 * Each option is a card with the glyph that names its reach, its own blurb, and — when it is the
 * one in force — the accent border and filled check. `custom` is a derived state, so it is never
 * offered as a target; the hint at the foot says why the current value matches no card.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PermissionMenu(
    select: PermissionSelect,
    current: String,
    onDismiss: () -> Unit,
    onPick: (String) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val haptics = rememberDsHaptics()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    // A pick slides the sheet away first and acts when it is gone, so the confirmation dialog or
    // the switch never opens over a window that is still being torn down.
    val hide = remember(sheetState, scope) {
        var hiding = false
        val request: (() -> Unit) -> Unit = { then ->
            if (!hiding) {
                hiding = true
                scope.launch { sheetState.hide() }.invokeOnCompletion { then() }
            }
        }
        request
    }
    ModalBottomSheet(
        onDismissRequest = {
            haptics.tap()
            onDismiss()
        },
        sheetState = sheetState,
        containerColor = scheme.surfaceContainerLow,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(Res.string.permission_preset),
                    style = MaterialTheme.typography.headlineSmall,
                    color = scheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                IconButton(
                    onClick = { hide { onDismiss() } },
                    modifier = Modifier.testTag(DS_SHEET_CLOSE_TAG),
                ) {
                    Icon(DsIcons.Close, contentDescription = stringResource(Res.string.common_close))
                }
            }
            select.selectable.forEach { option ->
                PermissionCard(
                    option = option,
                    selected = option.value == current,
                    onSelect = {
                        haptics.selection()
                        // The preset in force: there is nothing to switch, so the pick just closes.
                        hide { if (option.value == current) onDismiss() else onPick(option.value) }
                    },
                )
            }
            if (select.currentValue !in select.selectable.map { it.value }) {
                Text(
                    stringResource(Res.string.permission_custom_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.tertiary,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
        Box(Modifier.padding(bottom = 16.dp))
    }
}

/**
 * One preset as a card: reach glyph, name, and a one-line blurb. The app's own text for the two
 * presets it owns the wording of (see [permissionPresetDescriptionRes]), the harness's for the rest.
 */
@Composable
private fun PermissionCard(option: PresetOption, selected: Boolean, onSelect: () -> Unit) {
    val own = permissionPresetDescription(option.value, option.name)
    ChoiceCard(
        icon = permissionIcon(option.value),
        title = permissionPresetLabel(option.value, option.name),
        description = when {
            own != null -> own
            !option.description.isNullOrBlank() -> option.description.orEmpty()
            else -> permissionFallbackDescription(option.value)
        },
        selected = selected,
        warn = option.value == FULL_ACCESS_PRESET,
        onSelect = onSelect,
    )
}

/**
 * A radio card: glyph, title, one-line blurb, and the accent border and filled check when it is the
 * one chosen. The permission sheet's presets, and the built-in harness's command choice.
 *
 * @param warn the amber glyph and blurb of an option that removes a question (Full access).
 */
@Composable
fun ChoiceCard(
    icon: ImageVector,
    title: String,
    description: String,
    selected: Boolean,
    warn: Boolean,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val fullAccess = warn
    val fill by animateColorAsState(
        targetValue = if (selected) scheme.primaryContainer else scheme.surfaceContainerLow,
        animationSpec = tween(180, easing = FastOutSlowInEasing),
        label = "permissionCardFill",
    )
    val stroke by animateColorAsState(
        targetValue = if (selected) scheme.primary else scheme.outlineVariant,
        animationSpec = tween(180, easing = FastOutSlowInEasing),
        label = "permissionCardStroke",
    )
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = fill,
        border = BorderStroke(1.dp, stroke),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .semantics { this.selected = selected }
                .clickable(role = Role.RadioButton, onClick = onSelect)
                .heightIn(min = 64.dp)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Icon(
                icon,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = when {
                    fullAccess -> scheme.tertiary
                    selected -> scheme.primary
                    else -> scheme.onSurfaceVariant
                },
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    color = scheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    description,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (fullAccess) scheme.tertiary else scheme.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(4.dp))
            RadioButton(selected = selected, onClick = null)
        }
    }
}

/** The glyph that names a preset's reach. Ids are the harness's; unknown ones fall back to a tool. */
internal fun permissionIcon(value: String): ImageVector = when (value) {
    FULL_ACCESS_PRESET -> FeatherIcons.AlertTriangle
    ASK_COMMANDS_PRESET -> FeatherIcons.CheckSquare
    "read-only", "read", "readonly" -> FeatherIcons.FileText
    "workspace-write", "workspace", "write" -> FeatherIcons.Edit3
    else -> FeatherIcons.Tool
}

/** A short blurb for a preset the harness did not describe itself. */
@Composable
internal fun permissionFallbackDescription(value: String): String = when (value) {
    "read-only", "read", "readonly" -> stringResource(Res.string.ink_panel_permission_readonly_desc)
    FULL_ACCESS_PRESET -> stringResource(Res.string.ink_panel_permission_full_desc)
    "auto" -> stringResource(Res.string.permission_preset_auto_desc)
    else -> stringResource(Res.string.ink_panel_permission_workspace_desc)
}

/**
 * Full access removes the approval prompt for every subsequent tool call, so it takes a deliberate
 * acknowledgement rather than a single tap — the same gate the desktop client puts on it.
 */
@Composable
fun FullAccessConfirmDialog(onDismiss: () -> Unit, onConfirm: () -> Unit) {
    val haptics = rememberDsHaptics()
    var acknowledged by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = {
            haptics.tap()
            onDismiss()
        },
        title = { Text(stringResource(Res.string.permission_confirm_title), style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    stringResource(Res.string.permission_confirm_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.medium)
                        .clickable { acknowledged = !acknowledged }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Checkbox(
                        checked = acknowledged,
                        onCheckedChange = {
                            haptics.toggle(it)
                            acknowledged = it
                        },
                    )
                    Text(
                        stringResource(Res.string.permission_confirm_ack),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    haptics.confirm()
                    onConfirm()
                },
                enabled = acknowledged,
            ) { Text(stringResource(Res.string.common_ok)) }
        },
        dismissButton = {
            TextButton(
                onClick = {
                    haptics.reject()
                    onDismiss()
                },
            ) { Text(stringResource(Res.string.common_cancel)) }
        },
    )
}
