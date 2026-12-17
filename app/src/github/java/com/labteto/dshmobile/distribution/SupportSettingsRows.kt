package com.labteto.dshmobile.distribution

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import com.labteto.dshmobile.R
import com.labteto.dshmobile.ui.components.DsRowItem

private const val SPONSOR_URL = "https://github.com/wenxiangL521/DSH-Mobile"

/**
 * Settings, About: a link to the project's own GitHub repository from this distribution.
 * No billing here; the Google Play distribution has a tip jar in the same place.
 */
@Composable
fun SupportSettingsRows() {
    val uriHandler = LocalUriHandler.current
    DsRowItem(
        title = stringResource(R.string.support_sponsor_row),
        showChevron = true,
        onClick = { runCatching { uriHandler.openUri(SPONSOR_URL) } },
    )
}
