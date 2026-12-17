package com.labteto.dshmobile.ui.screens.main.commands

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.labteto.dshmobile.R
import com.labteto.dshmobile.ui.components.FeatherIcons
import com.labteto.dshmobile.ui.components.rememberDsHaptics
import com.labteto.dshmobile.ui.screens.main.GlyphTile
import com.labteto.dshmobile.ui.screens.main.MainModalSheet
import com.labteto.dshmobile.ui.screens.main.MainSheetSearch
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** Resolve [UiText] against resources. */
@Composable
internal fun UiText.resolve(): String = when (this) {
    is UiText.Literal -> text
    is UiText.Res -> if (args.isEmpty()) {
        stringResource(id)
    } else {
        stringResource(id, *args.map { if (it is UiText) it.resolve() else it }.toTypedArray())
    }
    is UiText.Lines -> buildString {
        lines.forEachIndexed { index, line ->
            if (index > 0) append('\n')
            append(line.resolve())
        }
    }
}

private fun Exception.uiText(): UiText = (this as? CommandUiException)?.text ?: (message ?: toString()).ui()

private fun SelectOption.matches(query: String): Boolean =
    listOfNotNull(label, detail).any { (it as? UiText.Literal)?.text?.lowercase()?.contains(query) == true }

/** The shared popup-select shell built on the Material 3 modal sheet. */
@Composable
internal fun PopupSelectSheet(
    command: String,
    spec: CommandUiSpec.PopupSelect,
    context: CommandContext,
    initialStep: SelectStep? = null,
    onDismiss: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val haptics = rememberDsHaptics()
    var step by remember { mutableStateOf(initialStep) }
    var options by remember { mutableStateOf<List<SelectOption>>(emptyList()) }
    var note by remember { mutableStateOf<UiText?>(null) }
    var loading by remember { mutableStateOf(true) }
    var submitting by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<UiText?>(null) }
    var search by remember { mutableStateOf("") }
    var revision by remember { mutableIntStateOf(0) }

    LaunchedEffect(revision) {
        if (step != null) return@LaunchedEffect
        loading = true; error = null
        try {
            options = spec.options(context)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = e.uiText()
        } finally {
            loading = false
        }
    }
    LaunchedEffect(step, revision) {
        val current = step ?: return@LaunchedEffect
        options = current.options; note = current.note; search = ""
        val load = current.load ?: return@LaunchedEffect
        loading = true; error = null
        try {
            val next = load()
            if (step === current) { step = next.copy(load = null) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = e.uiText()
        } finally {
            loading = false
        }
    }

    suspend fun pick(option: SelectOption) {
        error = null
        try {
            val current = step
            val next = if (current != null) current.onSelect(option) else spec.onSelect(option, context)
            if (next == null) onDismiss() else step = next
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = e.uiText()
        } finally {
            submitting = false
        }
    }

    val title = step?.title?.resolve() ?: "/$command"
    val visible = remember(options, search) {
        val q = search.trim().lowercase()
        if (q.isEmpty()) options else options.filter { it.matches(q) }
    }
    val scope = rememberCoroutineScope()

    MainModalSheet(
        title = title,
        onDismiss = {
            haptics.tap()
            onDismiss()
        },
    ) {
        if (step == null && options.size > 8) MainSheetSearch(search, { search = it }, stringResource(R.string.common_search))
        if (loading || submitting) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
        }
        Column(
            Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            note?.let {
                Text(
                    it.resolve(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 4.dp, top = 4.dp),
                )
            }
            error?.let { message ->
                Card(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(message.resolve(), style = MaterialTheme.typography.bodyMedium, color = scheme.error)
                        OutlinedButton(onClick = { error = null; revision++ }) {
                            Text(stringResource(R.string.common_retry))
                        }
                    }
                }
            }
            if (!loading && error == null && visible.isEmpty()) {
                val empty = spec.empty.takeIf { step == null && search.isBlank() }
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    GlyphTile(FeatherIcons.Info)
                    Text(
                        empty?.resolve() ?: stringResource(R.string.command_popup_no_matches),
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurfaceVariant,
                    )
                }
            }
            visible.forEachIndexed { index, option ->
                val clickable = option.enabled && !submitting
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(MaterialTheme.shapes.small)
                        .then(
                            if (clickable) {
                                Modifier.clickable {
                                    if (!submitting) {
                                        haptics.tap()
                                        submitting = true
                                        scope.launch { pick(option) }
                                    }
                                }
                            } else {
                                Modifier
                            },
                        )
                        .padding(horizontal = 4.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    GlyphTile(FeatherIcons.Terminal)
                    Column(Modifier.weight(1f)) {
                        Text(
                            option.label.resolve(),
                            style = MaterialTheme.typography.bodyLarge,
                            color = if (clickable) scheme.onSurface else scheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        option.detail?.let {
                            Text(it.resolve(), style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                        }
                    }
                    option.badge?.let {
                        Spacer(Modifier.width(8.dp))
                        Text(
                            it,
                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                            color = scheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }
                if (index != visible.lastIndex) {
                    HorizontalDivider(
                        color = scheme.outlineVariant,
                        modifier = Modifier.padding(start = 40.dp),
                    )
                }
            }
        }
    }
}
