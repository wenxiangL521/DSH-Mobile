package com.labteto.dshmobile.ui.screens.main

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.labteto.dshmobile.R
import com.labteto.dshmobile.core.usage.BalanceState
import com.labteto.dshmobile.core.usage.LimitHit
import com.labteto.dshmobile.core.usage.LimitKind
import com.labteto.dshmobile.core.usage.appliesTo
import com.labteto.dshmobile.core.usage.UsageSnapshot
import com.labteto.dshmobile.core.usage.compactCount
import com.labteto.dshmobile.core.usage.localizedNumber
import com.labteto.dshmobile.core.usage.percentText
import com.labteto.dshmobile.core.usage.resetClock
import com.labteto.dshmobile.core.usage.usageFooter
import com.labteto.dshmobile.core.usage.walletText
import com.labteto.dshmobile.core.wire.dto.TokenUsageView
import com.labteto.dshmobile.data.SessionStore
import com.labteto.dshmobile.ui.components.FeatherIcons
import com.labteto.dshmobile.ui.components.StateDot
import com.labteto.dshmobile.ui.components.StateDotState
import kotlinx.coroutines.delay
import java.text.DateFormat
import java.util.Date

/** Visible-only local clock; repository coalesces the card and footer's simultaneous refreshes. */
@Composable internal fun rememberQuotaClock(store: SessionStore, identity: Any?, includeAll: Boolean = false): Long {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(store, lifecycle, identity, includeAll) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) { store.refreshQuota(includeAll); now = System.currentTimeMillis(); delay(60_000) }
        }
    }
    return now
}

/** What the composer footer says about usage, kept to a few words; empty when there is nothing to add. */
@Composable internal fun usageFooterText(snapshot: UsageSnapshot, provider: String?, limit: LimitHit?, now: Long): String {
    limit.appliesTo(provider)?.let { return stringResource(if (it.kind == LimitKind.QUOTA) R.string.quota_limit_short else R.string.quota_rate_short) }
    val labels = quotaLabels()
    val windows = usageFooter(snapshot.rows.firstOrNull { it.provider == provider }, now, false, labels)
    if (windows.isNotEmpty()) return windows
    return (snapshot.balance as? BalanceState.Ready)?.let { usageFooter(it.row, now, false, labels) }.orEmpty()
}

