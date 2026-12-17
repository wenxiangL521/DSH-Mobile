@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.labteto.dshmobile.ui.screens.runtime

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.labteto.dshmobile.R
import com.labteto.dshmobile.connection.ConnectStage
import com.labteto.dshmobile.runtime.BuiltInHarnessHost
import com.labteto.dshmobile.runtime.BuiltInHarnessState
import com.labteto.dshmobile.runtime.RuntimeAction
import com.labteto.dshmobile.runtime.RuntimeFailure
import com.labteto.dshmobile.runtime.RuntimeIssueKind
import com.labteto.dshmobile.runtime.RuntimeState
import com.labteto.dshmobile.runtime.SetupStep
import com.labteto.dshmobile.runtime.StepStatus
import com.labteto.dshmobile.runtime.failedStep
import com.labteto.dshmobile.runtime.formatBytes
import com.labteto.dshmobile.runtime.runtimeIssue
import com.labteto.dshmobile.runtime.setupProgress
import com.labteto.dshmobile.runtime.setupSteps
import com.labteto.dshmobile.termux.StartSignIn
import com.labteto.dshmobile.ui.components.FullScreenDialog
import com.labteto.dshmobile.ui.components.MascotMark
import com.labteto.dshmobile.ui.components.MascotState
import com.labteto.dshmobile.ui.components.rememberDsHaptics

/** What the page is showing; each has its own title, body and buttons. */
private enum class SetupPhase { Intro, Working, NoSpace, Failed, Done }

/**
 * The set-up page: from nothing to a running harness the app is signed in to.
 *
 * Download, check, unpack, start and sign in, as one step tracker. The active step carries the
 * numbers (bytes, speed and time left for the download, files for the unpack), and a finished step
 * settles with a check. The work belongs to [BuiltInHarnessHost], not to this page: closing it, or
 * leaving the app, changes nothing, and opening it again shows the step it has reached.
 *
 * It asks before downloading on a metered network, says "not enough space" with the numbers, and
 * asks once before a cancel, which leaves nothing half-installed. When the harness is up, the
 * Connect screen's own auto-connect connects, and this page steps aside as the connection opens.
 */
