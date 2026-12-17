@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.labteto.dshmobile.ui.screens.harnesssettings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.labteto.dshmobile.R
import com.labteto.dshmobile.core.settings.DraftResult
import com.labteto.dshmobile.core.settings.FieldFailure
import com.labteto.dshmobile.core.settings.FieldProblem
import com.labteto.dshmobile.core.settings.FieldTraits
import com.labteto.dshmobile.core.settings.HarnessSettingsController
import com.labteto.dshmobile.core.settings.HarnessSettingsState
import com.labteto.dshmobile.core.settings.SettingsField
import com.labteto.dshmobile.core.settings.secretDraft
import com.labteto.dshmobile.ui.components.NoCopyTextToolbar
import com.labteto.dshmobile.ui.components.rememberDsHaptics
import com.labteto.dshmobile.ui.screens.main.technicalDisplay
import kotlinx.serialization.json.JsonPrimitive

/**
 * Entry for one value that never comes back from the harness: a key. The stored value is not shown,
 * only whether there is one; a new one can be typed or pasted, and the old one removed.
 *
 * The same pattern as the Models screen's key field: the text is masked, never offered to the
 * clipboard, kept in this composition only (not in saved state, not in a view model), and a link
 * that crosses the network unencrypted asks first. The screen that hosts it holds `SecureContent`.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SecretControl(
    label: String,
    status: String,
    hint: String?,
    /** False when the value is not this app's to change; [notWritableText] says why instead of a field. */
    writable: Boolean,
    notWritableText: String?,
    canRemove: Boolean,
    busy: Boolean,
    failure: FieldFailure?,
    cleartext: Boolean,
    hostLabel: String,
    removeTitle: String,
    removeBody: String,
    onSave: (String) -> Unit,
    onRemove: () -> Unit,
    onDismissFailure: () -> Unit,
    /** Set when other settings read the same credential: said under the status and again before a removal. */
    sharedNote: String? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val haptics = rememberDsHaptics()
    // The key's only home: this composition. Not saveable on purpose; it is gone with the page.
    var draft by remember { mutableStateOf("") }
    var shown by remember { mutableStateOf(false) }
    var askCleartext by remember { mutableStateOf(false) }
    var cleartextAccepted by remember { mutableStateOf(false) }
    var confirmRemove by remember { mutableStateOf(false) }
    var wasBusy by remember { mutableStateOf(false) }
    DisposableEffect(Unit) { onDispose { draft = "" } }

    // A save that landed empties the box; one that was refused keeps what was typed, so it can be fixed.
    LaunchedEffect(busy) {
        if (wasBusy && !busy && failure == null) draft = ""
        wasBusy = busy
    }
    LaunchedEffect(failure?.serial) { if (failure != null) haptics.reject() }

    val problem = (secretDraft(draft) as? DraftResult.Invalid)?.problem.takeIf { draft.isNotEmpty() }
    val canSave = writable && !busy && draft.isNotEmpty() && problem == null

    fun save() {
        if (!canSave) return
        if (cleartext && !cleartextAccepted) {
            askCleartext = true
            return
        }
        haptics.tap()
        onSave(draft.trim())
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, style = MaterialTheme.typography.titleSmall, color = scheme.onSurface)
        Text(
            status,
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurfaceVariant,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
        sharedNote?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = scheme.tertiary) }
        if (!writable) {
            notWritableText?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant) }
        } else {
            hint?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant) }
            val toolbar = LocalTextToolbar.current
            val safeToolbar = remember(toolbar) { NoCopyTextToolbar(toolbar) }
            val clipboard = LocalClipboardManager.current
            CompositionLocalProvider(LocalTextToolbar provides safeToolbar) {
                OutlinedTextField(
                    value = draft,
                    onValueChange = {
                        draft = it
                        if (failure != null) onDismissFailure()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !busy,
                    singleLine = true,
                    label = { Text(label) },
                    placeholder = {
                        Text(
                            stringResource(R.string.models_key_placeholder),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    },
                    isError = problem != null,
                    visualTransformation = if (shown) VisualTransformation.None else PasswordVisualTransformation(),
                    // A password field to the keyboard: no suggestions, no learning, no autocorrect.
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        autoCorrectEnabled = false,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(onDone = { save() }),
                    trailingIcon = {
                        IconButton(
                            onClick = {
                                haptics.tap()
                                shown = !shown
                            },
                        ) {
                            Icon(
                                if (shown) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                contentDescription = stringResource(if (shown) R.string.models_key_hide else R.string.models_key_show),
                                tint = scheme.onSurfaceVariant,
                            )
                        }
                    },
                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                )
            }
            problem?.let {
                Text(
                    if (it == FieldProblem.Required) stringResource(R.string.models_key_blank) else problemText(it, null, FieldTraits()),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.error,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            FailureLine(failure)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SettingsButton(
                    text = stringResource(if (busy) R.string.models_saving else R.string.models_save),
                    onClick = { save() },
                    enabled = canSave,
                    variant = SettingsButtonStyle.Primary,
                )
                SettingsButton(
                    text = stringResource(R.string.models_key_paste),
                    onClick = {
                        haptics.tap()
                        clipboard.getText()?.text?.let {
                            draft = it.trim()
                            if (failure != null) onDismissFailure()
                        }
                    },
                    enabled = !busy,
                    variant = SettingsButtonStyle.Ghost,
                    icon = Icons.Filled.ContentPaste,
                )
                if (canRemove) {
                    SettingsButton(
                        text = stringResource(R.string.hs_remove),
                        onClick = {
                            haptics.tap()
                            confirmRemove = true
                        },
                        enabled = !busy,
                        variant = SettingsButtonStyle.Ghost,
                        description = stringResource(R.string.hs_remove_item, label),
                    )
                }
            }
        }
    }

    if (askCleartext) {
        AlertDialog(
            onDismissRequest = { askCleartext = false },
            title = { Text(stringResource(R.string.models_cleartext_title)) },
            text = { Text(stringResource(R.string.models_cleartext_body, technicalDisplay(hostLabel))) },
            confirmButton = {
                TextButton(
                    onClick = {
                        askCleartext = false
                        cleartextAccepted = true
                        save()
                    },
                ) {
                    Text(stringResource(R.string.models_cleartext_send), color = scheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { askCleartext = false }) {
                    Text(stringResource(R.string.common_cancel))
                }
            },
        )
    }
    if (confirmRemove) {
        AlertDialog(
            onDismissRequest = { confirmRemove = false },
            title = { Text(removeTitle) },
            text = { Text(if (sharedNote == null) removeBody else "$removeBody\n\n$sharedNote") },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmRemove = false
                        haptics.reject()
                        onRemove()
                    },
                ) {
                    Text(stringResource(R.string.hs_remove), color = scheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmRemove = false }) {
                    Text(stringResource(R.string.common_cancel))
                }
            },
        )
    }
}


/**
 * A secret field of a namespace the app has no page for: the value goes in through `settings/mutate`
 * (the harness strips it from every answer) and only "set or not" ever comes back.
 */
@Composable
internal fun GenericSecretField(
    field: SettingsField,
    label: String,
    hint: String?,
    state: HarnessSettingsState,
    controller: HarnessSettingsController,
    hostLabel: String,
) {
    SecretControl(
        label = label,
        status = stringResource(if (field.secretSet) R.string.hs_secret_set else R.string.hs_secret_unset),
        hint = hint,
        writable = state.writable,
        notWritableText = stringResource(R.string.hs_read_only),
        canRemove = field.secretSet && state.writable,
        busy = field.id in state.writing,
        failure = state.failures[field.id],
        cleartext = controller.cleartext,
        hostLabel = hostLabel,
        removeTitle = stringResource(R.string.hs_secret_remove_title),
        removeBody = stringResource(R.string.hs_secret_remove_body),
        onSave = { controller.set(field, JsonPrimitive(it)) },
        onRemove = { controller.reset(field) },
        onDismissFailure = { controller.dismissFailure(field.id) },
    )
}
