package com.labteto.dshmobile.ui.screens.settings

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.labteto.dshmobile.BuildConfig
import com.labteto.dshmobile.R
import com.labteto.dshmobile.connection.AppSettings
import com.labteto.dshmobile.connection.ConnectionPhase
import com.labteto.dshmobile.connection.ConnectionUiState
import com.labteto.dshmobile.connection.DELIVERY_QUEUE
import com.labteto.dshmobile.connection.DELIVERY_STEER
import com.labteto.dshmobile.connection.WorkStepDisplay
import com.labteto.dshmobile.connection.normalizeDeliveryMode
import com.labteto.dshmobile.core.DshCore
import com.labteto.dshmobile.core.wire.dto.PluginFiberPhase
import com.labteto.dshmobile.core.wire.dto.PluginInventoryEntry
import com.labteto.dshmobile.core.wire.dto.PluginInventorySnapshot
import com.labteto.dshmobile.distribution.BuiltInSettingsSection
import com.labteto.dshmobile.distribution.Distribution
import com.labteto.dshmobile.distribution.SupportSettingsRows
import com.labteto.dshmobile.distribution.UpdateSettingsRows
import com.labteto.dshmobile.termux.HarnessControl
import com.labteto.dshmobile.termux.TermuxPaths
import com.labteto.dshmobile.ui.LocalSessionStore
import com.labteto.dshmobile.ui.screens.addons.UiAddonsScreen
import com.labteto.dshmobile.ui.screens.addons.UiAddonsSettingsCardContent
import com.labteto.dshmobile.ui.screens.connect.LoopbackStatus
import com.labteto.dshmobile.ui.screens.connect.harnessFailureCommand
import com.labteto.dshmobile.ui.screens.connect.harnessFailureMessage
import com.labteto.dshmobile.ui.screens.connect.loopbackStatusText
import com.labteto.dshmobile.ui.screens.harnesssettings.HarnessSettingsRow
import com.labteto.dshmobile.ui.screens.harnesssettings.HarnessSettingsScreen
import com.labteto.dshmobile.ui.screens.main.ArchivedSessions
import com.labteto.dshmobile.ui.screens.main.AutomationScreen
import com.labteto.dshmobile.ui.screens.main.PluginManagerScreen
import com.labteto.dshmobile.ui.screens.main.technicalDisplay
import com.labteto.dshmobile.ui.screens.models.ModelsSettingsRow
import com.labteto.dshmobile.ui.theme.FontSizeOption
import com.labteto.dshmobile.ui.theme.HapticStrength
import com.labteto.dshmobile.ui.theme.ThemePreference
import com.labteto.dshmobile.ui.theme.storageKey
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * App settings, grouped into the seven Material 3 categories from the settings information
 * architecture. Each category is one block of a single lazy list, with its sections in the order
 * [SettingsCategory.sections] declares and the M3 components rendered directly from
 * [MaterialTheme]. The legacy connection, harness and data rows keep their behaviour; the old
 * appearance-only theme controls are gone, while the theme mode, text size and haptics settings
 * remain.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SettingsScreen(onClose: () -> Unit, viewModel: SettingsViewModel = hiltViewModel()) {
    val settings by viewModel.state.collectAsStateWithLifecycle()
    val connectionState by viewModel.connectionState.collectAsStateWithLifecycle()
    val store = LocalSessionStore.current
    val plugins by store.plugins.collectAsStateWithLifecycle()
    val pluginManagementAvailable by store.pluginManagementAvailable.collectAsStateWithLifecycle()
    val harnessSettingsAvailable by store.harnessSettingsAvailable.collectAsStateWithLifecycle()
    val accountAvailable by store.accountAvailable.collectAsStateWithLifecycle()
    val uiAddonsAvailable by store.uiAddonsAvailable.collectAsStateWithLifecycle()
    val automationAvailable by store.automationAvailable.collectAsStateWithLifecycle()
    val rememberedHosts by viewModel.rememberedHostCount.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val hostsCleared = stringResource(R.string.settings_forget_hosts_done)
    val sessionsCleared = stringResource(R.string.settings_clear_last_sessions_done)
    val unsupportedAutomation = stringResource(R.string.ux_b_automation_unavailable)
    var showDisconnectDialog by remember { mutableStateOf(false) }
    // Saveable: a text size, display size, theme or language change recreates the activity, and the
    // page should still be open afterwards. The confirmations below are not: they ask about a deletion.
    var pluginsOpen by rememberSaveable { mutableStateOf(false) }
    var harnessSettingsOpen by rememberSaveable { mutableStateOf(false) }
    var addonsOpen by rememberSaveable { mutableStateOf(false) }
    var automationsOpen by rememberSaveable { mutableStateOf(false) }
    var archivedOpen by rememberSaveable { mutableStateOf(false) }
    var openCategoryKey by rememberSaveable { mutableStateOf<String?>(null) }
    val openCategory = openCategoryKey?.let { key -> SETTINGS_CATEGORIES.firstOrNull { it.key == key } }
    var hapticsOpen by rememberSaveable { mutableStateOf(false) }
    var sshHostsOpen by rememberSaveable { mutableStateOf(false) }
    var mcpOpen by rememberSaveable { mutableStateOf(false) }
    var allSettingsOpen by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var focusSectionKey by rememberSaveable { mutableStateOf<String?>(null) }
    var confirmForget by remember { mutableStateOf(false) }
    var confirmClearSessions by remember { mutableStateOf(false) }

    // Fetched on open rather than kept live: the inventory only changes when the harness is
    // restarted with a different composition, and nothing pushes that over the wire.
    LaunchedEffect(Unit) { store.refreshPlugins() }
    LaunchedEffect(automationAvailable, automationsOpen) {
        if (automationAvailable == false && automationsOpen) {
            automationsOpen = false
            snackbarHostState.showSnackbar(unsupportedAutomation)
        }
    }
    val connectionStatusLabel = stringResource(connectionPhaseLabel(connectionState.phase))
    val themePreference = ThemePreference.of(settings.themePreference)
    val themeLabel = stringResource(themePreferenceLabel(themePreference))
    val categoryTrailing = mapOf(
        SettingsCategory.ConnectionHosts to connectionStatusLabel,
        SettingsCategory.Appearance to themeLabel,
        SettingsCategory.AboutSupport to BuildConfig.VERSION_NAME,
    )
    val isSectionVisible: (SettingsSection) -> Boolean = { section ->
        when (section) {
            SettingsSection.HarnessSettings ->
                connectionState.phase == ConnectionPhase.CONNECTED &&
                    (harnessSettingsAvailable != false || accountAvailable != false)
            SettingsSection.ModelsApiKeys -> connectionState.phase == ConnectionPhase.CONNECTED
            SettingsSection.DeepSeekAccount, SettingsSection.Projects, SettingsSection.Desktop -> false
            SettingsSection.PluginsMarket -> pluginManagementAvailable != false || plugins != null
            SettingsSection.Addons -> uiAddonsAvailable == true
            SettingsSection.Automations -> automationAvailable != false
            SettingsSection.BuiltInRuntime, SettingsSection.AppUpdates -> !Distribution.isPlay
            SettingsSection.Termux -> viewModel.termuxInstalled
            else -> true
        }
    }
    BackHandler {
        when {
            mcpOpen -> mcpOpen = false
            sshHostsOpen -> sshHostsOpen = false
            allSettingsOpen -> allSettingsOpen = false
            archivedOpen -> archivedOpen = false
            hapticsOpen -> hapticsOpen = false
            openCategory != null -> {
                focusSectionKey = null
                openCategoryKey = null
            }
            else -> onClose()
        }
    }
    val onForgetHosts: () -> Unit = {
        // Nothing remembered means nothing to lose, so no question to ask.
        if (rememberedHosts > 0) {
            confirmForget = true
        } else {
            viewModel.forgetHosts { scope.launch { snackbarHostState.showSnackbar(hostsCleared) } }
        }
    }
    val onClearLastSessions: () -> Unit = { confirmClearSessions = true }

    when {
        archivedOpen -> SettingsScaffold(
            title = stringResource(R.string.settings_archived_page_title),
            onBack = { archivedOpen = false },
            snackbarHostState = snackbarHostState,
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ArchivedSessions(store)
            }
        }

        hapticsOpen -> SettingsScaffold(
            title = stringResource(R.string.appearance_haptics),
            onBack = { hapticsOpen = false },
            snackbarHostState = snackbarHostState,
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
            ) {
                HapticsPanel(
                    strength = HapticStrength.of(settings.hapticStrength),
                    onStrength = { strength ->
                        viewModel.set { it.copy(hapticStrength = strength.key) }
                    },
                )
            }
        }

        mcpOpen -> McpServersPage(onBack = { mcpOpen = false })

        sshHostsOpen -> SshHostsPage(
            onBack = { sshHostsOpen = false },
            onConnected = onClose,
        )

        allSettingsOpen -> SettingsScaffold(
            title = stringResource(R.string.settings_all_settings_title),
            onBack = { allSettingsOpen = false },
            snackbarHostState = snackbarHostState,
        ) { padding ->
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                SETTINGS_CATEGORIES.forEach { category ->
                    val visibleSections = category.sections.filter(isSectionVisible)
                    if (visibleSections.isNotEmpty()) {
                        item(key = "all-${category.key}") {
                            Column(Modifier.fillMaxWidth()) {
                                SettingsSectionHeader(category.titleRes)
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    visibleSections.forEachIndexed { index, section ->
                                        SettingsActionRow(
                                            title = stringResource(section.titleRes),
                                            supporting = stringResource(category.titleRes),
                                            onClick = {
                                                allSettingsOpen = false
                                                searchQuery = ""
                                                focusSectionKey = section.key
                                                openCategoryKey = category.key
                                            },
                                            testTag = "settings-all-${section.key}",
                                            position = settingsCardPosition(index, visibleSections.size),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                item(key = "settings-bottom-spacer") { Spacer(Modifier.height(16.dp)) }
            }
        }

        openCategory != null -> {
            val visibleSections = openCategory.sections.filter(isSectionVisible)
            val sectionListState = rememberLazyListState()
            LaunchedEffect(focusSectionKey, openCategory.key) {
                val key = focusSectionKey ?: return@LaunchedEffect
                val index = visibleSections.indexOfFirst { it.key == key }
                if (index >= 0) sectionListState.scrollToItem(index)
                focusSectionKey = null
            }
            SettingsScaffold(
                title = stringResource(openCategory.titleRes),
                onBack = { openCategoryKey = null },
                snackbarHostState = snackbarHostState,
            ) { padding ->
                LazyColumn(
                    state = sectionListState,
                    modifier = Modifier.fillMaxSize().padding(padding),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    visibleSections.forEach { section ->
                        item(key = "section-${section.key}", contentType = "settings-section") {
                            when (section) {
                                SettingsSection.CurrentHost -> CurrentHostSection(connectionState) {
                                    showDisconnectDialog = true
                                }
                                SettingsSection.SshHosts -> SshHostsSection(onOpen = { sshHostsOpen = true })
                                SettingsSection.AutoConnect -> AutoConnectSection(
                                    settings = settings,
                                    onSet = viewModel::set,
                                    termuxInstalled = viewModel.termuxInstalled,
                                )
                                SettingsSection.Background -> BackgroundSection(
                                    settings = settings,
                                    onSet = viewModel::set,
                                )
                                SettingsSection.Notifications -> NotificationsSection(
                                    settings = settings,
                                    onSet = viewModel::set,
                                )
                                SettingsSection.HarnessSettings -> HarnessSettingsSection(
                                    connected = connectionState.phase == ConnectionPhase.CONNECTED,
                                    available = harnessSettingsAvailable != false || accountAvailable != false,
                                    onOpen = { harnessSettingsOpen = true },
                                )
                                SettingsSection.Theme -> ThemeSection(settings = settings, onSet = viewModel::set)
                                SettingsSection.TextSize -> TextSizeSection(
                                    settings = settings,
                                    onSet = viewModel::set,
                                )
                                SettingsSection.Haptics -> HapticsSection(
                                    settings = settings,
                                    onSet = viewModel::set,
                                    onOpenHaptics = { hapticsOpen = true },
                                )
                                SettingsSection.Language -> LanguageSection(settings = settings) { tag ->
                                    viewModel.set { it.copy(localeOverride = tag) }
                                }
                                SettingsSection.ChatDisplay -> ChatDisplaySection(settings = settings, onSet = viewModel::set)
                                SettingsSection.Permissions -> PermissionsSection(viewModel)
                                SettingsSection.WorkSteps -> WorkStepsSection(settings = settings, onSet = viewModel::set)
                                SettingsSection.ModelsApiKeys -> ModelsApiKeysSection(
                                    connected = connectionState.phase == ConnectionPhase.CONNECTED,
                                )
                                // DeepSeek sign-in stays in the Harness settings subpage, which owns the
                                // account controller; a second row here would duplicate that entry.
                                SettingsSection.DeepSeekAccount -> Unit
                                SettingsSection.Balance -> BalanceSection(settings = settings) { choice ->
                                    viewModel.set { it.copy(balanceCurrency = choice) }
                                }
                                SettingsSection.AutoTranslate -> AutoTranslateSection(
                                    settings = settings,
                                    onSet = viewModel::set,
                                )
                                SettingsSection.Dictation -> DictationSection(
                                    settings = settings,
                                    onSet = viewModel::set,
                                )
                                SettingsSection.PluginsMarket -> PluginsMarketSection(
                                    pluginManagementAvailable = pluginManagementAvailable,
                                    plugins = plugins,
                                    onOpen = { pluginsOpen = true },
                                )
                                SettingsSection.McpServers -> McpServersSection(onOpen = { mcpOpen = true })
                                SettingsSection.Addons -> if (uiAddonsAvailable == true) {
                                    SettingsSectionCard(SettingsSection.Addons.titleRes) {
                                        SettingsCard {
                                            UiAddonsSettingsCardContent(
                                                settings = settings,
                                                onToggle = { on -> viewModel.set { it.copy(showUiAddons = on) } },
                                                onOpen = { addonsOpen = true },
                                            )
                                        }
                                    }
                                }
                                SettingsSection.Automations -> if (automationAvailable != false) {
                                    SettingsSectionCard(SettingsSection.Automations.titleRes) {
                                        SettingsActionRow(
                                            title = stringResource(R.string.harness_automations),
                                            supporting = stringResource(R.string.ink_files_automations_intro),
                                            onClick = { automationsOpen = true },
                                        )
                                    }
                                }
                                // The built-in runtime card carries its own Projects and Desktop rows, so those
                                // two sections are not repeated here (one entry per destination).
                                SettingsSection.BuiltInRuntime -> if (!Distribution.isPlay) {
                                    SettingsSectionHeader(SettingsSection.BuiltInRuntime.titleRes)
                                    BuiltInSettingsSection(viewModel, settings)
                                }
                                SettingsSection.Projects -> Unit
                                SettingsSection.Desktop -> Unit
                                SettingsSection.Termux -> TermuxSettingsSection(viewModel)
                                SettingsSection.SessionData -> SessionDataSection(
                                    onArchived = { archivedOpen = true },
                                    onForgetHosts = onForgetHosts,
                                    onClearLastSessions = onClearLastSessions,
                                )
                                SettingsSection.AppUpdates -> if (!Distribution.isPlay) {
                                    SettingsSectionCard(SettingsSection.AppUpdates.titleRes) {
                                        SettingsCard { UpdateSettingsRows(settings, viewModel::set) }
                                    }
                                }
                                SettingsSection.AboutVersion -> AboutVersionSection()
                                SettingsSection.Diagnostics -> DiagnosticsSection(viewModel)
                                SettingsSection.Help -> HelpSection()
                                SettingsSection.Support -> SupportSection()
                            }
                        }
                    }
                    item(key = "settings-bottom-spacer") { Spacer(Modifier.height(16.dp)) }
                }
            }
        }

        else -> {
            val query = searchQuery.trim()
            val searchResults = if (query.isEmpty()) {
                emptyList()
            } else {
                settingsSearchEntries(isSectionVisible)
                    .filter { it.label.contains(query, ignoreCase = true) || it.categoryTitle.contains(query, ignoreCase = true) }
                    .take(40)
            }
            SettingsScaffold(
                title = stringResource(R.string.settings_title),
                onBack = onClose,
                snackbarHostState = snackbarHostState,
            ) { padding ->
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(padding),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item(key = "settings-search") {
                        SettingsSearchField(query = searchQuery, onQueryChange = { searchQuery = it })
                    }
                    if (query.isNotEmpty()) {
                        if (searchResults.isEmpty()) {
                            item(key = "settings-search-empty") {
                                SettingsNoteRow(stringResource(R.string.settings_search_empty))
                            }
                        } else {
                            item(key = "settings-search-results", contentType = "settings-categories") {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    searchResults.forEachIndexed { index, entry ->
                                        SettingsActionRow(
                                            title = entry.label,
                                            supporting = entry.categoryTitle,
                                            onClick = {
                                                searchQuery = ""
                                                focusSectionKey = entry.section?.key
                                                openCategoryKey = entry.category.key
                                            },
                                            testTag = "settings-search-result-$index",
                                            position = settingsCardPosition(index, searchResults.size),
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        item(key = "settings-categories", contentType = "settings-categories") {
                            SettingsCategoryGroup(
                                onOpenCategory = { category ->
                                    searchQuery = ""
                                    focusSectionKey = null
                                    openCategoryKey = category.key
                                },
                                trailingFor = { category -> categoryTrailing[category] },
                            )
                        }
                        item(key = "settings-all-settings") {
                            SettingsActionRow(
                                title = stringResource(R.string.settings_all_settings_title),
                                supporting = stringResource(R.string.settings_search_hint),
                                onClick = { allSettingsOpen = true },
                                testTag = "settings-all-settings",
                                position = SettingsCardPosition.Single,
                            )
                        }
                    }
                    item(key = "settings-bottom-spacer") { Spacer(Modifier.height(16.dp)) }
                }
            }
        }
    }

    if (showDisconnectDialog) {
        AlertDialog(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
            onDismissRequest = { showDisconnectDialog = false },
            title = { Text(stringResource(R.string.settings_connection_disconnect_confirm)) },
            text = { Text(stringResource(R.string.settings_connection_disconnect_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDisconnectDialog = false
                        viewModel.disconnect()
                        onClose()
                    },
                ) {
                    Text(
                        stringResource(R.string.settings_connection_disconnect),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showDisconnectDialog = false }) {
                    Text(stringResource(R.string.common_cancel))
                }
            },
        )
    }
    if (confirmForget) {
        AlertDialog(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
            onDismissRequest = { confirmForget = false },
            title = { Text(stringResource(R.string.settings_forget_hosts_confirm_title)) },
            text = {
                Text(
                    pluralStringResource(
                        R.plurals.settings_forget_hosts_confirm_body,
                        rememberedHosts,
                        rememberedHosts,
                    ),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmForget = false
                        viewModel.forgetHosts {
                            scope.launch { snackbarHostState.showSnackbar(hostsCleared) }
                        }
                    },
                ) {
                    Text(
                        stringResource(R.string.settings_forget_hosts_confirm_action),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmForget = false }) {
                    Text(stringResource(R.string.common_cancel))
                }
            },
        )
    }
    if (confirmClearSessions) {
        AlertDialog(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
            onDismissRequest = { confirmClearSessions = false },
            title = { Text(stringResource(R.string.settings_clear_last_sessions_confirm_title)) },
            text = { Text(stringResource(R.string.settings_clear_last_sessions_confirm_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmClearSessions = false
                        viewModel.clearLastSessions {
                            scope.launch { snackbarHostState.showSnackbar(sessionsCleared) }
                        }
                    },
                ) {
                    Text(
                        stringResource(R.string.settings_clear_last_sessions_confirm_action),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearSessions = false }) {
                    Text(stringResource(R.string.common_cancel))
                }
            },
        )
    }

    if (pluginsOpen) {
        if (pluginManagementAvailable == false) {
            plugins?.let { inventory ->
                PluginsSheet(inventory, onDismiss = { pluginsOpen = false })
            }
        } else {
            PluginManagerScreen(
                onClose = { pluginsOpen = false },
                onDraftOpened = {
                    pluginsOpen = false
                    onClose()
                },
            )
        }
    }
    if (harnessSettingsOpen) {
        HarnessSettingsScreen(onClose = { harnessSettingsOpen = false })
    }
    if (addonsOpen) {
        UiAddonsScreen(settings, onClose = { addonsOpen = false })
    }
    if (automationsOpen) {
        AutomationScreen(sessionId = null, onClose = { automationsOpen = false })
    }
}

@StringRes
internal fun connectionPhaseLabel(phase: ConnectionPhase): Int = when (phase) {
    ConnectionPhase.CONNECTED -> R.string.common_connected
    ConnectionPhase.RECONNECTING -> R.string.common_reconnecting
    ConnectionPhase.CONNECTING -> R.string.common_loading
    else -> R.string.common_offline
}

@Composable
private fun CurrentHostSection(state: ConnectionUiState, onDisconnect: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val isConnected = state.phase == ConnectionPhase.CONNECTED ||
        state.phase == ConnectionPhase.RECONNECTING
    val statusText = stringResource(connectionPhaseLabel(state.phase))
    val statusColor = when (state.phase) {
        ConnectionPhase.CONNECTED -> scheme.primary
        ConnectionPhase.RECONNECTING, ConnectionPhase.CONNECTING -> scheme.tertiary
        else -> scheme.outline
    }
    val host = state.host
    val hasHost = isConnected && host != null
    val hasDescription = state.description != null
    val cardCount = 1 + (if (hasHost) 2 else 0) + (if (hasDescription) 1 else 0)
    SettingsSectionCard(SettingsSection.CurrentHost.titleRes) {
        SettingsStatusRow(
            label = stringResource(R.string.settings_connection_status),
            value = statusText,
            dotColor = statusColor,
            position = settingsCardPosition(0, cardCount),
        )
        if (hasHost && host != null) {
            SettingsInfoRow(
                label = stringResource(R.string.settings_connection_host),
                value = host.authority,
                position = settingsCardPosition(1, cardCount),
            )
            SettingsActionRow(
                title = stringResource(R.string.settings_connection_disconnect),
                onClick = onDisconnect,
                titleColor = scheme.error,
                testTag = "settings-disconnect",
                position = settingsCardPosition(2, cardCount),
            )
        }
        state.description?.let { description ->
            SettingsInfoRow(
                label = stringResource(R.string.settings_host_info),
                value = description.home,
                position = settingsCardPosition(if (hasHost) 3 else 1, cardCount),
            )
        }
        SettingsNoteRow(stringResource(R.string.settings_readonly_banner))
    }
}

@Composable
private fun AutoConnectSection(
    settings: AppSettings,
    onSet: ((AppSettings) -> AppSettings) -> Unit,
    termuxInstalled: Boolean,
) {
    val hasBuiltInAuto = !Distribution.isPlay
    val total = 4 + (if (hasBuiltInAuto) 1 else 0) + (if (termuxInstalled) 1 else 0)
    SettingsSectionCard(SettingsSection.AutoConnect.titleRes) {
        SettingsSwitchRow(
            title = stringResource(R.string.connect_auto_last),
            checked = settings.autoConnectLast,
            onCheckedChange = { onSet { it.copy(autoConnectLast = !it.autoConnectLast) } },
            position = settingsCardPosition(0, total),
        )
        SettingsSwitchRow(
            title = stringResource(R.string.connect_auto_lan),
            checked = settings.autoConnectLan,
            onCheckedChange = { onSet { it.copy(autoConnectLan = !it.autoConnectLan) } },
            position = settingsCardPosition(1, total),
        )
        SettingsSwitchRow(
            title = stringResource(R.string.connect_auto_loopback),
            checked = settings.autoConnectLoopback,
            onCheckedChange = { onSet { it.copy(autoConnectLoopback = !it.autoConnectLoopback) } },
            position = settingsCardPosition(2, total),
        )
        SettingsSwitchRow(
            title = stringResource(R.string.connect_auto_relay),
            checked = settings.autoConnectRelay,
            onCheckedChange = { onSet { it.copy(autoConnectRelay = !it.autoConnectRelay) } },
            position = settingsCardPosition(3, total),
        )
        if (hasBuiltInAuto) {
            SettingsSwitchRow(
                title = stringResource(R.string.runtime_switch_auto_start),
                checked = settings.autoStartBuiltInHarness,
                onCheckedChange = { onSet { it.copy(autoStartBuiltInHarness = !it.autoStartBuiltInHarness) } },
                supporting = stringResource(R.string.runtime_switch_auto_start_hint),
                position = settingsCardPosition(4, total),
            )
        }
        if (termuxInstalled) {
            SettingsSwitchRow(
                title = stringResource(R.string.connect_auto_start_loopback),
                checked = settings.autoStartLoopbackHarness,
                onCheckedChange = { onSet { it.copy(autoStartLoopbackHarness = !it.autoStartLoopbackHarness) } },
                supporting = stringResource(R.string.connect_auto_start_loopback_hint),
                position = settingsCardPosition(if (hasBuiltInAuto) 5 else 4, total),
            )
        }
    }
}

@Composable
private fun BackgroundSection(
    settings: AppSettings,
    onSet: ((AppSettings) -> AppSettings) -> Unit,
) {
    SettingsSectionCard(SettingsSection.Background.titleRes) {
        SettingsSwitchRow(
            title = stringResource(R.string.settings_background),
            checked = settings.keepConnectedInBackground,
            onCheckedChange = { onSet { it.copy(keepConnectedInBackground = !it.keepConnectedInBackground) } },
            supporting = stringResource(R.string.settings_background_hint),
        )
    }
}

@Composable
private fun NotificationsSection(
    settings: AppSettings,
    onSet: ((AppSettings) -> AppSettings) -> Unit,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val permission = rememberPermissionSnapshot()
    val allowed = stringResource(R.string.settings_permission_allowed)
    val denied = stringResource(R.string.settings_permission_denied)
    SettingsSectionCard(SettingsSection.Notifications.titleRes) {
        SettingsActionRow(
            title = stringResource(R.string.settings_permission_notifications),
            supporting = if (permission.notifications) allowed else denied,
            onClick = { openNotificationSettings(context) },
            testTag = "settings-notifications-permission",
            position = settingsCardPosition(0, 5),
        )
        SettingsSwitchRow(
            title = stringResource(R.string.settings_notifications_turn),
            checked = settings.notifyTurnComplete,
            onCheckedChange = { onSet { it.copy(notifyTurnComplete = !it.notifyTurnComplete) } },
            supporting = stringResource(R.string.settings_notifications_turn_hint),
            position = settingsCardPosition(1, 5),
        )
        SettingsSwitchRow(
            title = stringResource(R.string.settings_notifications_goal),
            checked = settings.notifyGoal,
            onCheckedChange = { onSet { it.copy(notifyGoal = !it.notifyGoal) } },
            supporting = stringResource(R.string.settings_notifications_goal_hint),
            position = settingsCardPosition(2, 5),
        )
        SettingsSwitchRow(
            title = stringResource(R.string.settings_notifications_approvals),
            checked = settings.notifyApprovals,
            onCheckedChange = { onSet { it.copy(notifyApprovals = !it.notifyApprovals) } },
            supporting = stringResource(R.string.settings_notifications_approvals_hint),
            position = settingsCardPosition(3, 5),
        )
        SettingsSwitchRow(
            title = stringResource(R.string.settings_notifications_questions),
            checked = settings.notifyQuestions,
            onCheckedChange = { onSet { it.copy(notifyQuestions = !it.notifyQuestions) } },
            supporting = stringResource(R.string.settings_notifications_questions_hint),
            position = settingsCardPosition(4, 5),
        )
    }
}

@Composable
private fun HarnessSettingsSection(connected: Boolean, available: Boolean, onOpen: () -> Unit) {
    if (!connected || !available) return
    SettingsSectionCard(SettingsSection.HarnessSettings.titleRes) {
        SettingsCard { HarnessSettingsRow(onOpen = onOpen) }
    }
}

private fun themePreferenceLabel(preference: ThemePreference): Int = when (preference) {
    ThemePreference.LIGHT -> R.string.settings_appearance_light
    ThemePreference.DARK -> R.string.settings_appearance_dark
    ThemePreference.SYSTEM -> R.string.settings_appearance_system
}

private fun fontSizeLabel(option: FontSizeOption): Int = when (option) {
    FontSizeOption.Compact -> R.string.appearance_text_size_compact
    FontSizeOption.Default -> R.string.appearance_text_size_default
    FontSizeOption.Large -> R.string.appearance_text_size_large
    FontSizeOption.Larger -> R.string.appearance_text_size_larger
}

private fun hapticStrengthLabel(strength: HapticStrength): Int = when (strength) {
    HapticStrength.Light -> R.string.haptics_strength_light
    HapticStrength.Normal -> R.string.haptics_strength_normal
    HapticStrength.Strong -> R.string.haptics_strength_strong
}

@Composable
private fun ThemeSection(settings: AppSettings, onSet: ((AppSettings) -> AppSettings) -> Unit) {
    val preference = ThemePreference.of(settings.themePreference)
    var open by rememberSaveable { mutableStateOf(false) }
    SettingsSectionCard(SettingsSection.Theme.titleRes) {
        SettingsActionRow(
            title = stringResource(R.string.settings_appearance),
            supporting = stringResource(themePreferenceLabel(preference)),
            onClick = { open = true },
            testTag = "settings-theme-mode",
            position = SettingsCardPosition.First,
        )
        SettingsActionRow(
            title = stringResource(R.string.appearance_reset),
            onClick = {
                onSet {
                    it.copy(
                        fontSize = FontSizeOption.Default.key,
                        hapticsEnabled = true,
                        hapticStrength = HapticStrength.Normal.key,
                    )
                }
            },
            testTag = "settings-appearance-reset",
            position = SettingsCardPosition.Last,
        )
    }
    if (open) {
        SettingsOptionSheet(
            title = stringResource(R.string.settings_appearance),
            options = listOf(
                SettingsChoice(ThemePreference.LIGHT.storageKey, stringResource(R.string.settings_appearance_light)),
                SettingsChoice(ThemePreference.DARK.storageKey, stringResource(R.string.settings_appearance_dark)),
                SettingsChoice(ThemePreference.SYSTEM.storageKey, stringResource(R.string.settings_appearance_system)),
            ),
            selectedKey = preference.storageKey,
            onSelect = { mode -> onSet { it.copy(themePreference = mode) } },
            onDismiss = { open = false },
            listTestTag = "settings-theme-list",
        )
    }
}

@Composable
private fun TextSizeSection(settings: AppSettings, onSet: ((AppSettings) -> AppSettings) -> Unit) {
    val fontSize = FontSizeOption.of(settings.fontSize)
    var sizeOpen by rememberSaveable { mutableStateOf(false) }
    SettingsSectionCard(SettingsSection.TextSize.titleRes) {
        SettingsActionRow(
            title = stringResource(R.string.appearance_text_size),
            supporting = stringResource(fontSizeLabel(fontSize)),
            onClick = { sizeOpen = true },
            testTag = "settings-font-size",
        )
    }
    if (sizeOpen) {
        SettingsOptionSheet(
            title = stringResource(R.string.appearance_text_size),
            options = FontSizeOption.entries.map { option ->
                SettingsChoice(
                    key = option.key,
                    label = stringResource(fontSizeLabel(option)),
                    testTag = "settings-font-size-${option.key}",
                )
            },
            selectedKey = fontSize.key,
            onSelect = { key -> onSet { it.copy(fontSize = key) } },
            onDismiss = { sizeOpen = false },
            listTestTag = "settings-font-size-list",
        )
    }
}

@Composable
private fun HapticsSection(
    settings: AppSettings,
    onSet: ((AppSettings) -> AppSettings) -> Unit,
    onOpenHaptics: () -> Unit,
) {
    SettingsSectionCard(SettingsSection.Haptics.titleRes) {
        SettingsSwitchRow(
            title = stringResource(R.string.appearance_haptics),
            checked = settings.hapticsEnabled,
            onCheckedChange = { onSet { it.copy(hapticsEnabled = !it.hapticsEnabled) } },
            supporting = stringResource(R.string.appearance_haptics_hint),
            position = if (settings.hapticsEnabled) SettingsCardPosition.First else SettingsCardPosition.Single,
        )
        if (settings.hapticsEnabled) {
            SettingsActionRow(
                title = stringResource(R.string.haptics_strength),
                supporting = stringResource(hapticStrengthLabel(HapticStrength.of(settings.hapticStrength))),
                onClick = onOpenHaptics,
                testTag = "settings-haptics-page",
                position = SettingsCardPosition.Last,
            )
        }
    }
}

@Composable
private fun LanguageSection(settings: AppSettings, onSelect: (String?) -> Unit) {
    SettingsSectionCard(SettingsSection.Language.titleRes) {
        LanguageRow(settings = settings, onSelect = onSelect)
    }
}

@Composable
private fun LanguageRow(settings: AppSettings, onSelect: (String?) -> Unit) {
    val labels = LanguageOptions.associateWith { option ->
        option.label ?: option.labelRes?.let { stringResource(it) }.orEmpty()
    }
    val current = LanguageOptions.firstOrNull { it.tag == settings.localeOverride }
        ?: LanguageOptions.first()
    var open by rememberSaveable { mutableStateOf(false) }
    SettingsActionRow(
        title = stringResource(R.string.settings_language),
        supporting = labels[current].orEmpty(),
        onClick = { open = true },
        testTag = "settings-language",
    )
    if (open) {
        SettingsOptionSheet(
            title = stringResource(R.string.settings_language),
            options = LanguageOptions.map { option ->
                val key = option.tag ?: "system"
                SettingsChoice(
                    key = key,
                    label = labels[option].orEmpty(),
                    testTag = "settings-language-$key",
                )
            },
            selectedKey = current.tag ?: "system",
            onSelect = { key ->
                val option = LanguageOptions.firstOrNull { (it.tag ?: "system") == key }
                onSelect(option?.tag)
            },
            onDismiss = { open = false },
            listTestTag = "settings-language-list",
        )
    }
}

@Composable
private fun ChatDisplaySection(settings: AppSettings, onSet: ((AppSettings) -> AppSettings) -> Unit) {
    var deliveryOpen by rememberSaveable { mutableStateOf(false) }
    val delivery = normalizeDeliveryMode(settings.defaultDeliveryMode)
    val deliveryLabel = stringResource(
        if (delivery == DELIVERY_STEER) R.string.chat_composer_steer else R.string.chat_composer_queue,
    )
    SettingsSectionCard(SettingsSection.ChatDisplay.titleRes) {
        SettingsSwitchRow(
            title = stringResource(R.string.settings_follow_streaming),
            checked = settings.followStreamingReply,
            onCheckedChange = { onSet { it.copy(followStreamingReply = !it.followStreamingReply) } },
            supporting = stringResource(R.string.settings_follow_streaming_hint),
            position = SettingsCardPosition.First,
        )
        SettingsActionRow(
            title = stringResource(R.string.settings_default_delivery_mode),
            supporting = deliveryLabel,
            onClick = { deliveryOpen = true },
            testTag = "settings-delivery-mode",
            position = SettingsCardPosition.Last,
        )
        SettingsNoteRow(stringResource(R.string.settings_default_delivery_mode_hint))
    }
    if (deliveryOpen) {
        SettingsOptionSheet(
            title = stringResource(R.string.settings_default_delivery_mode),
            options = listOf(
                SettingsChoice(DELIVERY_QUEUE, stringResource(R.string.chat_composer_queue), testTag = "settings-delivery-queue"),
                SettingsChoice(DELIVERY_STEER, stringResource(R.string.chat_composer_steer), testTag = "settings-delivery-steer"),
            ),
            selectedKey = delivery,
            onSelect = { mode -> onSet { it.copy(defaultDeliveryMode = mode) } },
            onDismiss = { deliveryOpen = false },
            listTestTag = "settings-delivery-list",
        )
    }
}

@Composable
private fun WorkStepsSection(settings: AppSettings, onSet: ((AppSettings) -> AppSettings) -> Unit) {
    SettingsSectionCard(SettingsSection.WorkSteps.titleRes) {
        WorkStepDisplayPicker(
            selected = WorkStepDisplay.of(settings.workStepDisplay),
            onSelect = { level -> onSet { it.copy(workStepDisplay = level.key) } },
        )
    }
}

@Composable
private fun ModelsApiKeysSection(connected: Boolean) {
    if (!connected) return
    SettingsSectionCard(SettingsSection.ModelsApiKeys.titleRes) {
        SettingsCard { ModelsSettingsRow() }
    }
}

@Composable
private fun BalanceSection(settings: AppSettings, onSelect: (String) -> Unit) {
    SettingsSectionCard(SettingsSection.Balance.titleRes) {
        BalanceCurrencyRow(settings = settings, onSelect = onSelect)
    }
}

@Composable
private fun AutoTranslateSection(
    settings: AppSettings,
    onSet: ((AppSettings) -> AppSettings) -> Unit,
) {
    SettingsSectionCard(SettingsSection.AutoTranslate.titleRes) {
        AutoTranslateReasoningRow(settings.autoTranslateReasoning) {
            onSet { it.copy(autoTranslateReasoning = !it.autoTranslateReasoning) }
        }
    }
}

@Composable
private fun DictationSection(
    settings: AppSettings,
    onSet: ((AppSettings) -> AppSettings) -> Unit,
) {
    SettingsSectionCard(SettingsSection.Dictation.titleRes) {
        DictationSettingsRows(settings = settings, onSet = onSet)
    }
}

@Composable
private fun PluginsMarketSection(
    pluginManagementAvailable: Boolean?,
    plugins: PluginInventorySnapshot?,
    onOpen: () -> Unit,
) {
    when {
        pluginManagementAvailable != false -> SettingsSectionCard(SettingsSection.PluginsMarket.titleRes) {
            SettingsActionRow(
                title = stringResource(R.string.ux_a_manage_plugins),
                supporting = if (plugins == null) stringResource(R.string.common_loading) else null,
                onClick = onOpen,
                testTag = "settings-plugins-manage",
            )
        }
        plugins != null -> SettingsSectionCard(SettingsSection.PluginsMarket.titleRes) {
            if (plugins.entries.isEmpty()) {
                SettingsNoteRow(stringResource(R.string.plugins_empty))
            } else {
                SettingsActionRow(
                    title = stringResource(R.string.settings_plugins_inventory),
                    supporting = plugins.entries.size.toString(),
                    onClick = onOpen,
                    testTag = "settings-plugins-inventory",
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TermuxSettingsSection(viewModel: SettingsViewModel) {
    if (!viewModel.termuxInstalled) return
    val harnessControl by viewModel.harnessControl.collectAsStateWithLifecycle()
    val loopback by viewModel.loopback.collectAsStateWithLifecycle()
    val loopbackPort by viewModel.loopbackPort.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var pendingStop by rememberSaveable { mutableStateOf(false) }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            if (pendingStop) viewModel.stopHarness() else viewModel.startHarness()
        }
    }
    LaunchedEffect(Unit) { viewModel.refreshLoopback() }
    SettingsSectionCard(SettingsSection.Termux.titleRes) {
        SettingsInfoRow(
            label = stringResource(R.string.settings_termux_status),
            value = loopbackStatusText(loopback, harnessControl, loopbackPort),
        )
        (harnessControl as? HarnessControl.Failed)?.let { failed ->
            SettingsNoteRow(harnessFailureMessage(failed.reason), color = MaterialTheme.colorScheme.error)
            harnessFailureCommand(failed.reason)?.let { command ->
                Text(
                    command,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
        }
        SettingsCard {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val busy = harnessControl.busy
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                when (loopback) {
                    is LoopbackStatus.Down -> OutlinedButton(
                        onClick = {
                            if (viewModel.hasTermuxPermission()) {
                                viewModel.startHarness()
                            } else {
                                pendingStop = false
                                permissionLauncher.launch(TermuxPaths.PERMISSION)
                            }
                        },
                        enabled = !busy,
                    ) {
                        Text(stringResource(R.string.connect_loopback_start))
                    }
                    LoopbackStatus.Unknown -> Unit
                    else -> OutlinedButton(
                        onClick = {
                            if (viewModel.hasTermuxPermission()) {
                                viewModel.stopHarness()
                            } else {
                                pendingStop = true
                                permissionLauncher.launch(TermuxPaths.PERMISSION)
                            }
                        },
                        enabled = !busy,
                    ) {
                        Text(stringResource(R.string.connect_loopback_stop))
                    }
                }
                TextButton(
                    onClick = {
                        viewModel.openTermuxIntent()?.let { intent ->
                            runCatching { context.startActivity(intent) }
                        }
                    },
                ) {
                    Text(stringResource(R.string.connect_loopback_open_termux))
                }
                if (harnessControl is HarnessControl.Failed) {
                    TextButton(onClick = viewModel::acknowledgeHarnessControl) {
                        Text(stringResource(R.string.common_ok))
                    }
                }
            }
            Text(
                stringResource(R.string.settings_termux_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        }
    }
}

@Composable
private fun SessionDataSection(
    onArchived: () -> Unit,
    onForgetHosts: () -> Unit,
    onClearLastSessions: () -> Unit,
) {
    SettingsSectionCard(SettingsSection.SessionData.titleRes) {
        SettingsActionRow(
            title = stringResource(R.string.settings_archived_page_title),
            onClick = onArchived,
            testTag = "settings-archived",
            position = SettingsCardPosition.First,
        )
        SettingsActionRow(
            title = stringResource(R.string.settings_forget_hosts),
            onClick = onForgetHosts,
            titleColor = MaterialTheme.colorScheme.error,
            testTag = "settings-forget-hosts",
            position = SettingsCardPosition.Middle,
        )
        SettingsActionRow(
            title = stringResource(R.string.settings_clear_last_sessions),
            onClick = onClearLastSessions,
            testTag = "settings-clear-sessions",
            position = SettingsCardPosition.Last,
        )
    }
}

@Composable
private fun AboutVersionSection() {
    SettingsSectionCard(SettingsSection.AboutVersion.titleRes) {
        SettingsNoteRow(
            stringResource(
                R.string.settings_about_version,
                BuildConfig.VERSION_NAME,
                DshCore.PROTOCOL_BASELINE,
            ),
        )
    }
}

@Composable
private fun SupportSection() {
    SettingsSectionCard(SettingsSection.Support.titleRes) {
        SettingsCard { SupportSettingsRows() }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PluginsSheet(inventory: PluginInventorySnapshot, onDismiss: () -> Unit) {
    var filter by rememberSaveable { mutableStateOf("") }
    val matching = remember(inventory, filter) {
        val q = filter.trim().lowercase(Locale.ROOT)
        if (q.isEmpty()) {
            inventory.entries
        } else {
            inventory.entries.filter {
                it.moduleName.lowercase(Locale.ROOT).contains(q) ||
                    it.entryId.lowercase(Locale.ROOT).contains(q)
            }
        }
    }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(stringResource(R.string.settings_plugins), style = MaterialTheme.typography.titleLargeEmphasized)
            Text(
                inventory.entries.size.toString(),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedTextField(
                value = filter,
                onValueChange = { filter = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.plugins_search_hint)) },
                singleLine = true,
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            )
            if (matching.isEmpty()) {
                Text(
                    stringResource(R.string.plugins_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 420.dp)) {
                    items(matching, key = { entry -> entry.entryId }) { entry ->
                        PluginRow(entry)
                    }
                }
            }
        }
    }
}

@Composable
private fun PluginRow(entry: PluginInventoryEntry) {
    var expanded by remember(entry.entryId) { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth()) {
        ListItem(
            headlineContent = {
                Text(moduleShortName(entry.moduleName), style = MaterialTheme.typography.bodyLarge)
            },
            supportingContent = {
                Text(
                    stringResource(if (entry.enabled) R.string.plugins_enabled else R.string.plugins_disabled),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            trailingContent = {
                Icon(
                    if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            modifier = Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button) { expanded = !expanded },
        )
        if (expanded) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    entry.entryId,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    technicalDisplay(entry.moduleName),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                // The mount phase only means anything for a plugin the composition asked for.
                if (entry.enabled) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        val phaseColor = when (entry.fiberPhase) {
                            PluginFiberPhase.ACTIVE -> MaterialTheme.colorScheme.primary
                            PluginFiberPhase.FAILED -> MaterialTheme.colorScheme.error
                            PluginFiberPhase.LOADING, PluginFiberPhase.UNLOADING -> MaterialTheme.colorScheme.tertiary
                            PluginFiberPhase.PENDING, null -> MaterialTheme.colorScheme.outline
                        }
                        Box(Modifier.size(8.dp).clip(CircleShape).background(phaseColor))
                        Text(
                            stringResource(pluginPhaseLabel(entry.fiberPhase)),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        SettingsDivider()
    }
}

private fun pluginPhaseLabel(phase: PluginFiberPhase?): Int = when (phase) {
    PluginFiberPhase.PENDING -> R.string.plugins_phase_pending
    PluginFiberPhase.LOADING -> R.string.plugins_phase_loading
    PluginFiberPhase.ACTIVE -> R.string.plugins_phase_active
    PluginFiberPhase.FAILED -> R.string.plugins_phase_failed
    PluginFiberPhase.UNLOADING -> R.string.plugins_phase_unloading
    null -> R.string.plugins_phase_unmounted
}

/**
 * `@deepseek-ai/dsh-client-ui-plan` → `ui-plan`.
 *
 * Ported from the harness's own `moduleShortName`, prefix for prefix, so the two lists name the
 * same plugin the same way.
 */
private fun moduleShortName(moduleName: String): String {
    val prefixes = listOf("cordis:", "cordis-plugin-", "dsh-host-", "dsh-client-", "dsh-")
    var name = moduleName.substringAfterLast('/')
    for (prefix in prefixes) name = name.removePrefix(prefix)
    return name.ifBlank { moduleName }
}
