@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.labteto.dshmobile.ui.screens.harnesssettings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.labteto.dshmobile.R
import com.labteto.dshmobile.core.settings.DraftResult
import com.labteto.dshmobile.core.settings.FieldFailure
import com.labteto.dshmobile.core.settings.FieldKind
import com.labteto.dshmobile.core.settings.FieldProblem
import com.labteto.dshmobile.core.settings.FieldTraits
import com.labteto.dshmobile.core.settings.HarnessSettingsController
import com.labteto.dshmobile.core.settings.HarnessSettingsState
import com.labteto.dshmobile.core.settings.SettingsFailure
import com.labteto.dshmobile.core.settings.SettingsField
import com.labteto.dshmobile.core.settings.TextAction
import com.labteto.dshmobile.core.settings.TextExit
import com.labteto.dshmobile.core.settings.draftFromChoice
import com.labteto.dshmobile.core.settings.draftFromList
import com.labteto.dshmobile.core.settings.draftFromSelection
import com.labteto.dshmobile.core.settings.draftFromText
import com.labteto.dshmobile.core.settings.fieldText
import com.labteto.dshmobile.core.settings.formatNumber
import com.labteto.dshmobile.core.settings.keepsFocusOnDone
import com.labteto.dshmobile.core.settings.textAction
import com.labteto.dshmobile.core.settings.valuesEquivalent
import com.labteto.dshmobile.ui.screens.main.technicalDisplay
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull

/** The M3 button tone a settings control uses. */
internal enum class SettingsButtonStyle { Primary, Outline, Ghost, Danger }

/**
 * One field of one namespace, drawn for its kind and saved the way the Settings screen saves: a
 * switch or a choice the moment it is touched, a text or number box when its keyboard says Done
 * or it loses focus. A refusal puts the previous value back and says why, next to the field.
 */
@Composable
internal fun SettingsFieldControl(
    field: SettingsField,
    words: FieldText,
    state: HarnessSettingsState,
    controller: HarnessSettingsController,
    hostLabel: String,
) {
    val label = words.labelRes?.let { stringResource(it) } ?: words.label ?: field.key
    val hint = words.hint?.let { res -> words.hintArg?.let { stringResource(res, technicalDisplay(it)) } ?: stringResource(res) }
        ?: field.description
    val unit = words.unit?.let { stringResource(it) }
    val busy = field.id in state.writing
    val shown = if (busy) state.writing[field.id] ?: field.baseValue else field.value
    val failure = state.failures[field.id]
    val onSet: (JsonElement) -> Unit = { controller.set(field, it) }
    val onReset: () -> Unit = { controller.reset(field) }
    val onDismiss: () -> Unit = { controller.dismissFailure(field.id) }

    when (val kind = field.kind) {
        FieldKind.Toggle -> {
            val checked = (shown as? JsonPrimitive)?.booleanOrNull == true
            SettingsToggleRow(
                label = label,
                checked = checked,
                hint = hint,
                enabled = state.writable,
            ) {
                onSet(JsonPrimitive(!checked))
            }
            OverrideLine(label, field.overridden, state.writable, busy, onReset)
            FailureLine(failure)
        }
        is FieldKind.Number, is FieldKind.Text -> TextualField(
            field, label, hint, unit, words.traits, words.technical, state.writable, failure, onSet, onReset, onDismiss,
        )
        is FieldKind.Choice -> ChoiceField(field, kind, label, hint, shown, state.writable, busy, failure, onSet, onReset)
        is FieldKind.StringList -> StringListField(field, label, hint, shown, state.writable, failure, onSet, onReset)
        is FieldKind.ChoiceList -> ChoiceListField(field, kind, label, hint, shown, state.writable, failure, onSet, onReset)
        FieldKind.Secret -> GenericSecretField(field, label, hint, state, controller, hostLabel)
        is FieldKind.ReadOnly -> ReadOnlyField(label, hint, shown)
    }
}

