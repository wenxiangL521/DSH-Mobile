package com.labteto.dshmobile.distribution

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import com.labteto.dshmobile.R
import com.labteto.dshmobile.ui.components.DsIcons

private const val SPONSOR_URL = "https://github.com/wenxiangL521/DSH-Mobile"

/** Settings, About: a link to the project's own GitHub repository from this distribution. */
@Composable
fun SupportSettingsRows() {
    val uriHandler = LocalUriHandler.current
    ListItem(
        headlineContent = { Text(stringResource(R.string.support_sponsor_row)) },
        trailingContent = { Icon(DsIcons.ChevronRight, contentDescription = null) },
        modifier = Modifier.fillMaxWidth().clickable { runCatching { uriHandler.openUri(SPONSOR_URL) } },
    )
}
