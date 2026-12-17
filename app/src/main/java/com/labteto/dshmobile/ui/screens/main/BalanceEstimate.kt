package com.labteto.dshmobile.ui.screens.main

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextDecoration
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.labteto.dshmobile.R
import com.labteto.dshmobile.connection.AppSettings
import com.labteto.dshmobile.core.rates.BalanceCurrency
import com.labteto.dshmobile.core.rates.RateSource
import com.labteto.dshmobile.core.rates.RateTable
import com.labteto.dshmobile.core.rates.balanceEstimateText
import com.labteto.dshmobile.core.usage.UsageLabels
import com.labteto.dshmobile.core.wire.dto.CurrencyWallet
import com.labteto.dshmobile.rates.ExchangeRateRepository
import com.labteto.dshmobile.ui.SessionStoreEntryPoint
import com.labteto.dshmobile.ui.rememberHostsStore
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.delay
import java.text.DateFormat
import java.util.Date
import java.util.Locale

/**
 * What a card that prints the DeepSeek balance adds after it: ` · ≈ 389.66 CNY`.
 */
@Stable
internal class BalanceEstimator(
    private val target: String?,
    val table: RateTable?,
    private val now: Long,
    private val labels: UsageLabels,
    private val format: String,
) {
    fun text(wallets: List<CurrencyWallet>): String? =
        balanceEstimateText(wallets, target, table, now, labels)
            ?.let { format.format(it).replace(' ', NO_BREAK_SPACE) }

    fun withEstimate(line: String, wallets: List<CurrencyWallet>): String =
        text(wallets)?.let { "$line · $it" } ?: line

    companion object {
        val Off = BalanceEstimator(target = null, table = null, now = 0L, labels = UsageLabels(), format = "≈ %1\$s")
    }
}

internal val LocalBalanceEstimatorOverride = compositionLocalOf<BalanceEstimator?> { null }

private val NO_BREAK_SPACE = Char(0x00A0)

@Composable
internal fun appLocale(): Locale = LocalResources.current.configuration.locales[0]

/** The currency of the device's region, or null when it has none or the locale carries no region. */
internal fun deviceRegionCurrency(): String? = runCatching {
    val locale = android.content.res.Resources.getSystem().configuration.locales[0]
    java.util.Currency.getInstance(locale)?.currencyCode
}.getOrNull()

/** The process-wide rate table, resolved once per composition. */
@Composable
internal fun rememberExchangeRates(): ExchangeRateRepository {
    val context = LocalContext.current.applicationContext
    return remember {
        EntryPointAccessors.fromApplication(context, SessionStoreEntryPoint::class.java).exchangeRates()
    }
}

@Composable
internal fun rememberBalanceEstimator(labels: UsageLabels = quotaLabels()): BalanceEstimator {
    LocalBalanceEstimatorOverride.current?.let { return it }
    val hostsStore = rememberHostsStore()
    val settings by hostsStore.settings.collectAsStateWithLifecycle(initialValue = AppSettings())
    val repository = rememberExchangeRates()
    val target = remember(settings.balanceCurrency) { BalanceCurrency.target(settings.balanceCurrency, deviceRegionCurrency()) }
    val table by repository.table.collectAsStateWithLifecycle()
    LaunchedEffect(target) {
        if (target != null) while (true) {
            repository.refresh()
            delay(REFRESH_CHECK_MS)
        }
    }
    val format = stringResource(R.string.balance_estimate)
    val now = remember(table, target) { System.currentTimeMillis() }
    return remember(target, table, now, labels, format) { BalanceEstimator(target, table, now, labels, format) }
}

private const val REFRESH_CHECK_MS = 60L * 60 * 1000

@Composable
internal fun RatesSourceNote(table: RateTable, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val uriHandler = LocalUriHandler.current
    val locale = appLocale()
    val date = remember(table.asOf, locale) { DateFormat.getDateInstance(DateFormat.MEDIUM, locale).format(Date(table.asOf)) }
    Text(
        stringResource(
            if (table.source == RateSource.EXCHANGE_RATE_API) R.string.balance_rates_source else R.string.balance_rates_source_fallback,
            date,
        ),
        style = MaterialTheme.typography.labelSmall,
        color = scheme.onSurfaceVariant,
        textDecoration = TextDecoration.Underline,
        modifier = modifier.fillMaxWidth().clickable(role = Role.Button) { runCatching { uriHandler.openUri(table.source.url) } },
    )
}