/** A Material 3 list row with a switch, used for boolean settings fields. */
@Composable
internal fun SettingsToggleRow(
    label: String,
    checked: Boolean,
    hint: String?,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    androidx.compose.material3.ListItem(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .toggleable(value = checked, enabled = enabled, role = Role.Switch) { onCheckedChange(it) },
        colors = androidx.compose.material3.ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
        headlineContent = { Text(label, style = MaterialTheme.typography.bodyLarge) },
        supportingContent = hint?.let { { Text(it, style = MaterialTheme.typography.bodySmall) } },
        trailingContent = {
            androidx.compose.material3.Switch(
                checked = checked,
                onCheckedChange = null,
                enabled = enabled,
            )
        },
    )
}

/** A small tonal label for "Changed" and similar state. */
@Composable
internal fun SettingsTag(text: String, warn: Boolean = false, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.small,
        color = if (warn) scheme.tertiaryContainer else scheme.secondaryContainer,
        contentColor = if (warn) scheme.onTertiaryContainer else scheme.onSecondaryContainer,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelSmall,
            color = if (warn) scheme.onTertiaryContainer else scheme.onSecondaryContainer,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** The label of a field and, beside it, a tag that says it differs from the harness's default. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FieldHeader(label: String, overridden: Boolean) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            label,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.align(Alignment.CenterVertically),
        )
        if (overridden) {
            SettingsTag(
                stringResource(R.string.hs_overridden),
                modifier = Modifier.align(Alignment.CenterVertically),
            )
        }
    }
}

/**
 * A button that is at least 48dp tall and wraps its words at large text sizes. [description] is what
 * a screen reader says when the visible words are not enough on their own ("Reset to default" for
 * which field?).
 */
@Composable
internal fun SettingsButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    variant: SettingsButtonStyle = SettingsButtonStyle.Outline,
    description: String? = null,
    icon: ImageVector? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val base = modifier
        .heightIn(min = 48.dp)
        .then(if (description != null) Modifier.semantics { contentDescription = description } else Modifier)
    val content: @Composable () -> Unit = {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
        }
        Text(text, textAlign = TextAlign.Center)
    }
    when (variant) {
        SettingsButtonStyle.Primary -> Button(onClick = onClick, modifier = base, enabled = enabled) { content() }
        SettingsButtonStyle.Outline -> OutlinedButton(onClick = onClick, modifier = base, enabled = enabled) { content() }
        SettingsButtonStyle.Ghost -> TextButton(onClick = onClick, modifier = base, enabled = enabled) { content() }
        SettingsButtonStyle.Danger -> TextButton(
            onClick = onClick,
            modifier = base,
            enabled = enabled,
            colors = ButtonDefaults.textButtonColors(contentColor = scheme.error),
        ) { content() }
    }
}

