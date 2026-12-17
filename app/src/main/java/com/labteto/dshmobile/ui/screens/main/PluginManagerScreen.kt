@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.labteto.dshmobile.ui.screens.main

import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.labteto.dshmobile.R
import com.labteto.dshmobile.core.wire.*
import com.labteto.dshmobile.core.wire.dto.*
import com.labteto.dshmobile.data.HarnessFeature
import com.labteto.dshmobile.distribution.LocalPluginArchiveMeta
import com.labteto.dshmobile.distribution.LocalPluginFailure
import com.labteto.dshmobile.distribution.LocalPluginStage
import com.labteto.dshmobile.distribution.StagedLocalPluginArchive
import com.labteto.dshmobile.distribution.stageLocalPluginArchive
import com.labteto.dshmobile.data.PluginOperationState
import com.labteto.dshmobile.ui.LocalSessionStore
import com.labteto.dshmobile.ui.components.rememberDsHaptics
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults

@Composable
internal fun PluginManagerScreen(onClose: () -> Unit, onDraftOpened: () -> Unit = onClose) {
    val store = LocalSessionStore.current
    val available by store.pluginManagementAvailable.collectAsStateWithLifecycle()
    val inventory by store.plugins.collectAsStateWithLifecycle()
    if (available == false) {
        inventory?.let { com.labteto.dshmobile.ui.screens.settings.PluginsSheet(it, onDismiss = onClose) }
        LaunchedEffect(inventory) { if (inventory == null) onClose() }
        return
    }
    val connection by store.connectionState.collectAsStateWithLifecycle()
    val host = store.activeHostKey
    val scope = rememberCoroutineScope()
    val scheme = MaterialTheme.colorScheme
    val operation by store.pluginOperations.state.collectAsStateWithLifecycle()
    val pending by store.pluginOperations.pending.collectAsStateWithLifecycle()
    val presets by store.agentPresets.collectAsStateWithLifecycle()
    var inventoryOpen by remember { mutableStateOf(false) }
    var bundles by remember(host) { mutableStateOf<List<PluginBundle>>(emptyList()) }
    var plugins by remember(host) { mutableStateOf<List<ManagedPlugin>>(emptyList()) }
    var registries by remember(host) { mutableStateOf<PluginRegistries?>(null) }
    var spec by remember(host) { mutableStateOf("") }
    var registry by remember(host) { mutableStateOf("") }
    val openedFor = rememberSaveable { mutableStateOf(host) }.value
    val stateHost = host ?: openedFor
    var composedBefore by rememberSaveable { mutableStateOf(false) }
    val restored = remember { composedBefore }
    SideEffect { composedBefore = true }
    LaunchedEffect(host) {
        if (openedFor != null && host != openedFor && (host != null || restored)) onClose()
    }
    var search by rememberSaveable(stateHost) { mutableStateOf("") }
    var filter by rememberSaveable(stateHost) { mutableStateOf(PluginFilter.ALL) }
    var detailName by rememberSaveable(stateHost) { mutableStateOf<String?>(null) }
    var detailSearch by rememberSaveable(stateHost) { mutableStateOf("") }
    var detailFilter by rememberSaveable(stateHost) { mutableStateOf(PluginFilter.ALL) }
    val listState = rememberLazyListState()
    val marketAvailable by store.pluginMarketAvailable.collectAsStateWithLifecycle()
    val onBuiltIn = com.labteto.dshmobile.distribution.rememberOnBuiltInHarness()
    var viewChoice by remember(host) { mutableStateOf(PluginView.INSTALLED) }
    var communityQuery by remember(host) { mutableStateOf("") }
    val communityBrowser = remember(scope) { CommunityPluginMarketBrowser(scope) }
    val view = if (viewChoice == PluginView.DISCOVER && marketAvailable != true) PluginView.INSTALLED else viewChoice
    var marketSearch by remember(host) { mutableStateOf("") }
    val marketListState = rememberLazyListState()
    val browser = remember(host) { PluginMarketBrowser(scope, store, host) }
    var marketEntryName by remember(host) { mutableStateOf<String?>(null) }
    var sourcesOpen by remember(host) { mutableStateOf(false) }
    val languages = rememberMarketLanguages()
    var installOpen by remember(host) { mutableStateOf(false) }
    var operationOpen by remember(host) { mutableStateOf(false) }
    var installedVersion by remember(host) { mutableStateOf<String?>(null) }
    var replacing by remember(host) { mutableStateOf<String?>(null) }
    var inspection by remember(host) { mutableStateOf<PluginInspection?>(null) }
    var confirm by remember(host) { mutableStateOf<PluginInstallSubject?>(null) }
    var remove by remember(host) { mutableStateOf<PluginBundle?>(null) }
    var loading by remember(host) { mutableStateOf(false) }
    var loaded by remember(host) { mutableStateOf(false) }
    var error by remember(host) { mutableStateOf<String?>(null) }
    var revision by remember { mutableIntStateOf(0) }
    var pendingLocalImport by remember(host) { mutableStateOf<StagedLocalPluginArchive?>(null) }
    var activeLocalImport by remember(host) { mutableStateOf<StagedLocalPluginArchive?>(null) }
    val context = LocalContext.current
    val localImportInvalid = stringResource(R.string.plugins_import_local_invalid)
    val localImportTooLarge = stringResource(R.string.plugins_import_local_too_large)
    val localImportReadFailed = stringResource(R.string.plugins_import_local_read_failed)
    val localImportUnsupported = stringResource(R.string.plugins_import_local_unsupported)
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val staged = withContext(Dispatchers.IO) { stageLocalPluginArchive(context, uri) }
            when (staged) {
                is LocalPluginStage.Ready -> {
                    pendingLocalImport?.discard()
                    pendingLocalImport = staged.archive
                    confirm = PluginInstallSubject(
                        target = staged.archive.spec,
                        registry = null,
                        enabled = true,
                        saveExact = true,
                        localArchive = LocalPluginArchiveMeta(staged.archive.name, staged.archive.version),
                    )
                }
                is LocalPluginStage.Failed -> {
                    error = when (staged.failure) {
                        LocalPluginFailure.INVALID -> localImportInvalid
                        LocalPluginFailure.TOO_LARGE -> localImportTooLarge
                        LocalPluginFailure.READ_FAILED -> localImportReadFailed
                        LocalPluginFailure.UNSUPPORTED -> localImportUnsupported
                    }
                }
            }
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            pendingLocalImport?.discard()
            pendingLocalImport = null
        }
    }
    val busy = loading || pending.any { it.host == host && it.busy }
    val offline = stringResource(R.string.common_offline)
    val creator = stringResource(R.string.harness_creator_draft)
    val current = operation.takeIf { it.host == host }
    LaunchedEffect(current, pending, host) {
        val tracked = activeLocalImport ?: return@LaunchedEffect
        val done = current?.takeIf { it.host == host && it.result != null } ?: return@LaunchedEffect
        val result = done.result
        if (result?.application == "applied" || result?.application == "restart-required" || result?.application == "overridden") {
            activeLocalImport = null
        } else if (result != null && result.pendingBuilds.isEmpty() && !done.unknown) {
            tracked.discard()
            activeLocalImport = null
        }
    }
    fun run(block: suspend (DshApiClient) -> Unit) { scope.launch {
        loading = true; error = null
        try { block(store.apiForHost(host) ?: error(offline)) }
        catch (e: CancellationException) { throw e }
        catch (e: Exception) { error = e.message ?: offline }
        finally { loading = false }
    } }
    fun recheckMarket() { scope.launch { store.apiForHost(host)?.let { store.recheckPluginMarket(it) } } }
    LaunchedEffect(host, connection.phase, revision, current?.result, current?.unknown) { run { api ->
        store.recheckPluginMarket(api)
        val next = store.featureCall(HarnessFeature.PLUGIN_MANAGEMENT, api) { api.pluginBundles() }.featureValue()
        val rows = store.featureCall(HarnessFeature.PLUGIN_MANAGEMENT, api) { api.managedPlugins() }.featureValue()
        val sources = store.featureCall(HarnessFeature.PLUGIN_MANAGEMENT, api) { api.pluginRegistries() }.featureValue()
        if (store.activeHostKey == host) { bundles = next; plugins = rows; registries = sources; loaded = true }
    } }
    LaunchedEffect(host) { store.hostEvents.collect { if (it.first == "plugin-manager/changed") revision++ } }
    LaunchedEffect(host, view) {
        if (view == PluginView.DISCOVER) browser.ensureLoaded()
        if (view == PluginView.MARKET) communityBrowser.ensureLoaded()
    }
    LaunchedEffect(host, revision, current?.result, current?.unknown) { if (marketAvailable != false) browser.invalidate() }
    LaunchedEffect(host) { store.hostEvents.collect { if (it.first == "plugin-market/changed") browser.invalidate() } }
    LaunchedEffect(host, marketAvailable) {
        if (marketAvailable == false) {
            if (viewChoice == PluginView.DISCOVER) viewChoice = PluginView.INSTALLED
            marketEntryName = null
            sourcesOpen = false
        } else if (marketAvailable == true) browser.invalidate()
    }
    LaunchedEffect(marketSearch, view) {
        if (view == PluginView.DISCOVER) { if (marketSearch != browser.query.text) delay(250); browser.setText(marketSearch) }
    }

    val pluginsById = remember(plugins) { plugins.associateBy { it.entryId } }
    val model = remember(bundles, plugins, search, filter) { pluginListModel(bundles, plugins, search, filter) }
    val standalone = remember(model.standalone) { pluginStandaloneModel(model.standalone) }
    val subjectNames = remember(bundles, plugins, model.names) { pluginSubjectNames(bundles, plugins, model.names) }
    fun subjectText(state: PluginOperationState): String? =
        state.displaySubject()?.let { pluginSubjectText(it, subjectNames) }?.let(::technicalDisplay)
    val enabledCounts = remember(bundles, pluginsById) {
        bundles.distinctBy { it.name }.associate { it.name to pluginEnabledCount(pluginModuleRows(it, pluginsById)) }
    }
    val detail = detailName?.let { name -> bundles.firstOrNull { it.name == name } }
    LaunchedEffect(detail == null, loaded) { if (loaded && detail == null && detailName != null) detailName = null }

    fun togglePlugin(plugin: ManagedPlugin) = run { api ->
        val result = store.featureCall(HarnessFeature.PLUGIN_MANAGEMENT, api) { api.setPluginEnabled(plugin.entryId, !plugin.enabled) }.featureValue()
        if (host != null) store.pluginOperations.changed(host, result); revision++
    }

    fun toggleBundle(bundle: PluginBundle) {
        if (!bundle.enabled && bundle.availability == "missing" && bundle.installTarget != null) {
            confirm = bundle.catalogInstall(enabled = true)
        } else run { api ->
            val result = store.featureCall(HarnessFeature.PLUGIN_MANAGEMENT, api) { api.setBundleEnabled(bundle.name, !bundle.enabled) }.featureValue()
            if (host != null) store.pluginOperations.changed(host, result); revision++
        }
    }

    fun updateBundle(bundle: PluginBundle) {
        val catalog = bundle.catalogInstall(enabled = bundle.enabled)
        if (catalog != null) confirm = catalog
        else { spec = bundle.source ?: bundle.name; registry = ""; inspection = null; installedVersion = bundle.version; replacing = bundle.name.takeIf { bundle.installed }; installOpen = true }
    }

    fun openDetail(bundle: PluginBundle) {
        detailSearch = bundle.searchCarriedToDetail(search)
        detailFilter = PluginFilter.ALL
        detailName = bundle.name
    }

    val marketEntry = marketEntryName?.let { name -> browser.page?.entries?.firstOrNull { it.name == name } }
    LaunchedEffect(marketEntry == null, browser.status) {
        if (browser.status == MarketStatus.READY && marketEntry == null && marketEntryName != null) marketEntryName = null
    }

    fun beginMarketInstall(entry: com.labteto.dshmobile.core.market.MarketEntry, action: MarketAction) {
        val (version, update) = when (action) {
            is MarketAction.Install -> action.version to false
            is MarketAction.Update -> action.version to true
            else -> return
        }
        val installation = com.labteto.dshmobile.core.market.marketInstallationFor(entry, bundles)
        val note = marketInstallNote(entry, version, browser.page?.header, installation, languages)
        val replaces = if (update) com.labteto.dshmobile.core.market.marketInstalledBundle(entry.name, bundles)?.takeIf { it.installed }?.name else null
        browser.beginInstall(entry, version, marketInstallSubject(version, note, replaces), update) { confirm = it }
    }

    @Composable
    fun Failure() {
        error?.let { message ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = scheme.errorContainer, contentColor = scheme.onErrorContainer),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.ux_a_action_error), color = scheme.error, style = MaterialTheme.typography.bodyMedium)
                    Button(onClick = { revision++ }, enabled = !busy) { Text(stringResource(R.string.common_retry)) }
                    if (inventory != null) {
                        OutlinedButton(onClick = { inventoryOpen = true }) { Text(stringResource(R.string.settings_plugins_inventory)) }
                    }
                    PluginDiagnostics(message)
                }
            }
        }
    }

    @Composable
    fun Operations() {
        pending.filter { it.host == host }.forEach { state ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = scheme.surfaceBright),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            subjectText(state) ?: stringResource(R.string.ux_a_previous_install),
                            style = MaterialTheme.typography.titleSmall,
                            color = scheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        PluginPhaseTag(
                            state.result?.application,
                            busy = state.busy,
                            unknown = state.unknown,
                            failed = state.result?.application == "failed",
                        )
                    }
                    if (state.busy) {
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                        Text(stringResource(pluginPhase(state.phase)), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                        TextButton(onClick = { val id = state.requestId; if (host != null && id != null) store.pluginOperations.cancel(host, id) }) {
                            Text(stringResource(R.string.common_cancel))
                        }
                    }
                    if (state.unknown) {
                        Text(stringResource(R.string.ux_a_unknown), style = MaterialTheme.typography.bodySmall, color = scheme.tertiary)
                        TextButton(onClick = { if (host != null) store.pluginOperations.resume(host, state.requestId) }) {
                            Text(stringResource(R.string.ux_a_check_status))
                        }
                        TextButton(onClick = { val id = state.requestId; if (host != null && id != null) store.pluginOperations.dismissUnknown(host, id) }) {
                            Text(stringResource(R.string.harness_dismiss_unknown))
                        }
                    }
                    PluginDiagnostics(listOfNotNull(state.requestId, state.phase, state.error, state.log.takeIf { it.isNotBlank() }).joinToString("\n"))
                }
            }
        }
        current?.let { state -> state.result?.let { result ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = scheme.surfaceBright),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            subjectText(state) ?: stringResource(R.string.ux_a_previous_install),
                            style = MaterialTheme.typography.titleSmall,
                            color = scheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        PluginPhaseTag(result.application, busy = false, unknown = false, failed = result.application == "failed")
                    }
                    result.version?.let { Text(technicalDisplay(it), style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace), color = scheme.onSurfaceVariant) }
                    pluginStatusLine(result.application, busy = false, unknown = false, phase = null)?.let { line ->
                        Text(
                            stringResource(line),
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (result.application == "restart-required") scheme.tertiary else scheme.onSurfaceVariant,
                        )
                    }
                    result.error?.let { Text(stringResource(pluginReason(it.code, it.diagnostic)), color = scheme.error, style = MaterialTheme.typography.bodySmall) }
                    state.approvalSubject()?.let { approval ->
                        Button(onClick = { confirm = approval }, enabled = !busy) {
                            Text(stringResource(R.string.ux_a_approve_retry))
                        }
                    }
                    PluginDiagnostics(listOfNotNull(state.requestId, result.error?.code, result.error?.diagnostic,
                        result.warnings.joinToString("\n").ifBlank { null }, result.packageResult?.output?.takeLast(8192),
                        result.packageResult?.takeIf { it.truncated }?.logPath, state.log.ifBlank { null }).joinToString("\n"))
                }
            }
        } }
    }

    val operationCards = pending.filter { it.host == host } + listOfNotNull(current?.takeIf { it.result != null })
    val showCreate = presets?.presets?.any { it.id == "cordis" && it.broken == null } == true
    val nothingMatched = !(search.isBlank() && filter == PluginFilter.ALL)
    val emptyText = stringResource(if (nothingMatched) R.string.plugins_no_matches else R.string.plugins_empty)
    val installedHeader = stringResource(R.string.ux_a_installed)
    val availableHeader = stringResource(R.string.ux_a_available)
    val marketAll = stringResource(R.string.market_filter_all)

    val detailBundle = detail
    if (detailBundle != null) {
        PluginBundleDetailPage(
            bundle = detailBundle,
            title = detailBundle.localizedTitle(languages) ?: model.names[detailBundle.name] ?: detailBundle.name,
            languages = languages,
            rows = pluginModuleRows(detailBundle, pluginsById),
            search = detailSearch,
            onSearch = { detailSearch = it },
            filter = detailFilter,
            onFilter = { detailFilter = it },
            busy = busy,
            onClose = { detailName = null },
            onRefresh = { if (!busy) { revision++ } },
            onToggleBundle = { toggleBundle(detailBundle) },
            onTogglePlugin = ::togglePlugin,
            onUpdate = { updateBundle(detailBundle) },
            onRemove = { remove = detailBundle },
        )
    } else if (marketEntry != null) {
        PluginMarketEntryPage(
            entry = marketEntry,
            header = browser.page?.header,
            installation = com.labteto.dshmobile.core.market.marketInstallationFor(marketEntry, bundles),
            installedBundle = com.labteto.dshmobile.core.market.marketInstalledBundle(marketEntry.name, bundles),
            languages = languages,
            onBuiltIn = onBuiltIn,
            busy = busy,
            check = browser.check,
            onInstall = { beginMarketInstall(marketEntry, it) },
            onOpenInstalled = { name ->
                browser.dismissCheck(); marketEntryName = null; viewChoice = PluginView.INSTALLED
                bundles.firstOrNull { it.name == name }?.let(::openDetail)
            },
            onDismissCheck = browser::dismissCheck,
            onClose = { browser.dismissCheck(); marketEntryName = null },
            onRefresh = { if (!busy) { recheckMarket(); browser.refresh() } },
        )
    } else if (sourcesOpen) {
        PluginMarketSourcesPage(browser, languages) { sourcesOpen = false }
    } else if (operationOpen) {
        PluginFormPage(title = stringResource(R.string.harness_install_update), onClose = { operationOpen = false }) {
            Operations()
        }
    } else if (installOpen) {
        PluginFormPage(title = stringResource(R.string.harness_install_update), onClose = { installOpen = false }) {
            OutlinedTextField(
                value = spec,
                onValueChange = { spec = it; inspection = null },
                modifier = Modifier.fillMaxWidth(),
                enabled = !busy,
                singleLine = true,
                label = { Text(stringResource(R.string.harness_package)) },
                textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                keyboardOptions = KeyboardOptions(autoCorrectEnabled = false),
            )
            OutlinedTextField(
                value = registry,
                onValueChange = { registry = it; inspection = null },
                modifier = Modifier.fillMaxWidth(),
                enabled = !busy,
                singleLine = true,
                label = { Text(stringResource(R.string.harness_registry)) },
                textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                keyboardOptions = KeyboardOptions(autoCorrectEnabled = false),
            )
            installedVersion?.let { Text(stringResource(R.string.ux_a_installed_version, technicalDisplay(it)), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant) }
            PluginDiagnostics(registries?.let { (listOfNotNull(it.registry ?: it.resolved) + it.fallbackRegistries).distinct().joinToString("\n", transform = ::technicalDisplay) })
            OutlinedButton(
                onClick = { run { api ->
                    inspection = store.featureCall(HarnessFeature.PLUGIN_MANAGEMENT, api) { api.inspectPlugin(spec.trim(), registry.trim().ifBlank { null }) }.featureValue()
                } },
                enabled = !busy && spec.isNotBlank(),
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(stringResource(R.string.harness_inspect))
            }
            inspection?.let { inspected ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = scheme.surfaceBright),
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(listOfNotNull(inspected.name, inspected.version).joinToString(" · ", transform = ::technicalDisplay), style = MaterialTheme.typography.titleSmall, color = scheme.onSurface)
                        inspected.description?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant) }
                        Text(stringResource(if (inspected.status == "accepted") R.string.ux_a_inspected else R.string.ux_a_inspect_notice), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                        if (inspected.problem != null || inspected.reason != null) Text(stringResource(pluginReason(inspected.problem, inspected.reason)), style = MaterialTheme.typography.bodySmall, color = scheme.error)
                        PluginDiagnostics(listOfNotNull(inspected.status, inspected.problem, inspected.reason).joinToString("\n"))
                    }
                }
            }
            Button(
                onClick = { confirm = PluginInstallSubject(spec.trim(), registry.trim().ifBlank { null }, replaces = replacing) },
                enabled = !busy && spec.isNotBlank(),
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) {
                Text(stringResource(R.string.harness_install_update), textAlign = TextAlign.Center)
            }
            if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            Failure()
        }
    } else {
        PluginLazyPage(
            title = stringResource(R.string.settings_plugins),
            onClose = onClose,
            onRefresh = {
                if (!busy) {
                    when (view) {
                        PluginView.DISCOVER -> { recheckMarket(); browser.refresh() }
                        PluginView.MARKET -> communityBrowser.refresh()
                        else -> revision++
                    }
                }
            },
            footer = {
                Text(
                    stringResource(R.string.ink_files_plugins_intro),
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                )
            },
            pinned = {
                val entries = listOfNotNull(
                    PluginView.INSTALLED to stringResource(R.string.ux_a_installed),
                    if (marketAvailable == true) PluginView.DISCOVER to stringResource(R.string.market_view_discover) else null,
                    PluginView.MARKET to stringResource(R.string.community_market_title),
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    entries.forEach { (entryView, label) ->
                        val selected = view == entryView
                        Surface(
                            onClick = { viewChoice = entryView },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                            shape = RoundedCornerShape(22.dp),
                            color = if (selected) scheme.primaryContainer else scheme.surfaceContainerLowest,
                            contentColor = if (selected) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                            ) {
                                if (selected) {
                                    Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                }
                                Text(
                                    label,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                }
                if (view == PluginView.DISCOVER) {
                    PluginSearchField(marketSearch, { marketSearch = it }, stringResource(R.string.market_search_hint))
                    MarketFilterChips(browser.page?.header?.let { marketChips(it, browser.query, languages, marketAll) }.orEmpty()) { browser.applyQuery(browser.query.tap(it)) }
                } else if (view == PluginView.MARKET) {
                    PluginSearchField(communityQuery, { communityQuery = it }, stringResource(R.string.community_market_search))
                } else {
                    PluginSearchField(search, { search = it }, stringResource(R.string.plugins_search_hint))
                    PluginFilterChips(model.counts, filter) { filter = it }
                }
            },
            progress = busy || (view == PluginView.DISCOVER && (browser.status == MarketStatus.LOADING || browser.status == MarketStatus.MORE)) || (view == PluginView.MARKET && communityBrowser.loading),
            listState = if (view == PluginView.DISCOVER) marketListState else listState,
        ) {
            if (view == PluginView.INSTALLED) item(key = "actions") {
                PluginButtonPair {
                    Button(
                        onClick = { spec = ""; registry = ""; inspection = null; installedVersion = null; replacing = null; installOpen = true },
                        enabled = !busy,
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text(stringResource(R.string.harness_install_update), textAlign = TextAlign.Center)
                    }
                    if (showCreate) OutlinedButton(
                        onClick = {
                            run {
                                if (host != null && store.stageFeatureDraft(host, creator, "cordis")) onDraftOpened() else error(offline)
                            }
                        },
                        enabled = !busy,
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text(stringResource(if (loading) R.string.common_loading else R.string.harness_create_plugin), textAlign = TextAlign.Center)
                    }
                }
            }
            if (view == PluginView.INSTALLED && onBuiltIn && host != null) item(key = "local-import") {
                OutlinedButton(
                    onClick = {
                        error = null
                        importLauncher.launch(arrayOf("*/*"))
                    },
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) {
                    Text(stringResource(R.string.plugins_import_local), textAlign = TextAlign.Center)
                }
            }
            itemsIndexed(operationCards, key = { index, _ -> "operation:$index" }) { _, state ->
                Card(
                    onClick = { operationOpen = true },
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = scheme.surfaceBright),
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                subjectText(state) ?: stringResource(R.string.ux_a_previous_install),
                                style = MaterialTheme.typography.titleSmall,
                                color = scheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            PluginPhaseTag(
                                state.result?.application,
                                busy = state.busy,
                                unknown = state.unknown,
                                failed = state.result?.application == "failed" || state.unknown,
                            )
                        }
                        pluginStatusLine(state.result?.application, state.busy, state.unknown, state.phase)?.let { line ->
                            Text(
                                stringResource(line),
                                style = MaterialTheme.typography.bodySmall,
                                color = if (state.unknown || state.result?.application == "restart-required") scheme.tertiary else scheme.onSurfaceVariant,
                            )
                        }
                        if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                    }
                }
            }
            if (view == PluginView.MARKET) {
                communityMarketItems(communityBrowser, languages, communityQuery) { entry ->
                    confirm = PluginInstallSubject(
                        entry.spec,
                        entry.registry,
                        enabled = true,
                        saveExact = true,
                        replaces = bundles.firstOrNull { it.name == entry.name && it.installed }?.name,
                    )
                }
            } else if (view == PluginView.DISCOVER) {
                marketListItems(browser, bundles, languages, onOpenEntry = { marketEntryName = it }, onOpenSources = { sourcesOpen = true })
            } else {
            if (busy && !loaded) item(key = "skeleton") { SkeletonPluginCards() }
            if (error != null) item(key = "failure") { Failure() }
            if (loaded && model.bundles.isEmpty() && model.standalone.isEmpty()) item(key = "empty") {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 40.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        emptyText,
                        style = MaterialTheme.typography.bodyLarge,
                        color = scheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
            listOf(true, false).forEach { installed ->
                val group = model.bundles.filter { it.listedAsInstalled() == installed }
                val unbundled = if (installed) standalone else PluginStandaloneModel(emptyList(), emptyList())
                if (group.isNotEmpty() || unbundled.open.isNotEmpty() || unbundled.locked.isNotEmpty()) item(key = "section:$installed") {
                    Text(
                        if (installed) installedHeader else availableHeader,
                        style = MaterialTheme.typography.titleSmall,
                        color = scheme.primary,
                        modifier = Modifier.padding(top = 4.dp).semantics { heading() },
                    )
                }
                items(unbundled.open, key = { "plugin:${it.entryId}" }) { plugin ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = scheme.surfaceBright),
                    ) {
                        PluginToggleRow(
                            label = technicalDisplay(model.names[plugin.moduleName] ?: plugin.moduleName),
                            checked = plugin.enabled,
                            enabled = !busy,
                            onToggle = { togglePlugin(plugin) },
                            leading = { PluginGlyph(size = 40.dp) },
                        )
                    }
                }
                items(unbundled.locked, key = { "locked:${it.reason}" }) { locked ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = scheme.surfaceBright),
                    ) {
                        Column(Modifier.padding(vertical = 8.dp)) {
                            PluginLockedHeader(
                                stringResource(pluginReason(locked.reason)),
                                Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                            )
                            locked.plugins.forEachIndexed { index, plugin ->
                                if (index > 0) PluginRowDivider()
                                PluginLockedRow(
                                    label = technicalDisplay(model.names[plugin.moduleName] ?: plugin.moduleName),
                                    enabled = plugin.enabled,
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                )
                            }
                        }
                    }
                }
                items(group, key = { "bundle:${it.name}" }) { bundle ->
                    PluginBundleCard(
                        bundle = bundle,
                        name = model.names[bundle.name] ?: bundle.name,
                        languages = languages,
                        count = enabledCounts[bundle.name],
                        search = search,
                        switchEnabled = !busy,
                        onOpen = { openDetail(bundle) },
                        onToggle = { toggleBundle(bundle) },
                    )
                }
            }
            }
        }
    }

    if (inventoryOpen) inventory?.let { com.labteto.dshmobile.ui.screens.settings.PluginsSheet(it, onDismiss = { inventoryOpen = false }) }
    fun dismissInstallConfirm() {
        val subject = confirm
        confirm = null
        if (subject?.localArchive != null) {
            pendingLocalImport?.discard()
            pendingLocalImport = null
        }
    }
    confirm?.let { subject ->
        val localArchive = subject.localArchive
        AlertDialog(
            onDismissRequest = { dismissInstallConfirm() },
            title = {
                Text(
                    stringResource(
                        when {
                            localArchive != null -> R.string.plugins_import_local
                            subject.approvedBuilds == null -> R.string.harness_install_update
                            else -> R.string.ux_a_approve_retry
                        },
                    ),
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (localArchive != null) {
                        Text(
                            stringResource(R.string.plugins_import_local_confirm, localArchive.name, localArchive.version),
                            style = MaterialTheme.typography.bodyMedium,
                            color = scheme.onSurface,
                        )
                        Text(technicalDisplay(subject.target), style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace), color = scheme.onSurfaceVariant)
                    } else {
                        Text(technicalDisplay(subject.target), style = MaterialTheme.typography.titleSmall, color = scheme.onSurface)
                        subject.registry?.let { Text(technicalDisplay(it), style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace), color = scheme.onSurfaceVariant) }
                        subject.approvedBuilds?.forEach { Text(technicalDisplay(it), style = MaterialTheme.typography.bodySmall, color = scheme.onSurface) }
                        subject.market?.let { MarketConfirmNotes(it, registryNamed = subject.registry != null, defaultRegistry = registries?.let { r -> r.resolved ?: r.registry }) }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    confirm = null; installOpen = false; operationOpen = true
                    if (subject.localArchive != null) {
                        activeLocalImport = pendingLocalImport
                        pendingLocalImport = null
                    }
                    if (host != null) store.pluginOperations.install(host, subject.target, subject.registry, subject.approvedBuilds, subject.enabled, subject.saveExact, subject.replaces)
                }) {
                    Text(stringResource(if (subject.approvedBuilds == null) R.string.harness_install_update else R.string.ux_a_approve_retry))
                }
            },
            dismissButton = {
                TextButton(onClick = { dismissInstallConfirm() }) { Text(stringResource(R.string.common_cancel)) }
            },
        )
    }
    remove?.let { bundle ->
        AlertDialog(
            onDismissRequest = { remove = null },
            title = { Text(stringResource(R.string.common_remove)) },
            text = { Text(technicalDisplay(bundle.name)) },
            confirmButton = {
                TextButton(onClick = {
                    remove = null
                    run { api ->
                        val result = store.featureCall(HarnessFeature.PLUGIN_MANAGEMENT, api) { api.removePluginBundle(bundle.name) }.featureValue()
                        if (host != null) store.pluginOperations.changed(host, result); revision++
                    }
                }) {
                    Text(stringResource(R.string.common_remove), color = scheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { remove = null }) { Text(stringResource(R.string.common_cancel)) }
            },
        )
    }
}

