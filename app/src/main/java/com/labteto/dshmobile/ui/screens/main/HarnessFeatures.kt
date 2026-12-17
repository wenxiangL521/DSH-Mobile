@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.labteto.dshmobile.ui.screens.main

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.labteto.dshmobile.R
import com.labteto.dshmobile.core.wire.DshApiClient
import com.labteto.dshmobile.core.wire.automationCatalog
import com.labteto.dshmobile.core.wire.automationEdit
import com.labteto.dshmobile.core.wire.featureValue
import com.labteto.dshmobile.core.wire.dto.AutomationEditRequest
import com.labteto.dshmobile.core.wire.dto.AutomationPatch
import com.labteto.dshmobile.core.wire.dto.AutomationTask
import com.labteto.dshmobile.core.wire.dto.SessionCreateRequest
import com.labteto.dshmobile.data.HarnessFeature
import com.labteto.dshmobile.data.SessionStore
import com.labteto.dshmobile.ui.LocalSessionStore
import com.labteto.dshmobile.ui.components.EmptyHero
import com.labteto.dshmobile.ui.components.rememberDsHaptics
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.time.ZoneId

/** Full-screen management page shell built on Material 3 [Scaffold] and [LargeTopAppBar]. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FeaturePage(
    title: String,
    onClose: () -> Unit,
    onRefresh: (() -> Unit)? = null,
    subtitle: String? = null,
    footer: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    FeatureScaffold(title, onClose, onRefresh, subtitle, footer) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content,
        )
    }
}

/** [FeaturePage] for a long list, keeping its rows in a [LazyColumn]. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LazyFeaturePage(
    title: String,
    onClose: () -> Unit,
    onRefresh: (() -> Unit)? = null,
    subtitle: String? = null,
    footer: (@Composable () -> Unit)? = null,
    pinned: (@Composable ColumnScope.() -> Unit)? = null,
    progress: Boolean? = null,
    listState: LazyListState = rememberLazyListState(),
    verticalArrangement: Arrangement.Vertical = Arrangement.spacedBy(12.dp),
    content: LazyListScope.() -> Unit,
) {
    FeatureScaffold(title, onClose, onRefresh, subtitle, footer) {
        pinned?.let {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(top = 8.dp, bottom = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                content = it,
            )
        }
        if (progress != null) {
            Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(4.dp)) {
                if (progress) FeatureProgress()
            }
        }
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            state = listState,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = verticalArrangement,
            content = content,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FeatureScaffold(
    title: String,
    onClose: () -> Unit,
    onRefresh: (() -> Unit)?,
    subtitle: String?,
    footer: (@Composable () -> Unit)?,
    body: @Composable ColumnScope.() -> Unit,
) {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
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
                            modifier = Modifier.fillMaxWidth(),
                        )
                        subtitle?.let {
                            Text(
                                it,
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant,
                                maxLines = 3,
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
            Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            AnimatedVisibility(
                visible = shown,
                modifier = Modifier.weight(1f),
                enter = fadeIn(tween(180)) +
                    slideInVertically(tween(240)) { it / 30 },
            ) {
                Column(Modifier.fillMaxSize()) {
                    body()
                    footer?.let {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                        ) {
                            it()
                        }
                    }
                }
            }
        }
    }
}

/** Material 3 outlined input used across management pages. */
@Composable
internal fun FeatureField(
    value: String,
    onChange: (String) -> Unit,
    label: Int,
    enabled: Boolean = true,
    singleLine: Boolean = false,
    technical: Boolean = false,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        modifier = Modifier.fillMaxWidth(),
        enabled = enabled,
        singleLine = singleLine,
        label = { Text(stringResource(label)) },
        textStyle = if (technical) {
            MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace, textDirection = TextDirection.Ltr)
        } else {
            MaterialTheme.typography.bodyMedium
        },
        shape = MaterialTheme.shapes.small,
    )
}

@Composable
internal fun FeatureProgress() = LinearWavyProgressIndicator(
    Modifier.fillMaxWidth(),
    color = MaterialTheme.colorScheme.primary,
    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
)

