@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class, androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.labteto.dshmobile.ui.screens.runtime

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.labteto.dshmobile.R
import com.labteto.dshmobile.runtime.BuiltInHarnessHost
import com.labteto.dshmobile.runtime.BuiltInHarnessState
import com.labteto.dshmobile.runtime.RuntimeAction
import com.labteto.dshmobile.runtime.RuntimeFailure
import com.labteto.dshmobile.runtime.RuntimeInstaller
import com.labteto.dshmobile.runtime.RuntimeState
import com.labteto.dshmobile.runtime.RuntimeStorageUsage
import com.labteto.dshmobile.runtime.UpdateOutcome
import com.labteto.dshmobile.runtime.UpdatePhase
import com.labteto.dshmobile.runtime.formatBytes
import com.labteto.dshmobile.runtime.runtimeActionLabel
import com.labteto.dshmobile.runtime.runtimeIssue
import com.labteto.dshmobile.runtime.runtimeIssueText
import com.labteto.dshmobile.runtime.setupProgressDetail
import com.labteto.dshmobile.runtime.updateProgress
import com.labteto.dshmobile.ui.components.FullScreenDialog
import com.labteto.dshmobile.ui.components.localizedCount
import com.labteto.dshmobile.ui.components.rememberDsHaptics
import com.labteto.dshmobile.ui.screens.main.technicalDisplay
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Everything about the built-in harness in one page: its state, start/stop/restart, the three
 * switches, updates, storage, the log and what keeps it alive in the background.
 *
 * Information architecture: Overview (status and the actions for the current state), Actions
 * (command permission and projects), Storage, Settings (options, updates, keeping it alive) and
 * Log. Standard Material 3 Scaffold/LargeTopAppBar/Card/ListItem/Switch/Button/AlertDialog components
 * carry the page; the VNC-free runtime business state and callbacks are unchanged.
 *
 * Opened from Settings ("Harness on this phone") and from the Connect card. The auto-start switch is
 * an app setting (`AppSettings.autoStartBuiltInHarness`) and comes in from whichever screen opened
 * the page, so both write the same value.
 *
 * @param scrollToLog open at the log, for a "Show log" after a failed start.
 */
