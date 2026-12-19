@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.labteto.dshmobile.ui.screens.main

import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.labteto.dshmobile.R
import com.labteto.dshmobile.ui.components.EmptyHero
import com.labteto.dshmobile.ui.components.FeatherIcons
import com.labteto.dshmobile.ui.components.clickableWithHold
import com.labteto.dshmobile.ui.components.relativeTime
import com.labteto.dshmobile.ui.components.rememberDsHaptics
import kotlinx.coroutines.launch
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.OutlinedTextFieldDefaults

/** Test tag of the close button every titled M3 sheet draws at the end of its title row. */
internal const val MAIN_SHEET_CLOSE_TAG = "ds-sheet-close"

/**
 * The shared Material 3 modal sheet for the main screens: standard [ModalBottomSheet] with a
 * title row, standard drag handle, scrim/back/IME handling and a close affordance for long lists.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MainModalSheet(
    title: String?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val haptics = rememberDsHaptics()
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    fun dismissAnimated() {
        scope.launch { state.hide() }.invokeOnCompletion { onDismiss() }
    }
    ModalBottomSheet(
        onDismissRequest = {
            haptics.tap()
            onDismiss()
        },
        sheetState = state,
        modifier = modifier,
        shape = MaterialTheme.shapes.extraLarge,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        scrimColor = MaterialTheme.colorScheme.scrim.copy(alpha = 0.32f),
        contentWindowInsets = {
            WindowInsets.systemBars.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
                .union(WindowInsets.ime)
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (title != null) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            title,
                            style = MaterialTheme.typography.titleLargeEmphasized,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        if (subtitle != null) {
                            Text(
                                subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    trailing?.invoke()
                    FilledTonalIconButton(
                        onClick = {
                            haptics.tap()
                            dismissAnimated()
                        },
                        modifier = Modifier.testTag(MAIN_SHEET_CLOSE_TAG),
                        shapes = IconButtonDefaults.shapes(
                            shape = IconButtonDefaults.smallRoundShape,
                            pressedShape = IconButtonDefaults.smallPressedShape,
                        ),
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        ),
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.common_close), modifier = Modifier.size(18.dp))
                    }
                }
            }
            content()
        }
    }
}

/** Material 3 search field used across the main sheets. */
@Composable
internal fun MainSheetSearch(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth(),
        singleLine = true,
        placeholder = { Text(placeholder, style = MaterialTheme.typography.bodyLarge) },
        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, modifier = Modifier.size(20.dp)) },
        shape = RoundedCornerShape(22.dp),
        textStyle = MaterialTheme.typography.bodyMedium,
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = scheme.surfaceBright,
            unfocusedContainerColor = scheme.surfaceBright,
            focusedBorderColor = scheme.primary,
            unfocusedBorderColor = scheme.outlineVariant.copy(alpha = 0.55f),
        ),
    )
}

/**
 * The prompts the reader sent in this session, so they can jump back to something asked a hundred
 * screens ago without dragging through the replies it produced.
 */
@Composable
internal fun HistorySheet(
    entries: List<HistoryEntry>,
    hasMore: Boolean,
    loadingOlder: Boolean,
    loadOlderFailed: Boolean,
    onLoadOlder: () -> Unit,
    onPick: (Long) -> Unit,
    onDismiss: () -> Unit,
    /** Puts a listed prompt back in the composer; null offers only the copy. */
    onEdit: ((String) -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val haptics = rememberDsHaptics()
    var query by remember { mutableStateOf("") }
    var held by remember { mutableStateOf<HistoryEntry?>(null) }
    val shown = remember(entries, query) {
        if (query.isBlank()) entries else entries.filter { historyMatches(query, it.text) }
    }
    MainModalSheet(
        title = stringResource(R.string.chat_history_title),
        subtitle = if (entries.isEmpty()) null else entries.size.toString(),
        onDismiss = onDismiss,
    ) {
        if (entries.size > SEARCH_FROM) MainSheetSearch(query, { query = it }, stringResource(R.string.common_search))
        when {
            entries.isEmpty() -> if (!hasMore) {
                Box(Modifier.fillMaxWidth().padding(vertical = 16.dp)) {
                    EmptyHero(headline = stringResource(R.string.chat_history_empty), subtitle = null)
                }
            }
            shown.isEmpty() -> Text(
                stringResource(R.string.chat_history_no_match),
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant,
            )
            else -> LazyColumn(
                modifier = Modifier.heightIn(max = 440.dp),
                verticalArrangement = Arrangement.spacedBy(0.dp),
            ) {
                itemsIndexed(shown, key = { _, entry -> entry.seq }) { index, entry ->
                    HistoryRow(
                        entry = entry,
                        onClick = {
                            haptics.tap()
                            onPick(entry.seq)
                        },
                        onHold = if (entry.text.isNotEmpty()) ({ held = entry }) else null,
                    )
                    if (index != shown.lastIndex) {
                        HorizontalDivider(color = scheme.outlineVariant)
                    }
                }
            }
        }
        if (hasMore) {
            LoadOlderRow(
                loading = loadingOlder,
                failed = loadOlderFailed,
                offerManual = true,
                onRetry = onLoadOlder,
            )
        }
    }
    held?.let { entry ->
        PromptHoldMenu(
            text = entry.text,
            onEdit = onEdit?.let { edit -> { text: String -> onDismiss(); edit(text) } },
            onDismiss = { held = null },
        )
    }
}

/** One prompt: when it was sent, then enough of it to recognise. */
@Composable
private fun HistoryRow(entry: HistoryEntry, onClick: () -> Unit, onHold: (() -> Unit)?) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .then(
                if (onHold != null) {
                    Modifier.clickableWithHold(stringResource(R.string.hold_message_actions), onHold = onHold, onClick = onClick)
                } else {
                    Modifier.clickable(onClick = onClick)
                },
            )
            .padding(horizontal = 8.dp, vertical = 12.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            FeatherIcons.MessageSquare,
            contentDescription = null,
            tint = scheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 2.dp).size(16.dp),
        )
        Column(Modifier.weight(1f)) {
            entry.timeMs?.let { timestamp ->
                Text(
                    relativeTime(timestamp),
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(2.dp))
            }
            val text = entry.text.ifEmpty { stringResource(R.string.chat_history_image) }
            Text(
                text,
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurface,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            if (entry.hasImage && entry.text.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = scheme.secondaryContainer,
                ) {
                    Text(
                        stringResource(R.string.chat_history_image),
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                    )
                }
            }
        }
    }
}

/**
 * Below this many prompts the whole list fits in a thumb-flick, so a search field would cost more
 * attention than it saves.
 */
private const val SEARCH_FROM = 8
