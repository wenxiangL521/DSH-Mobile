@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.labteto.dshmobile.ui.screens.main.preview

import androidx.compose.ui.unit.dp

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.labteto.dshmobile.R
import com.labteto.dshmobile.data.SessionStore
import com.labteto.dshmobile.ui.components.FeatherIcons
import com.labteto.dshmobile.ui.screens.main.ComposerKey
import com.labteto.dshmobile.ui.screens.main.PreviewTab
import kotlinx.coroutines.launch

/** What only the full-screen viewer keeps: the zoom, the find bar, and the PDF list and zoom. */
@Stable
internal class ViewerState(tab: PreviewTab) {
    val zoom = ZoomState()
    val find = FindState()
    val pdf = PdfViewState(tab.listState("Full:pdf"))
    var findOpen by mutableStateOf(false)

    fun closeFind() {
        findOpen = false
        find.query = ""
    }
}

/**
 * The file on its own screen: a [Surface] with a top bar (back, who the file is, save,
 * overflow), a row of tools that fit the kind of file, the mode toggle, and the file filling the
 * rest. Back closes find first, then the viewer.
 *
 * Tools by kind: text in the code view gets find, wrap and line numbers; a picture gets zoom and
 * fit or fill; a PDF gets page and zoom steps; everything with text can be copied.
 */
@Composable
internal fun FullPreview(
    store: SessionStore,
    key: ComposerKey,
    tab: PreviewTab,
    loader: PreviewLoader,
    actions: PreviewActions,
    commands: FileCommands,
    onDismiss: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val viewer = remember(tab) { ViewerState(tab) }
    val back = {
        if (viewer.findOpen) viewer.closeFind() else onDismiss()
    }
    BackHandler(enabled = true, onBack = back)
    Surface(modifier = Modifier.fillMaxSize(), color = colors.background) {
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = back) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.common_back))
            }
            FileIdentity(tab, Modifier.weight(1f).padding(horizontal = 6.dp), showFolder = false)
            IconButton(onClick = actions.onSave, enabled = actions.canSave && !actions.saving) {
                Icon(PreviewIcons.Download, contentDescription = stringResource(R.string.preview_save_copy))
            }
            FileMenu(commands, includeClose = false, tint = colors.onSurfaceVariant)
        }
        val type = tab.type
        if (type != null) {
            ViewerTools(tab, type, viewer, commands.onCopy)
            val codeFace = type.isText && tab.text != null && usesCodeView(type.kind, tab.mode)
            AnimatedVisibility(
                visible = viewer.findOpen && codeFace,
                enter = fadeIn(androidx.compose.animation.core.tween(200)) + expandVertically(androidx.compose.animation.core.tween(200)),
                exit = fadeOut(androidx.compose.animation.core.tween(200)) + shrinkVertically(androidx.compose.animation.core.tween(200)),
            ) {
                FindBar(
                    viewer.find,
                    partial = !tab.eof,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
        }
        PreviewBody(
            store = store,
            key = key,
            tab = tab,
            loader = loader,
            surface = PreviewSurface.Full,
            actions = actions.copy(onOpenFull = null),
            viewer = viewer,
            modifier = Modifier.weight(1f).fillMaxWidth(),
        )
        }
    }
}

/** The row of tools that suit the file; empty (and not drawn) for kinds that bring their own controls. */
@Composable
private fun ViewerTools(tab: PreviewTab, type: FileType, viewer: ViewerState, onCopy: (() -> Unit)?) {
    val scope = rememberCoroutineScope()
    val codeFace = type.isText && tab.text != null && usesCodeView(type.kind, tab.mode)
    val zoom = viewer.zoom
    val pdf = viewer.pdf
    val hasTools = codeFace || (type.isText && onCopy != null) || type.kind == PreviewKind.Image || type.kind == PreviewKind.Pdf
    if (!hasTools) return
    Row(
        Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (codeFace) {
            IconButton(onClick = { if (viewer.findOpen) viewer.closeFind() else viewer.findOpen = true }) {
                Icon(FeatherIcons.Search, contentDescription = stringResource(R.string.preview_find), tint = if (viewer.findOpen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = { tab.wrap = !tab.wrap }) {
                Icon(PreviewIcons.Wrap, contentDescription = stringResource(R.string.preview_wrap), tint = if (tab.wrap) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = { tab.numbers = !tab.numbers }) {
                Icon(PreviewIcons.Hash, contentDescription = stringResource(R.string.preview_line_numbers), tint = if (tab.numbers) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (type.isText && onCopy != null) {
            IconButton(onClick = onCopy, enabled = tab.text != null) {
                Icon(Icons.Outlined.ContentCopy, contentDescription = stringResource(R.string.ink_files_copy_contents))
            }
        }
        if (type.kind == PreviewKind.Image) {
            IconButton(onClick = { scope.launch { zoom.zoomBy(1f / 1.6f) } }) {
                Icon(PreviewIcons.ZoomOut, contentDescription = stringResource(R.string.preview_zoom_out))
            }
            IconButton(onClick = { scope.launch { zoom.zoomBy(1.6f) } }) {
                Icon(PreviewIcons.ZoomIn, contentDescription = stringResource(R.string.preview_zoom_in))
            }
            IconButton(onClick = zoom::toggleFill) {
                Icon(if (zoom.fill) PreviewIcons.Fit else PreviewIcons.Fill, contentDescription = stringResource(if (zoom.fill) R.string.preview_fit else R.string.preview_fill))
            }
        }
        if (type.kind == PreviewKind.Pdf) {
            IconButton(onClick = { scope.launch { pdf.list.animateScrollToItem((pdf.page - 1).coerceAtLeast(0)) } }, enabled = pdf.page > 0) {
                Icon(PreviewIcons.ChevronUp, contentDescription = stringResource(R.string.preview_prev_page))
            }
            IconButton(onClick = { scope.launch { pdf.list.animateScrollToItem((pdf.page + 1).coerceAtMost((pdf.pages - 1).coerceAtLeast(0))) } }, enabled = pdf.page + 1 < pdf.pages) {
                Icon(PreviewIcons.ChevronDown, contentDescription = stringResource(R.string.preview_next_page))
            }
            IconButton(onClick = { pdf.zoomBy(1f / 1.5f) }, enabled = pdf.zoom > 1f) {
                Icon(PreviewIcons.ZoomOut, contentDescription = stringResource(R.string.preview_zoom_out))
            }
            IconButton(onClick = { pdf.zoomBy(1.5f) }, enabled = pdf.zoom < 4f) {
                Icon(PreviewIcons.ZoomIn, contentDescription = stringResource(R.string.preview_zoom_in))
            }
        }
    }
}
