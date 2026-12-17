package com.labteto.dshmobile.ui.screens.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.labteto.dshmobile.R
import com.labteto.dshmobile.connection.AppSettings
import com.labteto.dshmobile.core.rates.BalanceCurrency
import com.labteto.dshmobile.core.rates.RateSource
import com.labteto.dshmobile.ui.screens.main.appLocale
import com.labteto.dshmobile.ui.screens.main.deviceRegionCurrency
import java.util.Currency
import java.util.Locale

/**
 * The balance currency row: what is picked and the way into [BalanceCurrencySheet]. The choice is
 * stored on this device and read by the usage card's estimate.
 */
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

/**
 * Off, match my region, or one of the currencies, each with its code and its name in the app's
 * language. Picking one stores it and closes the sheet; the page behind shows the pick at once.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BalanceCurrencySheet(selected: String, onSelect: (String) -> Unit, onDismiss: () -> Unit) {
    val locale = appLocale()
    // "EUR · Euro": the region's own currency, so the row says what it would pick.
    val region = remember(locale) {
        deviceRegionCurrency()?.let { code -> code + currencyName(code, locale)?.let { " · $it" }.orEmpty() }
    }
    val uriHandler = LocalUriHandler.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Text(
            text = stringResource(R.string.balance_currency_title),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
        )
        Text(
            text = stringResource(R.string.balance_currency_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
        )
        Column(
            Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState())
                .selectableGroup()
                .testTag("balance-currency-list"),
        ) {
            val pick: (String) -> Unit = { value ->
                // Stored first, then the sheet closes over a page that already shows the pick.
                onSelect(value)
                onDismiss()
            }
            CurrencyOption(BalanceCurrency.OFF, stringResource(R.string.balance_currency_off), null, selected, pick)
            CurrencyOption(
                BalanceCurrency.REGION,
                stringResource(R.string.balance_currency_region),
                region?.let { stringResource(R.string.balance_currency_region_hint, it) }
                    ?: stringResource(R.string.balance_currency_region_none),
                selected,
                pick,
            )
            BalanceCurrency.choices.forEach { code ->
                CurrencyOption(code, code, currencyName(code, locale), selected, pick)
            }
        }
        // Their free terms ask for this link wherever the rates are used.
        TextButton(
            onClick = { runCatching { uriHandler.openUri(RateSource.EXCHANGE_RATE_API.url) } },
            modifier = Modifier
                .padding(horizontal = 8.dp, vertical = 8.dp)
                .testTag("balance-rates-credit"),
        ) {
            Text(stringResource(R.string.balance_rates_credit))
        }
    }
}

/** The currency's name in [locale] (`Euro`, `欧元`, `يورو`), or null for a code this device does not know. */
private fun currencyName(code: String, locale: Locale): String? =
    runCatching { Currency.getInstance(code).getDisplayName(locale) }.getOrNull()?.takeIf { it.isNotBlank() && it != code }

@Composable
private fun CurrencyOption(value: String, title: String, hint: String?, selected: String, onPick: (String) -> Unit) {
    ListItem(
        headlineContent = { Text(title, style = MaterialTheme.typography.bodyLarge) },
        supportingContent = if (hint != null) {
            {
                Text(
                    hint,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            null
        },
        leadingContent = { RadioButton(selected = value == selected, onClick = null) },
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = value == selected, role = Role.RadioButton) { onPick(value) }
            .testTag("balance-currency-$value"),
    )
}
