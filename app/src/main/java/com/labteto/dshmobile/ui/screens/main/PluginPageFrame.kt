@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.labteto.dshmobile.ui.screens.main

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.labteto.dshmobile.R

/** Full-screen Material 3 shell for plugin pages that scroll as one column. */
@Composable
internal fun PluginFormPage(
    title: String,
    subtitle: String? = null,
    onClose: () -> Unit,
    onRefresh: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    BackHandler(enabled = true, onBack = onClose)
    val scheme = MaterialTheme.colorScheme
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
                            title,
                            style = MaterialTheme.typography.titleLargeEmphasized,
                            color = scheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (!subtitle.isNullOrBlank()) {
                            Text(
                                subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                },
                navigationIcon = {
                    FilledTonalIconButton(
                        onClick = onClose,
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
                    if (onRefresh != null) {
                        FilledTonalIconButton(
                            onClick = onRefresh,
                            shapes = buttonShapes,
                            colors = buttonColors,
                        ) {
                            Icon(
                                Icons.Filled.Refresh,
                                contentDescription = stringResource(R.string.ux_a_refresh),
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
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content,
        )
    }
}

/** Full-screen Material 3 shell for plugin pages with a pinned control area and a lazy list. */
@Composable
internal fun PluginLazyPage(
    title: String,
    subtitle: String? = null,
    onClose: () -> Unit,
    onRefresh: (() -> Unit)? = null,
    footer: (@Composable () -> Unit)? = null,
    pinned: (@Composable ColumnScope.() -> Unit)? = null,
    progress: Boolean? = null,
    listState: LazyListState = rememberLazyListState(),
    content: LazyListScope.() -> Unit,
) {
    BackHandler(enabled = true, onBack = onClose)
    val scheme = MaterialTheme.colorScheme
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
                            title,
                            style = MaterialTheme.typography.titleLargeEmphasized,
                            color = scheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (!subtitle.isNullOrBlank()) {
                            Text(
                                subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                },
                navigationIcon = {
                    FilledTonalIconButton(
                        onClick = onClose,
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
                    if (onRefresh != null) {
                        FilledTonalIconButton(
                            onClick = onRefresh,
                            shapes = buttonShapes,
                            colors = buttonColors,
                        ) {
                            Icon(
                                Icons.Filled.Refresh,
                                contentDescription = stringResource(R.string.ux_a_refresh),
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
        bottomBar = {
            if (footer != null) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    footer()
                }
            }
        },
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding),
        ) {
            pinned?.let { pinnedContent ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .padding(top = 8.dp, bottom = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    content = pinnedContent,
                )
            }
            if (progress != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .height(4.dp),
                ) {
                    if (progress) {
                        LinearWavyProgressIndicator(Modifier.fillMaxWidth())
                    }
                }
            }
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                state = listState,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                content = content,
            )
        }
    }
}
