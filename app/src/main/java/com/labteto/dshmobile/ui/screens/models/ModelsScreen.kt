@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.labteto.dshmobile.ui.screens.models

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.MediumFlexibleTopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.labteto.dshmobile.R
import com.labteto.dshmobile.models.EditorResult
import com.labteto.dshmobile.models.EditorWork
import com.labteto.dshmobile.models.KeyProblem
import com.labteto.dshmobile.models.ModelsController
import com.labteto.dshmobile.models.ModelsNotice
import com.labteto.dshmobile.models.ModelsPhase
import com.labteto.dshmobile.models.ModelsState
import com.labteto.dshmobile.models.ModelsTarget
import com.labteto.dshmobile.models.ProviderFamily
import com.labteto.dshmobile.models.ProviderRow
import com.labteto.dshmobile.models.ProviderStatus
import com.labteto.dshmobile.models.status
import com.labteto.dshmobile.models.baseUrlLooksValid
import com.labteto.dshmobile.models.keyProblemOf
import com.labteto.dshmobile.ui.components.NoCopyTextToolbar
import com.labteto.dshmobile.ui.components.PlatformBackHandler
import com.labteto.dshmobile.ui.components.SecureContent
import com.labteto.dshmobile.ui.components.clickable
import com.labteto.dshmobile.ui.components.rememberDsHaptics
import com.labteto.dshmobile.ui.screens.main.technicalDisplay
import kotlinx.coroutines.launch

/**
 * Models and API keys: the providers the harness knows, whether each can answer, and a key field
 * for each. Everything is written to the harness and kept there; see [ModelsController].
 *
 * The page calls [SecureContent] so a key on screen is not in the recents thumbnail or a
 * screenshot. The key's text lives only in this composition: never in a saved-state bundle, the
 * controller's state, a log line or the clipboard.
 *
 * [target] is resolved once when the page opens: the connected harness, or the built-in one
 * reached on its own before the app connects to it.
 */