/** Technical details folded under a card: a compact monospace note. */
@Composable
internal fun PluginDiagnostics(text: String?) {
    if (text.isNullOrBlank()) return
    Text(
        technicalDisplay(text),
        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 10,
        overflow = TextOverflow.Ellipsis,
    )
}

/** The same search field the Settings home uses, so plugin lists and the market match it. */
@Composable
internal fun PluginSearchField(value: String, onValueChange: (String) -> Unit, hint: String) {
    val scheme = MaterialTheme.colorScheme
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        shape = RoundedCornerShape(22.dp),
        placeholder = { Text(hint, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
        trailingIcon = if (value.isNotEmpty()) {
            {
                Icon(
                    Icons.Filled.Close,
                    contentDescription = null,
                    modifier = Modifier
                        .size(20.dp)
                        .clickable { onValueChange("") },
                )
            }
        } else {
            null
        },
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = scheme.surfaceBright,
            unfocusedContainerColor = scheme.surfaceBright,
            focusedBorderColor = scheme.primary,
            unfocusedBorderColor = scheme.outlineVariant.copy(alpha = 0.55f),
        ),
    )
}

/**
 * One or two buttons as a row: side by side at equal width when the longer label fits on one line in
 * half the row, otherwise stacked, each at the full width.
 */