// ------------------------------------------------------------------------------ text and number

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TextualField(
    field: SettingsField,
    label: String,
    hint: String?,
    unit: String?,
    traits: FieldTraits,
    technical: Boolean,
    writable: Boolean,
    failure: FieldFailure?,
    onSet: (JsonElement) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val focusManager = LocalFocusManager.current
    var text by rememberSaveable(field.ns, field.key) { mutableStateOf(fieldText(field.value)) }
    var edited by rememberSaveable(field.ns, field.key) { mutableStateOf(false) }
    var hadFocus by remember { mutableStateOf(false) }

    LaunchedEffect(field.value) { if (!edited) text = fieldText(field.value) }
    LaunchedEffect(failure?.serial) {
        if (failure != null) {
            text = fieldText(field.value)
            edited = false
        }
    }

    val draft = field.draftFromText(text, traits)
    val problem = (draft as? DraftResult.Invalid)?.problem
    val showProblem = edited && problem != null
    fun leave(exit: TextExit) {
        when (val action = field.textAction(text, traits, edited, exit)) {
            is TextAction.Send -> {
                edited = false
                onSet(action.value)
            }
            TextAction.Restore -> {
                edited = false
                text = fieldText(field.value)
            }
            TextAction.Keep -> Unit
        }
    }

    val latestLeave by rememberUpdatedState { leave(TextExit.Dispose) }
    DisposableEffect(Unit) { onDispose { latestLeave() } }

    val whole = (field.kind as? FieldKind.Number)?.let { it.whole || traits.whole }
    val keyboard = when {
        field.kind is FieldKind.Number -> if (whole == true) KeyboardType.Number else KeyboardType.Decimal
        technical -> KeyboardType.Uri
        else -> KeyboardType.Text
    }
    val textStyle = if (technical) {
        MaterialTheme.typography.bodyMedium.copy(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace, textDirection = TextDirection.Ltr)
    } else {
        MaterialTheme.typography.bodyLarge
    }

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        FieldHeader(label, field.overridden)
        OutlinedTextField(
            value = text,
            onValueChange = {
                text = it
                edited = true
                if (failure != null) onDismiss()
            },
            modifier = Modifier
                .fillMaxWidth()
                .onFocusChanged { state ->
                    if (hadFocus && !state.isFocused) leave(TextExit.Blur)
                    hadFocus = state.isFocused
                },
            enabled = writable,
            singleLine = true,
            isError = showProblem,
            textStyle = textStyle,
            suffix = unit?.let { { Text(it, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant) } },
            keyboardOptions = KeyboardOptions(keyboardType = keyboard, autoCorrectEnabled = false, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = {
                val keepFocus = field.keepsFocusOnDone(text, traits, edited)
                leave(TextExit.Done)
                if (!keepFocus) focusManager.clearFocus()
            }),
        )
        if (showProblem && problem != null) {
            Text(
                problemText(problem, field.kind, traits),
                style = MaterialTheme.typography.bodySmall,
                color = scheme.error,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        } else if (hint != null) {
            Text(hint, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
        }
        FailureLine(failure)
        if (field.overridden && writable) {
            SettingsButton(
                text = stringResource(R.string.hs_reset),
                onClick = {
                    edited = false
                    text = fieldText(field.baseValue)
                    onReset()
                },
                variant = SettingsButtonStyle.Ghost,
                description = stringResource(R.string.hs_reset_for, label),
            )
        }
    }
}

/**
 * The marker and the way back for a control that has no label row of its own (a switch): a word,
 * "Changed", and "Reset to default", only while the value carries an override.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun OverrideLine(label: String, overridden: Boolean, writable: Boolean, busy: Boolean, onReset: () -> Unit) {
    if (!overridden) return
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        SettingsTag(stringResource(R.string.hs_overridden), modifier = Modifier.align(Alignment.CenterVertically))
        if (writable) {
            SettingsButton(
                text = stringResource(R.string.hs_reset),
                onClick = onReset,
                enabled = !busy,
                variant = SettingsButtonStyle.Ghost,
                description = stringResource(R.string.hs_reset_for, label),
            )
        }
    }
}

// ----------------------------------------------------------------------------------------- choices

@Composable
private fun ChoiceField(
    field: SettingsField,
    kind: FieldKind.Choice,
    label: String,
    hint: String?,
    shown: JsonElement?,
    writable: Boolean,
    busy: Boolean,
    failure: FieldFailure?,
    onSet: (JsonElement) -> Unit,
    onReset: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        FieldHeader(label, field.overridden)
        hint?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        kind.options.forEach { option ->
            val selected = valuesEquivalent(option.value, shown)
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .selectable(selected = selected, enabled = writable, role = Role.RadioButton) {
                        if (!selected) {
                            (field.draftFromChoice(option.value) as? DraftResult.Write)?.let { onSet(it.value) }
                        }
                    },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected = selected, onClick = null, enabled = writable)
                Spacer(Modifier.width(12.dp))
                Text(option.label, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
            }
        }
        FailureLine(failure)
        if (field.overridden && writable) {
            SettingsButton(
                text = stringResource(R.string.hs_reset),
                onClick = onReset,
                enabled = !busy,
                variant = SettingsButtonStyle.Ghost,
                description = stringResource(R.string.hs_reset_for, label),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChoiceListField(
    field: SettingsField,
    kind: FieldKind.ChoiceList,
    label: String,
    hint: String?,
    shown: JsonElement?,
    writable: Boolean,
    failure: FieldFailure?,
    onSet: (JsonElement) -> Unit,
    onReset: () -> Unit,
) {
    val chosen = (shown as? JsonArray).orEmpty().filterIsInstance<JsonPrimitive>()
    var problem by remember { mutableStateOf<FieldProblem?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        FieldHeader(label, field.overridden)
        hint?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        kind.options.forEach { option ->
            val checked = chosen.any { valuesEquivalent(it, option.value) }
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .toggleable(value = checked, enabled = writable, role = Role.Checkbox) { on ->
                        val next = kind.options.map { it.value }.filter { value ->
                            if (valuesEquivalent(value, option.value)) on else chosen.any { valuesEquivalent(it, value) }
                        }
                        when (val draft = field.draftFromSelection(next)) {
                            is DraftResult.Write -> {
                                problem = null
                                onSet(draft.value)
                            }
                            is DraftResult.Invalid -> problem = draft.problem
                        }
                    },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(checked = checked, onCheckedChange = null, enabled = writable)
                Spacer(Modifier.width(12.dp))
                Text(option.label, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
            }
        }
        problem?.let { Text(problemText(it, field.kind, FieldTraits()), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
        FailureLine(failure)
        if (field.overridden && writable) {
            SettingsButton(
                stringResource(R.string.hs_reset), onReset, variant = SettingsButtonStyle.Ghost,
                description = stringResource(R.string.hs_reset_for, label),
            )
        }
    }
}

// ------------------------------------------------------------------------------------ string list

@Composable
private fun StringListField(
    field: SettingsField,
    label: String,
    hint: String?,
    shown: JsonElement?,
    writable: Boolean,
    failure: FieldFailure?,
    onSet: (JsonElement) -> Unit,
    onReset: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val items = (shown as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
    var draft by rememberSaveable(field.ns, field.key) { mutableStateOf("") }
    var problem by remember { mutableStateOf<FieldProblem?>(null) }

    fun commit(next: List<String>) {
        when (val result = field.draftFromList(next)) {
            is DraftResult.Write -> {
                problem = null
                onSet(result.value)
            }
            is DraftResult.Invalid -> problem = result.problem
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        FieldHeader(label, field.overridden)
        hint?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant) }
        items.forEach { item ->
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    technicalDisplay(item),
                    style = MaterialTheme.typography.bodyMedium.copy(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace),
                    color = scheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                IconButton(
                    onClick = { commit(items - item) },
                    enabled = writable,
                ) {
                    Icon(
                        Icons.Filled.Close,
                        contentDescription = stringResource(R.string.hs_remove_item, item),
                    )
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it },
                modifier = Modifier.weight(1f),
                enabled = writable,
                singleLine = true,
                placeholder = { Text(stringResource(R.string.hs_new_item), style = MaterialTheme.typography.bodyMedium) },
                textStyle = MaterialTheme.typography.bodyLarge,
                keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = {
                    if (draft.isNotBlank()) {
                        commit(items + draft)
                        draft = ""
                    }
                }),
            )
            SettingsButton(
                text = stringResource(R.string.hs_add),
                onClick = {
                    commit(items + draft)
                    draft = ""
                },
                enabled = writable && draft.isNotBlank(),
            )
        }
        problem?.let { Text(problemText(it, field.kind, FieldTraits()), style = MaterialTheme.typography.bodySmall, color = scheme.error) }
        FailureLine(failure)
        if (field.overridden && writable) {
            SettingsButton(
                stringResource(R.string.hs_reset), onReset, variant = SettingsButtonStyle.Ghost,
                description = stringResource(R.string.hs_reset_for, label),
            )
        }
    }
}

// ------------------------------------------------------------------------------------- read only

/** A field this app cannot edit: its name, its value as the harness holds it, and why it is only shown. */
@Composable
private fun ReadOnlyField(label: String, hint: String?, shown: JsonElement?) {
    val scheme = MaterialTheme.colorScheme
    val value = when (shown) {
        null, JsonNull -> "-"
        is JsonPrimitive -> shown.contentOrNull.orEmpty()
        else -> shown.toString()
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(vertical = 8.dp)) {
        Text(label, style = MaterialTheme.typography.titleSmall, color = scheme.onSurface)
        Text(
            technicalDisplay(value),
            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace, textDirection = TextDirection.Ltr),
            color = scheme.onSurfaceVariant,
            maxLines = 8,
            overflow = TextOverflow.Ellipsis,
        )
        hint?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant) }
        Text(stringResource(R.string.hs_readonly_note), style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
    }
}