@Composable fun UsageCard(
    snapshot: UsageSnapshot,
    provider: String?,
    now: Long,
    route: String? = null,
    tokens: TokenUsageView? = null,
    limit: LimitHit? = null,
    onExpanded: (Boolean) -> Unit = {},
    onRefresh: () -> Unit,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(expanded) { onExpanded(expanded) }
    val scheme = MaterialTheme.colorScheme
    val labels = quotaLabels()
    val locale = appLocale()
    val balance = snapshot.balance
    val rows = snapshot.rows.filter { it.windows.isNotEmpty() && (expanded || it.provider == provider) }.sortedBy { it.provider != provider }
    val canRefresh = snapshot.subscriptions == true || balance != BalanceState.Hidden
    Card(
        modifier = Modifier.fillMaxWidth().testTag("quota-card"),
        shape = MaterialTheme.shapes.medium,
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(FeatherIcons.Activity, contentDescription = null, modifier = Modifier.size(18.dp), tint = scheme.onSurfaceVariant)
                Spacer(Modifier.width(12.dp))
                Text(stringResource(R.string.quota_title), style = MaterialTheme.typography.titleMedium, color = scheme.onSurface, modifier = Modifier.weight(1f))
                if (canRefresh) {
                    IconButton(
                        onClick = onRefresh,
                        enabled = !snapshot.loading,
                        modifier = Modifier.size(40.dp).testTag("quota-refresh"),
                    ) {
                        Icon(
                            FeatherIcons.RefreshCw,
                            contentDescription = stringResource(if (snapshot.loading) R.string.quota_checking else R.string.quota_refresh),
                            modifier = Modifier.size(18.dp),
                            tint = scheme.onSurfaceVariant,
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.testTag("usage-session")) {
                Text(
                    route ?: stringResource(R.string.quota_session_title),
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (tokens != null && tokens.inputTokens + tokens.outputTokens > 0) {
                    UsageLine(stringResource(R.string.quota_tokens_input), compactCount(tokens.inputTokens, labels), "usage-input")
                    UsageLine(stringResource(R.string.quota_tokens_output), compactCount(tokens.outputTokens, labels), "usage-output")
                    if (tokens.cacheReadTokens > 0) tokens.cacheHitRatio?.let {
                        UsageLine(stringResource(R.string.quota_tokens_cache), percentText((it * 100).toInt(), labels), "usage-cache")
                    }
                    UsageLine(stringResource(R.string.quota_tokens_total), compactCount(tokens.inputTokens + tokens.outputTokens, labels), "usage-total")
                } else {
                    Text(
                        stringResource(R.string.quota_session_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                        modifier = Modifier.testTag("usage-empty"),
                    )
                }
            }

            limit.appliesTo(provider)?.let { hit ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(top = 8.dp).testTag("usage-limit"),
                ) {
                    StateDot(if (hit.kind == LimitKind.QUOTA) StateDotState.Error else StateDotState.Warning, size = 8.dp)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        stringResource(if (hit.kind == LimitKind.QUOTA) R.string.quota_limit_reached else R.string.quota_rate_limited),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (hit.kind == LimitKind.QUOTA) scheme.error else scheme.onSurface,
                    )
                }
            }

            when (balance) {
                BalanceState.Hidden -> Unit
                BalanceState.Failed -> Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(top = 8.dp).testTag("usage-balance-failed"),
                ) {
                    Text(stringResource(R.string.quota_balance_title), style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                    Text(stringResource(R.string.quota_balance_failed), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                }
                is BalanceState.Ready -> Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(top = 8.dp).testTag("usage-balance"),
                ) {
                    val estimator = rememberBalanceEstimator(labels)
                    Text(stringResource(R.string.quota_balance_title), style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                    Text(
                        estimator.withEstimate(balance.row.wallets.joinToString(" · ") { walletText(it, labels) }, balance.row.wallets),
                        style = MaterialTheme.typography.titleMedium,
                        color = scheme.onSurface,
                        modifier = Modifier.testTag("usage-balance-main"),
                    )
                    balance.row.bonusWallets.forEach {
                        Text(
                            stringResource(R.string.quota_balance_bonus, estimator.withEstimate(walletText(it, labels), listOf(it))),
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                    balance.row.sampledAt?.let {
                        val updated = stringResource(R.string.quota_updated, DateFormat.getTimeInstance(DateFormat.SHORT, locale).format(Date(it)))
                        Text(
                            if (now - it > 300_000) updated + " · " + stringResource(R.string.quota_stale) else updated,
                            style = MaterialTheme.typography.labelSmall,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                }
            }

            rows.forEachIndexed { rowIndex, row ->
                Text(
                    row.provider,
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp),
                )
                row.windows.forEachIndexed { windowIndex, window ->
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(vertical = 2.dp)) {
                        val label = window.scope ?: when (window.kind) {
                            "session" -> stringResource(R.string.quota_short)
                            "weekly" -> stringResource(R.string.quota_week)
                            else -> stringResource(R.string.quota_other)
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth().testTag("quota-window-$rowIndex-$windowIndex"),
                        ) {
                            Text(label, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                            Spacer(Modifier.width(12.dp))
                            Text(
                                localizedNumber("${window.percent}%", labels),
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace),
                                color = scheme.onSurface,
                            )
                        }
                        val ratio = (window.percent / 100f).coerceIn(0f, 1f)
                        val remaining = stringResource(R.string.quota_remaining_percent, localizedNumber("${window.percent}%", labels))
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(CircleShape)
                                .background(scheme.surfaceContainerHighest)
                                .testTag("quota-bar-$rowIndex-$windowIndex")
                                .semantics {
                                    contentDescription = "$label · $remaining"
                                    progressBarRangeInfo = ProgressBarRangeInfo(ratio, 0f..1f)
                                },
                        ) {
                            Box(Modifier.fillMaxWidth(ratio).fillMaxHeight().background(scheme.primary))
                        }
                        window.resetsAt?.let { reset ->
                            val clock = resetClock(reset, now, false, labels)
                            val absolute = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT, locale).format(Date(reset))
                            Text(
                                stringResource(R.string.quota_reset, listOf(clock, absolute).filter { it.isNotEmpty() }.joinToString(" · ")),
                                style = MaterialTheme.typography.labelSmall,
                                color = scheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                val metadata = buildList {
                    row.sampledAt?.let { add(stringResource(R.string.quota_updated, DateFormat.getTimeInstance(DateFormat.SHORT, locale).format(Date(it)))) }
                    snapshot.checkedAt?.let { add(stringResource(R.string.quota_checked, DateFormat.getTimeInstance(DateFormat.SHORT, locale).format(Date(it)))) }
                }
                if (metadata.isNotEmpty()) Text(metadata.joinToString(" · "), style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                if (row.stale || row.sampledAt?.let { now - it > 300_000 } == true) Text(stringResource(R.string.quota_stale), style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
            }
            if (snapshot.subscriptions == true) {
                TextButton(
                    onClick = { expanded = !expanded },
                    contentPadding = PaddingValues(horizontal = 0.dp, vertical = 0.dp),
                    modifier = Modifier.testTag("quota-all"),
                ) {
                    Text(stringResource(if (expanded) R.string.quota_current else R.string.quota_all), style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable private fun UsageLine(label: String, value: String, tag: String) {
    val scheme = MaterialTheme.colorScheme
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().testTag(tag).semantics(mergeDescendants = true) {},
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(12.dp))
        Text(
            value,
            style = MaterialTheme.typography.labelMedium.copy(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace),
            color = scheme.onSurface,
        )
    }
}