@Composable
internal fun RuntimeSetupPage(
    host: BuiltInHarnessHost,
    state: BuiltInHarnessState,
    connectStage: ConnectStage,
    onSetUp: () -> Unit,
    onConnect: () -> Unit,
    onAction: (RuntimeAction) -> Unit,
    onClose: () -> Unit,
    /** False where the page cannot connect (opened from Settings): the last button just closes it. */
    canConnect: Boolean = true,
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
    val page = rememberPageVisibility(onClose)
    fun requestClose() = page.hide()

    val runtime = state.runtime
    val desktopRuntime by host.desktopRuntime.collectAsStateWithLifecycle()
    val progress = setupProgress(state)
    val failure = (runtime as? RuntimeState.Failed)?.reason?.takeIf { !(state.settingUp && state.waitingForNetwork) }
        ?: state.releaseProblem?.takeIf { runtime == RuntimeState.NotInstalled && !state.settingUp && it !is RuntimeFailure.Network }
    val issue = failure?.let { runtimeIssue(it, installed = state.installed != null, port = 0) }
    val signedIn = (runtime as? RuntimeState.Running)?.signIn == StartSignIn.SIGNED_IN
    val phase = when {
        runtime is RuntimeState.Running -> SetupPhase.Done
        issue?.kind == RuntimeIssueKind.NoSpace -> SetupPhase.NoSpace
        issue != null -> SetupPhase.Failed
        progress != null || state.settingUp -> SetupPhase.Working
        else -> SetupPhase.Intro
    }

    // Felt as well as seen: the harness answering, or the set-up stopping on a failure.
    var lastPhase by rememberSaveable { mutableStateOf<SetupPhase?>(null) }
    LaunchedEffect(phase) {
        val before = lastPhase
        if (before != null && before != phase) {
            when (phase) {
                SetupPhase.Done -> haptics.confirm()
                SetupPhase.Failed, SetupPhase.NoSpace -> haptics.reject()
                else -> Unit
            }
        }
        lastPhase = phase
    }
    // The connection opening is the end of this page's job; it steps aside rather than cutting out.
    LaunchedEffect(connectStage) {
        if (connectStage != ConnectStage.Idle && runtime is RuntimeState.Running) requestClose()
    }
    LaunchedEffect(Unit) { host.refreshRelease() }

    var askMetered by remember { mutableStateOf(false) }
    var askCancel by remember { mutableStateOf(false) }
    val start = {
        if (host.isMetered()) askMetered = true else {
            haptics.confirm()
            onSetUp()
        }
    }

    FullScreenDialog(
        onDismissRequest = ::requestClose,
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
                            onClick = ::requestClose,
                            shapes = buttonShapes,
                            colors = buttonColors,
                        ) {
                            Icon(
                                Icons.Filled.Close,
                                contentDescription = stringResource(R.string.common_close),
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
            bottomBar = {
                Surface(color = colors.surfaceContainer, tonalElevation = 0.dp) {
                    Column(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Column(Modifier.widthIn(max = 640.dp).fillMaxWidth()) {
                            when (phase) {
                                SetupPhase.Intro -> Button(
                                    // Installed already (a set-up that was left after the unpack): only the start is left.
                                    onClick = start,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        if (state.installed != null) {
                                            com.labteto.dshmobile.runtime.runtimeActionLabel(RuntimeAction.Start)
                                        } else {
                                            state.release?.let { stringResource(R.string.runtime_setup_start_sized, formatBytes(it.downloadBytes)) }
                                                ?: stringResource(R.string.runtime_setup_start)
                                        },
                                    )
                                }
                                SetupPhase.Working -> OutlinedButton(
                                    onClick = { askCancel = true },
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(stringResource(R.string.common_cancel))
                                }
                                SetupPhase.NoSpace, SetupPhase.Failed -> issue?.let {
                                    RuntimeActionRow(
                                        primary = it.fix,
                                        secondary = it.second ?: RuntimeAction.ShowLog.takeIf { _ -> it.logTail.isNotBlank() },
                                        issue = it,
                                        onAction = { action ->
                                            if (action == RuntimeAction.RetryInstall) start() else onAction(action)
                                        },
                                    )
                                }
                                SetupPhase.Done -> if (!canConnect) {
                                    Button(
                                        onClick = ::requestClose,
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Text(stringResource(R.string.common_done))
                                    }
                                } else {
                                    val connecting = connectStage != ConnectStage.Idle
                                    Button(
                                        onClick = onConnect,
                                        enabled = !connecting && signedIn,
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Text(stringResource(if (connecting) R.string.runtime_setup_connecting else R.string.connect_button))
                                    }
                                }
                            }
                        }
                    }
                }
            },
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
                    Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(top = 8.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    // Hero: mascot, what this phase means, and the one sentence to read first.
                    Column(
                        Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        MascotMark(
                            size = 64.dp,
                            state = when (phase) {
                                SetupPhase.Intro -> MascotState.Idle
                                SetupPhase.Working -> if (progress?.waitingForNetwork == true) MascotState.Offline else MascotState.Working
                                SetupPhase.Done -> MascotState.Done
                                SetupPhase.Failed, SetupPhase.NoSpace -> MascotState.NeedsYou
                            },
                        )
                        AnimatedContent(
                            targetState = phase,
                            transitionSpec = {
                                fadeIn() togetherWith fadeOut() using SizeTransform(clip = false)
                            },
                            label = "setupHeading",
                        ) { shown ->
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    stringResource(
                                        when (shown) {
                                            SetupPhase.Intro -> R.string.runtime_setup_title
                                            SetupPhase.Working -> R.string.runtime_setup_working_title
                                            SetupPhase.NoSpace -> R.string.runtime_setup_no_space_title
                                            SetupPhase.Failed -> R.string.runtime_setup_failed_title
                                            SetupPhase.Done -> R.string.runtime_setup_done_title
                                        },
                                    ),
                                    style = MaterialTheme.typography.headlineMediumEmphasized,
                                    color = colors.onSurface,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.semantics { heading() },
                                )
                                Text(
                                    when (shown) {
                                        SetupPhase.Intro -> stringResource(R.string.runtime_setup_intro)
                                        SetupPhase.Working -> stringResource(R.string.runtime_setup_leave_hint)
                                        SetupPhase.NoSpace, SetupPhase.Failed -> stringResource(R.string.runtime_setup_failed_body)
                                        SetupPhase.Done -> stringResource(if (signedIn) R.string.runtime_setup_done_body else R.string.runtime_card_signed_out)
                                    },
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = colors.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }

                    // Variant: what will be downloaded, and the sizes before starting.
                    if (phase == SetupPhase.Intro) {
                        SetupCard {
                            Column(
                                Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Text(
                                    stringResource(R.string.runtime_setup_beta_note),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.onSurfaceVariant,
                                )
                                state.release?.let { release ->
                                    Text(
                                        stringResource(R.string.runtime_setup_arch, release.abi),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.onSurfaceVariant,
                                    )
                                    // desktopAvailable covers both a `desktop` feature layer and an old
                                    // release's desktopBase variant; desktopDownloadBytes is that
                                    // variant's fresh download total.
                                    val useDesktop = desktopRuntime && release.desktopAvailable
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text(
                                            stringResource(R.string.runtime_setup_variant_title),
                                            style = MaterialTheme.typography.labelLarge,
                                            color = colors.onSurface,
                                        )
                                        val minimalLabel = stringResource(R.string.runtime_setup_variant_minimal)
                                        val desktopLabel = stringResource(R.string.runtime_setup_variant_desktop)
                                        val keys = if (release.desktopAvailable) listOf("minimal", "desktop") else listOf("minimal")
                                        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                                            keys.forEachIndexed { index, key ->
                                                val selected = if (key == "desktop") useDesktop else !useDesktop
                                                SegmentedButton(
                                                    selected = selected,
                                                    onClick = { host.setDesktopRuntime(key == "desktop") },
                                                    shape = SegmentedButtonDefaults.itemShape(index = index, count = keys.size),
                                                    enabled = !state.settingUp,
                                                    label = { Text(if (key == "desktop") desktopLabel else minimalLabel) },
                                                )
                                            }
                                        }
                                        Text(
                                            stringResource(
                                                if (useDesktop) R.string.runtime_setup_variant_desktop_hint
                                                else R.string.runtime_setup_variant_minimal_hint,
                                            ),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.onSurfaceVariant,
                                        )
                                        if (release.desktopAvailable) {
                                            Text(
                                                stringResource(
                                                    R.string.runtime_setup_variant_sizes,
                                                    formatBytes(release.minimalDownloadBytes),
                                                    formatBytes(release.desktopDownloadBytes),
                                                ),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = colors.onSurfaceVariant,
                                            )
                                        }
                                    }
                                    Text(
                                        stringResource(R.string.runtime_card_sizes, formatBytes(release.downloadBytes), formatBytes(release.unpackedBytes)),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }

                    if (phase == SetupPhase.NoSpace && issue != null) {
                        SpaceNumbers(needed = issue.neededBytes, available = issue.availableBytes)
                    }

                    // Progress: the five steps in one filled Card.
                    StepTracker(
                        steps = when (phase) {
                            SetupPhase.Done -> setupSteps(null, finished = true)
                            SetupPhase.Failed, SetupPhase.NoSpace -> setupSteps(null, failedAt = failure?.let(::failedStep) ?: SetupStep.Download)
                            SetupPhase.Working -> setupSteps(progress?.step ?: SetupStep.Download)
                            // Installed: the first three steps are behind it, the start is next.
                            SetupPhase.Intro -> setupSteps(if (state.installed != null) SetupStep.Start else null)
                                .map { (step, status) -> step to if (status == StepStatus.Active) StepStatus.Pending else status }
                        },
                        progress = progress,
                        transferLine = rememberTransferLine(progress),
                    )

                    if (phase == SetupPhase.Failed && issue != null) {
                        RuntimeIssueBlock(issue = issue, onAction = onAction, showActions = false, showLog = true)
                    }

                    // The command choice, explained once, while the download runs: there is time to
                    // read it then, and nothing waits on it (the default stands until it is changed).
                    val explained by host.commandPermissionExplained.collectAsStateWithLifecycle()
                    var choiceHere by rememberSaveable { mutableStateOf(false) }
                    val choiceMoment = (phase == SetupPhase.Working || phase == SetupPhase.Done) && commandChoiceSupported(state)
                    LaunchedEffect(choiceMoment, explained) {
                        if (choiceMoment && !explained) choiceHere = true
                    }
                    AnimatedVisibility(
                        visible = choiceHere && phase != SetupPhase.Failed && phase != SetupPhase.NoSpace,
                        enter = fadeIn() + expandVertically(),
                        exit = fadeOut() + shrinkVertically(),
                    ) {
                        CommandChoiceBlock(
                            host = host,
                            state = state,
                            place = CommandChoicePlace.SetUp,
                            onRestart = host::restart,
                            onDone = { choiceHere = false },
                        )
                    }

                    // The one thing the harness needs besides itself: a model provider it can use. Asked
                    // of the harness as soon as it is up and signed in, with the way to add a key.
                    com.labteto.dshmobile.ui.screens.models.BuiltInModelsHint(
                        port = (runtime as? RuntimeState.Running)?.port ?: 0,
                        signedIn = phase == SetupPhase.Done && signedIn,
                    )
                    Spacer(Modifier.height(8.dp))
                }
            }
        }
    }

    if (askMetered) {
        RuntimeAlertDialog(
            title = stringResource(R.string.runtime_setup_metered_title),
            onDismissRequest = { askMetered = false },
            confirmText = stringResource(R.string.runtime_setup_metered_confirm),
            onConfirm = {
                askMetered = false
                haptics.confirm()
                onSetUp()
            },
            dismissText = stringResource(R.string.common_cancel),
        ) {
            Text(
                stringResource(R.string.runtime_setup_metered_body, state.release?.let { formatBytes(it.downloadBytes) } ?: "150 MB"),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    if (askCancel) {
        RuntimeAlertDialog(
            title = stringResource(R.string.runtime_setup_cancel_title),
            onDismissRequest = { askCancel = false },
            confirmText = stringResource(R.string.runtime_setup_cancel_confirm),
            onConfirm = {
                askCancel = false
                haptics.reject()
                host.cancelSetUp()
            },
            dismissText = stringResource(R.string.runtime_setup_keep_going),
            danger = true,
        ) {
            Text(
                stringResource(R.string.runtime_setup_cancel_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** The five steps in one M3 Card. */
@Composable
private fun StepTracker(steps: List<Pair<SetupStep, StepStatus>>, progress: com.labteto.dshmobile.runtime.SetupProgress?, transferLine: String?) {
    SetupCard {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            steps.forEachIndexed { index, (step, status) ->
                SetupStepRow(
                    step = step,
                    status = status,
                    index = index,
                    progress = progress.takeIf { status == StepStatus.Active },
                    transferLine = transferLine.takeIf { status == StepStatus.Active && step == SetupStep.Download },
                )
            }
        }
    }
}

/** Needed and free, side by side, for the not-enough-space state. */
@Composable
private fun SpaceNumbers(needed: Long, available: Long) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        listOf(R.string.runtime_space_needed to needed, R.string.runtime_space_free to available).forEach { (label, bytes) ->
            SetupCard(modifier = Modifier.weight(1f)) {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        stringResource(label),
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.onSurfaceVariant,
                    )
                    Text(
                        formatBytes(bytes),
                        style = MaterialTheme.typography.headlineSmall,
                        color = colors.onSurface,
                    )
                }
            }
        }
    }
}

@Composable
internal fun HintPlate(text: String) {
    SetupCard {
        Text(
            text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun SetupCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            content = content,
        )
    }
}