/** Button styling shared by the management pages. */
internal enum class FeatureActionStyle { Outline, Primary, Danger, Ghost }

@Composable
internal fun FeatureAction(
    text: String,
    enabled: Boolean = true,
    style: FeatureActionStyle = FeatureActionStyle.Outline,
    onClick: () -> Unit,
) {
    val modifier = Modifier.heightIn(min = 48.dp)
    when (style) {
        FeatureActionStyle.Primary -> Button(onClick = onClick, enabled = enabled, modifier = modifier) {
            Text(text, textAlign = TextAlign.Center)
        }
        FeatureActionStyle.Danger -> Button(
            onClick = onClick,
            enabled = enabled,
            modifier = modifier,
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.error,
                contentColor = MaterialTheme.colorScheme.onError,
            ),
        ) {
            Text(text, textAlign = TextAlign.Center)
        }
        FeatureActionStyle.Ghost -> TextButton(onClick = onClick, enabled = enabled, modifier = modifier) {
            Text(text, textAlign = TextAlign.Center)
        }
        FeatureActionStyle.Outline -> OutlinedButton(onClick = onClick, enabled = enabled, modifier = modifier) {
            Text(text, textAlign = TextAlign.Center)
        }
    }
}

@Composable
internal fun FeatureDiagnostics(text: String?) {
    if (text.isNullOrBlank()) return
    val scheme = MaterialTheme.colorScheme
    var expanded by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth()) {
        TextButton(
            onClick = { expanded = !expanded },
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
        ) {
            Text(stringResource(R.string.ux_a_details), style = MaterialTheme.typography.labelLarge)
        }
        if (expanded) {
            Surface(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                shape = MaterialTheme.shapes.small,
                color = scheme.surfaceContainerHighest,
            ) {
                Box(Modifier.padding(12.dp)) {
                    SelectionContainer {
                        Text(
                            text,
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            color = scheme.onSurfaceVariant,
                            softWrap = true,
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun scheduleFormatter(): ScheduleFormatter {
    val resources = LocalContext.current.resources
    val locale = LocalConfiguration.current.locales[0]
    return remember(resources, locale) { ScheduleFormatter(locale, ZoneId.systemDefault(),
        { id, args -> resources.getString(id, *args.toTypedArray()) },
        { id, count, number -> resources.getQuantityString(id, count, number) }) }
}

/** The stored rule in words, its next/last run, and whether it is live. */
@Composable
internal fun ScheduleSummary(task: AutomationTask) {
    val scheme = MaterialTheme.colorScheme
    val formatter = scheduleFormatter()
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(formatter.frequency(task), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
        formatter.runSummary(task)?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant) }
        Surface(
            shape = MaterialTheme.shapes.small,
            color = scheme.secondaryContainer,
        ) {
            Text(
                stringResource(if (task.status == "active") R.string.harness_active else R.string.harness_inactive),
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSecondaryContainer,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            )
        }
    }
}

/** New tasks are drafted through the agent; the management API has no create endpoint. */
internal suspend fun SessionStore.stageFeatureDraft(host: String, text: String, preset: String? = null): Boolean {
    val api = apiForHost(host) ?: return false
    val id = api.sessionCreate(SessionCreateRequest()).featureValue().sessionId
    if (activeHostKey != host) return false
    if (preset != null) api.agentPresetSelect(id, preset).featureValue()
    if (activeHostKey != host) return false
    composers.get(ComposerKey(host, id)).text = text
    openSession(id)
    return activeHostKey == host && currentSessionId.value == id
}

@Composable
internal fun AutomationScreen(sessionId: String? = null, onClose: () -> Unit, onUnsupported: () -> Unit = onClose) {
    val store = LocalSessionStore.current
    val available by store.automationAvailable.collectAsStateWithLifecycle()
    LaunchedEffect(available) { if (available == false) onUnsupported() }
    if (available == false) return
    val connection by store.connectionState.collectAsStateWithLifecycle()
    val host = store.activeHostKey
    val scope = rememberCoroutineScope()
    var tasks by remember(host, sessionId) { mutableStateOf<List<AutomationTask>>(emptyList()) }
    var selected by remember(host, sessionId) { mutableStateOf<AutomationTask?>(null) }
    var search by remember(host, sessionId) { mutableStateOf("") }
    var statusFilter by remember(host, sessionId) { mutableStateOf(AutomationStatusFilter.ALL) }
    val listModel = remember(tasks, search, statusFilter) { automationListModel(tasks, search, statusFilter) }
    var error by remember(host) { mutableStateOf<String?>(null) }
    var busy by remember(host) { mutableStateOf(false) }
    var revision by remember { mutableIntStateOf(0) }
    val offline = stringResource(R.string.common_offline)
    val newPrompt = stringResource(R.string.harness_automation_draft)
    suspend fun refresh() {
        val api = store.apiForHost(host) ?: error(offline)
        val result = store.featureCall(HarnessFeature.AUTOMATION, api) { api.automationCatalog() }.featureValue()
        if (host == store.activeHostKey) tasks = result.filter { sessionId == null || it.belongsToSession(sessionId) }
    }
    fun run(block: suspend () -> Unit) { scope.launch {
        busy = true; error = null
        try { block() } catch (e: CancellationException) { throw e } catch (e: Exception) { error = e.message ?: offline }
        finally { busy = false }
    } }
    LaunchedEffect(host, sessionId, connection.phase, revision) { run { refresh() } }
    LaunchedEffect(host) { store.hostEvents.collect { if (it.first == "schedule/changed") revision++ } }
    FeaturePage(
        title = stringResource(R.string.harness_automations),
        subtitle = stringResource(R.string.ink_files_automations_intro),
        onClose = onClose,
        onRefresh = { if (!busy) revision++ },
        footer = {
            Button(
                onClick = {
                    run {
                        if (host != null && store.stageFeatureDraft(host, newPrompt)) onClose() else error(offline)
                    }
                },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.ink_files_new_automation), textAlign = TextAlign.Center)
            }
        },
    ) {
        MainSheetSearch(search, { search = it }, stringResource(R.string.harness_automation_search))
        val filters = AutomationStatusFilter.entries
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            filters.forEachIndexed { index, filter ->
                SegmentedButton(
                    selected = statusFilter == filter,
                    onClick = { statusFilter = filter },
                    shape = SegmentedButtonDefaults.itemShape(index = index, count = filters.size),
                    label = {
                        Text(
                            stringResource(when (filter) {
                                AutomationStatusFilter.ALL -> R.string.harness_automation_all
                                AutomationStatusFilter.ACTIVE -> R.string.harness_active
                                AutomationStatusFilter.INACTIVE -> R.string.harness_inactive
                            }),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                )
            }
        }
        if (busy) FeatureProgress()
        error?.let { diagnostic ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.ux_a_load_error), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                    FeatureAction(stringResource(R.string.common_retry), !busy) { run { refresh() } }
                    FeatureDiagnostics(diagnostic)
                }
            }
        }
        if (!busy && error == null) listModel.emptyState?.let { empty ->
            EmptyHero(
                headline = stringResource(when (empty) {
                    AutomationEmptyState.NO_TASKS -> R.string.harness_automation_empty
                    AutomationEmptyState.NO_MATCHES -> R.string.harness_automation_no_matches
                    AutomationEmptyState.NO_INACTIVE_TASKS -> R.string.harness_automation_empty_inactive
                }),
                subtitle = if (empty == AutomationEmptyState.NO_TASKS) stringResource(R.string.harness_automation_empty_hint) else null,
                showPreview = false,
            )
        }
        listModel.tasks.forEach { task ->
            AutomationCard(task) { selected = task }
        }
    }
    selected?.let { task -> key(host, task.sessionIdEffective, task.id) {
        AutomationEditor(store, host, task, onClose = { selected = null; revision++ }, onSessionOpened = onClose)
    } }
}

