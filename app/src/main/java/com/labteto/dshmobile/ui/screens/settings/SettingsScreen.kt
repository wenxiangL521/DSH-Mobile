package com.labteto.dshmobile.ui.screens.settings

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.material3.MediumFlexibleTopAppBar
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
    BackHandler { if (archivedOpen) archivedOpen = false else onClose() }

    val onForgetHosts: () -> Unit = {
        // Nothing remembered means nothing to lose, so no question to ask.
        if (rememberedHosts > 0) {
            confirmForget = true
        } else {
            viewModel.forgetHosts { scope.launch { snackbarHostState.showSnackbar(hostsCleared) } }
        }
    }
    val onClearLastSessions: () -> Unit = { confirmClearSessions = true }

    if (archivedOpen) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            topBar = {
                MediumFlexibleTopAppBar(
                    title = {
                        Text(
                            stringResource(R.string.settings_archived_page_title),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.semantics { heading() },
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = { archivedOpen = false }) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.common_back),
                            )
                        }
                    },
                )
            },
            snackbarHost = { SnackbarHost(snackbarHostState) },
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
    } else {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            topBar = {
                MediumFlexibleTopAppBar(
                    title = {
                        Text(
                            stringResource(R.string.settings_title),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.semantics { heading() },
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = onClose) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.common_back),
                            )
                        }
                    },
                )
            },
            snackbarHost = { SnackbarHost(snackbarHostState) },
        ) { padding ->
            LazyColumn(modifier = Modifier.fillMaxSize().padding(padding)) {
                SETTINGS_CATEGORIES.forEach { category ->
                    item(key = "category-${category.key}", contentType = "settings-category") {
                        SettingsCategoryHeader(category.titleRes)
                    }
                    category.sections.forEach { section ->
                        item(key = "section-${section.key}", contentType = "settings-section") {
                            when (section) {
                                SettingsSection.CurrentHost -> CurrentHostSection(connectionState) {
                                    showDisconnectDialog = true
                                }
                                SettingsSection.AutoConnect -> AutoConnectSection(
                                    settings = settings,
                                    onSet = viewModel::set,
                                    termuxInstalled = viewModel.termuxInstalled,
                                )
                                SettingsSection.BackgroundNotifications -> BackgroundNotificationsSection(
                                    settings = settings,
                                    onSet = viewModel::set,
                                )
                                SettingsSection.HarnessSettings -> HarnessSettingsSection(
                                    connected = connectionState.phase == ConnectionPhase.CONNECTED,
                                    available = harnessSettingsAvailable != false || accountAvailable != false,
                                    onOpen = { harnessSettingsOpen = true },
                                )
                                SettingsSection.Theme -> ThemeSection(settings = settings, onSet = viewModel::set)
                                SettingsSection.TextTouch -> TextTouchSection(settings = settings, onSet = viewModel::set)
                                SettingsSection.Language -> LanguageSection(settings = settings) { tag ->
                                    viewModel.set { it.copy(localeOverride = tag) }
                                }
                                SettingsSection.ChatDisplay -> ChatDisplaySection(settings = settings, onSet = viewModel::set)
                                SettingsSection.ModelsApiKeys -> ModelsApiKeysSection(
                                    connected = connectionState.phase == ConnectionPhase.CONNECTED,
                                )
                                // DeepSeek sign-in stays in the Harness settings subpage, which owns the
                                // account controller; a second row here would duplicate that entry.
                                SettingsSection.DeepSeekAccount -> Unit
                                SettingsSection.Balance -> BalanceSection(settings = settings) { choice ->
                                    viewModel.set { it.copy(balanceCurrency = choice) }
                                }
                                SettingsSection.TranslationDictation -> TranslationDictationSection(
                                    settings = settings,
                                    onSet = viewModel::set,
                                )
                                SettingsSection.PluginsMarket -> PluginsMarketSection(
                                    pluginManagementAvailable = pluginManagementAvailable,
                                    plugins = plugins,
                                    onOpen = { pluginsOpen = true },
                                )
                                SettingsSection.Addons -> if (uiAddonsAvailable == true) {
                                    SettingsSectionHeader(SettingsSection.Addons.titleRes)
                                    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                                        UiAddonsSettingsCardContent(
                                            settings = settings,
                                            onToggle = { on -> viewModel.set { it.copy(showUiAddons = on) } },
                                            onOpen = { addonsOpen = true },
                                        )
                                    }
                                }
                                SettingsSection.Automations -> if (automationAvailable != false) {
                                    SettingsSectionHeader(SettingsSection.Automations.titleRes)
                                    SettingsActionRow(
                                        title = stringResource(R.string.harness_automations),
                                        supporting = stringResource(R.string.ink_files_automations_intro),
                                        onClick = { automationsOpen = true },
                                    )
                                }
                                // The built-in runtime card carries its own Projects and Desktop rows, so those
                                // two sections are not repeated here (one entry per destination).
                                SettingsSection.BuiltInRuntime -> if (!Distribution.isPlay) {
                                    SettingsSectionHeader(SettingsSection.BuiltInRuntime.titleRes)
                                    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
                                        BuiltInSettingsSection(viewModel, settings)
                                    }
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
                                    SettingsSectionHeader(SettingsSection.AppUpdates.titleRes)
                                    UpdateSettingsRows(settings, viewModel::set)
                                }
                                SettingsSection.AboutVersion -> AboutVersionSection()
                                SettingsSection.Support -> SupportSection()
                            }
                        }
                    }
                }
                item(key = "settings-bottom-spacer") { Spacer(Modifier.height(24.dp)) }
            }
        }
    }

    if (showDisconnectDialog) {
        AlertDialog(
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

@Composable
private fun CurrentHostSection(state: ConnectionUiState, onDisconnect: () -> Unit) {
    SettingsSectionHeader(SettingsSection.CurrentHost.titleRes)
    val isConnected = state.phase == ConnectionPhase.CONNECTED ||
        state.phase == ConnectionPhase.RECONNECTING
    val statusText = when (state.phase) {
        ConnectionPhase.CONNECTED -> stringResource(R.string.common_connected)
        ConnectionPhase.RECONNECTING -> stringResource(R.string.common_reconnecting)
        ConnectionPhase.CONNECTING -> stringResource(R.string.common_loading)
        else -> stringResource(R.string.common_offline)
    }
    val statusColor = when (state.phase) {
        ConnectionPhase.CONNECTED -> MaterialTheme.colorScheme.primary
        ConnectionPhase.RECONNECTING, ConnectionPhase.CONNECTING -> MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.outline
    }
    ListItem(
        headlineContent = { Text(stringResource(R.string.settings_connection_status), style = MaterialTheme.typography.bodyLarge) },
        trailingContent = {
            androidx.compose.foundation.layout.Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(statusColor))
                Text(statusText, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        modifier = Modifier.fillMaxWidth(),
    )
    SettingsDivider()
    val host = state.host
    if (isConnected && host != null) {
        SettingsInfoRow(stringResource(R.string.settings_connection_host), host.authority)
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
            OutlinedButton(
                onClick = onDisconnect,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
            ) {
                Text(stringResource(R.string.settings_connection_disconnect))
            }
        }
    }
    state.description?.let { description ->
        SettingsInfoRow(stringResource(R.string.settings_host_info), description.home)
    }
    SettingsHintText(stringResource(R.string.settings_readonly_banner))
}

@Composable
private fun AutoConnectSection(
    settings: AppSettings,
    onSet: ((AppSettings) -> AppSettings) -> Unit,
    termuxInstalled: Boolean,
) {
    SettingsSectionHeader(SettingsSection.AutoConnect.titleRes)
    SettingsSwitchRow(
        title = stringResource(R.string.connect_auto_last),
        checked = settings.autoConnectLast,
        onCheckedChange = { onSet { it.copy(autoConnectLast = !it.autoConnectLast) } },
    )
    SettingsSwitchRow(
        title = stringResource(R.string.connect_auto_lan),
        checked = settings.autoConnectLan,
        onCheckedChange = { onSet { it.copy(autoConnectLan = !it.autoConnectLan) } },
    )
    SettingsSwitchRow(
        title = stringResource(R.string.connect_auto_loopback),
        checked = settings.autoConnectLoopback,
        onCheckedChange = { onSet { it.copy(autoConnectLoopback = !it.autoConnectLoopback) } },
    )
    SettingsSwitchRow(
        title = stringResource(R.string.connect_auto_relay),
        checked = settings.autoConnectRelay,
        onCheckedChange = { onSet { it.copy(autoConnectRelay = !it.autoConnectRelay) } },
    )
    if (!Distribution.isPlay) {
        SettingsSwitchRow(
            title = stringResource(R.string.runtime_switch_auto_start),
            checked = settings.autoStartBuiltInHarness,
            onCheckedChange = { onSet { it.copy(autoStartBuiltInHarness = !it.autoStartBuiltInHarness) } },
            supporting = stringResource(R.string.runtime_switch_auto_start_hint),
        )
    }
    if (termuxInstalled) {
        SettingsSwitchRow(
            title = stringResource(R.string.connect_auto_start_loopback),
            checked = settings.autoStartLoopbackHarness,
            onCheckedChange = { onSet { it.copy(autoStartLoopbackHarness = !it.autoStartLoopbackHarness) } },
            supporting = stringResource(R.string.connect_auto_start_loopback_hint),
        )
    }
}

@Composable
private fun BackgroundNotificationsSection(
    settings: AppSettings,
    onSet: ((AppSettings) -> AppSettings) -> Unit,
) {
    SettingsSectionHeader(SettingsSection.BackgroundNotifications.titleRes)
    SettingsSwitchRow(
        title = stringResource(R.string.settings_background),
        checked = settings.keepConnectedInBackground,
        onCheckedChange = { onSet { it.copy(keepConnectedInBackground = !it.keepConnectedInBackground) } },
        supporting = stringResource(R.string.settings_background_hint),
    )
    SettingsSwitchRow(
        title = stringResource(R.string.settings_notifications_turn),
        checked = settings.notifyTurnComplete,
        onCheckedChange = { onSet { it.copy(notifyTurnComplete = !it.notifyTurnComplete) } },
        supporting = stringResource(R.string.settings_notifications_turn_hint),
    )
    SettingsSwitchRow(
        title = stringResource(R.string.settings_notifications_goal),
        checked = settings.notifyGoal,
        onCheckedChange = { onSet { it.copy(notifyGoal = !it.notifyGoal) } },
        supporting = stringResource(R.string.settings_notifications_goal_hint),
    )
    SettingsSwitchRow(
        title = stringResource(R.string.settings_notifications_action),
        checked = settings.notifyNeedsAction,
        onCheckedChange = { onSet { it.copy(notifyNeedsAction = !it.notifyNeedsAction) } },
        supporting = stringResource(R.string.settings_notifications_action_hint),
    )
}

@Composable
private fun HarnessSettingsSection(connected: Boolean, available: Boolean, onOpen: () -> Unit) {
    if (!connected || !available) return
    SettingsSectionHeader(SettingsSection.HarnessSettings.titleRes)
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        HarnessSettingsRow(onOpen = onOpen)
    }
}

@Composable
private fun ThemeSection(settings: AppSettings, onSet: ((AppSettings) -> AppSettings) -> Unit) {
    val preference = ThemePreference.of(settings.themePreference)
    SettingsSectionHeader(SettingsSection.Theme.titleRes)
    SettingsSegmentedChoice(
        options = listOf(
            SettingsChoice(ThemePreference.LIGHT.storageKey, stringResource(R.string.settings_appearance_light)),
            SettingsChoice(ThemePreference.DARK.storageKey, stringResource(R.string.settings_appearance_dark)),
            SettingsChoice(ThemePreference.SYSTEM.storageKey, stringResource(R.string.settings_appearance_system)),
        ),
        selectedKey = preference.storageKey,
        onSelect = { mode -> onSet { it.copy(themePreference = mode) } },
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
    )
    TextButton(
        onClick = {
            onSet {
                it.copy(
                    fontSize = FontSizeOption.Default.key,
                    hapticsEnabled = true,
                    hapticStrength = HapticStrength.Normal.key,
                )
            }
        },
        modifier = Modifier.padding(horizontal = 8.dp),
    ) {
        Text(stringResource(R.string.appearance_reset))
    }
}

@Composable
private fun TextTouchSection(settings: AppSettings, onSet: ((AppSettings) -> AppSettings) -> Unit) {
    val fontSize = FontSizeOption.of(settings.fontSize)
    SettingsSectionHeader(SettingsSection.TextTouch.titleRes)
    SettingsFieldLabel(stringResource(R.string.appearance_text_size))
    SettingsSegmentedChoice(
        options = listOf(
            SettingsChoice(FontSizeOption.Compact.key, stringResource(R.string.appearance_text_size_compact)),
            SettingsChoice(FontSizeOption.Default.key, stringResource(R.string.appearance_text_size_default)),
            SettingsChoice(FontSizeOption.Large.key, stringResource(R.string.appearance_text_size_large)),
            SettingsChoice(FontSizeOption.Larger.key, stringResource(R.string.appearance_text_size_larger)),
        ),
        selectedKey = fontSize.key,
        onSelect = { key -> onSet { it.copy(fontSize = key) } },
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
    )
    SettingsSwitchRow(
        title = stringResource(R.string.appearance_haptics),
        checked = settings.hapticsEnabled,
        onCheckedChange = { onSet { it.copy(hapticsEnabled = !it.hapticsEnabled) } },
        supporting = stringResource(R.string.appearance_haptics_hint),
    )
    if (settings.hapticsEnabled) {
        HapticsPanel(
            strength = HapticStrength.of(settings.hapticStrength),
            onStrength = { strength -> onSet { it.copy(hapticStrength = strength.key) } },
        )
    }
}

@Composable
private fun LanguageSection(settings: AppSettings, onSelect: (String?) -> Unit) {
    SettingsSectionHeader(SettingsSection.Language.titleRes)
    LanguageRow(settings = settings, onSelect = onSelect)
}

@OptIn(ExperimentalMaterial3Api::class)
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
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(onDismissRequest = { open = false }, sheetState = sheetState) {
            Text(
                stringResource(R.string.settings_language),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
            )
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 480.dp)) {
                items(LanguageOptions, key = { option -> option.tag ?: "system" }) { option ->
                    val selected = option.tag == settings.localeOverride
                    ListItem(
                        headlineContent = {
                            Text(labels[option].orEmpty(), style = MaterialTheme.typography.bodyLarge)
                        },
                        leadingContent = { RadioButton(selected = selected, onClick = null) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectable(selected = selected, role = Role.RadioButton) {
                                open = false
                                onSelect(option.tag)
                            },
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun ChatDisplaySection(settings: AppSettings, onSet: ((AppSettings) -> AppSettings) -> Unit) {
    SettingsSectionHeader(SettingsSection.ChatDisplay.titleRes)
    SettingsSwitchRow(
        title = stringResource(R.string.settings_follow_streaming),
        checked = settings.followStreamingReply,
        onCheckedChange = { onSet { it.copy(followStreamingReply = !it.followStreamingReply) } },
        supporting = stringResource(R.string.settings_follow_streaming_hint),
    )
    SettingsFieldLabel(stringResource(R.string.settings_default_delivery_mode))
    // The composer's own labels, not copies: the same two modes must not be named differently in
    // the sheet and here, in any of the eleven languages.
    SettingsSegmentedChoice(
        options = listOf(
            SettingsChoice(DELIVERY_QUEUE, stringResource(R.string.chat_composer_queue)),
            SettingsChoice(DELIVERY_STEER, stringResource(R.string.chat_composer_steer)),
        ),
        selectedKey = normalizeDeliveryMode(settings.defaultDeliveryMode),
        onSelect = { mode -> onSet { it.copy(defaultDeliveryMode = mode) } },
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
    )
    SettingsHintText(stringResource(R.string.settings_default_delivery_mode_hint))
    WorkStepDisplayPicker(
        selected = WorkStepDisplay.of(settings.workStepDisplay),
        onSelect = { level -> onSet { it.copy(workStepDisplay = level.key) } },
    )
}

@Composable
private fun ModelsApiKeysSection(connected: Boolean) {
    if (!connected) return
    SettingsSectionHeader(SettingsSection.ModelsApiKeys.titleRes)
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        ModelsSettingsRow()
    }
}

@Composable
private fun BalanceSection(settings: AppSettings, onSelect: (String) -> Unit) {
    SettingsSectionHeader(SettingsSection.Balance.titleRes)
    BalanceCurrencyRow(settings = settings, onSelect = onSelect)
}

@Composable
private fun TranslationDictationSection(
    settings: AppSettings,
    onSet: ((AppSettings) -> AppSettings) -> Unit,
) {
    SettingsSectionHeader(SettingsSection.TranslationDictation.titleRes)
    AutoTranslateReasoningRow(settings.autoTranslateReasoning) {
        onSet { it.copy(autoTranslateReasoning = !it.autoTranslateReasoning) }
    }
    DictationSettingsRows(settings = settings, onSet = onSet)
}

@Composable
private fun PluginsMarketSection(
    pluginManagementAvailable: Boolean?,
    plugins: PluginInventorySnapshot?,
    onOpen: () -> Unit,
) {
    when {
        pluginManagementAvailable != false -> {
            SettingsSectionHeader(SettingsSection.PluginsMarket.titleRes)
            SettingsActionRow(
                title = stringResource(R.string.ux_a_manage_plugins),
                supporting = if (plugins == null) stringResource(R.string.common_loading) else null,
                onClick = onOpen,
            )
        }
        plugins != null -> {
            SettingsSectionHeader(SettingsSection.PluginsMarket.titleRes)
            if (plugins.entries.isEmpty()) {
                SettingsHintText(stringResource(R.string.plugins_empty))
            } else {
                SettingsActionRow(
                    title = stringResource(R.string.settings_plugins_inventory),
                    supporting = plugins.entries.size.toString(),
                    onClick = onOpen,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TermuxSettingsSection(viewModel: SettingsViewModel) {
    if (!viewModel.termuxInstalled) return
    SettingsSectionHeader(SettingsSection.Termux.titleRes)
    val harnessControl by viewModel.harnessControl.collectAsStateWithLifecycle()
    val loopback by viewModel.loopback.collectAsStateWithLifecycle()
    val loopbackPort by viewModel.loopbackPort.collectAsStateWithLifecycle()
    val context = LocalContext.current
    // Which button opened the permission dialog; saveable for the same reason as on the connect
    // card, since it can outlive a rotation.
    var pendingStop by rememberSaveable { mutableStateOf(false) }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            if (pendingStop) viewModel.stopHarness() else viewModel.startHarness()
        }
    }
    LaunchedEffect(Unit) { viewModel.refreshLoopback() }
    SettingsInfoRow(
        label = stringResource(R.string.settings_termux_status),
        value = loopbackStatusText(loopback, harnessControl, loopbackPort),
    )
    (harnessControl as? HarnessControl.Failed)?.let { failed ->
        SettingsHintText(harnessFailureMessage(failed.reason), color = MaterialTheme.colorScheme.error)
        harnessFailureCommand(failed.reason)?.let { command ->
            Text(
                command,
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            )
        }
    }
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

@Composable
private fun SessionDataSection(
    onArchived: () -> Unit,
    onForgetHosts: () -> Unit,
    onClearLastSessions: () -> Unit,
) {
    SettingsSectionHeader(SettingsSection.SessionData.titleRes)
    SettingsActionRow(
        title = stringResource(R.string.settings_archived_page_title),
        onClick = onArchived,
    )
    // Both ask first. Forgetting the harnesses also drops every relay credential, so each relay
    // needs a fresh QR pairing, and neither can be taken back.
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FilledTonalButton(
            onClick = onForgetHosts,
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.filledTonalButtonColors(
                containerColor = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer,
            ),
        ) {
            Text(stringResource(R.string.settings_forget_hosts))
        }
        OutlinedButton(onClick = onClearLastSessions, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.settings_clear_last_sessions))
        }
    }
}

@Composable
private fun AboutVersionSection() {
    SettingsSectionHeader(SettingsSection.AboutVersion.titleRes)
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text(
            stringResource(
                R.string.settings_about_version,
                BuildConfig.VERSION_NAME,
                DshCore.PROTOCOL_BASELINE,
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun SupportSection() {
    SettingsSectionHeader(SettingsSection.Support.titleRes)
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        SupportSettingsRows()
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
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(stringResource(R.string.settings_plugins), style = MaterialTheme.typography.titleLarge)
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
