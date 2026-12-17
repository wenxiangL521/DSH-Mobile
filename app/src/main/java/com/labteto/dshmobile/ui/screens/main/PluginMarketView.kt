@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.labteto.dshmobile.ui.screens.main

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.labteto.dshmobile.R
import com.labteto.dshmobile.core.market.MarketEntry
import com.labteto.dshmobile.core.market.MarketHeader
import com.labteto.dshmobile.core.market.MarketInstallStatus
import com.labteto.dshmobile.core.market.MarketInstallation
import com.labteto.dshmobile.core.market.MarketLimits
import com.labteto.dshmobile.core.market.marketInstallationFor
import com.labteto.dshmobile.core.market.marketLanguageChain
import com.labteto.dshmobile.core.wire.dto.PluginBundle
import com.labteto.dshmobile.ui.components.rememberDsHaptics
import java.text.DateFormat
import java.util.Date
import java.util.Locale
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilterChipDefaults

// ---- The Discover view of the Plugins page, its entry page and the sources page. ----

/** The language preference the market's texts are resolved with: the app's own locale, then English. */
@Composable
internal fun rememberMarketLanguages(): List<String> {
    val locale = LocalConfiguration.current.locales[0]
    return remember(locale) { marketLanguageChain(locale.toLanguageTag()) }
}

/** The chips a market offers. Scrolls sideways, so a large font or a long title never clips a chip. */
@Composable
internal fun MarketFilterChips(chips: List<MarketChip>, onTap: (MarketChip) -> Unit) {
    if (chips.isEmpty()) return
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        chips.forEach { chip ->
            FilterChip(
                selected = chip.selected,
                onClick = { onTap(chip) },
                shape = CircleShape,
                border = null,
                colors = FilterChipDefaults.filterChipColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                    labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                ),
                label = { Text(chip.title, maxLines = 1) },
            )
        }
    }
}

/**
 * The Discover list: which market, its plugins as cards, and the plain messages for a market with no
 * plugins, a search with no matches, a read that failed, and a market not set up yet.
 */
internal fun LazyListScope.marketListItems(
    browser: PluginMarketBrowser,
    bundles: List<PluginBundle>,
    languages: List<String>,
    onOpenEntry: (String) -> Unit,
    onOpenSources: () -> Unit,
) {
    val page = browser.page
    val sources = browser.sources
    val status = browser.status
    val failure = browser.failure
    if (sources != null && sources.isEmpty()) {
        item(key = "market-none") { MarketNoSources(onOpenSources) }
        return
    }
    if (sources != null) item(key = "market-header") {
        MarketHeaderRow(
            title = page?.header?.title?.resolve(languages) ?: sources.firstOrNull { it.url == browser.selectedUrl }?.let { it.title?.resolve(languages) ?: marketHost(it.url) },
            onOpenSources = onOpenSources,
        )
    }
    if (page == null && (status == MarketStatus.LOADING || status == MarketStatus.IDLE)) item(key = "market-skeleton") { SkeletonPluginCards() }
    if (failure != null) item(key = "market-failure") {
        val label = browser.failureUrl?.let { marketLabel(it, sources, languages) }
        if (page == null) MarketFailureCard(browser, label) else MarketFailureNotice(browser, label)
    }
    val empty = marketEmpty(page, browser.answered)
    if (page != null && empty != null) item(key = "market-empty") {
        Text(
            stringResource(if (empty == MarketEmpty.INDEX) R.string.market_empty_index else R.string.plugins_no_matches),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
        )
    }
    if (page != null) {
        items(page.entries, key = { "market:${it.name}" }) { entry ->
            val installation = marketInstallationFor(entry, bundles)
            MarketCardView(marketCard(entry, installation, languages), onOpen = { onOpenEntry(entry.name) })
        }
        if (page.dropped > 0) item(key = "market-dropped") {
            Text(
                stringResource(R.string.market_dropped),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        val capped = page.entries.size >= MarketLimits.MAX_LOADED && page.total > page.entries.size
        if (capped) item(key = "market-capped") {
            Text(
                stringResource(R.string.market_capped, page.entries.size, page.total),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (page.nextOffset != null) item(key = "market-more") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (status == MarketStatus.MORE) LinearProgressIndicator(Modifier.fillMaxWidth())
                OutlinedButton(
                    onClick = { browser.more() },
                    enabled = status == MarketStatus.READY || status == MarketStatus.ERROR,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(stringResource(R.string.market_show_more))
                }
            }
        }
    }
}

@Composable
private fun MarketHeaderRow(title: String?, onOpenSources: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            technicalDisplay(title.orEmpty()),
            style = MaterialTheme.typography.labelLarge,
            color = scheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
        OutlinedButton(
            onClick = onOpenSources,
            modifier = Modifier.heightIn(min = 48.dp),
        ) {
            Text(stringResource(R.string.market_sources))
        }
    }
}

@Composable
private fun MarketNoSources(onOpenSources: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = scheme.surfaceContainerLow),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(stringResource(R.string.market_no_sources_title), style = MaterialTheme.typography.titleSmall, color = scheme.onSurface)
            Text(stringResource(R.string.market_no_sources_body), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
            Button(
                onClick = onOpenSources,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) {
                Text(stringResource(R.string.market_add_first), textAlign = TextAlign.Center)
            }
        }
    }
}