@Composable
internal fun RuntimeControlPage(
    host: BuiltInHarnessHost,
    port: Int,
    autoStart: Boolean,
    onAutoStartChange: (Boolean) -> Unit,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onRestart: () -> Unit,
    onSetUp: () -> Unit,
    onAction: (RuntimeAction) -> Unit,
    onClose: () -> Unit,
    /** Remove the runtime; [keepUserData] keeps the harness's sessions and settings. */
    onUninstall: (keepUserData: Boolean) -> Unit,
    scrollToLog: Boolean = false,
) {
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
    val haptics = rememberDsHaptics()
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    fun notify(message: String) {
        scope.launch { snackbar.showSnackbar(message) }
    }
    val state by host.state.collectAsStateWithLifecycle()
    val holdWakeLock by host.holdWakeLock.collectAsStateWithLifecycle()
    val modulePack by host.modulePack.collectAsStateWithLifecycle()
    val chroot by host.chroot.collectAsStateWithLifecycle()
    val desktopRuntime by host.desktopRuntime.collectAsStateWithLifecycle()
    val notifyUpdates by host.notifyUpdates.collectAsStateWithLifecycle()
    val autoInstallUpdates by host.autoInstallUpdates.collectAsStateWithLifecycle()
    // Outside the page's own window: the activity's view models, for "Check now" and "Update the app".
    val controls: BuiltInControlsViewModel = androidx.hilt.navigation.compose.hiltViewModel()
    val page = rememberPageVisibility(onClose)
    val runtime = state.runtime

    var storage by remember { mutableStateOf<RuntimeStorageUsage?>(null) }
    var log by remember { mutableStateOf("") }
    var checkResult by remember { mutableStateOf<RuntimeInstaller.CheckResult?>(null) }
    var checking by remember { mutableStateOf(false) }
    var confirmRemove by remember { mutableStateOf(false) }
    var confirmDeleteAll by remember { mutableStateOf(false) }
    var confirmGoBack by remember { mutableStateOf(false) }
    // A hand-started update on a metered network asks first, as a set-up does.
    var askMeteredUpdate by remember { mutableStateOf(false) }
    var projectsOpen by rememberSaveable { mutableStateOf(false) }
    val projectsVm: ProjectsViewModel = androidx.hilt.navigation.compose.hiltViewModel()
    // Storage and the log follow the state: re-read whenever it changes, and the log every few
    // seconds while the harness runs, so a start can be watched as it happens.
    LaunchedEffect(runtime::class, state.installed) {
        storage = runCatching { host.storageUsage() }.getOrNull()
    }
    LaunchedEffect(runtime::class) {
        while (true) {
            log = host.logTail(LOG_LINES)
            if (runtime !is RuntimeState.Running && runtime !is RuntimeState.Starting) break
            delay(3_000)
        }
    }

    val scroll = rememberScrollState()
    var logTop by remember { mutableStateOf(0) }
    LaunchedEffect(scrollToLog, logTop) {
        if (scrollToLog && logTop > 0) scroll.animateScrollTo(logTop)
    }

    fun checkNow() {
        haptics.tap()
        checking = true
        scope.launch {
            checkResult = runCatching { controls.checkNow() }.getOrNull()
            checking = false
            when (checkResult) {
                is RuntimeInstaller.CheckResult.Refused -> haptics.reject()
                else -> haptics.confirm()
            }
        }
    }
    fun updateNow() {
        // Nothing to ask about when the update is still on the phone (0 bytes).
        if (host.isMetered() && (state.update?.downloadBytes ?: 1L) > 0L) {
            haptics.tap()
            askMeteredUpdate = true
            return
        }
        haptics.confirm()
        host.dismissOutcome()
        host.update()
    }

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
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                stringResource(R.string.runtime_card_title),
                                style = MaterialTheme.typography.titleLargeEmphasized,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.semantics { heading() },
                            )
                            Spacer(Modifier.width(8.dp))
                            BetaBadge()
                        }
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
                    .verticalScroll(scroll)
                    .padding(horizontal = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Column(
                    Modifier.widthIn(max = 720.dp).fillMaxWidth().padding(top = 8.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    // 1. Overview: state, identity and the actions for that state.
                    StatusSection(state, port, onStart, onStop, onRestart, onSetUp, onAction)

                    if (state.installed != null) {
                        // 2. Actions: what the agent may run.
                        RuntimeSection(stringResource(R.string.runtime_section_commands)) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                if (state.installed?.commandPermissions == true) {
                                    CommandChoiceBlock(
                                        host = host,
                                        state = state,
                                        place = CommandChoicePlace.Control,
                                        onRestart = onRestart,
                                        onUpdate = ::updateNow,
                                        onCheck = ::checkNow,
                                        checking = checking,
                                    )
                                } else {
                                    CommandChoiceUnsupported(state, onUpdate = ::updateNow)
                                }
                            }
                        }

                        // Projects: the runtime's own files, with their management page.
                        RuntimeSection(stringResource(R.string.projects_title)) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                val projectList by projectsVm.operations.projects.collectAsStateWithLifecycle()
                                LaunchedEffect(Unit) { projectsVm.operations.refresh() }
                                val total = projectsVm.operations.totalBytes()
                                ValueRow(
                                    stringResource(R.string.projects_section_list),
                                    pluralStringResource(R.plurals.projects_count, projectList.size, projectList.size),
                                )
                                ValueRow(
                                    stringResource(R.string.projects_space_label),
                                    total?.let { isolated(com.labteto.dshmobile.ui.screens.main.preview.formatBytes(it)) } ?: "…",
                                )
                                Text(
                                    stringResource(R.string.projects_files_hint, isolated(stringResource(R.string.app_name))),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.onSurfaceVariant,
                                )
                                FlowButtons {
                                    OutlinedButton(onClick = {
                                        haptics.tap()
                                        projectsOpen = true
                                    }) { Text(stringResource(R.string.projects_manage)) }
                                    val noFiles = stringResource(R.string.projects_no_files_app)
                                    OutlinedButton(onClick = {
                                        haptics.tap()
                                        if (!openInFiles(context)) notify(noFiles)
                                    }) { Text(stringResource(R.string.projects_open_files)) }
                                }
                            }
                        }

                        // 3. Storage: what the runtime uses and the two cleanup actions.
                        RuntimeSection(stringResource(R.string.runtime_section_storage)) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                val usage = storage
                                ValueRow(stringResource(R.string.runtime_storage_runtime), usage?.let { formatBytes(it.layersBytes) } ?: "…")
                                ValueRow(stringResource(R.string.runtime_storage_data), usage?.let { formatBytes(it.userDataBytes) } ?: "…")
                                ValueRow(stringResource(R.string.runtime_storage_other), usage?.let { formatBytes(it.cacheBytes + it.logBytes) } ?: "…")
                                FlowButtons {
                                    OutlinedButton(
                                        onClick = { confirmRemove = true },
                                        enabled = !runtime.busy,
                                    ) { Text(stringResource(R.string.runtime_remove)) }
                                    OutlinedButton(
                                        onClick = { confirmDeleteAll = true },
                                        enabled = !runtime.busy,
                                        colors = androidx.compose.material3.ButtonDefaults.outlinedButtonColors(
                                            contentColor = colors.error,
                                        ),
                                    ) { Text(stringResource(R.string.runtime_delete_all)) }
                                }
                            }
                        }

                        // 4. Settings: options, updates and the system settings that keep it alive.
                        RuntimeSection(stringResource(R.string.runtime_section_options)) {
                            RuntimeSwitchRow(
                                title = stringResource(R.string.runtime_switch_auto_start),
                                supporting = stringResource(R.string.runtime_switch_auto_start_hint),
                                checked = autoStart,
                            ) { onAutoStartChange(!autoStart) }
                            RuntimeSwitchRow(
                                title = stringResource(R.string.runtime_switch_wake_lock),
                                supporting = stringResource(R.string.runtime_switch_wake_lock_hint),
                                checked = holdWakeLock,
                            ) { host.setHoldWakeLock(!holdWakeLock) }
                            RuntimeSwitchRow(
                                title = stringResource(R.string.runtime_switch_fast_start),
                                supporting = stringResource(R.string.runtime_switch_fast_start_hint),
                                checked = modulePack,
                            ) { host.setModulePack(!modulePack) }
                            RuntimeSwitchRow(
                                title = stringResource(R.string.runtime_switch_chroot),
                                supporting = stringResource(R.string.runtime_switch_chroot_hint),
                                checked = chroot,
                            ) { host.setChroot(!chroot) }
                            RuntimeSwitchRow(
                                title = stringResource(R.string.runtime_switch_desktop_runtime),
                                supporting = stringResource(R.string.runtime_switch_desktop_runtime_hint),
                                checked = desktopRuntime,
                            ) { host.setDesktopRuntime(!desktopRuntime) }
                        }
                        UpdateSection(
                            state = state,
                            checking = checking,
                            checkResult = checkResult,
                            notify = notifyUpdates,
                            autoInstall = autoInstallUpdates,
                            onCheck = ::checkNow,
                            onUpdate = ::updateNow,
                            onCancel = host::cancelUpdate,
                            onGoBack = { confirmGoBack = true },
                            onUpdateApp = { controls.updateApp(context) },
                            onDismissOutcome = {
                                haptics.tap()
                                host.dismissOutcome()
                            },
                            onNotifyChange = host::setNotifyUpdates,
                            onAutoInstallChange = host::setAutoInstallUpdates,
                        )
                    }

                    // Keeping it alive applies whether or not the runtime is installed yet.
                    ReliabilitySection()

                    // 5. Log: the tail of the harness output.
                    Column(Modifier.onTop { logTop = it }) {
                        RuntimeSection(stringResource(R.string.runtime_section_log)) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                LogBlock(log)
                                val copied = stringResource(R.string.runtime_log_copied)
                                val shareTitle = stringResource(R.string.runtime_section_log)
                                FlowButtons {
                                    OutlinedButton(
                                        onClick = {
                                            clipboard.setText(AnnotatedString(log))
                                            haptics.confirm()
                                            notify(copied)
                                        },
                                        enabled = log.isNotBlank(),
                                    ) { Text(stringResource(R.string.common_copy)) }
                                    OutlinedButton(
                                        onClick = { RuntimeSystem.share(context, log, shareTitle) },
                                        enabled = log.isNotBlank(),
                                    ) { Text(stringResource(R.string.runtime_log_share)) }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (projectsOpen) {
        ProjectsPage(projectsVm.operations, onClose = { projectsOpen = false })
    }

    if (confirmRemove) {
        RuntimeAlertDialog(
            title = stringResource(R.string.runtime_remove_title),
            onDismissRequest = { confirmRemove = false },
            confirmText = stringResource(R.string.runtime_remove),
            onConfirm = {
                confirmRemove = false
                haptics.confirm()
                onUninstall(true)
            },
            dismissText = stringResource(R.string.common_cancel),
        ) {
            Text(
                stringResource(R.string.runtime_remove_body, storage?.let { formatBytes(it.layersBytes + it.cacheBytes) } ?: "…"),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    if (askMeteredUpdate) {
        RuntimeAlertDialog(
            title = stringResource(R.string.runtime_setup_metered_title),
            onDismissRequest = { askMeteredUpdate = false },
            confirmText = stringResource(R.string.runtime_setup_metered_confirm),
            onConfirm = {
                askMeteredUpdate = false
                haptics.confirm()
                host.dismissOutcome()
                host.update()
            },
            dismissText = stringResource(R.string.common_cancel),
        ) {
            Text(
                stringResource(R.string.runtime_update_metered_body, state.update?.let { formatBytes(it.downloadBytes) } ?: "…"),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    val goBackTo = state.installed?.previousRelease
    if (confirmGoBack && goBackTo != null) {
        RuntimeAlertDialog(
            title = stringResource(R.string.runtime_go_back_title, technicalDisplay(goBackTo.releaseId)),
            onDismissRequest = { confirmGoBack = false },
            confirmText = stringResource(R.string.runtime_update_go_back),
            onConfirm = {
                confirmGoBack = false
                haptics.confirm()
                host.dismissOutcome()
                host.goBack()
            },
            dismissText = stringResource(R.string.common_cancel),
        ) {
            Text(
                stringResource(
                    R.string.runtime_go_back_body,
                    technicalDisplay(goBackTo.harnessVersion),
                    technicalDisplay(state.installed?.releaseId.orEmpty()),
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    if (confirmDeleteAll) {
        RuntimeAlertDialog(
            title = stringResource(R.string.runtime_delete_all_title),
            onDismissRequest = { confirmDeleteAll = false },
            confirmText = stringResource(R.string.runtime_delete_all),
            onConfirm = {
                confirmDeleteAll = false
                haptics.reject()
                onUninstall(false)
            },
            dismissText = stringResource(R.string.common_cancel),
            danger = true,
        ) {
            Text(
                stringResource(R.string.runtime_delete_all_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

}

/** Reports where this element starts inside the scrolling column, for scrolling to it. */
private fun Modifier.onTop(report: (Int) -> Unit): Modifier =
    this.onGloballyPositioned { report(it.positionInParent().y.toInt()) }

@Composable
private fun StatusSection(
    state: BuiltInHarnessState,
    port: Int,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onRestart: () -> Unit,
    onSetUp: () -> Unit,
    onAction: (RuntimeAction) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val haptics = rememberDsHaptics()
    val runtime = state.runtime
    val installed = state.installed
    val busy = runtime is RuntimeState.Starting || runtime is RuntimeState.Stopping || runtime is RuntimeState.Updating ||
        runtime is RuntimeState.Downloading || runtime is RuntimeState.Verifying || runtime is RuntimeState.Unpacking
    RuntimeSection(stringResource(R.string.runtime_section_status)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                when {
                    runtime is RuntimeState.Running -> Icon(
                        Icons.Filled.Check,
                        contentDescription = null,
                        tint = colors.primary,
                        modifier = Modifier.size(20.dp),
                    )
                    runtime is RuntimeState.Failed -> Icon(
                        Icons.Filled.Warning,
                        contentDescription = null,
                        tint = colors.error,
                        modifier = Modifier.size(20.dp),
                    )
                    busy -> CircularProgressIndicator(Modifier.size(18.dp), color = colors.primary, strokeWidth = 2.dp)
                    else -> Icon(
                        Icons.Outlined.RadioButtonUnchecked,
                        contentDescription = null,
                        tint = colors.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Spacer(Modifier.width(12.dp))
                AnimatedContent(
                    targetState = statusLine(state, port),
                    transitionSpec = { fadeIn() togetherWith fadeOut() using SizeTransform(clip = false) },
                    label = "runtimeStatus",
                    modifier = Modifier.weight(1f),
                ) { line ->
                    Text(
                        line,
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.onSurface,
                    )
                }
            }
            if (runtime is RuntimeState.Running) {
                ValueRow(stringResource(R.string.runtime_info_uptime), uptimeText(runtime.sinceEpochMs))
            }
            if (installed != null) {
                ValueRow(stringResource(R.string.runtime_info_harness), installed.harnessVersion, mono = true)
                ValueRow(stringResource(R.string.runtime_info_release), installed.releaseId, mono = true)
                ValueRow(stringResource(R.string.runtime_info_port), port.toString(), mono = true)
            }
            // The update section says it in full (with the reason and the log) while its outcome is shown.
            (runtime as? RuntimeState.Running)?.rolledBack?.takeIf { state.outcome !is UpdateOutcome.RolledBack }?.let { rolledBack ->
                Text(
                    stringResource(R.string.runtime_update_rolled_back, technicalDisplay(rolledBack.failedVersion)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.tertiary,
                )
            }
            (runtime as? RuntimeState.Failed)?.let { failed ->
                RuntimeIssueBlock(
                    issue = runtimeIssue(failed.reason, installed = failed.installed != null, port = port),
                    onAction = onAction,
                    showActions = false,
                    showLog = false,
                )
            }
            FlowButtons {
                fun tap(action: () -> Unit): () -> Unit = {
                    haptics.tap()
                    action()
                }
                when {
                    installed == null && !runtime.busy -> Button(onClick = tap(onSetUp)) {
                        Text(runtimeActionLabel(RuntimeAction.SetUp))
                    }
                    installed == null -> Button(onClick = tap(onSetUp)) {
                        Text(runtimeActionLabel(RuntimeAction.ShowProgress))
                    }
                    runtime is RuntimeState.Running -> {
                        OutlinedButton(onClick = tap(onStop)) {
                            Text(runtimeActionLabel(RuntimeAction.Stop))
                        }
                        FilledTonalButton(onClick = tap(onRestart)) {
                            Text(runtimeActionLabel(RuntimeAction.Restart))
                        }
                    }
                    runtime is RuntimeState.Starting -> OutlinedButton(onClick = tap(onStop)) {
                        Text(runtimeActionLabel(RuntimeAction.Stop))
                    }
                    runtime is RuntimeState.Stopped || runtime is RuntimeState.Failed -> Button(onClick = tap(onStart)) {
                        Text(runtimeActionLabel(RuntimeAction.Start))
                    }
                    runtime is RuntimeState.Updating -> Unit
                    else -> OutlinedButton(onClick = {}, enabled = false) {
                        Text(stringResource(R.string.runtime_card_stopping))
                    }
                }
            }
        }
    }
}

@Composable
private fun statusLine(state: BuiltInHarnessState, port: Int): String = when (val r = state.runtime) {
    is RuntimeState.NotSupported, RuntimeState.NotInstalled -> stringResource(R.string.runtime_status_not_set_up)
    is RuntimeState.Downloading, is RuntimeState.Verifying, is RuntimeState.Unpacking -> stringResource(R.string.runtime_card_setting_up)
    is RuntimeState.Stopped -> stringResource(R.string.runtime_status_stopped)
    is RuntimeState.Starting -> stringResource(R.string.runtime_card_starting)
    is RuntimeState.Running -> stringResource(R.string.runtime_card_running, port.toString())
    is RuntimeState.Stopping -> stringResource(R.string.runtime_card_stopping)
    is RuntimeState.Updating -> stringResource(R.string.runtime_card_updating)
    is RuntimeState.Failed -> stringResource(if (r.installed != null) R.string.runtime_status_stopped else R.string.runtime_status_not_set_up)
}

/** "Running for", refreshed every half minute: a clock ticking every second would be noise. */
@Composable
private fun uptimeText(sinceEpochMs: Long): String {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(sinceEpochMs) {
        while (true) {
            now = System.currentTimeMillis()
            delay(30_000)
        }
    }
    val minutes = ((now - sinceEpochMs).coerceAtLeast(0) / 60_000).toInt()
    return when {
        minutes < 1 -> stringResource(R.string.runtime_uptime_just_now)
        minutes < 60 -> stringResource(R.string.runtime_uptime_minutes, localizedCount(minutes))
        else -> stringResource(R.string.runtime_uptime_hours, localizedCount(minutes / 60), localizedCount(minutes % 60))
    }
}

/**
 * Updates: what is on offer and what it would change, the progress of one, how the last one ended,
 * "go back to the previous version", and the two switches. One block at a time, cross-faded, so
 * the section never shows an offer and a result that contradict each other.
 */
@Composable
private fun UpdateSection(
    state: BuiltInHarnessState,
    checking: Boolean,
    checkResult: RuntimeInstaller.CheckResult?,
    notify: Boolean,
    autoInstall: Boolean,
    onCheck: () -> Unit,
    onUpdate: () -> Unit,
    onCancel: () -> Unit,
    onGoBack: () -> Unit,
    onUpdateApp: () -> Unit,
    onDismissOutcome: () -> Unit,
    onNotifyChange: (Boolean) -> Unit,
    onAutoInstallChange: (Boolean) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val runtime = state.runtime
    val update = state.update
    val installed = state.installed
    val outcome = state.outcome
    RuntimeSection(stringResource(R.string.runtime_section_update)) {
        Column(
            Modifier.fillMaxWidth().padding(16.dp).animateContentSize(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when {
                runtime is RuntimeState.Updating -> {
                    val progress = updateProgress(runtime.phase, update?.takeIf { !runtime.goingBack }, null)
                    // The offer being installed is known before its manifest is read again.
                    val target = runtime.target ?: update?.ref?.takeIf { !runtime.goingBack }
                    Text(
                        when {
                            target == null -> stringResource(R.string.runtime_card_updating)
                            runtime.goingBack -> stringResource(R.string.runtime_update_going_back_to, technicalDisplay(target.releaseId))
                            else -> stringResource(R.string.runtime_update_updating_to, technicalDisplay(target.releaseId))
                        },
                        style = MaterialTheme.typography.bodyLarge,
                        color = colors.onSurface,
                    )
                    if (target != null) FromTo(runtime.installed.releaseId, target.releaseId, runtime.installed.harnessVersion, target.harnessVersion)
                    RuntimeProgressBar(progress.fraction)
                    Text(setupProgressDetail(progress), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    if (runtime.phase !is UpdatePhase.Switching) {
                        OutlinedButton(onClick = onCancel) { Text(stringResource(R.string.common_cancel)) }
                    }
                }
                outcome is UpdateOutcome.RolledBack -> NoticeBlock(
                    warn = true,
                    text = stringResource(R.string.runtime_update_rolled_back_title),
                    detail = runtimeIssueText(runtimeIssue(outcome.reason, installed = true, port = 0)) + " " +
                        stringResource(R.string.runtime_update_rolled_back_detail, technicalDisplay(outcome.to.releaseId), technicalDisplay(outcome.from.releaseId)),
                    log = failureLog(outcome.reason),
                ) {
                    OutlinedButton(onClick = onDismissOutcome) { Text(stringResource(R.string.common_ok)) }
                }
                outcome is UpdateOutcome.Failed -> NoticeBlock(
                    warn = false,
                    text = runtimeIssueText(runtimeIssue(outcome.reason, installed = true, port = 0)),
                    detail = null,
                    log = null,
                ) {
                    Button(
                        onClick = if (outcome.wentBack) onGoBack else onUpdate,
                        enabled = !runtime.busy,
                    ) { Text(runtimeActionLabel(RuntimeAction.RetryInstall)) }
                    OutlinedButton(onClick = onDismissOutcome) { Text(stringResource(R.string.common_ok)) }
                }
                state.updateNeedsApp != null -> {
                    Text(
                        stringResource(R.string.runtime_update_needs_app_title),
                        style = MaterialTheme.typography.bodyLarge,
                        color = colors.onSurface,
                    )
                    Text(
                        runtimeIssueText(runtimeIssue(RuntimeFailure.AppTooOld(state.updateNeedsApp!!), installed = false, port = 0)),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                    Button(onClick = onUpdateApp) { Text(runtimeActionLabel(RuntimeAction.UpdateApp)) }
                }
                update != null && state.skippedRelease != null -> {
                    Text(
                        stringResource(R.string.runtime_update_skipped, technicalDisplay(state.skippedRelease!!)),
                        style = MaterialTheme.typography.bodyLarge,
                        color = colors.onSurface,
                    )
                    Text(stringResource(R.string.runtime_update_skipped_hint), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    if (installed != null) FromTo(installed.releaseId, update.releaseId, installed.harnessVersion, update.harnessVersion)
                    OutlinedButton(onClick = onUpdate, enabled = !runtime.busy) {
                        Text(stringResource(R.string.runtime_update_anyway))
                    }
                }
                update != null -> {
                    Text(
                        stringResource(R.string.runtime_card_update),
                        style = MaterialTheme.typography.bodyLarge,
                        color = colors.onSurface,
                    )
                    if (installed != null) FromTo(installed.releaseId, update.releaseId, installed.harnessVersion, update.harnessVersion)
                    Text(
                        if (update.downloadBytes <= 0) {
                            // The release kept for a rollback is still unpacked: nothing to fetch.
                            stringResource(R.string.runtime_update_nothing_to_download)
                        } else {
                            stringResource(
                                if (update.baseChanges) R.string.runtime_update_what_both else R.string.runtime_update_what_harness,
                                formatBytes(update.downloadBytes),
                            )
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                    Button(onClick = onUpdate, enabled = !runtime.busy) {
                        Text(stringResource(R.string.runtime_update_button))
                    }
                }
                else -> {
                    if (outcome is UpdateOutcome.Applied) {
                        Text(
                            stringResource(
                                if (outcome.wentBack) R.string.runtime_update_went_back_done else R.string.runtime_update_done,
                                technicalDisplay(outcome.to.releaseId),
                            ),
                            style = MaterialTheme.typography.bodyLarge,
                            color = colors.onSurface,
                        )
                    }
                    val line = when {
                        checking -> stringResource(R.string.runtime_update_checking)
                        checkResult is RuntimeInstaller.CheckResult.UpToDate -> stringResource(R.string.runtime_update_none)
                        checkResult is RuntimeInstaller.CheckResult.Refused -> runtimeIssueTextOf(checkResult)
                        else -> null
                    }
                    if (line != null) {
                        Text(
                            line,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (checkResult is RuntimeInstaller.CheckResult.Refused && !checking) colors.error else colors.onSurfaceVariant,
                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        )
                    }
                    OutlinedButton(onClick = onCheck, enabled = !checking && !runtime.busy) {
                        Text(stringResource(R.string.runtime_update_check))
                    }
                }
            }

            val previous = installed?.previousRelease
            if (previous != null && runtime !is RuntimeState.Updating) {
                HorizontalDivider()
                ValueRow(stringResource(R.string.runtime_update_previous), previous.releaseId, mono = true)
                OutlinedButton(onClick = onGoBack, enabled = !runtime.busy) {
                    Text(stringResource(R.string.runtime_update_go_back))
                }
            }
        }
        HorizontalDivider()
        RuntimeSwitchRow(
            title = stringResource(R.string.runtime_switch_notify_updates),
            supporting = stringResource(R.string.runtime_switch_notify_updates_hint),
            checked = notify,
        ) { onNotifyChange(!notify) }
        RuntimeSwitchRow(
            title = stringResource(R.string.runtime_switch_auto_update),
            supporting = stringResource(R.string.runtime_switch_auto_update_hint),
            checked = autoInstall,
        ) { onAutoInstallChange(!autoInstall) }
    }
}

/**
 * Release and harness, from what is installed to what an update brings. Each label sits above its
 * "from → to": two release ids side by side do not leave a label room beside them on a narrow
 * screen with large text. An unchanged harness version is shown once.
 */
@Composable
private fun FromTo(fromRelease: String, toRelease: String, fromHarness: String, toHarness: String) {
    StackedValue(
        stringResource(R.string.runtime_info_release),
        stringResource(R.string.runtime_update_versions, technicalDisplay(fromRelease), technicalDisplay(toRelease)),
    )
    // A release that only changes the system layer keeps the same harness: one value, not "x → x".
    StackedValue(
        stringResource(R.string.runtime_info_harness),
        if (fromHarness == toHarness) {
            technicalDisplay(toHarness)
        } else {
            stringResource(R.string.runtime_update_versions, technicalDisplay(fromHarness), technicalDisplay(toHarness))
        },
    )
}

@Composable
private fun StackedValue(label: String, value: String) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium, color = colors.onSurface)
    }
}

/**
 * The part of a failed start's output worth reading in the rollback notice: from the last line that
 * names an error (a stack trace's own end is rarely the point), at most [LOG_EXCERPT] lines; the
 * last lines when nothing names one. Null when there is no output.
 */
internal fun failureLog(reason: RuntimeFailure): String? {
    val text = when (reason) {
        is RuntimeFailure.ExitedBeforeReady -> reason.logTail
        is RuntimeFailure.ReadyTimeout -> reason.logTail
        is RuntimeFailure.Crashed -> reason.logTail
        is RuntimeFailure.LaunchFailed -> reason.detail
        else -> null
    }?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    val lines = text.lines()
    val error = lines.indexOfLast { ERROR_LINE.containsMatchIn(it) }
    val excerpt = if (error >= 0) lines.drop(error).take(LOG_EXCERPT) else lines.takeLast(LOG_EXCERPT)
    return excerpt.joinToString("\n")
}

private const val LOG_EXCERPT = 8
private val ERROR_LINE = Regex("^\\s*(\\w*Error|Error)\\b|^\\s*error:", RegexOption.IGNORE_CASE)

/** A tonal M3 block for how an update ended: tertiary when things are working again, error when not. */
@Composable
private fun NoticeBlock(warn: Boolean, text: String, detail: String?, log: String?, buttons: @Composable () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val tint = if (warn) colors.onTertiaryContainer else colors.onErrorContainer
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (warn) colors.tertiaryContainer else colors.errorContainer,
            contentColor = tint,
        ),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text,
                style = MaterialTheme.typography.bodyLarge,
                color = tint,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
            if (detail != null) {
                Text(detail, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
            if (log != null) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.small,
                        color = colors.surfaceContainerHighest,
                        contentColor = colors.onSurface,
                    ) {
                        Text(
                            log,
                            style = runtimeMonospace().copy(textDirection = TextDirection.Ltr),
                            color = colors.onSurface,
                            modifier = Modifier
                                .horizontalScroll(rememberScrollState())
                                .padding(12.dp),
                            softWrap = false,
                        )
                    }
                }
            }
            FlowButtons { buttons() }
        }
    }
}

@Composable
private fun runtimeIssueTextOf(refused: RuntimeInstaller.CheckResult.Refused): String =
    com.labteto.dshmobile.runtime.runtimeIssueText(runtimeIssue(refused.failure, installed = false, port = 0))

/** The end of the harness log: monospace, selectable, scrolls on its own both ways. */
@Composable
private fun LogBlock(log: String) {
    val colors = MaterialTheme.colorScheme
    val vertical = rememberScrollState()
    // The newest lines are the ones worth reading: stay at the end as the log grows.
    LaunchedEffect(log, vertical.maxValue) { vertical.scrollTo(vertical.maxValue) }
    // A log is left to right in every language: in Arabic or Urdu a line that starts with "----"
    // would otherwise be reordered and pushed to the right edge.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Surface(
            modifier = Modifier.fillMaxWidth().heightIn(max = 280.dp),
            shape = MaterialTheme.shapes.small,
            color = colors.surfaceContainerHighest,
            contentColor = colors.onSurface,
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(vertical)
                    .horizontalScroll(rememberScrollState())
                    .padding(12.dp),
            ) {
                SelectionContainer {
                    Text(
                        log.ifBlank { stringResource(R.string.runtime_log_empty) },
                        style = runtimeMonospace().copy(textDirection = TextDirection.Ltr),
                        color = if (log.isBlank()) colors.outline else colors.onSurface,
                        softWrap = false,
                    )
                }
            }
        }
    }
}

/** What keeps the harness alive in the background, each row opening the screen that changes it. */
@Composable
private fun ReliabilitySection() {
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    var notifications by remember { mutableStateOf(RuntimeSystem.notificationsEnabled(context)) }
    var battery by remember { mutableStateOf(RuntimeSystem.batteryUnrestricted(context)) }
    var childOff by remember { mutableStateOf(RuntimeSystem.childRestrictionsOff(context)) }
    // Each row opens a system screen; coming back is when the answer may have changed.
    LifecycleResumeEffect(Unit) {
        notifications = RuntimeSystem.notificationsEnabled(context)
        battery = RuntimeSystem.batteryUnrestricted(context)
        childOff = RuntimeSystem.childRestrictionsOff(context)
        onPauseOrDispose { }
    }
    RuntimeSection(stringResource(R.string.runtime_section_reliability)) {
        CheckRow(
            title = stringResource(R.string.runtime_check_notifications),
            detail = stringResource(if (notifications) R.string.runtime_check_notifications_on else R.string.runtime_check_notifications_off),
            ok = notifications,
            onOpen = { RuntimeSystem.openNotificationSettings(context) },
        )
        CheckRow(
            title = stringResource(R.string.runtime_check_battery),
            detail = stringResource(if (battery) R.string.runtime_check_battery_on else R.string.runtime_check_battery_off),
            ok = battery,
            onOpen = { RuntimeSystem.openBatterySettings(context) },
        )
        if (RuntimeSystem.hasChildProcessLimit) {
            val switch = RuntimeSystem.hasChildProcessSwitch
            CheckRow(
                title = stringResource(R.string.runtime_check_child),
                detail = when {
                    !switch -> stringResource(R.string.runtime_check_child_body_12)
                    childOff == true -> stringResource(R.string.runtime_check_child_off)
                    else -> stringResource(R.string.runtime_check_child_body_14)
                },
                ok = if (switch) childOff else null,
                onOpen = if (switch) ({ RuntimeSystem.openDeveloperOptions(context) }) else null,
            )
        }
        Text(
            stringResource(R.string.runtime_check_footer),
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )
    }
}

/**
 * One checklist row: an M3 ListItem with a mark for its state ([ok] null is "can't tell"), the
 * title and what it means, and a chevron when tapping opens the system screen that changes it.
 */
@Composable
private fun CheckRow(title: String, detail: String, ok: Boolean?, onOpen: (() -> Unit)?) {
    val colors = MaterialTheme.colorScheme
    val haptics = rememberDsHaptics()
    val clickable = if (onOpen != null) {
        Modifier.clickable(role = Role.Button, onClickLabel = stringResource(R.string.runtime_check_open)) {
            haptics.tap()
            onOpen()
        }
    } else {
        Modifier
    }
    val trailing: (@Composable () -> Unit)? = if (onOpen != null) {
        {
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = colors.onSurfaceVariant,
                modifier = Modifier.size(24.dp),
            )
        }
    } else {
        null
    }
    ListItem(
        headlineContent = { Text(title, style = MaterialTheme.typography.bodyLarge, color = colors.onSurface) },
        supportingContent = {
            Text(
                detail,
                style = MaterialTheme.typography.bodyMedium,
                color = if (ok == false) colors.tertiary else colors.onSurfaceVariant,
            )
        },
        leadingContent = {
            when (ok) {
                true -> Icon(Icons.Filled.Check, contentDescription = null, tint = colors.primary, modifier = Modifier.size(20.dp))
                false -> Icon(Icons.Filled.Warning, contentDescription = null, tint = colors.tertiary, modifier = Modifier.size(20.dp))
                null -> Icon(Icons.Outlined.RadioButtonUnchecked, contentDescription = null, tint = colors.onSurfaceVariant, modifier = Modifier.size(20.dp))
            }
        },
        trailingContent = trailing,
        colors = ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
        modifier = Modifier.heightIn(min = 56.dp).then(clickable),
    )
}

@Composable
private fun ValueRow(label: String, value: String, mono: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val maxValueWidth = maxWidth * 0.6f
        Row(
            Modifier.fillMaxWidth().heightIn(min = 36.dp).padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                label,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            Text(
                // A version or a port is left-to-right in every language: isolated, so Arabic and Urdu
                // do not reorder "0.2.2-rc.1" into "rc.1-0.2.2".
                if (mono) technicalDisplay(value) else value,
                style = if (mono) runtimeMonospace() else MaterialTheme.typography.bodyMedium,
                color = colors.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.End,
                // Its own width up to most of the row, so a long value never squeezes its label to a
                // letter a line; the label takes whatever is left.
                modifier = Modifier.widthIn(max = maxValueWidth),
            )
        }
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

private const val LOG_LINES = 200
