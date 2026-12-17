package com.labteto.dshmobile.ui.screens.main

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.labteto.dshmobile.R
import com.labteto.dshmobile.core.wire.RpcResult
import com.labteto.dshmobile.core.wire.classifyCapability
import com.labteto.dshmobile.core.wire.sessionReferenceCandidates
import com.labteto.dshmobile.data.HarnessFeature
import com.labteto.dshmobile.data.SessionStore
import com.labteto.dshmobile.ui.components.EmptyHero
import com.labteto.dshmobile.ui.components.rememberDsHaptics
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

internal data class ReferencePick(val mention: String, val label: String, val kind: String, val target: String)
internal data class AtQuery(val start: Int, val end: Int, val query: String)
internal fun activeReference(text: String, cursor: Int): AtQuery? {
    val before = text.take(cursor.coerceIn(0, text.length))
    val match = Regex("(?:^|\\s)(@\"([^\"]*)|@([^\\s]*))$").find(before) ?: return null
    val token = match.groupValues[1]
    return AtQuery(before.length - token.length, before.length, match.groupValues[2].ifEmpty { match.groupValues[3] })
}
internal fun fileMention(path: String, directory: Boolean): String? {
    if (path.any { it.code < 32 || it.code in 127..159 || it == '"' }) return null
    val target = path.trimEnd('/') + if (directory) "/" else ""
    return if (target.any(Char::isWhitespace)) "@\"$target\"" else "@$target"
}

/** The `@` reference picker. */
@Composable
internal fun ReferencePicker(store: SessionStore, composer: ComposerDraft, initial: AtQuery, onClose: () -> Unit) {
    val sessionsAvailable by store.sessionReferencesAvailable.collectAsStateWithLifecycle()
    var query by remember { mutableStateOf(initial.query) }
    var rows by remember { mutableStateOf<List<ReferencePick>>(emptyList()) }
    var failed by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(true) }
    var revision by remember { mutableIntStateOf(0) }
    val scheme = MaterialTheme.colorScheme
    val haptics = rememberDsHaptics()
    fun replaceQuery(value: String) { query = value; rows = emptyList(); loading = true; failed = false }
    LaunchedEffect(query, composer.key, revision) {
        rows = emptyList(); loading = true; failed = false
        delay(180)
        val api = store.apiForHost(composer.key.host)
        if (api == null) { failed = true; loading = false; return@LaunchedEffect }
        try {
            try {
                when (val files = api.fileReferencesList(composer.key.sessionId, query)) {
                    is RpcResult.Ok -> rows = (files.value as? JsonArray).orEmpty().mapNotNull { item ->
                        val obj = item as? JsonObject ?: return@mapNotNull null
                        val path = obj["path"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                        val folder = obj["kind"]?.jsonPrimitive?.contentOrNull == "directory"
                        fileMention(path, folder)?.let { ReferencePick(it, path, if (folder) "folder" else "file", path) }
                    }
                    is RpcResult.Err -> failed = true
                }
            } catch (e: CancellationException) { throw e } catch (_: Exception) { failed = true }
            if (store.sessionReferencesAvailable.value != false) {
                try {
                    when (val sessions = store.featureCall(HarnessFeature.SESSION_REFERENCES, api) {
                        api.sessionReferenceCandidates(composer.key.sessionId, query)
                    }) {
                        is RpcResult.Ok -> rows = rows + sessions.value.map {
                            ReferencePick(it.mention, it.displayTitle ?: it.label, "session", it.sessionId.orEmpty())
                        }
                        is RpcResult.Err -> if (sessions.error.classifyCapability().code != "capability-unavailable") failed = true
                    }
                } catch (e: CancellationException) { throw e } catch (_: Exception) { failed = true }
            }
        } finally { loading = false }
    }
    MainModalSheet(
        title = stringResource(R.string.harness_references),
        onDismiss = {
            haptics.tap()
            onClose()
        },
    ) {
        MainSheetSearch(query, ::replaceQuery, stringResource(R.string.common_search))
        if (loading) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
        }
        Column(
            Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (failed) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = scheme.errorContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            stringResource(R.string.ux_b_reference_error),
                            style = MaterialTheme.typography.bodyMedium,
                            color = scheme.onErrorContainer,
                        )
                        OutlinedButton(onClick = { rows = emptyList(); loading = true; revision++ }) {
                            Text(stringResource(R.string.common_retry))
                        }
                    }
                }
            }
            val visible = rows.filter { it.kind != "session" || sessionsAvailable != false }
            if (!loading && !failed && visible.isEmpty()) EmptyHero(
                stringResource(if (query.isBlank()) R.string.ux_b_no_references else R.string.ux_b_no_matches), null,
            )
            visible.forEach { row ->
                val type = referenceKindLabel(row.kind)
                val selectLabel = stringResource(R.string.ux_b_select_reference, type, row.label)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Row(
                        Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clickable {
                                haptics.selection()
                                composer.insertReference(initial.start, initial.end, row.mention, row.label, row.kind, row.target)
                                onClose()
                            }
                            .semantics(mergeDescendants = true) { contentDescription = selectLabel }
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        GlyphTile(referenceKindIcon(row.kind))
                        Column(Modifier.weight(1f)) {
                            Text(
                                technicalDisplay(row.label),
                                style = MaterialTheme.typography.bodyMedium.copy(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace),
                                color = scheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                type,
                                style = MaterialTheme.typography.labelSmall,
                                color = scheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                    }
                    if (row.kind == "folder") {
                        IconButton(onClick = { replaceQuery(row.target.trimEnd('/') + "/") }) {
                            Icon(
                                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = stringResource(R.string.ux_b_browse_folder, row.label),
                            )
                        }
                    }
                }
            }
        }
    }
}