@Composable
private fun MarketFailureCard(browser: PluginMarketBrowser, market: String?) {
    val scheme = MaterialTheme.colorScheme
    val failure = browser.failure ?: return
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = scheme.errorContainer, contentColor = scheme.onErrorContainer),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            market?.let { Text(technicalDisplay(it), style = MaterialTheme.typography.labelLarge, color = scheme.onErrorContainer) }
            Text(stringResource(marketFailureText(failure)), color = scheme.error, style = MaterialTheme.typography.bodyMedium)
            Button(
                onClick = { browser.retry() },
                enabled = browser.status != MarketStatus.LOADING,
            ) {
                Text(stringResource(R.string.common_retry))
            }
            PluginDiagnostics(marketFailureDetails(failure)?.let(::technicalDisplay))
        }
    }
}

@Composable
private fun MarketFailureNotice(browser: PluginMarketBrowser, market: String?) {
    val scheme = MaterialTheme.colorScheme
    val failure = browser.failure ?: return
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = scheme.errorContainer,
        contentColor = scheme.onErrorContainer,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            market?.let { Text(technicalDisplay(it), style = MaterialTheme.typography.labelLarge, color = scheme.onErrorContainer) }
            Text(stringResource(marketFailureText(failure)), color = scheme.error, style = MaterialTheme.typography.bodySmall)
            TextButton(
                onClick = { browser.retry() },
                enabled = browser.status != MarketStatus.LOADING,
            ) {
                Text(stringResource(R.string.common_retry))
            }
            PluginDiagnostics(marketFailureDetails(failure)?.let(::technicalDisplay))
        }
    }
}

