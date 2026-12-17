@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class, androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.labteto.dshmobile.ui.screens.runtime

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.labteto.dshmobile.R
import com.labteto.dshmobile.runtime.workspace.ProjectInfo
import com.labteto.dshmobile.runtime.workspace.ProjectJob
import com.labteto.dshmobile.runtime.workspace.ProjectList
import com.labteto.dshmobile.runtime.workspace.ProjectOperations
import com.labteto.dshmobile.ui.components.FullScreenDialog
import com.labteto.dshmobile.ui.components.relativeTime
import com.labteto.dshmobile.ui.components.rememberDsHaptics
import com.labteto.dshmobile.ui.screens.main.preview.formatBytes
import kotlinx.coroutines.launch

/**
 * The built-in harness's projects: what is on the phone, how big, when it last changed, and
 * everything to do with one (start a session, open it in Files, share it as a zip, save a copy,
 * rename, delete), plus the four ways to start a new one.
 *
 * Standard Material 3 structure: a LargeTopAppBar, one Card of start actions, the active job card, and
 * one Card of project ListItems whose overflow opens an M3 DropdownMenu.
 */
@Composable
internal fun ProjectsPage(operations: ProjectOperations, onClose: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(
        snapAnimationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
    )
    val buttonColors = IconButtonDefaults.filledTonalIconButtonColors(
        containerColor = colors.surfaceContainerHighest,
        contentColor = colors.onSurfaceVariant,
    )
    val buttonShapes = IconButtonDefaults.shapes(
        shape = IconButtonDefaults.smallRoundShape,
        pressedShape = IconButtonDefaults.smallPressedShape,
    )
    val context = LocalContext.current
    val haptics = rememberDsHaptics()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    fun notify(message: String) {
        scope.launch { snackbar.showSnackbar(message) }
    }
    val page = rememberPageVisibility(onClose)
    val projects by operations.projects.collectAsStateWithLifecycle()
    val job by operations.job.collectAsStateWithLifecycle()
    var exporting by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    var renaming by remember { mutableStateOf<String?>(null) }
    var deleting by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { operations.refresh() }
    val noFiles = stringResource(R.string.projects_no_files_app)
    val inUse = stringResource(R.string.projects_in_use)
    val failed = stringResource(R.string.projects_change_failed)
    val onBuiltIn = operations.onBuiltIn()
    val starters = rememberProjectStarters(operations, open = false, onStarted = {})

    FullScreenDialog(
        onDismissRequest = page::hide,
        containerColor = colors.surfaceContainer,
        visibleState = page.state,
        onWindowReady = page::show,
    ) {
        Scaffold(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .nestedScroll(scrollBehavior.nestedScrollConnection),
            containerColor = colors.surfaceContainer,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                LargeTopAppBar(
                    title = {
                        Text(
                            stringResource(R.string.projects_title),
                            style = MaterialTheme.typography.titleLargeEmphasized,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.semantics { heading() },
                        )
                    },
                    navigationIcon = {
                        FilledTonalIconButton(
                            onClick = page::hide,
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
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = colors.surfaceContainer,
                        scrolledContainerColor = colors.surfaceContainer,
                        titleContentColor = colors.onSurface,
                        navigationIconContentColor = colors.onSurfaceVariant,
                        actionIconContentColor = colors.onSurfaceVariant,
                    ),
                    scrollBehavior = scrollBehavior,
                    windowInsets = WindowInsets(0, 0, 0, 0),
                )
            },
            snackbarHost = { SnackbarHost(snackbar) },
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Column(
                    Modifier.widthIn(max = 720.dp).fillMaxWidth().padding(top = 8.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Text(
                        stringResource(R.string.projects_intro, isolated(stringResource(R.string.app_name))),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                    )
                    ProjectStartButtons(starters)
                    job?.let { current ->
                        RuntimeSection(jobTitle(current)) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                ProjectJobBody(current)
                                FlowButtons {
                                    if (current is ProjectJob.Running) {
                                        OutlinedButton(onClick = {
                                            haptics.tap()
                                            operations.cancel()
                                        }) { Text(stringResource(R.string.common_cancel)) }
                                    } else {
                                        if (current is ProjectJob.Done && current.shareUri != null) {
                                            OutlinedButton(onClick = {
                                                shareZip(context, current.shareUri, current.name)
                                            }) { Text(stringResource(R.string.projects_job_share)) }
                                        }
                                        TextButton(onClick = {
                                            haptics.tap()
                                            operations.dismiss()
                                        }) { Text(stringResource(R.string.common_ok)) }
                                    }
                                }
                            }
                        }
                    }
                    val total = operations.totalBytes()
                    RuntimeSection(
                        if (projects.isEmpty()) {
                            stringResource(R.string.projects_section_list)
                        } else {
                            pluralStringResource(R.plurals.projects_count, projects.size, projects.size) + " · " +
                                (total?.let { stringResource(R.string.projects_space_used, isolated(formatBytes(it))) } ?: stringResource(R.string.projects_counting))
                        },
                    ) {
                        if (projects.isEmpty()) {
                            Text(
                                stringResource(R.string.projects_empty),
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.onSurfaceVariant,
                                modifier = Modifier.padding(16.dp),
                            )
                        }
                        projects.forEachIndexed { index, project ->
                            if (index > 0) ProjectRowDivider()
                            ProjectRow(
                                project = project,
                                onBuiltIn = onBuiltIn,
                                onSession = {
                                    scope.launch {
                                        if (operations.openSession(project.guestPath)) {
                                            haptics.confirm()
                                            page.hide()
                                        }
                                    }
                                },
                                onFiles = { if (!openInFiles(context, project.documentId)) notify(noFiles) },
                                onShare = { exporting = project.name to false },
                                onSave = { exporting = project.name to true },
                                onRename = { renaming = project.name },
                                onDelete = { deleting = project.name },
                            )
                        }
                    }
                    FlowButtons {
                        FilledTonalButton(onClick = {
                            haptics.tap()
                            if (!openInFiles(context)) notify(noFiles)
                        }) { Text(stringResource(R.string.projects_open_files)) }
                    }
                }
            }
        }
    }

    exporting?.let { (name, save) ->
        ExportDialog(operations, name, saveCopy = save, onDismiss = { exporting = null }, onStarted = { exporting = null })
    }
    renaming?.let { name ->
        RenameProjectDialog(operations, name, onDismiss = { renaming = null }, onResult = { message ->
            renaming = null
            message?.let { notify(it) }
        }, inUse = inUse, failed = failed)
    }
    deleting?.let { name ->
        RuntimeAlertDialog(
            title = stringResource(R.string.projects_delete_title, name),
            onDismissRequest = { deleting = null },
            confirmText = stringResource(R.string.common_delete),
            onConfirm = {
                deleting = null
                scope.launch {
                    when (operations.delete(name)) {
                        ProjectOperations.ChangeResult.Done -> haptics.confirm()
                        ProjectOperations.ChangeResult.InUse -> {
                            haptics.reject()
                            notify(inUse)
                        }
                        else -> {
                            haptics.reject()
                            notify(failed)
                        }
                    }
                }
            },
            dismissText = stringResource(R.string.common_cancel),
            danger = true,
        ) {
            Text(
                stringResource(R.string.projects_delete_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** The four ways to start a project, as Material 3 ListItems in one Card. */
@Composable
internal fun ProjectStartButtons(starters: ProjectStarters) {
    RuntimeSection(stringResource(R.string.projects_start_header)) {
        StartRow(
            title = stringResource(R.string.projects_new_empty),
            hint = stringResource(R.string.projects_new_empty_hint),
            icon = Icons.Outlined.Add,
        ) { starters.request(ProjectStart.EMPTY) }
        ProjectRowDivider()
        StartRow(
            title = stringResource(R.string.projects_clone),
            hint = stringResource(R.string.projects_clone_hint),
            icon = Icons.Outlined.ContentCopy,
        ) { starters.request(ProjectStart.CLONE) }
        ProjectRowDivider()
        StartRow(
            title = stringResource(R.string.projects_import_folder),
            hint = stringResource(R.string.projects_import_folder_hint),
            icon = Icons.Outlined.FolderOpen,
        ) { starters.request(ProjectStart.FOLDER) }
        ProjectRowDivider()
        StartRow(
            title = stringResource(R.string.projects_import_zip),
            hint = stringResource(R.string.projects_import_zip_hint),
            icon = Icons.Outlined.Description,
        ) { starters.request(ProjectStart.ZIP) }
    }
}

@Composable
private fun ProjectRowDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(horizontal = 16.dp),
        thickness = 0.5.dp,
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
    )
}

@Composable
private fun StartRow(
    title: String,
    hint: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = colors.primaryContainer,
            modifier = Modifier.size(36.dp),
        ) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = null, tint = colors.onPrimaryContainer, modifier = Modifier.size(20.dp))
            }
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = colors.onSurface)
            Text(hint, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
        Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = colors.onSurfaceVariant,
        )
    }
}