/** One scheduled task: the rule, when it next runs, and whether it is live. */
@Composable
private fun AutomationCard(task: AutomationTask, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val formatter = scheduleFormatter()
    val active = task.status == "active"
    val lastRun = task.lastDelivery?.let { stringResource(R.string.ux_a_last_run, formatter.absolute(it.deliveredAt)) }
    val next = if (active) runCatching { formatter.nextRelative(task.scheduledAt) }.getOrNull() else null
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Surface(
                    modifier = Modifier.size(40.dp),
                    shape = MaterialTheme.shapes.small,
                    color = scheme.secondaryContainer,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Outlined.Schedule,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                            tint = scheme.primary,
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        task.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = scheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textDecoration = if (!active) TextDecoration.LineThrough else null,
                    )
                    Text(
                        formatter.frequency(task),
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.width(8.dp))
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = if (active) scheme.primaryContainer else scheme.surfaceContainerHighest,
                ) {
                    Text(
                        stringResource(if (active) R.string.harness_active else R.string.harness_inactive),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (active) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                    )
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    Modifier
                        .size(6.dp)
                        .clip(MaterialTheme.shapes.extraSmall)
                        .background(if (active) scheme.primary else scheme.outline),
                )
                Text(
                    lastRun ?: task.prompt,
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (active && next != null) {
                    Text(
                        next,
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun AutomationEditor(store: SessionStore, host: String?, task: AutomationTask, onClose: () -> Unit, onSessionOpened: () -> Unit) {
    val scope = rememberCoroutineScope()
    val scheme = MaterialTheme.colorScheme
    var title by remember(task) { mutableStateOf(task.title) }
    var prompt by remember(task) { mutableStateOf(task.prompt) }
    var timing by remember { mutableStateOf(false) }
    var draft by remember { mutableStateOf(TimingEditorDraft.from(task)) }
    var tab by remember(task.sessionIdEffective, task.id) { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var deleteConfirm by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var diagnostics by remember { mutableStateOf<String?>(null) }
    val sessions by store.sessions.collectAsStateWithLifecycle()
    val archived by store.archivedSessionIds.collectAsStateWithLifecycle()
    val connection by store.connectionState.collectAsStateWithLifecycle()
    val deliverySession = task.sessionIdEffective
    val linkMessage = when {
        deliverySession == null -> null
        connection.phase == com.labteto.dshmobile.connection.ConnectionPhase.DISCONNECTED -> R.string.common_offline
        connection.phase != com.labteto.dshmobile.connection.ConnectionPhase.CONNECTED -> R.string.common_loading
        deliverySession in archived -> R.string.ux_a_session_archived
        sessions.none { it.sessionId == deliverySession } -> R.string.ux_a_session_unavailable
        else -> null
    }
    val offline = stringResource(R.string.common_offline)
    val failure = stringResource(R.string.ux_a_action_error)
    val saveFailure = stringResource(R.string.ux_a_save_error)
    val deleteFailure = stringResource(R.string.ux_a_delete_error)
    val conflict = stringResource(R.string.harness_conflict)
    val notFound = stringResource(R.string.harness_automation_history_not_found)
    val active = task.status == "active"
    fun run(errorText: String = failure, block: suspend (DshApiClient) -> Unit) { scope.launch {
        busy = true; message = null; diagnostics = null
        try { block(store.apiForHost(host) ?: error(offline)) }
        catch (e: CancellationException) { throw e }
        catch (e: Exception) { message = errorText; diagnostics = e.message }
        finally { busy = false }
    } }
    FeaturePage(title = task.title, onClose = onClose) {
        val tabs = listOf(
            "0" to stringResource(R.string.harness_automation_rules),
            "1" to stringResource(R.string.harness_automation_records),
        )
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            tabs.forEachIndexed { index, (key, label) ->
                SegmentedButton(
                    selected = tab.toString() == key,
                    onClick = { tab = key.toInt() },
                    enabled = !busy,
                    shape = SegmentedButtonDefaults.itemShape(index = index, count = tabs.size),
                    label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                )
            }
        }
        if (tab == 1) AutomationRecords(store, host, task) else {
            SectionLabel(stringResource(R.string.harness_automation_rules))
            FeatureField(title, { title = it }, R.string.harness_title, active && !busy)
            FeatureField(prompt, { prompt = it }, R.string.harness_prompt, active && !busy)
            OutlinedCard(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium) {
                Column(Modifier.padding(16.dp)) { ScheduleSummary(task) }
            }
            if (deliverySession != null) {
                FeatureAction(stringResource(R.string.harness_open_session), !busy && linkMessage == null) {
                    run {
                        if (host == store.activeHostKey) {
                            store.openSession(deliverySession)
                            if (host == store.activeHostKey && store.currentSessionId.value == deliverySession) onSessionOpened()
                        }
                    }
                }
                linkMessage?.let { Text(stringResource(it), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant) }
            }
            if (active) {
                if (draft.timingEditable) {
                    SectionLabel(stringResource(R.string.harness_change_timing))
                    Row(
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            stringResource(R.string.harness_change_timing),
                            style = MaterialTheme.typography.bodyLarge,
                            color = scheme.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                        Switch(
                            checked = timing,
                            onCheckedChange = { timing = it },
                            enabled = !busy,
                        )
                    }
                    if (timing) AutomationTimingFields(draft, { draft = it }, !busy)
                }
                Button(
                    onClick = {
                        run(saveFailure) { api ->
                            val result = store.featureCall(HarnessFeature.AUTOMATION, api) {
                                api.automationEdit(AutomationEditRequest(
                                    id = task.id,
                                    action = "update",
                                    patch = AutomationPatch(
                                        title = title.trim(),
                                        prompt = prompt.trim(),
                                        timing = if (timing && draft.timingEditable) draft.change() else null,
                                    ),
                                    expectedUpdatedAt = task.updatedAt,
                                ))
                            }.featureValue()
                            if (result.code == null && result.id != null) onClose() else {
                                message = when (result.code) { "schedule_conflict" -> conflict; "schedule_not_found" -> notFound; else -> saveFailure }
                                diagnostics = listOfNotNull(result.code, result.message).joinToString("\n")
                            }
                        }
                    },
                    enabled = !busy && title.trim().isNotEmpty() && title.trim().length <= 120 && prompt.trim().isNotEmpty() && (!timing || draft.valid),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) {
                    Text(stringResource(R.string.common_save), textAlign = TextAlign.Center)
                }
                OutlinedButton(
                    onClick = { deleteConfirm = true },
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = scheme.error),
                ) {
                    Text(stringResource(R.string.common_delete), textAlign = TextAlign.Center)
                }
            }
            if (busy) FeatureProgress()
            message?.let { text ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(text, color = scheme.error, style = MaterialTheme.typography.bodyMedium)
                        FeatureAction(stringResource(R.string.ux_a_refresh), !busy, onClick = onClose)
                        FeatureDiagnostics(diagnostics)
                    }
                }
            }
        }
    }
    if (deleteConfirm) {
        AlertDialog(
            onDismissRequest = { deleteConfirm = false },
            title = { Text(stringResource(R.string.common_delete)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(task.title, style = MaterialTheme.typography.bodyLarge, color = scheme.onSurface)
                    Text(
                        stringResource(R.string.ux_a_delete_error),
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        deleteConfirm = false
                        run(deleteFailure) { api ->
                            val result = store.featureCall(HarnessFeature.AUTOMATION, api) {
                                api.automationEdit(AutomationEditRequest(task.id, "delete", expectedUpdatedAt = task.updatedAt))
                            }.featureValue()
                            if (result.deleted == true) onClose() else {
                                message = if (result.code == "schedule_not_found") notFound else deleteFailure
                                diagnostics = listOfNotNull(result.code, result.message).joinToString("\n")
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = scheme.error, contentColor = scheme.onError),
                ) {
                    Text(stringResource(R.string.common_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteConfirm = false }) {
                    Text(stringResource(R.string.common_cancel))
                }
            },
        )
    }
}

/** Uppercase section label used inside management pages. */
@Composable
internal fun SectionLabel(text: String) {
    Text(
        text.uppercase(),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 4.dp),
    )
}
