@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.labteto.dshmobile.ui.screens.addons

import android.os.SystemClock
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.labteto.dshmobile.R
import com.labteto.dshmobile.connection.AppSettings
import com.labteto.dshmobile.connection.ConnectionPhase
import com.labteto.dshmobile.core.settings.SettingsFailure
import com.labteto.dshmobile.core.uisync.UiSyncDiscoveryOutcome
import com.labteto.dshmobile.core.uisync.UiSyncDiscoveryPhase
import com.labteto.dshmobile.core.uisync.UiSyncDiscoveryTrigger
import com.labteto.dshmobile.core.uisync.UiSyncSettingsPhase
import com.labteto.dshmobile.core.uisync.UiSyncSettingsState
import com.labteto.dshmobile.core.uisync.UiSyncStoredItem
import com.labteto.dshmobile.core.uisync.uiSyncDiscoveryNeed
import com.labteto.dshmobile.core.uisync.uiSyncDiscoveryStale
import com.labteto.dshmobile.core.wire.RpcResult
import com.labteto.dshmobile.core.wire.managedPlugins
import com.labteto.dshmobile.data.SessionStore
import com.labteto.dshmobile.ui.addons.LocalUiAddonsHost
import com.labteto.dshmobile.ui.addons.UiAddonsDiscoveryRecords
import com.labteto.dshmobile.ui.addons.uiAddonsDefaultOn
import com.labteto.dshmobile.ui.addons.uiAddonsHostKey
import com.labteto.dshmobile.ui.LocalSessionStore
import com.labteto.dshmobile.ui.components.rememberDsHaptics
import com.labteto.dshmobile.ui.screens.main.technicalDisplay
import com.labteto.dshmobile.ui.screens.models.Notice
import kotlinx.coroutines.CancellationException

/** Whether "Show plugin add-ons" reads as on: what was set, else this device's memory default. */
@Composable
internal fun rememberUiAddonsShown(settings: AppSettings): Boolean {
    val context = LocalContext.current
    val defaultOn = remember(context) { uiAddonsDefaultOn(context) }
    return settings.showUiAddons ?: defaultOn
}

/**
 * The Settings card for plugin add-ons, shown while the harness has the `dsh-ui-sync` companion:
 * the device's own switch, and the way into the per-item targets.
 */
@Composable
fun UiAddonsSettingsCardContent(settings: AppSettings, onToggle: (Boolean) -> Unit, onOpen: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val context = LocalContext.current
    val defaultOn = remember(context) { uiAddonsDefaultOn(context) }
    val shown = settings.showUiAddons ?: defaultOn
    val haptics = rememberDsHaptics()
    Column(Modifier.fillMaxWidth()) {
        ListItem(
            modifier = Modifier
                .fillMaxWidth()
                .toggleable(value = shown, role = Role.Switch) {
                    haptics.toggle(it)
                    onToggle(!shown)
                },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            headlineContent = { Text(stringResource(R.string.ua_switch), style = MaterialTheme.typography.bodyLarge) },
            supportingContent = {
                Text(stringResource(R.string.ua_switch_hint), style = MaterialTheme.typography.bodySmall)
            },
            trailingContent = { Switch(checked = shown, onCheckedChange = null) },
        )
        if (settings.showUiAddons == null && !defaultOn) {
            Text(
                stringResource(R.string.ua_switch_low_memory),
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
        }
        ListItem(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable(role = Role.Button) {
                    haptics.tap()
                    onOpen()
                },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            headlineContent = {
                Text(
                    stringResource(R.string.ua_entry),
                    style = MaterialTheme.typography.bodyLarge,
                    color = scheme.onSurface,
                )
            },
            trailingContent = {
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = scheme.onSurfaceVariant,
                )
            },
        )
    }
}

/**
 * Settings > Add-ons: every plugin item the harness's item store knows, grouped by plugin package,
 * each with where it sits in the harness and where it shows: Both, Phone, Desktop or Off.
 */