@Composable
private fun PluginButtonPair(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val gap = 8.dp
    Layout(content = content, modifier = modifier.fillMaxWidth()) { measurables, constraints ->
        val gapPx = gap.roundToPx()
        val width = constraints.maxWidth
        val half = (width - gapPx) / 2
        val sideBySide = measurables.size == 2 && measurables.all { it.maxIntrinsicWidth(0) <= half }
        if (sideBySide) {
            val first = measurables.map { it.measure(Constraints(minWidth = half, maxWidth = half, maxHeight = constraints.maxHeight)) }
            val height = first.maxOf { it.height }
            val placeables = if (first.all { it.height == height }) first else measurables.map {
                it.measure(Constraints.fixed(half, height))
            }
            layout(width, height) {
                placeables[0].placeRelative(0, 0)
                placeables[1].placeRelative(half + gapPx, 0)
            }
        } else {
            val placeables = measurables.map {
                it.measure(Constraints(minWidth = width, maxWidth = width, maxHeight = constraints.maxHeight))
            }
            val height = placeables.sumOf { it.height } + gapPx * (placeables.size - 1).coerceAtLeast(0)
            layout(width, height) {
                var y = 0
                placeables.forEach {
                    it.placeRelative(0, y)
                    y += it.height + gapPx
                }
            }
        }
    }
}