@Composable
private fun ProjectRowDividerUnused() {}

@Composable
private fun ProjectRow(
    project: ProjectInfo,
    onBuiltIn: Boolean,
    onSession: () -> Unit,
    onFiles: () -> Unit,
    onShare: () -> Unit,
    onSave: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val size = project.sizeBytes?.let { isolated(formatBytes(it)) } ?: stringResource(R.string.projects_counting)
    val changed = relativeTime(project.lastChange)
    val more = stringResource(R.string.projects_more_for, project.name)
    var menuOpen by remember { mutableStateOf(false) }
    ListItem(
        headlineContent = {
            Text(
                project.name,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        },
        supportingContent = {
            Text(
                stringResource(R.string.projects_row_detail, size, changed),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        trailingContent = {
            Box {
                IconButton(
                    onClick = { menuOpen = true },
                    modifier = Modifier.semantics { contentDescription = more },
                ) {
                    Icon(Icons.Filled.MoreVert, contentDescription = null, tint = colors.onSurfaceVariant)
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    if (onBuiltIn) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.projects_action_session)) },
                            onClick = {
                                menuOpen = false
                                onSession()
                            },
                        )
                    }
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.projects_open_files)) },
                        onClick = {
                            menuOpen = false
                            onFiles()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.projects_action_share_zip)) },
                        onClick = {
                            menuOpen = false
                            onShare()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.projects_action_save_copy)) },
                        onClick = {
                            menuOpen = false
                            onSave()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.common_rename)) },
                        onClick = {
                            menuOpen = false
                            onRename()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.common_delete), color = colors.error) },
                        onClick = {
                            menuOpen = false
                            onDelete()
                        },
                    )
                }
            }
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.heightIn(min = 64.dp),
    )
}