@Composable
fun UiAddonsScreen(settings: AppSettings, onClose: () -> Unit) {
    val store = LocalSessionStore.current
    val state by store.uiAddonsSettings.state.collectAsStateWithLifecycle()
    val connection by store.connectionState.collectAsStateWithLifecycle()
    val shownHere = rememberUiAddonsShown(settings)
    val host = store.activeHostKey
    val openedFor = rememberSaveable { mutableStateOf(host) }.value
    LaunchedEffect(host) { if (openedFor != null && host != null && host != openedFor) onClose() }
    LaunchedEffect(Unit) { store.refreshUiAddons() }
    DisposableEffect(store) { onDispose { store.uiAddonsSettings.clearFailures() } }
    val connected = connection.phase == ConnectionPhase.CONNECTED
    val titles = rememberAddonPackageTitles(store, host, connected)

    val discovery by store.uiAddonsDiscovery.state.collectAsStateWithLifecycle()
    val inventory by store.uiAddonsInventory.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val records = remember(context) { UiAddonsDiscoveryRecords(context) }
    val canDiscover = LocalUiAddonsHost.current != null
    var watchedRun by rememberSaveable { mutableStateOf<Long?>(null) }
    LaunchedEffect(discovery) { (discovery as? UiSyncDiscoveryPhase.Running)?.let { watchedRun = it.run } }
    val plugins = inventory?.takeIf { it.host == host }
    val need = remember(state.row, state.store, plugins) {
        if (state.row != null && plugins != null) uiSyncDiscoveryNeed(state.store, plugins.entries) else null
    }
    val hostConfig = connection.host
    val record = remember(hostConfig, discovery) { hostConfig?.let { records.get(uiAddonsHostKey(it)) } }
    val find: (() -> Unit)? = if (canDiscover && connected) {
        { watchedRun = store.uiAddonsDiscovery.start(UiSyncDiscoveryTrigger.MANUAL, SystemClock.elapsedRealtime()) }
    } else {
        null
    }
    val finding = AddonsFinding(
        phase = discovery,
        result = (discovery as? UiSyncDiscoveryPhase.Done)?.takeIf { it.run == watchedRun }?.outcome,
        stale = uiSyncDiscoveryStale(need, record),
        find = find,
    )

    AddonsPageFrame(
        title = stringResource(R.string.ua_title),
        subtitle = stringResource(R.string.ua_intro),
        onClose = onClose,
        onRefresh = { store.refreshUiAddons() },
    ) {
        if (!connected) Notice(stringResource(R.string.common_offline), warning = true)
        if (!shownHere) Notice(stringResource(R.string.ua_off_notice), warning = false)
        UiAddonsBody(state, store, titles, finding)
    }
}

/** What the page knows about finding add-ons: the run, the result of the one it watched, whether the list looks stale, and the action. */
private data class AddonsFinding(
    val phase: UiSyncDiscoveryPhase,
    val result: UiSyncDiscoveryOutcome?,
    val stale: Boolean,
    val find: (() -> Unit)?,
) {
    val running: Boolean get() = phase is UiSyncDiscoveryPhase.Running
}

/**
 * The plugins' own titles by module name, from the harness's plugin list. Best effort: a
 * connection that may not call the plugin manager leaves this empty and the headers read the npm
 * names in words.
 */
@Composable
private fun rememberAddonPackageTitles(store: SessionStore, host: String?, connected: Boolean): Map<String, String> {
    val locale = LocalConfiguration.current.locales[0]
    val tags = remember(locale) { listOf(locale.toLanguageTag(), locale.language) }
    var titles by remember(host) { mutableStateOf<Map<String, String>>(emptyMap()) }
    LaunchedEffect(host, connected, tags) {
        if (!connected || store.pluginManagementAvailable.value == false) return@LaunchedEffect
        val api = store.apiForHost(host) ?: return@LaunchedEffect
        val result = try {
            api.managedPlugins()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return@LaunchedEffect
        }
        if (result is RpcResult.Ok && store.activeHostKey == host) titles = addonTitleMap(result.value, tags)
    }
    return titles
}

