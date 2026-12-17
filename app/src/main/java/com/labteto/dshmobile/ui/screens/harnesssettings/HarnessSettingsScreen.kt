@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.labteto.dshmobile.ui.screens.harnesssettings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.labteto.dshmobile.R
import com.labteto.dshmobile.core.account.AccountController
import com.labteto.dshmobile.core.account.AccountPhase
import com.labteto.dshmobile.core.account.SignInRoute
import com.labteto.dshmobile.core.account.signInRoute
import com.labteto.dshmobile.core.settings.DshHarnessSettingsPort
import com.labteto.dshmobile.core.settings.FieldKind
import com.labteto.dshmobile.core.settings.HarnessSettingsController
import com.labteto.dshmobile.core.settings.HarnessSettingsPort
import com.labteto.dshmobile.core.settings.HarnessSettingsState
import com.labteto.dshmobile.core.settings.SettingsNotice
import com.labteto.dshmobile.core.settings.SettingsPage
import com.labteto.dshmobile.core.settings.SettingsPhase
import com.labteto.dshmobile.core.settings.needsRestart
import com.labteto.dshmobile.core.settings.pageNamespaces
import com.labteto.dshmobile.core.settings.settingsFields
import com.labteto.dshmobile.core.wire.DshApiClient
import com.labteto.dshmobile.data.HarnessFeature
import com.labteto.dshmobile.data.SessionStore
import com.labteto.dshmobile.models.sendsInClear
import com.labteto.dshmobile.ui.components.SecureContent
import com.labteto.dshmobile.ui.components.rememberDsHaptics
import com.labteto.dshmobile.ui.LocalSessionStore
import com.labteto.dshmobile.ui.screens.models.Notice
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * The calls the pages make, over the connected harness, with `settings/describe` reported to the
 * store's capability record so the Settings entry can hide itself on a harness that lacks it.
 */
private class StoreSettingsPort(
    private val store: SessionStore,
    private val api: DshApiClient,
    private val base: HarnessSettingsPort = DshHarnessSettingsPort(api),
) : HarnessSettingsPort by base {
    override suspend fun describe() = store.featureCall(HarnessFeature.HARNESS_SETTINGS, api) { base.describe() }
}

