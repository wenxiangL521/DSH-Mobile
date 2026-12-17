@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.labteto.dshmobile.ui.screens.main

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.labteto.dshmobile.R
import com.labteto.dshmobile.core.wire.RpcResult
import com.labteto.dshmobile.core.wire.dto.WorkspaceDirectoryEntry
import com.labteto.dshmobile.data.SessionStore
import com.labteto.dshmobile.ui.components.EmptyHero
import com.labteto.dshmobile.ui.components.FeatherIcons
import com.labteto.dshmobile.ui.components.clickableWithHold
import com.labteto.dshmobile.ui.components.rememberDsHaptics
import com.labteto.dshmobile.ui.screens.main.preview.DocumentPreview
import com.labteto.dshmobile.ui.screens.main.preview.formatBytes
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

internal fun <T> RpcResult<T>.requireValue(): T = when (this) {
    is RpcResult.Ok -> value
    is RpcResult.Err -> throw IllegalStateException("${error.code}: ${error.message}")
}

/** The workspace, full screen, built on Material 3 [Scaffold] and [LargeTopAppBar]. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WorkspacePanels(
    store: SessionStore,
    state: PanelState,
    onDismiss: () -> Unit,
    onMention: ((String, Boolean) -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val sessions by store.sessions.collectAsStateWithLifecycle()
    val cwd = sessions.firstOrNull { it.sessionId == state.key.sessionId }?.cwd
    var searchOpen by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    LaunchedEffect(state.section) {
        if (state.section != 0 && searchOpen) {
            searchOpen = false
            query = ""
        }
    }
    val browser = com.labteto.dshmobile.ui.screens.main.browser.rememberBrowserViewHolder(state.browser)
    val close = {
        if (searchOpen) {
            searchOpen = false
            query = ""
        } else {
            onDismiss()
        }
    }
    val back = {
        val page = state.browser
        when {
            state.section != BROWSER_SECTION -> close()
            page.problem != null -> page.problem = null
            browser.goBack() -> Unit
            else -> close()
        }
    }
    BackHandler(enabled = true, onBack = back)
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(
        snapAnimationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
    )
    val buttonColors = IconButtonDefaults.filledTonalIconButtonColors(
        containerColor = scheme.surfaceContainerHighest,
        contentColor = scheme.onSurfaceVariant,
    )
    val buttonShapes = IconButtonDefaults.shapes(
        shape = IconButtonDefaults.smallRoundShape,
        pressedShape = IconButtonDefaults.smallPressedShape,
    )
    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = scheme.surfaceContainer,
        topBar = {
            LargeTopAppBar(
                title = {
                    Column(Modifier.fillMaxWidth()) {
                        Text(
                            stringResource(R.string.panel_workspace),
                            style = MaterialTheme.typography.titleLargeEmphasized,
                            color = scheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        cwd?.let {
                            Text(
                                technicalDisplay(it),
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                color = scheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                },
                navigationIcon = {
                    FilledTonalIconButton(
                        onClick = close,
                        shapes = buttonShapes,
                        colors = buttonColors,
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.common_back),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                },
                actions = {
                    if (state.section == 0) {
                        FilledTonalIconButton(
                            onClick = {
                                searchOpen = !searchOpen
                                if (!searchOpen) query = ""
                            },
                            shapes = buttonShapes,
                            colors = buttonColors,
                        ) {
                            Icon(
                                if (searchOpen) Icons.Filled.Close else FeatherIcons.Search,
                                contentDescription = stringResource(if (searchOpen) R.string.common_close else R.string.ink_files_search_files),
                                tint = if (searchOpen) scheme.primary else scheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = scheme.surfaceContainer,
                    scrolledContainerColor = scheme.surfaceContainer,
                    titleContentColor = scheme.onSurface,
                    navigationIconContentColor = scheme.onSurfaceVariant,
                    actionIconContentColor = scheme.onSurfaceVariant,
                ),
                scrollBehavior = scrollBehavior,
            )
        },
    ) { padding ->
        AnimatedVisibility(
            visible = shown,
            modifier = Modifier.fillMaxSize().padding(padding),
            enter = fadeIn(tween(180)) +
                slideInVertically(tween(260)) { it / 28 },
            exit = fadeOut(tween(120)),
        ) {
            WorkspacePanelBody(
                store = store,
                state = state,
                browser = browser,
                modifier = Modifier.fillMaxSize(),
                onMention = onMention,
                searchOpen = searchOpen,
                query = query,
                onQuery = { query = it },
            )
        }
    }
}

/** The workspace browser itself: Files / Preview / Terminal / Browser. */
@Composable
internal fun WorkspacePanelBody(
    store: SessionStore,
    state: PanelState,
    browser: com.labteto.dshmobile.ui.screens.main.browser.BrowserViewHolder,
    modifier: Modifier = Modifier,
    onMention: ((String, Boolean) -> Unit)? = null,
    searchOpen: Boolean = false,
    query: String = "",
    onQuery: (String) -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val key = state.key
    val scheme = MaterialTheme.colorScheme
    var heldEntry by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    val activeDocument = state.previews.getOrNull(state.selectedPreview)?.path
    val conversation by store.currentConversation.collectAsStateWithLifecycle()
    val currentSessionId by store.currentSessionId.collectAsStateWithLifecycle()
    val changedFiles = remember(conversation?.nodes, currentSessionId, key.sessionId) {
        if (key.sessionId == currentSessionId) sessionChangedFiles(conversation?.nodes.orEmpty()).distinct() else emptyList()
    }
    fun listDirectory(path: String) {
        if (state.busy) return
        val directory = workspacePath(path)
        state.busy = true; state.error = null
        scope.launch {
            try {
                val api = store.apiForHost(key.host) ?: error(context.getString(R.string.common_offline))
                when (val result = api.workspaceFileList(key.sessionId, directory)) {
                    is RpcResult.Ok -> {
                        state.listing = result.value
                        state.directory = workspacePath(result.value.path)
                    }
                    is RpcResult.Err -> if (result.error.code == "workspace-file/not-directory") {
                        state.directory = workspaceParentPath(directory)
                        state.listing = null
                        state.open(directory)
                    } else result.requireValue()
                }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { state.error = e.message }
            finally { state.busy = false }
        }
    }
    LaunchedEffect(key, state.directory, state.listing == null) { if (state.listing == null) listDirectory(state.directory) }
    val mux = store.muxForHost(key.host)
    val watched = state.previews.map { it.path }.distinct()
    var workspaceWide by remember(key, mux) { mutableStateOf(false) }
    fun invalidate(raw: kotlinx.serialization.json.JsonElement) {
        val frame = com.labteto.dshmobile.core.wire.decodeFromJsonElement(com.labteto.dshmobile.core.wire.dto.WorkspaceFileWatchFrame.serializer(), raw)
        frame.change?.let { change ->
            state.previews.filter { it.stat?.absolutePath == change.absolutePath }.forEach {
                if (change.absent || it.stat?.version != change.version) { it.stat = null; it.bytes = null; it.text = null }
            }
        }
    }
    if (mux != null && !workspaceWide) {
        watched.forEach { path -> key(path) {
            LaunchedEffect(key, mux, path) {
                try {
                    mux.openStream("workspaceFiles/changes", kotlinx.serialization.json.buildJsonObject {
                        put("workspaceFileScopeId", kotlinx.serialization.json.JsonPrimitive(key.sessionId))
                        put("path", kotlinx.serialization.json.JsonPrimitive(path))
                    }).collect { invalidate(it) }
                } catch (e: CancellationException) { throw e }
                catch (e: com.labteto.dshmobile.core.wire.RemoteStreamException) {
                    if (e.error.code == "gateway/arguments-invalid") workspaceWide = true
                }
                catch (_: Exception) { }
            }
        } }
    }
    if (mux != null && workspaceWide) {
        LaunchedEffect(key, mux) {
            try {
                mux.openStream("workspaceFiles/changes", kotlinx.serialization.json.buildJsonObject {
                    put("workspaceFileScopeId", kotlinx.serialization.json.JsonPrimitive(key.sessionId))
                }).collect { invalidate(it) }
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { }
        }
    }
    fun resolve(path: String) = activeDocument?.let { com.labteto.dshmobile.core.session.resolvePreviewReference(it, path) } ?: path
    CompositionLocalProvider(
        com.labteto.dshmobile.ui.components.LocalFileOpener provides { path: String -> state.open(resolve(path)) },
        com.labteto.dshmobile.ui.components.LocalFolderOpener provides { path: String -> state.browse(resolve(path)) },
        com.labteto.dshmobile.ui.components.LocalWebLinkOpener provides { url: String -> state.openBrowser(url) },
    ) {
        Column(
            modifier.fillMaxWidth().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val tabs = listOf(
                "0" to stringResource(R.string.panel_files),
                "1" to stringResource(R.string.panel_preview) + state.previews.size.takeIf { it > 0 }?.let { " · $it" }.orEmpty(),
                "2" to stringResource(R.string.panel_terminal),
                BROWSER_SECTION.toString() to stringResource(R.string.browser_tab),
            )
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) {
                tabs.forEachIndexed { index, (keyValue, label) ->
                    SegmentedButton(
                        selected = state.section.toString() == keyValue,
                        onClick = { state.section = keyValue.toInt() },
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = tabs.size),
                        label = {
                            Text(
                                label,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.labelMedium,
                            )
                        },
                    )
                }
            }
            when (state.section) {
                0 -> FilesSection(
                    modifier = Modifier.weight(1f),
                    state = state,
                    searchOpen = searchOpen,
                    query = query,
                    onQuery = onQuery,
                    onRoot = { listDirectory(".") },
                    onParent = { listDirectory(workspaceParentPath(state.directory)) },
                    onRefresh = { listDirectory(state.directory) },
                    onOpenDirectory = { if (!state.busy) listDirectory(it) },
                    onOpenFile = { state.open(it) },
                    onHold = { path, folder -> heldEntry = path to folder },
                    changedFiles = changedFiles,
                    onOpenChanged = { state.open(it) },
                )
                1 -> PreviewSection(store, key, state, Modifier.weight(1f))
                2 -> TerminalPanel(store, state, Modifier.weight(1f))
                BROWSER_SECTION -> com.labteto.dshmobile.ui.screens.main.browser.BrowserSection(
                    store = store,
                    key = key,
                    state = state.browser,
                    holder = browser,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
    heldEntry?.let { (path, folder) ->
        FileHoldMenu(path = path, folder = folder, onMention = onMention, onDismiss = { heldEntry = null })
    }
}

@Composable
private fun FilesSection(
    modifier: Modifier = Modifier,
    state: PanelState,
    searchOpen: Boolean,
    query: String,
    onQuery: (String) -> Unit,
    onRoot: () -> Unit,
    onParent: () -> Unit,
    onRefresh: () -> Unit,
    onOpenDirectory: (String) -> Unit,
    onOpenFile: (String) -> Unit,
    onHold: (String, Boolean) -> Unit,
    changedFiles: List<String> = emptyList(),
    onOpenChanged: (String) -> Unit = {},
) {
    val scheme = MaterialTheme.colorScheme
    val haptics = rememberDsHaptics()
    val busy = state.busy
    val entries = remember(state.listing, query) {
        state.listing?.entries.orEmpty()
            .sortedWith(compareBy({ it.type != "directory" }, { it.name.lowercase() }))
            .filter { matchesFileQuery(it.name, query) }
    }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(FeatherIcons.Folder, null, Modifier.size(16.dp), tint = scheme.primary)
            Spacer(Modifier.width(8.dp))
            Text(
                technicalDisplay(if (state.directory == ".") "/" else state.directory),
                style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                color = scheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = onRoot, enabled = !busy && state.directory != ".") {
                Icon(FeatherIcons.Folder, contentDescription = stringResource(R.string.panel_root), modifier = Modifier.size(18.dp), tint = scheme.onSurfaceVariant)
            }
            IconButton(onClick = onParent, enabled = !busy && state.directory != ".") {
                Icon(FeatherIcons.CornerLeftUp, contentDescription = stringResource(R.string.panel_parent), modifier = Modifier.size(18.dp), tint = scheme.onSurfaceVariant)
            }
            IconButton(onClick = onRefresh, enabled = !busy) {
                Icon(FeatherIcons.RefreshCw, contentDescription = stringResource(R.string.common_retry), modifier = Modifier.size(18.dp), tint = scheme.onSurfaceVariant)
            }
        }
        AnimatedVisibility(
            visible = searchOpen,
            enter = fadeIn(tween(160)) + androidx.compose.animation.expandVertically(),
            exit = fadeOut(tween(120)) + androidx.compose.animation.shrinkVertically(),
        ) {
            MainSheetSearch(
                value = query,
                onValueChange = onQuery,
                placeholder = stringResource(R.string.ink_files_filter_files),
            )
        }
        if (busy && state.listing != null) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
        }
        state.error?.let { message ->
            ErrorNotice(message = message, onRetry = onRefresh)
        }
        if (state.listing?.truncated == true) {
            Text(stringResource(R.string.panel_truncated), style = MaterialTheme.typography.labelSmall, color = scheme.error)
        }
        val shownChanged = remember(changedFiles, query) { filterChangedFiles(changedFiles, query) }
        if (shownChanged.isNotEmpty()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                color = scheme.surfaceContainerLow,
            ) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            stringResource(R.string.ink_files_changed_session),
                            style = MaterialTheme.typography.labelMedium,
                            color = scheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            shownChanged.size.toString(),
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                            color = scheme.onSurfaceVariant,
                        )
                    }
                    shownChanged.take(5).forEach { path ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = 36.dp)
                                .clip(MaterialTheme.shapes.small)
                                .clickable {
                                    haptics.tap()
                                    onOpenChanged(path)
                                },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(FeatherIcons.FileText, null, Modifier.size(15.dp), tint = scheme.tertiary)
                            Text(
                                technicalDisplay(path),
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                                color = scheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                    if (shownChanged.size > 5) {
                        Text(
                            "+${shownChanged.size - 5}",
                            style = MaterialTheme.typography.labelSmall,
                            color = scheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 4.dp),
                        )
                    }
                }
            }
        }
        Text(
            stringResource(R.string.ink_files_all_files),
            style = MaterialTheme.typography.labelMedium,
            color = scheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 4.dp, top = 4.dp),
        )
        val listing = state.listing
        when {
            busy && listing == null -> SkeletonList()
            listing != null && entries.isEmpty() -> EmptyPane(
                icon = if (query.isNotBlank()) FeatherIcons.Search else FeatherIcons.Folder,
                title = stringResource(if (query.isNotBlank()) R.string.ink_files_no_matches else R.string.panel_empty_folder),
            )
            else -> AnimatedContent(
                targetState = listing,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                transitionSpec = {
                    (fadeIn(tween(200)) +
                        slideInVertically(tween(240)) { it / 10 })
                        .togetherWith(fadeOut(tween(120)))
                },
                label = "directory",
            ) { target ->
                val rows = (target?.entries.orEmpty())
                    .sortedWith(compareBy({ it.type != "directory" }, { it.name.lowercase() }))
                    .filter { matchesFileQuery(it.name, query) }
                val directory = target?.path?.let { workspacePath(it) } ?: state.directory
                LazyColumn(
                    Modifier.fillMaxSize(),
                    state = state.directoryScroll.getOrPut(directory) { androidx.compose.foundation.lazy.LazyListState() },
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    contentPadding = PaddingValues(bottom = 16.dp),
                ) {
                    itemsIndexed(rows, key = { _, entry -> entry.name }) { _, entry ->
                        val entryPath = workspaceChildPath(directory, entry.name)
                        FileRow(
                            entry = entry,
                            busy = busy,
                            onOpen = {
                                haptics.tap()
                                if (entry.type == "directory") onOpenDirectory(entryPath) else onOpenFile(entryPath)
                            },
                            onHold = {
                                onHold(entryPath, entry.type == "directory")
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FileRow(
    entry: WorkspaceDirectoryEntry,
    busy: Boolean,
    onOpen: () -> Unit,
    onHold: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val directory = entry.type == "directory"
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 44.dp)
            .clip(MaterialTheme.shapes.small)
            .clickableWithHold(
                holdLabel = stringResource(R.string.hold_file_actions),
                onHold = onHold,
                enabled = !busy,
                role = Role.Button,
                onClick = onOpen,
            )
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (directory) {
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = scheme.onSurfaceVariant,
            )
        } else {
            Spacer(Modifier.width(16.dp))
        }
        Icon(
            if (directory) FeatherIcons.Folder else FeatherIcons.FileText,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            tint = if (directory) scheme.primary else scheme.onSurfaceVariant,
        )
        Text(
            technicalDisplay(entry.name),
            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
            color = scheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (!directory) {
            entry.size?.let {
                Text(
                    formatBytes(it),
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}

/** Six placeholder rows while a listing is still on the wire. */
@Composable
private fun SkeletonList() {
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        repeat(6) { index ->
            Row(
                Modifier.fillMaxWidth().height(44.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(Modifier.size(18.dp).clip(MaterialTheme.shapes.small).background(scheme.surfaceVariant))
                Box(
                    Modifier
                        .fillMaxWidth(if (index % 3 == 0) 0.38f else if (index % 3 == 1) 0.55f else 0.46f)
                        .height(12.dp)
                        .clip(MaterialTheme.shapes.small)
                        .background(scheme.surfaceVariant),
                )
            }
        }
    }
}

@Composable
private fun EmptyPane(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String) {
    val scheme = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxWidth().padding(vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(28.dp), tint = scheme.onSurfaceVariant)
        Text(title, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}

@Composable
private fun ErrorNotice(message: String, onRetry: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = scheme.errorContainer,
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(message, style = MaterialTheme.typography.bodyMedium, color = scheme.onErrorContainer, softWrap = true)
            OutlinedButton(onClick = onRetry) {
                Text(stringResource(R.string.common_retry))
            }
        }
    }
}

@Composable
private fun PreviewSection(store: SessionStore, key: ComposerKey, state: PanelState, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    if (state.previews.isEmpty()) {
        EmptyHero(
            headline = stringResource(R.string.panel_preview_empty),
            subtitle = stringResource(R.string.panel_preview_hint),
            showPreview = false,
        )
        return
    }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            state.previews.forEachIndexed { i, preview ->
                val selected = i == state.selectedPreview
                Surface(
                    onClick = { state.selectedPreview = i },
                    shape = MaterialTheme.shapes.small,
                    color = if (selected) scheme.secondaryContainer else scheme.surfaceContainerHighest,
                ) {
                    Text(
                        technicalDisplay(preview.path.substringAfterLast('/').substringAfterLast('\\')),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (selected) scheme.onSecondaryContainer else scheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                }
            }
        }
        val index = state.selectedPreview.coerceIn(0, state.previews.lastIndex)
        val preview = state.previews[index]
        key(preview) {
            DocumentPreview(
                store, key, preview, Modifier.weight(1f),
                onClose = {
                    state.previews.removeAt(index)
                    state.selectedPreview = (index - 1).coerceAtLeast(0)
                },
                onDirectory = { resolved ->
                    state.previews.remove(preview)
                    state.selectedPreview = (index - 1).coerceAtLeast(0)
                    state.browse(resolved)
                },
            )
        }
    }
}