@Composable
private fun UiAddonsBody(state: UiSyncSettingsState, store: SessionStore, titles: Map<String, String>, finding: AddonsFinding) {
    val scheme = MaterialTheme.colorScheme
    when (val phase = state.phase) {
        UiSyncSettingsPhase.Idle, UiSyncSettingsPhase.Loading -> if (state.row == null) Skeleton()
        UiSyncSettingsPhase.Missing -> Notice(stringResource(R.string.ua_missing), warning = false)
        is UiSyncSettingsPhase.Failed -> Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = scheme.errorContainer, contentColor = scheme.onErrorContainer),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(stringResource(R.string.ux_a_load_error), color = scheme.error, style = MaterialTheme.typography.bodyMedium)
                Button(onClick = { store.refreshUiAddons() }) {
                    Text(stringResource(R.string.common_retry))
                }
                AddonsDiagnostics(failureDetail(phase.failure))
            }
        }
        UiSyncSettingsPhase.Ready -> Unit
    }
    if (state.row == null) return
    if (!state.writable) Notice(stringResource(R.string.ua_read_only), warning = false)
    state.refreshFailed?.let {
        LaunchedEffect(it) {
            kotlinx.coroutines.delay(6000)
            store.uiAddonsSettings.dismissRefreshFailed()
        }
        Notice(stringResource(R.string.ua_refresh_failed), warning = true)
    }
    val groups = state.store.byPackage
    if (groups.isEmpty()) {
        EmptyAddons(finding)
        return
    }
    FindingAboveList(finding)
    val headings = groups.map { (pkg, _) -> addonPackageTitle(pkg, titles) }
    groups.forEachIndexed { groupIndex, (pkg, items) ->
        val heading = headings[groupIndex]
        Text(
            heading,
            style = MaterialTheme.typography.titleSmall,
            color = scheme.primary,
            modifier = Modifier.padding(top = 4.dp, start = 4.dp).semantics { heading() },
        )
        if (headings.count { it == heading } > 1) IdLine(pkg)
        OutlinedCard(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.outlinedCardColors(containerColor = scheme.surfaceContainerLowest),
        ) {
            Column {
                items.forEachIndexed { index, item ->
                    if (index > 0) HorizontalDivider(color = scheme.outlineVariant, modifier = Modifier.padding(vertical = 8.dp))
                    ItemRow(item, items, state, store)
                }
            }
        }
    }
    val find = finding.find
    if (find != null && !finding.running && !finding.stale && finding.result != UiSyncDiscoveryOutcome.FAILED) {
        TextButton(onClick = find) {
            Text(stringResource(R.string.ua_find_more))
        }
    }
}

