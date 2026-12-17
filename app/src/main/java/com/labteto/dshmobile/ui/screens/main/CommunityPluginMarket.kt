package com.labteto.dshmobile.ui.screens.main

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.labteto.dshmobile.R
import com.labteto.dshmobile.core.wire.dto.localizedPluginText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * App-side browser for the community DSH plugin markets (DSH Market Pro, dshfind).
 *
 * This does not depend on the host's experimental pluginMarket bundle: the app fetches a format-1
 * market index itself, so the marketplace stays usable on hosts that only have pluginManager.
 * Installing an entry still goes through the connected host's pluginManager via the normal
 * confirmation/install flow.
 */
internal data class CommunityMarketEntry(
    val name: String,
    val title: JsonElement?,
    val description: JsonElement?,
    val author: String?,
    val version: String,
    val spec: String,
    val registry: String?,
    val homepage: String?,
    val repository: String?,
)

private data class CommunityMarketSource(val label: String, val urls: List<String>)

private val COMMUNITY_MARKET_SOURCES = listOf(
    CommunityMarketSource(
        label = "DSH Market Pro",
        urls = listOf(
            "https://dsh-market-pro.com/index.json",
            "https://fastly.jsdelivr.net/gh/bruc3van/awesome-dsh-plugin-pro@main/data/dsh-market-index.json",
            "https://cdn.jsdelivr.net/gh/bruc3van/awesome-dsh-plugin-pro@main/data/dsh-market-index.json",
            "https://bruc3van.com/dsh-plugins/index.json",
        ),
    ),
    CommunityMarketSource(
        label = "dshfind",
        urls = listOf("https://api.dshfind.com/market/dsh-index.json"),
    ),
)

internal class CommunityPluginMarketBrowser(private val scope: CoroutineScope) {
    var loading by mutableStateOf(false)
        private set
    var loaded by mutableStateOf(false)
        private set
    var failed by mutableStateOf(false)
        private set
    var entries by mutableStateOf<List<CommunityMarketEntry>>(emptyList())
        private set
    var source by mutableStateOf<String?>(null)
        private set
    private var job: Job? = null

    fun ensureLoaded() {
        if (!loaded && !loading) load()
    }

    fun refresh() {
        if (!loading) load()
    }

    private fun load() {
        job?.cancel()
        job = scope.launch {
            loading = true
            failed = false
            val result = withContext(Dispatchers.IO) {
                try {
                    fetchCommunityMarket()
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (_: Exception) {
                    null
                }
            }
            if (result != null) {
                entries = result.second
                source = result.first
                failed = false
                loaded = true
            } else {
                failed = true
                loaded = true
            }
            loading = false
        }
    }
}

private fun fetchCommunityMarket(): Pair<String, List<CommunityMarketEntry>> {
    var last: Exception? = null
    for (source in COMMUNITY_MARKET_SOURCES) {
        for (url in source.urls) {
            try {
                val body = httpGet(url)
                val root = Json.parseToJsonElement(body).jsonObject
                val plugins = root["plugins"] as? JsonArray ?: continue
                val entries = plugins.mapNotNull(::parseCommunityEntry)
                return source.label to entries
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (e: Exception) {
                last = e
            }
        }
    }
    throw last ?: IllegalStateException("No plugin market index could be read")
}

private fun httpGet(url: String): String {
    val connection = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 15_000
        readTimeout = 30_000
        instanceFollowRedirects = true
        setRequestProperty("Accept", "application/json")
        setRequestProperty("Accept-Encoding", "identity")
        setRequestProperty("User-Agent", "DSH-Mobile")
    }
    try {
        val code = connection.responseCode
        if (code !in 200..299) throw IllegalStateException("HTTP " + code)
        val input = connection.inputStream
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            if (output.size() + read > 16 * 1024 * 1024) throw IllegalStateException("Plugin market index too large")
            output.write(buffer, 0, read)
        }
        return output.toString("UTF-8")
    } finally {
        connection.disconnect()
    }
}