@Composable
private fun MarketCardView(card: MarketCard, onOpen: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val haptics = rememberDsHaptics()
    val openLabel = stringResource(R.string.plugins_open_details)
    val meta = listOfNotNull(card.version?.let(::technicalDisplay), card.publisher?.let(::technicalDisplay)).joinToString(" · ")
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClickLabel = openLabel) {
                haptics.tap()
                onOpen()
            },
        colors = CardDefaults.cardColors(containerColor = scheme.surfaceContainerLow),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            PluginGlyph(size = 40.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    technicalDisplay(card.title),
                    style = if (card.technicalTitle) {
                        MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace)
                    } else {
                        MaterialTheme.typography.titleSmall
                    },
                    color = scheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (meta.isNotEmpty()) Text(meta, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                card.description?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (card.state != MarketCardState.NONE) {
                MarketStateTag(card.state)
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

/** The state as a word in a small tonal plate, so it never rests on colour alone. */
@Composable
private fun MarketStateTag(state: MarketCardState) {
    val scheme = MaterialTheme.colorScheme
    val (label, foreground, background) = when (state) {
        MarketCardState.INSTALLED -> Triple(R.string.ux_a_installed, scheme.onPrimaryContainer, scheme.primaryContainer)
        MarketCardState.UPDATE_AVAILABLE -> Triple(R.string.market_state_update, scheme.onTertiaryContainer, scheme.tertiaryContainer)
        MarketCardState.PROVIDED -> Triple(R.string.market_state_provided, scheme.onSurfaceVariant, scheme.surfaceContainerHighest)
        MarketCardState.NEEDS_NEWER -> Triple(R.string.market_state_needs_newer, scheme.onSurfaceVariant, scheme.surfaceContainerHighest)
        MarketCardState.NONE -> return
    }
    Surface(
        shape = MaterialTheme.shapes.small,
        color = background,
        contentColor = foreground,
        modifier = Modifier.widthIn(max = 104.dp),
    ) {
        Text(
            stringResource(label),
            style = MaterialTheme.typography.labelSmall,
            color = foreground,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}

// ---- The entry page ----

/** A fixed list of rows ("Publisher  Example Labs"), each a label over its value. A link row opens in the browser. */
@Composable
private fun MarketFactsCard(facts: List<MarketFact>) {
    val scheme = MaterialTheme.colorScheme
    val uri = LocalUriHandler.current
    val browserLabel = stringResource(R.string.market_open_in_browser)
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = scheme.surfaceContainerLow),
    ) {
        Column {
            facts.forEachIndexed { index, fact ->
                if (index > 0) PluginRowDivider()
                val link = fact.link
                Column(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .then(
                            if (link == null) {
                                Modifier
                            } else {
                                Modifier.clickable(role = Role.Button, onClickLabel = browserLabel) {
                                    runCatching { uri.openUri(link) }
                                }
                            },
                        )
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(stringResource(fact.label), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                    Text(
                        if (fact.technical) technicalDisplay(fact.value) else fact.value,
                        style = if (fact.technical) {
                            MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
                        } else {
                            MaterialTheme.typography.bodyMedium
                        },
                        color = if (link == null) scheme.onSurface else scheme.primary,
                        textDecoration = if (link == null) null else TextDecoration.Underline,
                    )
                }
            }
        }
    }
}

/** An icon and a sentence on one line of reading: a warning or a note that must not be missed. */
@Composable
private fun MarketNote(text: String, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            Icons.Outlined.WarningAmber,
            contentDescription = null,
            modifier = Modifier.padding(top = 2.dp).size(16.dp),
            tint = scheme.tertiary,
        )
        Text(text, style = MaterialTheme.typography.bodySmall, color = scheme.tertiary, modifier = Modifier.weight(1f))
    }
}

/**
 * An entry of the market as a page of its own: what it is, whether it works with this harness, who
 * publishes it and exactly where it installs from, and one action.
 */
@Composable
internal fun PluginMarketEntryPage(
    entry: MarketEntry,
    header: MarketHeader?,
    installation: MarketInstallation,
    installedBundle: PluginBundle?,
    languages: List<String>,
    onBuiltIn: Boolean,
    busy: Boolean,
    check: MarketCheckState,
    onInstall: (MarketAction) -> Unit,
    onOpenInstalled: (String) -> Unit,
    onDismissCheck: () -> Unit,
    onClose: () -> Unit,
    onRefresh: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val locale = LocalConfiguration.current.locales[0]
    val card = marketCard(entry, installation, languages)
    val action = marketAction(entry, installation, installedBundle?.name)
    val version = entry.presented
    val checking = check is MarketCheckState.Checking && check.name == entry.name
    val facts = remember(entry, header, installation, languages, locale) {
        version?.let { marketFacts(entry, it, header, installation, languages) { seconds -> formatMarketDate(seconds, locale) } }.orEmpty()
    }
    val description = entry.description?.resolve(languages)
    val listState = remember(entry.name) { androidx.compose.foundation.lazy.LazyListState() }
    PluginLazyPage(
        title = technicalDisplay(card.title),
        subtitle = listOfNotNull(technicalDisplay(entry.name), card.version?.let(::technicalDisplay)).joinToString(" · "),
        onClose = onClose,
        onRefresh = onRefresh,
        progress = busy || checking,
        listState = listState,
    ) {
        item(key = "summary") {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = scheme.surfaceContainerLow),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (card.state != MarketCardState.NONE) MarketStateTag(card.state)
                    description?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant) }
                    version?.let { MarketCompatLine(marketCompat(it)) }
                    MarketInstalledLine(installation, version?.version)
                }
            }
        }
        item(key = "action") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                when (action) {
                    is MarketAction.Install, is MarketAction.Update -> Button(
                        onClick = { onInstall(action) },
                        enabled = !busy && !checking,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    ) {
                        Text(
                            stringResource(
                                when {
                                    checking -> R.string.market_checking
                                    action is MarketAction.Update -> R.string.ux_a_update
                                    else -> R.string.market_install
                                },
                            ),
                            textAlign = TextAlign.Center,
                        )
                    }
                    is MarketAction.OpenInstalled -> OutlinedButton(
                        onClick = { onOpenInstalled(action.bundle) },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    ) {
                        Text(stringResource(R.string.market_open_installed), textAlign = TextAlign.Center)
                    }
                    MarketAction.None, MarketAction.Incompatible -> Unit
                }
                if (marketTrust(installation) == MarketTrust.UNVERIFIED) MarketNote(stringResource(R.string.market_unverified))
                if (onBuiltIn && action is MarketAction.Install) MarketNote(stringResource(R.string.market_builtin_note))
            }
        }
        if (check is MarketCheckState.Problem && check.name == entry.name) item(key = "check") { MarketCheckCard(check, onDismissCheck) }
        if (check is MarketCheckState.Failed && check.name == entry.name) item(key = "check-failed") {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = scheme.errorContainer, contentColor = scheme.onErrorContainer),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(stringResource(R.string.market_check_failed), color = scheme.error, style = MaterialTheme.typography.bodyMedium)
                    OutlinedButton(onClick = { onDismissCheck() }) {
                        Text(stringResource(R.string.common_close))
                    }
                    PluginDiagnostics(check.message)
                }
            }
        }
        if (facts.isNotEmpty()) item(key = "facts") { MarketFactsCard(facts) }
    }
}