@Composable
private fun PluginFilterChips(counts: PluginFilterCounts, selected: PluginFilter, onSelect: (PluginFilter) -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        PluginFilter.entries.forEach { filter ->
            FilterChip(
                selected = selected == filter,
                onClick = { onSelect(filter) },
                shape = CircleShape,
                border = null,
                colors = FilterChipDefaults.filterChipColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                    labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                ),
                label = {
                    Text(
                        stringResource(
                            when (filter) {
                                PluginFilter.ALL -> R.string.ink_chat_filter_all
                                PluginFilter.ON -> R.string.plugins_filter_on
                                PluginFilter.OFF -> R.string.plugins_filter_off
                            },
                            counts[filter],
                        ),
                        maxLines = 1,
                    )
                },
            )
        }
    }
}

@Composable
private fun PluginBundleCard(
    bundle: PluginBundle,
    name: String,
    languages: List<String>,
    count: PluginEnabledCount?,
    search: String,
    switchEnabled: Boolean,
    onOpen: () -> Unit,
    onToggle: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val haptics = rememberDsHaptics()
    val matches = if (search.isEmpty()) null else remember(bundle, search) {
        val names = pluginShortNames(bundle.rows.map { it.moduleName })
        bundle.rowMatches(search) { names[it] ?: it }
    }
    val countText = count?.let { stringResource(R.string.plugins_count_on, it.on, it.total) }
    val meta = pluginMetaLine(bundle.version?.let(::technicalDisplay), countText)
    val openLabel = stringResource(R.string.plugins_open_details)
    val localizedTitle = bundle.localizedTitle(languages)
    val localizedSummary = bundle.localizedSummary(languages)
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClickLabel = openLabel) {
                haptics.tap()
                onOpen()
            },
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = scheme.surfaceBright),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            PluginGlyph(size = 40.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    localizedTitle ?: technicalDisplay(name),
                    style = if (localizedTitle != null) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleSmall.copy(fontFamily = FontFamily.Monospace),
                    color = scheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (meta.isNotEmpty()) Text(meta, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                if (matches != null) {
                    matches.names.forEach {
                        Text(
                            technicalDisplay(it),
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            color = scheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (matches.more > 0) {
                        Text(stringResource(R.string.plugins_more_matches, matches.more), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1)
                    }
                } else {
                    localizedSummary?.takeIf { it.isNotBlank() }?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                bundle.error?.let {
                    Text(stringResource(pluginReason(it.code)), color = scheme.error, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
            if (bundle.readOnlyReason != null) {
                PluginLockedState(enabled = bundle.enabled)
            } else {
                PluginSwitch(name = name, checked = bundle.enabled, enabled = switchEnabled, onToggle = onToggle)
            }
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = scheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun PluginBundleDetailPage(
    bundle: PluginBundle,
    title: String,
    languages: List<String>,
    rows: List<PluginModuleRow>,
    search: String,
    onSearch: (String) -> Unit,
    filter: PluginFilter,
    onFilter: (PluginFilter) -> Unit,
    busy: Boolean,
    onClose: () -> Unit,
    onRefresh: () -> Unit,
    onToggleBundle: () -> Unit,
    onTogglePlugin: (ManagedPlugin) -> Unit,
    onUpdate: () -> Unit,
    onRemove: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val controls = pluginDetailShowsControls(rows.size)
    val names = remember(rows) { pluginShortNames(rows.map { it.row.moduleName }) }
    val qualifiers = remember(rows, names) { pluginRowQualifiers(rows, names) }
    val shown = remember(rows, search, filter, controls) {
        pluginDetailModel(rows, if (controls) search else "", if (controls) filter else PluginFilter.ALL)
    }
    val count = remember(rows) { pluginEnabledCount(rows) }
    val canInstall = bundle.availability != "installation" && (bundle.installed || bundle.installTarget != null)
    val canRemove = bundle.removable && bundle.readOnlyReason == null
    val lockReason = bundle.readOnlyReason
    val plainNote = if (shown.plain.isEmpty()) null else bundle.plainRowsNote()
    val listState = remember(bundle.name) { LazyListState() }
    PluginLazyPage(
        title = technicalDisplay(title),
        subtitle = listOfNotNull(technicalDisplay(bundle.name), bundle.version?.let(::technicalDisplay)).joinToString(" · "),
        onClose = onClose,
        onRefresh = onRefresh,
        pinned = if (controls) {
            {
                PluginSearchField(search, onSearch, stringResource(R.string.plugins_search_hint))
                PluginFilterChips(shown.counts, filter, onFilter)
            }
        } else {
            null
        },
        progress = busy,
        listState = listState,
    ) {
        item(key = "summary") {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = scheme.surfaceBright),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    bundle.localizedSummary(languages)?.takeIf { it.isNotBlank() }?.let {
                        Text(it, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                    }
                    bundle.error?.let {
                        Text(stringResource(pluginReason(it.code)), color = scheme.error, style = MaterialTheme.typography.bodySmall)
                        PluginDiagnostics(it.diagnostic)
                    }
                    val state = stringResource(if (bundle.enabled) R.string.plugins_enabled else R.string.plugins_disabled)
                    if (lockReason == null) {
                        PluginToggleRow(
                            label = state,
                            checked = bundle.enabled,
                            enabled = !busy,
                            onToggle = onToggleBundle,
                        )
                    } else {
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 48.dp).semantics(mergeDescendants = true) { },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.Outlined.Lock, contentDescription = null, modifier = Modifier.size(16.dp), tint = scheme.onSurfaceVariant)
                            Text(state, style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
                        }
                        Text(stringResource(pluginReason(lockReason)), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                    }
                }
            }
        }
        count?.let { enabled ->
            item(key = "count") {
                Text(
                    stringResource(R.string.plugins_count_on, enabled.on, enabled.total),
                    style = MaterialTheme.typography.labelLarge,
                    color = scheme.onSurfaceVariant,
                )
            }
        }
        if (rows.isNotEmpty() && shown.isEmpty) item(key = "no-matches") {
            Text(stringResource(R.string.plugins_no_matches), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
        }
        items(shown.toggleable, key = { "row:${it.row.rowId}" }) { module ->
            val plugin = module.plugin ?: return@items
            Column(Modifier.fillMaxWidth()) {
                PluginToggleRow(
                    label = technicalDisplay(names[module.row.moduleName] ?: module.row.moduleName),
                    qualifier = qualifiers[module.row.rowId],
                    checked = plugin.enabled,
                    enabled = !busy,
                    onToggle = { onTogglePlugin(plugin) },
                )
                PluginRowDivider()
            }
        }
        shown.locked.forEach { group ->
            item(key = "reason:${group.reason}") {
                PluginLockedHeader(
                    stringResource(pluginReason(group.reason)),
                    Modifier.padding(top = 8.dp),
                )
            }
            items(group.rows, key = { "row:${it.row.rowId}" }) { module ->
                Column(Modifier.fillMaxWidth()) {
                    PluginLockedRow(
                        label = technicalDisplay(names[module.row.moduleName] ?: module.row.moduleName),
                        enabled = module.plugin?.enabled == true,
                        qualifier = qualifiers[module.row.rowId],
                    )
                    PluginRowDivider()
                }
            }
        }
        plainNote?.let { note ->
            item(key = "plain-note") {
                Text(
                    stringResource(
                        when (note) {
                            PluginPlainNote.BUNDLE_OFF -> R.string.plugins_modules_need_bundle_on
                            PluginPlainNote.NOT_INSTALLED -> R.string.plugins_modules_need_install
                        },
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            }
        }
        items(shown.plain, key = { "row:${it.row.rowId}" }) { module ->
            PluginNameBlock(
                label = technicalDisplay(names[module.row.moduleName] ?: module.row.moduleName),
                qualifier = qualifiers[module.row.rowId],
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(vertical = 8.dp),
            )
        }
        if (canInstall || canRemove) item(key = "actions") {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (canInstall) {
                    Button(
                        onClick = onUpdate,
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    ) {
                        Text(stringResource(if (bundle.availability == "missing") R.string.harness_install_update else R.string.ux_a_update), textAlign = TextAlign.Center)
                    }
                }
                if (canRemove) {
                    OutlinedButton(
                        onClick = onRemove,
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    ) {
                        Text(stringResource(R.string.common_remove), color = scheme.error, textAlign = TextAlign.Center)
                    }
                }
            }
        }
    }
}

@Composable
private fun PluginSwitch(name: String, checked: Boolean, enabled: Boolean, onToggle: () -> Unit) {
    val haptics = rememberDsHaptics()
    Switch(
        checked = checked,
        onCheckedChange = {
            haptics.toggle(it)
            onToggle()
        },
        enabled = enabled,
        modifier = Modifier.semantics { contentDescription = name },
        thumbContent = {
            Icon(
                imageVector = if (checked) Icons.Filled.Check else Icons.Filled.Close,
                contentDescription = null,
                modifier = Modifier.size(SwitchDefaults.IconSize),
            )
        },
    )
}

@Composable
private fun PluginNameBlock(
    label: String,
    qualifier: String?,
    modifier: Modifier = Modifier,
    maxLines: Int = 2,
) {
    val scheme = MaterialTheme.colorScheme
    Column(modifier) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
            color = scheme.onSurface,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
        )
        qualifier?.let {
            Text(
                technicalDisplay(it),
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                color = scheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun PluginToggleRow(
    label: String,
    checked: Boolean,
    enabled: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    leading: (@Composable () -> Unit)? = null,
    qualifier: String? = null,
) {
    val haptics = rememberDsHaptics()
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .toggleable(value = checked, enabled = enabled, role = Role.Switch) {
                haptics.toggle(it)
                onToggle()
            }
            .padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        leading?.invoke()
        Column(Modifier.weight(1f)) {
            Text(
                label,
                style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            qualifier?.let {
                Text(
                    technicalDisplay(it),
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = null,
            enabled = enabled,
            thumbContent = {
                Icon(
                    imageVector = if (checked) Icons.Filled.Check else Icons.Filled.Close,
                    contentDescription = null,
                    modifier = Modifier.size(SwitchDefaults.IconSize),
                )
            },
        )
    }
}

@Composable
private fun PluginLockedState(enabled: Boolean, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier.padding(horizontal = 4.dp).semantics(mergeDescendants = true) { },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(Icons.Outlined.Lock, contentDescription = null, modifier = Modifier.size(12.dp), tint = scheme.onSurfaceVariant)
        Text(
            stringResource(if (enabled) R.string.plugins_enabled else R.string.plugins_disabled),
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun PluginLockedHeader(reason: String, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier.fillMaxWidth().semantics { heading() },
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(Icons.Outlined.Lock, contentDescription = null, modifier = Modifier.padding(top = 2.dp).size(16.dp), tint = scheme.onSurfaceVariant)
        Text(reason, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun PluginLockedRow(label: String, enabled: Boolean, modifier: Modifier = Modifier, qualifier: String? = null) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .semantics(mergeDescendants = true) { },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        PluginNameBlock(label, qualifier, Modifier.weight(1f), maxLines = Int.MAX_VALUE)
        Text(
            stringResource(if (enabled) R.string.plugins_enabled else R.string.plugins_disabled),
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurfaceVariant,
        )
    }
}

@Composable
internal fun PluginRowDivider() {
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}

/** The plugin glyph on its tonal plate. */
@Composable
internal fun PluginGlyph(size: Dp = 40.dp) {
    Surface(
        modifier = Modifier.size(size),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                Icons.Outlined.Extension,
                contentDescription = null,
                modifier = Modifier.size(size * 0.45f),
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
    }
}

/** On/off/loading/failed tag beside a managed plugin or an operation. */
@Composable
private fun PluginPhaseTag(application: String?, busy: Boolean, unknown: Boolean, failed: Boolean) {
    val scheme = MaterialTheme.colorScheme
    val label = stringResource(pluginTagLabel(application, busy, unknown, failed))
    val (foreground, background) = when {
        busy -> scheme.tertiary to scheme.tertiaryContainer
        unknown || failed -> scheme.error to scheme.errorContainer
        application == "applied" -> scheme.primary to scheme.primaryContainer
        application == "restart-required" -> scheme.tertiary to scheme.tertiaryContainer
        application != null -> scheme.error to scheme.errorContainer
        else -> scheme.onSurfaceVariant to scheme.surfaceContainerHighest
    }
    Surface(shape = MaterialTheme.shapes.small, color = background, contentColor = foreground) {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = foreground,
            maxLines = 2,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}

/** Placeholder cards while the plugin inventory is on the wire. */
@Composable
internal fun SkeletonPluginCards() {
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        repeat(3) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = scheme.surfaceBright),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(40.dp).clip(MaterialTheme.shapes.medium).background(scheme.surfaceContainerHighest))
                        Spacer(Modifier.width(8.dp))
                        Box(Modifier.fillMaxWidth(0.5f).height(12.dp).clip(MaterialTheme.shapes.small).background(scheme.surfaceContainerHighest))
                    }
                    Box(Modifier.fillMaxWidth(0.85f).height(10.dp).clip(MaterialTheme.shapes.small).background(scheme.surfaceContainerHigh))
                    Box(Modifier.fillMaxWidth(0.6f).height(10.dp).clip(MaterialTheme.shapes.small).background(scheme.surfaceContainerHigh))
                }
            }
        }
    }
}