// ------------------------------------------------------------------------------ problems, failures

/** The sentence for what is wrong with a typed value, with the limits in it. */
@Composable
internal fun problemText(problem: FieldProblem, kind: FieldKind?, traits: FieldTraits): String {
    val number = kind as? FieldKind.Number
    val min = listOfNotNull(number?.min, traits.min).maxOrNull()
    val max = listOfNotNull(number?.max, traits.max).minOrNull()
    val whole = number?.whole == true || traits.whole
    return when (problem) {
        FieldProblem.Required -> stringResource(if (number != null) R.string.hs_err_number else R.string.hs_err_required)
        FieldProblem.NotANumber -> stringResource(R.string.hs_err_number)
        FieldProblem.NotWhole -> stringResource(R.string.hs_err_whole)
        is FieldProblem.NotMultiple -> stringResource(R.string.hs_err_step, formatBound(problem.step))
        is FieldProblem.TooSmall ->
            if (max != null && whole) stringResource(R.string.hs_err_range, formatBound(problem.min), formatBound(max))
            else stringResource(R.string.hs_err_min, formatBound(problem.min))
        is FieldProblem.TooLarge ->
            if (min != null && whole) stringResource(R.string.hs_err_range, formatBound(min), formatBound(problem.max))
            else stringResource(R.string.hs_err_max, formatBound(problem.max))
        is FieldProblem.TooShort -> stringResource(R.string.hs_err_min_length, problem.min.toString())
        is FieldProblem.TooLong -> stringResource(R.string.hs_err_max_length, problem.max.toString())
        FieldProblem.WrongFormat -> stringResource(R.string.hs_err_format)
        FieldProblem.NotAnUrl -> stringResource(R.string.models_endpoint_invalid)
        FieldProblem.NotAnOption -> stringResource(R.string.hs_err_option)
        is FieldProblem.TooFewItems -> stringResource(R.string.hs_err_min_items, problem.min.toString())
        is FieldProblem.TooManyItems -> stringResource(R.string.hs_err_max_items, problem.max.toString())
        FieldProblem.KeyFormat -> stringResource(R.string.models_key_format)
    }
}