/** The row in Settings that opens the area: what is in it, and a chevron. */
@Composable
fun HarnessSettingsRow(onOpen: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val haptics = rememberDsHaptics()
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
                stringResource(R.string.hs_entry_summary),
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

/**
 * Harness settings: the namespaces the connected harness describes, each as a page, with the five
 * the app knows (web search, shell, subagents, agent loop, session log) grouped as Tools, Agent and
 * Data, the DeepSeek account on its own, and other namespaces under More. One controller serves the
 * list and every page opened from it, so a page opens on what the list already read.
 */
@Composable
fun HarnessSettingsScreen(onClose: () -> Unit) {
    val store = LocalSessionStore.current
    val connection by store.connectionState.collectAsStateWithLifecycle()
    val host = store.activeHostKey
    val api = store.apiForHost(host)
    val scope = rememberCoroutineScope()
    val cleartext = connection.host?.sendsInClear() == true
    val hostLabel = connection.host?.displayAddress.orEmpty()
    val controller = remember(host, api) {
        api?.let { HarnessSettingsController(StoreSettingsPort(store, it), scope, cleartext) }
    }
    LaunchedEffect(controller) { controller?.load() }

    val accountController = remember(host) {
        host?.let {
            AccountController(
                StoreAccountPort(store, it), scope,
                onSignInChanged = { scope.launch { store.refreshQuota(recheck = true) } },
            )
        }
    }
    val route = remember(connection.host) {
        connection.host?.let { signInRoute(it.host, it.port, it.useTls, it.basePath, it.isRelay) } ?: SignInRoute.OnHarnessComputer
    }
    LaunchedEffect(accountController) { accountController?.load() }
    LaunchedEffect(api) { if (api != null) accountController?.refresh() }
    LaunchedEffect(accountController) {
        if (accountController == null) return@LaunchedEffect
        store.hostEvents.collect { (event, _) ->
            if (event == "deepseek-account/session-expired") accountController.onSessionExpired()
        }
    }
    val openedFor = rememberSaveable { mutableStateOf(host) }.value
    val stateHost = host ?: openedFor
    var composedBefore by rememberSaveable { mutableStateOf(false) }
    val restored = remember { composedBefore }
    SideEffect { composedBefore = true }
    LaunchedEffect(host) {
        if (openedFor != null && host != openedFor && (host != null || restored)) onClose()
    }
    var openKey by rememberSaveable(stateHost) { mutableStateOf<String?>(null) }

    LaunchedEffect(controller) {
        if (controller == null) return@LaunchedEffect
        store.hostEvents.collect { (event, args) ->
            when (event) {
                "plugin-manager/changed" -> {
                    controller.load()
                    accountController?.refresh()
                }
                "settings/document-updated" -> {
                    val ns = (args.getOrNull(0) as? JsonPrimitive)?.contentOrNull ?: return@collect
                    val revision = (args.getOrNull(1) as? JsonPrimitive)?.contentOrNull?.toLongOrNull() ?: return@collect
                    controller.onDocumentUpdated(ns, revision)
                }
            }
        }
    }

    val state = controller?.state?.collectAsStateWithLifecycle()?.value
    val accountState = accountController?.state?.collectAsStateWithLifecycle()?.value
    val accountOffered = accountController != null && accountState?.phase != AccountPhase.Unavailable
    val pages = state?.pages.orEmpty()
    LaunchedEffect(accountOffered) { if (!accountOffered && openKey == SettingsPage.Account.key) openKey = null }

    if (accountController != null && accountOffered && openKey == SettingsPage.Account.key) {
        AccountPageScreen(accountController, route, onClose = { openKey = null })
        return
    }
    val openPage = pages.firstOrNull { it.key == openKey }
    if (openPage != null && controller != null) {
        HarnessSettingsPageScreen(openPage, controller, hostLabel, onClose = { openKey = null })
        return
    }

    SettingsPageFrame(
        title = stringResource(R.string.hs_title),
        subtitle = stringResource(R.string.hs_intro),
        onClose = onClose,
        onRefresh = if (controller != null) {
            {
                controller.load()
                accountController?.refresh()
            }
        } else {
            null
        },
    ) {
        if (controller == null) {
            Notice(stringResource(R.string.common_offline), warning = true)
        } else if (state != null) {
            SettingsAreaList(
                state = state,
                controller = controller,
                accountOffered = accountOffered,
                accountSummary = stringResource(R.string.acct_summary),
                onOpen = { openKey = it.key },
            )
        }
    }
}

@Composable
private fun SettingsAreaList(
    state: HarnessSettingsState,
    controller: HarnessSettingsController,
    accountOffered: Boolean,
    accountSummary: String,
    onOpen: (SettingsPage) -> Unit,
) {
    val pages = state.pages
    val accountPages = if (accountOffered) listOf(SettingsPage.Account) else emptyList()
    when (val phase = state.phase) {
        SettingsPhase.Loading -> SettingsSkeleton()
        SettingsPhase.Unsupported -> {
            Notice(stringResource(R.string.hs_unsupported), warning = false)
            if (accountPages.isNotEmpty()) {
                PageGroupSection(null)
                PageList(accountPages, accountSummary) { onOpen(it) }
            }
        }
        is SettingsPhase.Failed -> {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                ),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        stringResource(R.string.ux_a_load_error),
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    SettingsButton(stringResource(R.string.common_retry), onClick = { controller.load() })
                    SettingsDiagnostics(failureDetail(phase))
                }
            }
        }
        SettingsPhase.Ready -> {
            if (!state.writable) Notice(stringResource(R.string.hs_read_only), warning = false)
            RefreshNotice(state, controller)
            if (pages.isEmpty() && accountPages.isEmpty()) {
                Text(
                    stringResource(R.string.hs_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            val tools = pages.filter { it == SettingsPage.WebSearch || it == SettingsPage.Shell }
            val agent = pages.filter { it == SettingsPage.Subagents || it == SettingsPage.AgentLoop }
            val data = pages.filter { it == SettingsPage.SessionLog }
            val generic = pages.filterIsInstance<SettingsPage.Generic>()
            if (accountPages.isNotEmpty()) {
                PageGroupSection(stringResource(R.string.hs_group_account))
                PageList(accountPages, accountSummary) { onOpen(it) }
            }
            if (tools.isNotEmpty()) {
                PageGroupSection(stringResource(R.string.hs_group_tools))
                PageList(tools, null) { onOpen(it) }
            }
            if (agent.isNotEmpty()) {
                PageGroupSection(stringResource(R.string.hs_group_agent))
                PageList(agent, null) { onOpen(it) }
            }
            if (data.isNotEmpty()) {
                PageGroupSection(stringResource(R.string.hs_group_data))
                PageList(data, null) { onOpen(it) }
            }
            if (generic.isNotEmpty()) {
                PageGroupSection(stringResource(R.string.hs_section_more))
                PageList(generic, null) { onOpen(it) }
            }
        }
    }
}

@Composable
private fun PageGroupSection(title: String?) {
    if (title != null) {
        Text(
            title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(top = 8.dp, start = 4.dp).semantics { heading() },
        )
    }
}

/** The harness's own words for a failed first read. */
private fun failureDetail(phase: SettingsPhase.Failed): String? = when (val failure = phase.failure) {
    is com.labteto.dshmobile.core.settings.SettingsFailure.Rejected -> failure.detail
    is com.labteto.dshmobile.core.settings.SettingsFailure.Unreachable -> failure.detail
    else -> null
}

/** Said once when a refresh failed, then forgotten: what is on screen is what was read before. */
@Composable
private fun RefreshNotice(state: HarnessSettingsState, controller: HarnessSettingsController) {
    val notice = state.notice
    if (notice is SettingsNotice.RefreshFailed) {
        LaunchedEffect(notice) {
            delay(6000)
            controller.dismissNotice()
        }
        Notice(stringResource(R.string.hs_refresh_failed), warning = true)
    }
}

@Composable
private fun SettingsSkeleton() {
    val loading = stringResource(R.string.common_loading)
    Column(
        Modifier.fillMaxWidth().semantics { contentDescription = loading; liveRegion = LiveRegionMode.Polite },
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        repeat(3) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(72.dp)
                    .padding(vertical = 2.dp),
            ) {
                OutlinedCard(
                    modifier = Modifier.fillMaxWidth().height(64.dp),
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.outlinedCardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    ),
                ) {}
            }
        }
    }
}