@Composable
fun ModelsScreen(
    target: suspend () -> ModelsTarget?,
    onClose: () -> Unit,
    onChanged: () -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    var controller by remember { mutableStateOf<ModelsController?>(null) }
    var unreachable by remember { mutableStateOf(false) }
    var hostLabel by remember { mutableStateOf("") }
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(Unit) {
        val resolved = target()
        if (resolved == null) {
            unreachable = true
        } else {
            hostLabel = resolved.hostLabel
            controller = ModelsController(resolved.port, scope, resolved.cleartext, onChanged = onChanged).also { it.load() }
        }
    }
    SecureContent()
    PlatformBackHandler(enabled = true, onBack = onClose)
    val scheme = MaterialTheme.colorScheme
    Surface(modifier = Modifier.fillMaxSize(), color = scheme.surfaceContainer) {
        Scaffold(
            modifier = Modifier.fillMaxSize().imePadding(),
            containerColor = scheme.surfaceContainer,
            topBar = {
                MediumFlexibleTopAppBar(
                    title = {
                        Text(
                            stringResource(R.string.models_keys_title),
                            style = MaterialTheme.typography.titleLargeEmphasized,
                            modifier = Modifier.semantics { heading() },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    navigationIcon = {
                        FilledTonalIconButton(onClick = onClose) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.common_back),
                            )
                        }
                    },
                    actions = {
                        FilledTonalIconButton(onClick = { controller?.load() }, enabled = controller != null) {
                            Icon(
                                Icons.Filled.Refresh,
                                contentDescription = stringResource(R.string.ux_a_refresh),
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = scheme.surfaceContainerLowest,
                        titleContentColor = scheme.onSurface,
                        navigationIconContentColor = scheme.onSurface,
                        actionIconContentColor = scheme.onSurface,
                    ),
                )
            },
            snackbarHost = { SnackbarHost(snackbar) },
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Column(
                    modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(bottom = 32.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (hostLabel.isNotBlank()) {
                        Text(
                            technicalDisplay(hostLabel),
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            color = scheme.onSurfaceVariant,
                        )
                    }
                    val c = controller
                    when {
                        unreachable -> Notice(stringResource(R.string.common_offline), warning = true)
                        c == null -> Loading()
                        else -> {
                            val state by c.state.collectAsState()
                            ModelsBody(state, c, hostLabel, snackbar)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ModelsBody(
    state: ModelsState,
    controller: ModelsController,
    hostLabel: String,
    snackbar: SnackbarHostState,
) {
    val scheme = MaterialTheme.colorScheme
    val haptics = rememberDsHaptics()
    val scope = rememberCoroutineScope()
    Text(stringResource(R.string.models_intro), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
    if (state.cleartext) Notice(stringResource(R.string.models_cleartext_plate), warning = true)

    val noticeText = state.notice?.let { noticeText(it) }
    LaunchedEffect(state.notice) {
        if (noticeText != null) {
            haptics.confirm()
            scope.launch { snackbar.showSnackbar(noticeText) }
            controller.dismissNotice()
        }
    }

    when (val phase = state.phase) {
        ModelsPhase.Loading -> Loading()
        ModelsPhase.Unsupported -> Notice(stringResource(R.string.models_unsupported), warning = false)
        is ModelsPhase.Failed -> {
            Notice(stringResource(R.string.models_load_failed), warning = true, detail = phase.message)
            OutlinedButton(onClick = controller::load, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.common_retry))
            }
        }
        ModelsPhase.Ready -> {
            val directory = state.directory ?: return
            if (!directory.writable) Notice(stringResource(R.string.models_read_only), warning = false)
            directory.credentialError?.let { Notice(stringResource(R.string.models_credentials_unknown), warning = true, detail = it) }
            if (directory.rows.isEmpty()) Notice(stringResource(R.string.models_empty), warning = false)
            if (directory.yours.isNotEmpty()) {
                Text(
                    stringResource(R.string.models_section_yours),
                    style = MaterialTheme.typography.titleSmall,
                    color = scheme.primary,
                    modifier = Modifier.semantics { heading() },
                )
                directory.yours.forEach { row -> ProviderCard(row, state, controller, hostLabel) }
            }
            if (directory.addable.isNotEmpty()) {
                Text(
                    stringResource(R.string.models_section_add),
                    style = MaterialTheme.typography.titleSmall,
                    color = scheme.primary,
                    modifier = Modifier.semantics { heading() },
                )
                Text(stringResource(R.string.models_add_hint), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                var query by remember { mutableStateOf("") }
                if (directory.addable.size > 8) {
                    val searchLabel = stringResource(R.string.common_search)
                    OutlinedTextField(
                        shape = RoundedCornerShape(22.dp),
                        value = query,
                        onValueChange = { query = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        placeholder = { Text(searchLabel) },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    )
                }
                val shown = directory.addable
                    .filter { query.isBlank() || it.displayName.contains(query.trim(), ignoreCase = true) || it.provider.contains(query.trim(), ignoreCase = true) }
                if (shown.isNotEmpty()) {
                    OutlinedCard(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.outlinedCardColors(containerColor = scheme.surfaceContainerLowest),
                    ) {
                        Column {
                            shown.forEachIndexed { index, row ->
                                if (index > 0) HorizontalDivider(color = scheme.outlineVariant)
                                ProviderCard(row, state, controller, hostLabel, grouped = true)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun noticeText(notice: ModelsNotice): String = when (notice) {
    is ModelsNotice.Saved -> stringResource(if (notice.restartNeeded) R.string.models_saved_restart else R.string.models_saved, notice.displayName)
    is ModelsNotice.KeyRemoved -> stringResource(R.string.models_key_removed, notice.displayName)
    is ModelsNotice.ProviderRemoved -> stringResource(R.string.models_provider_removed, notice.displayName)
}

@Composable
private fun ProviderCard(row: ProviderRow, state: ModelsState, controller: ModelsController, hostLabel: String, grouped: Boolean = false) {
    val scheme = MaterialTheme.colorScheme
    val haptics = rememberDsHaptics()
    val open = state.editor?.provider == row.provider
    val status = row.status
    val statusText = statusText(status)
    val canOpen = !row.isAccount && row.settingsNs.isNotEmpty()
    val dotColor = when (status) {
        ProviderStatus.Ready, ProviderStatus.SignedIn -> scheme.primary
        ProviderStatus.NeedsKey, ProviderStatus.NotActive -> scheme.tertiary
        ProviderStatus.NotSetUp -> scheme.outline
    }
    val content: @Composable () -> Unit = {
        Column {
            ListItem(
                modifier = Modifier
                    .fillMaxWidth()
                    .animateContentSize()
                    .then(
                        if (!canOpen) {
                            Modifier
                        } else {
                            Modifier
                                .clickable(role = Role.Button, onClickLabel = row.displayName) {
                                    haptics.tap()
                                    if (open) controller.close() else controller.open(row.provider)
                                }
                        },
                    )
                    .semantics(mergeDescendants = true) { stateDescription = statusText },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                leadingContent = {
                    Box(
                        Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(dotColor),
                    )
                },
                headlineContent = {
                    Text(
                        row.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        color = scheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                supportingContent = if (!grouped || status != ProviderStatus.NotSetUp) {
                    {
                        Text(
                            statusText,
                            style = MaterialTheme.typography.bodySmall,
                            color = when (status) {
                                ProviderStatus.Ready, ProviderStatus.SignedIn -> scheme.primary
                                ProviderStatus.NeedsKey, ProviderStatus.NotActive -> scheme.tertiary
                                ProviderStatus.NotSetUp -> scheme.onSurfaceVariant
                            },
                        )
                    }
                } else {
                    null
                },
                trailingContent = if (canOpen) {
                    {
                        Icon(
                            Icons.Filled.ExpandMore,
                            contentDescription = null,
                            tint = scheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp).rotate(if (open) 180f else 0f),
                        )
                    }
                } else {
                    null
                },
            )
            row.error?.let { error ->
                Text(
                    stringResource(R.string.models_provider_error, error),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.error,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
                )
            }
            AnimatedVisibility(
                visible = open,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically(),
            ) {
                val editor = state.editor
                if (editor != null && editor.provider == row.provider) {
                    ProviderEditor(row, state, controller, hostLabel)
                }
            }
        }
    }
    if (grouped) {
        Box(Modifier.fillMaxWidth()) { content() }
    } else {
        OutlinedCard(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.outlinedCardColors(containerColor = scheme.surfaceContainerLowest),
            border = BorderStroke(1.dp, if (open) scheme.primary else scheme.outlineVariant),
        ) {
            content()
        }
    }
}

@Composable
private fun statusText(status: ProviderStatus): String = stringResource(
    when (status) {
        ProviderStatus.Ready -> R.string.models_status_ready
        ProviderStatus.NeedsKey -> R.string.models_status_needs_key
        ProviderStatus.SignedIn -> R.string.models_status_signed_in
        ProviderStatus.NotActive -> R.string.models_status_not_active
        ProviderStatus.NotSetUp -> R.string.models_status_not_set_up
    },
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProviderEditor(row: ProviderRow, state: ModelsState, controller: ModelsController, hostLabel: String) {
    val scheme = MaterialTheme.colorScheme
    val haptics = rememberDsHaptics()
    val editor = state.editor ?: return
    // The key's only home: this composition. Not saveable on purpose; it is gone with the editor.
    var key by remember(row.provider) { mutableStateOf("") }
    var shown by remember(row.provider) { mutableStateOf(false) }
    var endpointOpen by remember(row.provider) { mutableStateOf(row.baseUrl != null) }
    var confirmRemoveKey by remember { mutableStateOf(false) }
    var confirmRemoveProvider by remember { mutableStateOf(false) }
    DisposableEffect(row.provider) { onDispose { key = "" } }
    val focus = remember { FocusRequester() }
    LaunchedEffect(row.provider) { runCatching { focus.requestFocus() } }

    val busy = editor.work != null
    val problem = keyProblemOf(key)
    val canSave = controller.canSave(key)
    fun save() {
        if (!controller.canSave(key)) return
        haptics.tap()
        controller.save(key)
    }
    LaunchedEffect(editor.result) { if (editor.result is EditorResult.Failed || editor.result == EditorResult.Conflict) haptics.reject() }
    LaunchedEffect(editor.result) { if (editor.result is EditorResult.Checked) haptics.confirm() }

    Column(
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (row.keyStored) Text(stringResource(R.string.models_key_saved_line), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
        if (!row.keyWritable) {
            Text(stringResource(R.string.models_key_from_env), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
        } else {
            val toolbar = LocalTextToolbar.current
            val safeToolbar = remember(toolbar) { NoCopyTextToolbar(toolbar) }
            val clipboard = LocalClipboardManager.current
            CompositionLocalProvider(LocalTextToolbar provides safeToolbar) {
                OutlinedTextField(
                        shape = RoundedCornerShape(22.dp),
                    value = key,
                    onValueChange = {
                        key = it
                        controller.keyEdited()
                    },
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                    enabled = !busy,
                    singleLine = true,
                    label = { Text(stringResource(R.string.models_key_label)) },
                    placeholder = {
                        Text(
                            stringResource(if (row.keyStored) R.string.models_key_placeholder_saved else R.string.models_key_placeholder),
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
                            )
                        }
                    },
                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(
                    onClick = {
                        haptics.tap()
                        clipboard.getText()?.text?.let {
                            key = it.trim()
                            controller.keyEdited()
                        }
                    },
                    enabled = !busy,
                ) {
                    Icon(Icons.Filled.ContentPaste, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.models_key_paste))
                }
            }
            problem?.let {
                Text(
                    stringResource(if (it == KeyProblem.Blank) R.string.models_key_blank else R.string.models_key_format),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.error,
                )
            }
        }

        if (row.family != ProviderFamily.Other) {
            if (!endpointOpen) {
                TextButton(
                    onClick = {
                        haptics.tap()
                        endpointOpen = true
                    },
                    enabled = !busy,
                ) {
                    Text(stringResource(R.string.models_endpoint_toggle))
                }
            }
            AnimatedVisibility(
                visible = endpointOpen,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically(),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    val valid = baseUrlLooksValid(editor.baseUrlDraft)
                    OutlinedTextField(
                        shape = RoundedCornerShape(22.dp),
                        value = editor.baseUrlDraft,
                        onValueChange = controller::setBaseUrl,
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !busy,
                        singleLine = true,
                        label = { Text(stringResource(R.string.models_endpoint_label)) },
                        placeholder = {
                            Text(
                                row.defaultBaseUrl ?: "https://",
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        isError = !valid,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { save() }),
                        textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                    )
                    Text(
                        if (!valid) stringResource(R.string.models_endpoint_invalid)
                        else row.defaultBaseUrl?.let { stringResource(R.string.models_endpoint_default, technicalDisplay(it)) }
                            ?: stringResource(R.string.models_endpoint_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (!valid) scheme.error else scheme.onSurfaceVariant,
                    )
                }
            }
        }

        EditorResultLine(editor.result, editor.work)

        FlowRow(
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Button(
                onClick = { save() },
                enabled = canSave,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(stringResource(if (editor.work == EditorWork.Saving) R.string.models_saving else R.string.models_save))
            }
            if (controller.canCheck()) {
                OutlinedButton(
                    onClick = {
                        haptics.tap()
                        controller.check(key)
                    },
                    enabled = !busy && problem == null,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(stringResource(if (editor.work == EditorWork.Checking) R.string.models_checking else R.string.models_check))
                }
            }
            if (row.keyStored && row.keyWritable) {
                TextButton(
                    onClick = {
                        haptics.tap()
                        confirmRemoveKey = true
                    },
                    enabled = !busy,
                ) {
                    Text(
                        stringResource(if (editor.work == EditorWork.Removing) R.string.models_removing else R.string.models_remove_key),
                        color = scheme.error,
                    )
                }
            }
            if (row.removable) {
                TextButton(
                    onClick = {
                        haptics.tap()
                        confirmRemoveProvider = true
                    },
                    enabled = !busy,
                ) {
                    Text(stringResource(R.string.models_remove_provider), color = scheme.error)
                }
            }
        }
    }

    if (editor.askCleartext != null) {
        AlertDialog(
            onDismissRequest = { controller.answerCleartext(send = false, key = "") },
            title = { Text(stringResource(R.string.models_cleartext_title)) },
            text = {
                Text(stringResource(R.string.models_cleartext_body, technicalDisplay(hostLabel)))
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        haptics.tap()
                        controller.answerCleartext(send = true, key = key)
                    },
                ) {
                    Text(stringResource(R.string.models_cleartext_send), color = scheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { controller.answerCleartext(send = false, key = "") }) {
                    Text(stringResource(R.string.common_cancel))
                }
            },
        )
    }
    if (confirmRemoveKey) {
        AlertDialog(
            onDismissRequest = { confirmRemoveKey = false },
            title = { Text(stringResource(R.string.models_remove_key_title, row.displayName)) },
            text = { Text(stringResource(R.string.models_remove_key_body, row.displayName)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmRemoveKey = false
                        haptics.reject()
                        controller.removeKey()
                    },
                ) {
                    Text(stringResource(R.string.models_remove_key), color = scheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmRemoveKey = false }) {
                    Text(stringResource(R.string.common_cancel))
                }
            },
        )
    }
    if (confirmRemoveProvider) {
        AlertDialog(
            onDismissRequest = { confirmRemoveProvider = false },
            title = { Text(stringResource(R.string.models_remove_provider_title, row.displayName)) },
            text = { Text(stringResource(R.string.models_remove_provider_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmRemoveProvider = false
                        haptics.reject()
                        controller.removeProvider()
                    },
                ) {
                    Text(stringResource(R.string.models_remove_provider), color = scheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmRemoveProvider = false }) {
                    Text(stringResource(R.string.common_cancel))
                }
            },
        )
    }
}

@Composable
private fun EditorResultLine(result: EditorResult?, work: EditorWork?) {
    val scheme = MaterialTheme.colorScheme
    val text = when (result) {
        null -> null
        is EditorResult.Checked -> if (result.count == 0) stringResource(R.string.models_check_none) else stringResource(R.string.models_check_found, result.count)
        is EditorResult.Failed -> stringResource(R.string.models_failed, result.message)
        EditorResult.Conflict -> stringResource(R.string.models_conflict)
    }
    if (work != null && result == null) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(Modifier.size(14.dp), color = scheme.primary, strokeWidth = 2.dp)
        }
    }
    if (text != null) {
        Text(
            text,
            style = MaterialTheme.typography.bodySmall,
            color = if (result is EditorResult.Checked) scheme.primary else scheme.error,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
}

@Composable
private fun Loading() {
    val scheme = MaterialTheme.colorScheme
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(vertical = 12.dp),
    ) {
        CircularProgressIndicator(Modifier.size(16.dp), color = scheme.primary, strokeWidth = 2.dp)
        Spacer(Modifier.width(8.dp))
        Text(stringResource(R.string.common_loading), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
    }
}

/** A plate of information; a tonal tertiary container when it asks for care. */
@Composable
internal fun Notice(text: String, warning: Boolean, detail: String? = null) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = if (warning) scheme.tertiaryContainer else scheme.surfaceContainerLow,
        contentColor = if (warning) scheme.onTertiaryContainer else scheme.onSurface,
        border = if (warning) null else BorderStroke(1.dp, scheme.outlineVariant),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.Top) {
            if (warning) {
                Icon(
                    Icons.Filled.Warning,
                    contentDescription = null,
                    tint = scheme.onTertiaryContainer,
                    modifier = Modifier.padding(top = 2.dp).size(16.dp),
                )
                Spacer(Modifier.width(8.dp))
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(text, style = MaterialTheme.typography.bodySmall, color = if (warning) scheme.onTertiaryContainer else scheme.onSurfaceVariant)
                detail?.let {
                    Text(
                        technicalDisplay(it),
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        color = scheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