private fun stringValue(obj: JsonObject, key: String): String? {
    val value = obj[key] as? JsonPrimitive ?: return null
    if (!value.isString) return null
    return value.content.trim().takeIf { it.isNotEmpty() }
}

private fun parseCommunityEntry(element: JsonElement): CommunityMarketEntry? {
    val obj = element as? JsonObject ?: return null
    val name = stringValue(obj, "name") ?: return null
    val versions = obj["versions"] as? JsonArray ?: return null
    val latest = versions.firstOrNull() as? JsonObject ?: return null
    val version = stringValue(latest, "version") ?: return null
    val source = latest["source"] as? JsonObject
    val registry = source?.let { stringValue(it, "registry") }
    val gitUrl = source?.let { stringValue(it, "url") }
    val commit = source?.let { stringValue(it, "commit") }
    val path = source?.let { stringValue(it, "path") }
    val spec = if (gitUrl != null && commit != null) {
        val base = if (gitUrl.endsWith(".git")) gitUrl else gitUrl + ".git"
        "git+" + base + "#" + commit + (path?.let { "&path:/" + it } ?: "")
    } else {
        name + "@" + version
    }
    return CommunityMarketEntry(
        name = name,
        title = obj["title"],
        description = obj["description"],
        author = stringValue(obj, "author"),
        version = version,
        spec = spec,
        registry = registry,
        homepage = stringValue(obj, "homepage"),
        repository = stringValue(obj, "repositoryUrl") ?: stringValue(obj, "repository"),
    )
}

internal fun CommunityMarketEntry.displayTitle(languages: List<String>): String =
    localizedPluginText(title, languages) ?: name

internal fun CommunityMarketEntry.displaySummary(languages: List<String>): String? =
    localizedPluginText(description, languages)

private fun CommunityMarketEntry.matches(query: String, languages: List<String>): Boolean {
    val terms = query.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (terms.isEmpty()) return true
    val hay = listOf(name, displayTitle(languages), displaySummary(languages).orEmpty(), author.orEmpty()).joinToString(" ").lowercase()
    return terms.all { hay.contains(it) }
}

internal fun LazyListScope.communityMarketItems(
    browser: CommunityPluginMarketBrowser,
    languages: List<String>,
    query: String,
    onInstall: (CommunityMarketEntry) -> Unit,
) {
    if (!browser.loaded) {
        item(key = "community-loading") {
            Box(
                modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }
        }
        return
    }
    if (browser.failed && browser.entries.isEmpty()) {
        item(key = "community-failure") {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        stringResource(R.string.community_market_failed),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                    )
                    Button(
                        onClick = browser::refresh,
                        shape = RoundedCornerShape(22.dp),
                    ) {
                        Text(stringResource(R.string.common_retry))
                    }
                }
            }
        }
        return
    }
    val shown = browser.entries.filter { it.matches(query, languages) }
    if (shown.isEmpty()) {
        item(key = "community-empty") {
            Text(
                stringResource(R.string.community_market_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp),
            )
        }
        return
    }
    items(shown, key = { "community:" + it.name }) { entry ->
        CommunityMarketCard(entry = entry, languages = languages, onInstall = { onInstall(entry) })
    }
}

@Composable
private fun CommunityMarketCard(
    entry: CommunityMarketEntry,
    languages: List<String>,
    onInstall: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = scheme.surfaceContainerLowest),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                entry.displayTitle(languages),
                style = MaterialTheme.typography.titleMedium,
                color = scheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                entry.name + " · " + entry.version,
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                color = scheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            entry.displaySummary(languages)?.let { summary ->
                Text(
                    summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            entry.author?.let { author ->
                Text(
                    author,
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                FilledTonalButton(
                    onClick = onInstall,
                    shape = RoundedCornerShape(22.dp),
                ) {
                    Text(stringResource(R.string.community_market_install))
                }
            }
        }
    }
}