@Composable
private fun PageList(pages: List<SettingsPage>, accountSummary: String?, onOpen: (SettingsPage) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    OutlinedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.outlinedCardColors(containerColor = scheme.surfaceContainerLowest),
    ) {
        Column {
            pages.forEachIndexed { index, page ->
                if (index > 0) HorizontalDivider(color = scheme.outlineVariant)
                val title = pageTitleRes(page)?.let { stringResource(it) } ?: (page as? SettingsPage.Generic)?.let(::genericPageTitle).orEmpty()
                val summary = if (page == SettingsPage.Account) accountSummary else pageSummaryRes(page)?.let { stringResource(it) }
                PageRow(title, summary) { onOpen(page) }
            }
        }
    }
}

@Composable
private fun PageRow(title: String, summary: String?, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val haptics = rememberDsHaptics()
    ListItem(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(role = Role.Button) {
                haptics.tap()
                onClick()
            },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        headlineContent = {
            Text(title, style = MaterialTheme.typography.titleSmall, color = scheme.onSurface)
        },
        supportingContent = summary?.let {
            { Text(it, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant) }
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

// ------------------------------------------------------------------------------------- one page

@Composable
private fun HarnessSettingsPageScreen(
    page: SettingsPage,
    controller: HarnessSettingsController,
    hostLabel: String,
    onClose: () -> Unit,
) {
    val state by controller.state.collectAsStateWithLifecycle()
    val haptics = rememberDsHaptics()
    val title = pageTitleRes(page)?.let { stringResource(it) } ?: (page as? SettingsPage.Generic)?.let(::genericPageTitle).orEmpty()
    val served = state.namespaces
    val hasSecrets = remember(page, served) { pageHasSecrets(page, state) }
    val restart = remember(page, served) { needsRestart(pageNamespaces(page, served.keys).mapNotNull { served[it] }) }

    DisposableEffect(controller) { onDispose { controller.clearFailures() } }
    LaunchedEffect(state.notice) {
        when (state.notice) {
            SettingsNotice.KeySaved, SettingsNotice.KeyRemoved -> {
                haptics.confirm()
                controller.dismissNotice()
            }
            else -> Unit
        }
    }

    SettingsPageFrame(
        title = title,
        subtitle = pageSummaryRes(page)?.let { stringResource(it) },
        onClose = onClose,
        onRefresh = { controller.load() },
    ) {
        // A key on screen stays out of screenshots, the recents thumbnail and autofill.
        if (hasSecrets) SecureContent()
        if (pageNamespaces(page, served.keys).isEmpty()) {
            Text(stringResource(R.string.hs_empty), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            return@SettingsPageFrame
        }
        if (!state.writable) Notice(stringResource(R.string.hs_read_only), warning = false)
        if (restart) Notice(stringResource(R.string.hs_note_restart), warning = true)
        SettingsPageBody(page, state, controller, hostLabel)
    }
}

private fun pageHasSecrets(page: SettingsPage, state: HarnessSettingsState): Boolean = when (page) {
    SettingsPage.WebSearch -> true
    is SettingsPage.Generic -> state.namespaces[page.ns]?.let { row -> settingsFields(row).any { it.kind == FieldKind.Secret } } == true
    else -> false
}