@Composable
private fun RenameProjectDialog(
    operations: ProjectOperations,
    current: String,
    onDismiss: () -> Unit,
    onResult: (String?) -> Unit,
    inUse: String,
    failed: String,
) {
    val haptics = rememberDsHaptics()
    val scope = rememberCoroutineScope()
    var name by rememberSaveable { mutableStateOf(current) }
    var problem by remember { mutableStateOf<ProjectList.NameProblem?>(null) }
    val problemText: @Composable () -> Unit = {
        problem?.let { Text(nameProblemText(it)) }
    }
    RuntimeAlertDialog(
        title = stringResource(R.string.projects_rename_title),
        onDismissRequest = onDismiss,
        confirmText = stringResource(R.string.common_save),
        confirmEnabled = name.isNotBlank(),
        onConfirm = {
            scope.launch {
                when (val r = operations.rename(current, name)) {
                    ProjectOperations.ChangeResult.Done -> {
                        haptics.confirm()
                        onResult(null)
                    }
                    is ProjectOperations.ChangeResult.Problem -> {
                        haptics.reject()
                        problem = r.problem
                    }
                    ProjectOperations.ChangeResult.InUse -> {
                        haptics.reject()
                        onResult(inUse)
                    }
                    ProjectOperations.ChangeResult.Failed -> {
                        haptics.reject()
                        onResult(failed)
                    }
                }
            }
        },
        dismissText = stringResource(R.string.common_cancel),
    ) {
        OutlinedTextField(
            value = name,
            onValueChange = {
                name = it
                problem = null
            },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text(stringResource(R.string.projects_name_label)) },
            isError = problem != null,
            supportingText = if (problem != null) problemText else null,
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Done),
        )
        Text(
            stringResource(R.string.projects_rename_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun FlowButtons(content: @Composable () -> Unit) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) { content() }
}
