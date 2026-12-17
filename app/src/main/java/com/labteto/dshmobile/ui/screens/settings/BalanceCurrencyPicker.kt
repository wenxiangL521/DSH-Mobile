package com.labteto.dshmobile.ui.screens.settings

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.padding
import com.labteto.dshmobile.R
import com.labteto.dshmobile.connection.AppSettings
import com.labteto.dshmobile.core.rates.BalanceCurrency
import com.labteto.dshmobile.core.rates.RateSource
import com.labteto.dshmobile.ui.screens.main.appLocale
import com.labteto.dshmobile.ui.screens.main.deviceRegionCurrency
import java.util.Currency
import java.util.Locale

@Composable
internal fun BalanceCurrencyRow(settings: AppSettings, onSelect: (String) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    val current = BalanceCurrency.normalize(settings.balanceCurrency)
    val currentLabel = when (current) {
        BalanceCurrency.OFF -> stringResource(R.string.balance_currency_off)
        BalanceCurrency.REGION -> stringResource(R.string.balance_currency_region)
        else -> current
    }
    SettingsActionRow(
        title = stringResource(R.string.balance_currency_title),
        supporting = currentLabel,
        onClick = { open = true },
        testTag = "settings-balance-currency",
    )
    if (open) {
        BalanceCurrencySheet(selected = current, onSelect = onSelect, onDismiss = { open = false })
    }
}

@Composable
internal fun BalanceCurrencySheet(selected: String, onSelect: (String) -> Unit, onDismiss: () -> Unit) {
    val locale = appLocale()
    val region = remember(locale) {
        deviceRegionCurrency()?.let { code -> code + currencyName(code, locale)?.let { " · $it" }.orEmpty() }
    }
    val uriHandler = LocalUriHandler.current
    val options = buildList {
        add(
            SettingsChoice(
                key = BalanceCurrency.OFF,
                label = stringResource(R.string.balance_currency_off),
                testTag = "balance-currency-${BalanceCurrency.OFF}",
            ),
        )
        add(
            SettingsChoice(
                key = BalanceCurrency.REGION,
                label = stringResource(R.string.balance_currency_region),
                supporting = region?.let { stringResource(R.string.balance_currency_region_hint, it) }
                    ?: stringResource(R.string.balance_currency_region_none),
                testTag = "balance-currency-${BalanceCurrency.REGION}",
            ),
        )
        BalanceCurrency.choices.forEach { code ->
            add(
                SettingsChoice(
                    key = code,
                    label = code,
                    supporting = currencyName(code, locale),
                    testTag = "balance-currency-$code",
                ),
            )
        }
    }
    SettingsOptionSheet(
        title = stringResource(R.string.balance_currency_title),
        hint = stringResource(R.string.balance_currency_hint),
        options = options,
        selectedKey = selected,
        onSelect = onSelect,
        onDismiss = onDismiss,
        listTestTag = "balance-currency-list",
        footer = {
            TextButton(
                onClick = { runCatching { uriHandler.openUri(RateSource.EXCHANGE_RATE_API.url) } },
                modifier = Modifier.padding(vertical = 8.dp).testTag("balance-rates-credit"),
            ) {
                Text(stringResource(R.string.balance_rates_credit), style = MaterialTheme.typography.labelLarge)
            }
        },
    )
}

private fun currencyName(code: String, locale: Locale): String? =
    runCatching { Currency.getInstance(code).getDisplayName(locale) }.getOrNull()?.takeIf { it.isNotBlank() && it != code }
