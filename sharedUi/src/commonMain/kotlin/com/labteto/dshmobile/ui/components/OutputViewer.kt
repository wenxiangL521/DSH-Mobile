package com.labteto.dshmobile.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.MediumFlexibleTopAppBar
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.labteto.dshmobile.shared.resources.Res
import com.labteto.dshmobile.shared.resources.common_close
import com.labteto.dshmobile.shared.resources.hold_copy_all
import com.labteto.dshmobile.shared.resources.output_viewer_matches
import com.labteto.dshmobile.shared.resources.output_viewer_next
import com.labteto.dshmobile.shared.resources.output_viewer_no_matches
import com.labteto.dshmobile.shared.resources.output_viewer_prev
import com.labteto.dshmobile.shared.resources.output_viewer_search
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource

/** The text of a viewer and its line index, built together off the main thread. */
private class ViewerText(val text: String, val index: LineIndex)

/**
 * A long output in a full-screen page: the whole text, however long, lazy by line, selectable, with
 * Copy all and a search that steps from match to match.
 *
 * Nothing in the page is ever one big `Text`. The text is indexed once ([LineIndex], one integer per
 * line, built on a background thread because the text itself may need unwrapping first) and the list
 * asks for the lines on screen. A 200,000-line log or a 5 MB single line scrolls the same as ten
 * lines; the single line is shown as consecutive pieces of at most 2,000 characters.
 *
 * [contentKey] says when [load] would give a different text, so the page reloads only then.
 */
@OptIn(ExperimentalMaterial3Api::class, androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun OutputViewerDialog(
    title: String,
    contentKey: Any?,
    onDismiss: () -> Unit,
    load: () -> String,
) {
    var loaded by remember(contentKey) { mutableStateOf<ViewerText?>(null) }
    LaunchedEffect(contentKey) {
        loaded = withContext(Dispatchers.Default) {
            val text = load()
            ViewerText(text, LineIndex.of(text))
        }
    }
    val copy = rememberCopier()
    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    FullScreenPage(onDismissRequest = onDismiss) {
        MediumFlexibleTopAppBar(
            title = {
                Text(
                    title,
                    style = MaterialTheme.typography.titleLargeEmphasized,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            navigationIcon = {
                FilledTonalIconButton(onClick = onDismiss) {
                    Icon(DsIcons.Close, contentDescription = stringResource(Res.string.common_close))
                }
            },
            actions = {
                FilledTonalIconButton(onClick = { searching = !searching }) {
                    Icon(
                        DsIcons.Search,
                        contentDescription = stringResource(Res.string.output_viewer_search),
                        tint = if (searching) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                FilledTonalIconButton(
                    onClick = { loaded?.let { copy(it.text) } },
                    enabled = loaded != null,
                ) {
                    Icon(DsIcons.ContentCopy, contentDescription = stringResource(Res.string.hold_copy_all))
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            windowInsets = WindowInsets(0, 0, 0, 0),
        )
        val ready = loaded
        if (ready == null) {
            LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 16.dp))
            return@FullScreenPage
        }
        ViewerBody(ready, searching, query, onQuery = { query = it })
    }
}

@Composable
private fun ColumnScope.ViewerBody(ready: ViewerText, searching: Boolean, query: String, onQuery: (String) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val needle = if (searching) query.trim() else ""
    // The matching lines, found on a background thread a moment after the last keystroke: scanning
    // 5 MB for a prefix that changes with every letter should not run for every letter.
    var matches by remember(ready) { mutableStateOf(IntArray(0)) }
    LaunchedEffect(ready, needle) {
        if (needle.isEmpty()) {
            matches = IntArray(0)
            return@LaunchedEffect
        }
        delay(180)
        matches = withContext(Dispatchers.Default) { ready.index.linesContaining(needle) }
    }
    var current by remember(needle) { mutableIntStateOf(0) }
    LaunchedEffect(matches) {
        if (matches.isNotEmpty()) { current = 0; listState.scrollToItem(matches[0]) }
    }
    fun step(delta: Int) {
        if (matches.isEmpty()) return
        current = (current + delta).mod(matches.size)
        scope.launch { listState.animateScrollToItem(matches[current]) }
    }
    if (searching) {
        val focusRequester = remember { FocusRequester() }
        val searchPlaceholder = stringResource(Res.string.output_viewer_search)
        LaunchedEffect(Unit) {
            withFrameNanos { }
            runCatching { focusRequester.requestFocus() }
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            OutlinedTextField(
                value = query,
                shape = RoundedCornerShape(22.dp),
                onValueChange = onQuery,
                placeholder = { Text(searchPlaceholder) },
                singleLine = true,
                modifier = Modifier
                    .weight(1f)
                    .focusRequester(focusRequester)
                    .semantics { contentDescription = searchPlaceholder },
            )
            IconButton(onClick = { step(-1) }, enabled = matches.isNotEmpty()) {
                Icon(DsIcons.KeyboardArrowUp, contentDescription = stringResource(Res.string.output_viewer_prev))
            }
            IconButton(onClick = { step(1) }, enabled = matches.isNotEmpty()) {
                Icon(DsIcons.KeyboardArrowDown, contentDescription = stringResource(Res.string.output_viewer_next))
            }
        }
        if (needle.isNotEmpty()) {
            val capped = matches.size >= LineIndex.DEFAULT_MATCH_LIMIT
            Text(
                if (matches.isEmpty()) stringResource(Res.string.output_viewer_no_matches)
                else stringResource(Res.string.output_viewer_matches, localizedCount(current + 1), if (capped) "${matches.size}+" else "${matches.size}"),
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
        }
    }
    val highlight = scheme.primaryContainer
    val currentLine = matches.getOrNull(current)
    // Code and logs keep their order whatever the app's language is.
    LeftToRight {
        SelectionContainer(Modifier.weight(1f)) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            ) {
                items(ready.index.count) { i ->
                    val line = ready.index.line(i)
                    Text(
                        if (needle.isEmpty()) AnnotatedString(line.ifEmpty { " " }) else highlighted(line, needle, highlight, strong = i == currentLine),
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        color = scheme.onSurface,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

/** [line] with each occurrence of [needle] marked; the line the search is on is marked harder. */
private fun highlighted(line: String, needle: String, color: androidx.compose.ui.graphics.Color, strong: Boolean): AnnotatedString {
    val ranges = occurrences(line, needle)
    if (ranges.isEmpty()) return AnnotatedString(line.ifEmpty { " " })
    val shade = color.copy(alpha = if (strong) 0.9f else 0.45f)
    return buildAnnotatedString {
        var at = 0
        for (range in ranges) {
            append(line.substring(at, range.first))
            withStyle(SpanStyle(background = shade)) { append(line.substring(range.first, range.last + 1)) }
            at = range.last + 1
        }
        append(line.substring(at))
    }
}