@Composable
private fun MarketCompatLine(compat: MarketCompat) {
    val scheme = MaterialTheme.colorScheme
    when (compat) {
        is MarketCompat.Works -> Text(stringResource(R.string.market_compat_works), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
        MarketCompat.Allowed -> MarketNote(stringResource(R.string.market_compat_allowed))
        is MarketCompat.Needs -> {
            val needs = compat.requirement?.let(::technicalDisplay)
            val runtime = compat.runtime?.let(::technicalDisplay)
            val text = when {
                needs != null && runtime != null -> stringResource(R.string.market_compat_needs, needs, runtime)
                needs != null -> stringResource(R.string.market_compat_needs_short, needs)
                else -> stringResource(R.string.market_state_needs_newer)
            }
            MarketNote(text)
        }
    }
}

@Composable
private fun MarketInstalledLine(installation: MarketInstallation, listed: String?) {
    val text = when (installation.status) {
        MarketInstallStatus.PROVIDED -> stringResource(R.string.market_provided_line)
        MarketInstallStatus.UPDATE_AVAILABLE, MarketInstallStatus.DIFFERENT_VERSION -> {
            val installed = installation.installedVersion
            if (installed != null && listed != null) {
                stringResource(R.string.market_versions_line, technicalDisplay(installed), technicalDisplay(listed))
            } else {
                null
            }
        }
        else -> null
    } ?: return
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** A check that did not clear the install: what the harness found, in its own words under "Technical details". */
@Composable
private fun MarketCheckCard(problem: MarketCheckState.Problem, onDismiss: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val message = marketCheckProblem(problem.check) ?: return
    val details = marketCheckDetails(problem.check)
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = scheme.errorContainer, contentColor = scheme.onErrorContainer),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                if (problem.check is com.labteto.dshmobile.core.market.MarketCheck.Mismatch) {
                    stringResource(message, technicalDisplay(problem.check.name.orEmpty()), technicalDisplay(problem.check.version.orEmpty()))
                } else {
                    stringResource(message)
                },
                color = scheme.error,
                style = MaterialTheme.typography.bodyMedium,
            )
            OutlinedButton(onClick = { onDismiss() }) {
                Text(stringResource(R.string.common_close))
            }
            PluginDiagnostics(details?.let(::technicalDisplay))
        }
    }
}

private fun formatMarketDate(seconds: Long, locale: Locale): String =
    runCatching { DateFormat.getDateInstance(DateFormat.MEDIUM, locale).format(Date(seconds * 1000)) }.getOrDefault("")

