package com.labteto.dshmobile.ui.addons

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.labteto.dshmobile.R
import com.labteto.dshmobile.ui.components.rememberDsHaptics

/** Test tag on the Details card's switch row. */
internal const val UI_ADDONS_HERE_TAG = "ui-addons-here"

@Composable
internal fun UiAddonsHereCard(sessionId: String?) {
    val host = LocalUiAddonsHost.current ?: return
    val offered by host.offered.collectAsStateWithLifecycle()
    val hiddenKeys by host.hiddenKeys.collectAsStateWithLifecycle()
    if (!offered || sessionId == null) return
    val shown = remember(hiddenKeys, sessionId) { !host.hiddenIn(sessionId) }
    val scheme = MaterialTheme.colorScheme
    val haptics = rememberDsHaptics()
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = scheme.surfaceContainerLow,
        border = BorderStroke(1.dp, scheme.outlineVariant),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .testTag(UI_ADDONS_HERE_TAG)
                .toggleable(value = shown, role = Role.Switch) {
                    haptics.toggle(it)
                    host.setHiddenIn(sessionId, !it)
                }
                .heightIn(min = 56.dp)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(Icons.Outlined.Extension, contentDescription = null, Modifier.size(20.dp), tint = scheme.onSurfaceVariant)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(stringResource(R.string.ua_here_switch), style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
                Text(stringResource(R.string.ua_here_hint), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
            }
            Switch(checked = shown, onCheckedChange = null)
        }
    }
}