@Composable
private fun AddonsDiagnostics(text: String?) {
    if (text.isNullOrBlank()) return
    Text(
        technicalDisplay(text),
        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 10,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun EmptyAddons(finding: AddonsFinding) {
    val scheme = MaterialTheme.colorScheme
    val nothing = finding.result == UiSyncDiscoveryOutcome.NOTHING && !finding.running
    val failed = finding.result == UiSyncDiscoveryOutcome.FAILED && !finding.running
    OutlinedCard(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.outlinedCardColors(containerColor = scheme.surfaceContainerLowest),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                stringResource(if (nothing) R.string.ua_nothing_title else R.string.ua_empty_title),
                style = MaterialTheme.typography.titleMedium,
                color = scheme.onSurface,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                stringResource(if (nothing) R.string.ua_nothing else R.string.ua_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant,
                modifier = if (nothing) Modifier.semantics { liveRegion = LiveRegionMode.Polite } else Modifier,
            )
            when {
                finding.running -> FindingProgress()
                failed -> FindFailed()
                finding.find != null && !nothing -> Text(stringResource(R.string.ua_find_hint), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
            }
            val find = finding.find
            if (find != null && !finding.running) {
                if (nothing || failed) {
                    Button(onClick = find) {
                        Text(stringResource(R.string.ua_find_again))
                    }
                } else {
                    OutlinedButton(onClick = find) {
                        Text(stringResource(R.string.ua_find))
                    }
                }
            }
        }
    }
}

@Composable
private fun FindingAboveList(finding: AddonsFinding) {
    val find = finding.find
    when {
        finding.running -> OutlinedCard(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        ) {
            Box(Modifier.padding(16.dp)) { FindingProgress() }
        }
        finding.result == UiSyncDiscoveryOutcome.FAILED -> OutlinedCard(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FindFailed()
                if (find != null) {
                    Button(onClick = find) { Text(stringResource(R.string.ua_find_again)) }
                }
            }
        }
        finding.result == UiSyncDiscoveryOutcome.FOUND -> Box(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
            Notice(stringResource(R.string.ua_found), warning = false)
        }
        finding.stale && find != null -> OutlinedCard(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(stringResource(R.string.ua_stale), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(stringResource(R.string.ua_find_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Button(onClick = find) { Text(stringResource(R.string.ua_find)) }
            }
        }
    }
}

@Composable
private fun FindingProgress() {
    val scheme = MaterialTheme.colorScheme
    val text = stringResource(R.string.ua_finding)
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        CircularProgressIndicator(Modifier.size(18.dp), color = scheme.onSurfaceVariant, strokeWidth = 2.dp)
        Text(text, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
    }
}

@Composable
private fun FindFailed() {
    Text(
        stringResource(R.string.ua_find_failed),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.error,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
}

@Composable
private fun IdLine(id: String) {
    SelectionContainer {
        Text(
            technicalDisplay(id),
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ItemRow(item: UiSyncStoredItem, siblings: List<UiSyncStoredItem>, state: UiSyncSettingsState, store: SessionStore) {
    val scheme = MaterialTheme.colorScheme
    val title = item.displayTitle
    val phoneCanShow = item.placement != null
    val selected = addonOptionOf(state.writing[item.id] ?: item.target, phoneCanShow)
    val groupLabel = stringResource(R.string.ua_target_group, title)
    val options = addonOptions(phoneCanShow).map { option ->
        AddonPickerOption(option.name, stringResource(shortLabel(option)), stringResource(longLabel(option)))
    }
    val idLine = addonIdLine(item, siblings)
    Column(
        modifier = Modifier.fillMaxWidth().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                color = scheme.onSurface,
                modifier = Modifier.semantics { heading() },
            )
            Text(stringResource(slotText(addonSlot(item.slot))), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
            if (!phoneCanShow) Text(stringResource(R.string.ua_place_none), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
            if (idLine != null) IdLine(idLine)
        }
        AddonTargetPicker(
            options = options,
            selectedKey = selected.name,
            onSelect = { key ->
                addonOptionByName(key, phoneCanShow)?.let { store.uiAddonsSettings.setTarget(item.id, it.stores) }
            },
            groupLabel = groupLabel,
            enabled = state.writable,
        )
        state.failures[item.id]?.let { failure ->
            Text(
                stringResource(failureText(failure.failure)),
                style = MaterialTheme.typography.bodySmall,
                color = scheme.error,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
    }
}

/** The choice a picker key names, among those the item offers. */
private fun addonOptionByName(key: String, phoneCanShow: Boolean): AddonOption? = addonOptions(phoneCanShow).firstOrNull { it.name == key }

@StringRes
private fun shortLabel(option: AddonOption): Int = when (option) {
    AddonOption.BOTH -> R.string.ua_target_both
    AddonOption.PHONE -> R.string.ua_target_phone
    AddonOption.DESKTOP -> R.string.ua_target_desktop
    AddonOption.OFF -> R.string.ua_target_off
    AddonOption.SHOW_ON_DESKTOP -> R.string.ua_target_show_desktop
}

@StringRes
private fun longLabel(option: AddonOption): Int = when (option) {
    AddonOption.BOTH -> R.string.ua_target_both_long
    AddonOption.PHONE -> R.string.ua_target_phone_long
    AddonOption.DESKTOP -> R.string.ua_target_desktop_long
    AddonOption.OFF -> R.string.ua_target_off
    AddonOption.SHOW_ON_DESKTOP -> R.string.ua_target_show_desktop
}

@StringRes
private fun slotText(slot: AddonSlot): Int = when (slot) {
    AddonSlot.OVERLAY -> R.string.ua_slot_overlay
    AddonSlot.MESSAGE_BOX -> R.string.ua_slot_message_box
    AddonSlot.SESSION_HEADER -> R.string.ua_slot_session_header
    AddonSlot.PLUGIN_ROW -> R.string.ua_slot_plugin_row
    AddonSlot.SIDEBAR_FOOTER -> R.string.ua_slot_sidebar_footer
    AddonSlot.OTHER -> R.string.ua_slot_other
}

@StringRes
private fun failureText(failure: SettingsFailure): Int = when (failure) {
    SettingsFailure.Conflict -> R.string.ua_err_conflict
    SettingsFailure.Unavailable -> R.string.ua_err_unavailable
    is SettingsFailure.Rejected -> R.string.ua_err_rejected
    is SettingsFailure.Unreachable -> R.string.ua_err_unreachable
}

/** The harness's own words for a failed first read. */
private fun failureDetail(failure: SettingsFailure): String? = when (failure) {
    is SettingsFailure.Rejected -> failure.detail
    is SettingsFailure.Unreachable -> failure.detail
    else -> null
}

@Composable
private fun Skeleton() {
    val scheme = MaterialTheme.colorScheme
    val loading = stringResource(R.string.common_loading)
    Column(
        Modifier.fillMaxWidth().semantics { contentDescription = loading; liveRegion = LiveRegionMode.Polite },
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        repeat(2) {
            OutlinedCard(
                modifier = Modifier.fillMaxWidth().height(96.dp),
                colors = CardDefaults.outlinedCardColors(containerColor = scheme.surfaceContainerLowest),
            ) {}
        }
    }
}