// ---- The confirmation, beside the exact package ----

/**
 * What the Plugins page's confirmation adds for an install that comes from a market: what it is called and who
 * publishes it, which registry answers when the market named none, and the one-line warning.
 */
@Composable
internal fun MarketConfirmNotes(note: MarketInstallNote, registryNamed: Boolean, defaultRegistry: String?) {
    val scheme = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(technicalDisplay("${note.title} · ${note.version}"), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurface)
        note.publisher?.let { Text(stringResource(R.string.market_line_publisher, technicalDisplay(it)), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant) }
        note.market?.let { Text(stringResource(R.string.market_line_market, technicalDisplay(it)), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant) }
        val git = note.git
        if (git != null) {
            Text(stringResource(R.string.market_line_repository, technicalDisplay(git.url)), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
            Text(stringResource(R.string.market_line_commit, technicalDisplay(git.commit)), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
        } else if (!registryNamed) {
            Text(
                if (defaultRegistry != null) stringResource(R.string.market_line_registry, technicalDisplay(defaultRegistry)) else stringResource(R.string.market_line_registry_own),
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
        }
        if (note.exempted) MarketNote(stringResource(R.string.market_compat_allowed))
        if (note.unverified) MarketNote(stringResource(R.string.market_unverified))
    }
}

// ---- The market sources ----

/**
 * The markets the harness reads. Adding or removing a market is the harness's own setting.
 */
@Composable
internal fun PluginMarketSourcesPage(
    browser: PluginMarketBrowser,
    languages: List<String>,
    onClose: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val sources = browser.sources.orEmpty()
    var url by remember { mutableStateOf("") }
    var submitted by remember { mutableStateOf(false) }
    LaunchedEffect(browser.saving) {
        if (!browser.saving && submitted) { submitted = false; if (browser.sourceFailure == null) url = "" }
    }
    DisposableEffect(Unit) { onDispose { browser.clearSourceFailure() } }
    LaunchedEffect(Unit) { browser.refreshSources() }
    PluginFormPage(
        title = stringResource(R.string.market_sources_title),
        onClose = onClose,
    ) {
        MarketNote(stringResource(R.string.market_sources_trust))
        sources.forEach { source ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = scheme.surfaceContainerLow),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        technicalDisplay(source.title?.resolve(languages) ?: marketHost(source.url) ?: source.url),
                        style = MaterialTheme.typography.titleSmall,
                        color = scheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(technicalDisplay(source.url), style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace), color = scheme.onSurfaceVariant)
                    browser.sourceProblem(source)?.let { Text(technicalDisplay(it), style = MaterialTheme.typography.bodySmall, color = scheme.error) }
                    val showing = source.url == browser.selectedUrl
                    if (showing) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Icon(Icons.Outlined.Lock, contentDescription = null, modifier = Modifier.size(12.dp), tint = scheme.onSurfaceVariant)
                            Text(stringResource(R.string.market_showing), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                        }
                    } else {
                        OutlinedButton(
                            onClick = { browser.select(source.url); onClose() },
                            enabled = !browser.saving,
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Text(stringResource(R.string.market_show))
                        }
                    }
                    TextButton(
                        onClick = { browser.saveSources(sources.map { it.url }.filter { it != source.url }) },
                        enabled = !browser.saving,
                    ) {
                        Text(stringResource(R.string.common_remove), color = scheme.error)
                    }
                }
            }
        }
        OutlinedTextField(
            value = url,
            onValueChange = { url = it; browser.clearSourceFailure() },
            modifier = Modifier.fillMaxWidth(),
            enabled = !browser.saving,
            singleLine = true,
            label = { Text(stringResource(R.string.market_source_url)) },
            textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
        )
        browser.sourceFailure?.let { Text(stringResource(marketSourceFailureText(it)), style = MaterialTheme.typography.bodySmall, color = scheme.error) }
        Button(
            onClick = { submitted = true; browser.saveSources(sources.map { it.url } + url.trim(), select = url.trim()) },
            enabled = !browser.saving && url.isNotBlank(),
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        ) {
            Text(stringResource(R.string.market_source_add), textAlign = TextAlign.Center)
        }
        if (browser.saving) LinearProgressIndicator(Modifier.fillMaxWidth())
    }
}