/** A limit as a person writes it: `50`, not `50.0`. */
internal fun formatBound(value: Double): String = formatNumber(value)

/** What went wrong with the last save of a field, in words, with the harness's own message. */
@Composable
internal fun FailureLine(failure: FieldFailure?) {
    if (failure == null) return
    FailureText(failure.failure)
}

@Composable
internal fun FailureText(failure: SettingsFailure) {
    val (text, detail) = when (failure) {
        is SettingsFailure.Rejected -> stringResource(R.string.hs_fail_rejected) to failure.detail
        SettingsFailure.Conflict -> stringResource(R.string.hs_fail_conflict) to null
        is SettingsFailure.Unreachable -> stringResource(R.string.hs_fail_unreachable) to failure.detail
        SettingsFailure.Unavailable -> stringResource(R.string.hs_unsupported) to null
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive },
        )
        SettingsDiagnostics(detail)
    }
}

/** Technical detail folded under a failure or an error card: a compact, selectable monospace note. */
@Composable
internal fun SettingsDiagnostics(text: String?) {
    if (text.isNullOrBlank()) return
    Text(
        technicalDisplay(text),
        style = MaterialTheme.typography.bodySmall.copy(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 10,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
internal fun radioColors() = RadioButtonDefaults.colors()

@Composable
internal fun checkboxColors() = CheckboxDefaults.colors()

private fun JsonArray?.orEmpty(): List<JsonElement> = this ?: emptyList()
