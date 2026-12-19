package com.labteto.dshmobile.ui.screens.main

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.labteto.dshmobile.shared.resources.Res
import com.labteto.dshmobile.shared.resources.chat_composer_send
import com.labteto.dshmobile.shared.resources.ink_chat_start_task
import com.labteto.dshmobile.ui.components.DsIcons
import org.jetbrains.compose.resources.stringResource
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Surface
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Column
import com.labteto.dshmobile.connection.ConnectionPhase
import com.labteto.dshmobile.shared.resources.chat_context_tools
import com.labteto.dshmobile.shared.resources.common_connected
import com.labteto.dshmobile.shared.resources.common_loading
import com.labteto.dshmobile.shared.resources.common_offline
import com.labteto.dshmobile.shared.resources.settings_title
import com.labteto.dshmobile.ui.components.FeatherIcons

/**
 * The bottom bar: a task starts from here, on this harness. [compact] (a drawer too short for the whole
 * needs-you card, see [drawerIsShort]) trims it to a touch target, which is 8dp the list gets back.
 */
/** The drawer's foot: the harness it is talking to, Tools, and Settings. */
@Composable
internal fun DrawerStatusFooter(
    hostLabel: String,
    phase: ConnectionPhase,
    onOpenTools: () -> Unit,
    onOpenSettings: (() -> Unit)?,
) {
    val scheme = MaterialTheme.colorScheme
    val status = when (phase) {
        ConnectionPhase.CONNECTED -> stringResource(Res.string.common_connected)
        ConnectionPhase.DISCONNECTED -> stringResource(Res.string.common_offline)
        else -> stringResource(Res.string.common_loading)
    }
    val dot = when (phase) {
        ConnectionPhase.CONNECTED -> scheme.primary
        ConnectionPhase.CONNECTING, ConnectionPhase.RECONNECTING -> scheme.tertiary
        ConnectionPhase.DISCONNECTED -> scheme.outline
    }
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp),
        ) {
            Box(
                Modifier.size(40.dp).clip(CircleShape).background(scheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    FeatherIcons.Server,
                    contentDescription = null,
                    tint = scheme.onPrimaryContainer,
                    modifier = Modifier.size(20.dp),
                )
            }
            Column {
                Text(
                    hostLabel,
                    style = MaterialTheme.typography.titleSmall,
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.size(7.dp).clip(CircleShape).background(dot))
                    Text(status, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                }
            }
        }
        ExpressiveTonalIconButton(onClick = onOpenTools) {
            Icon(
                FeatherIcons.Tool,
                contentDescription = stringResource(Res.string.chat_context_tools),
                tint = scheme.onSurfaceVariant,
            )
        }
        if (onOpenSettings != null) {
            Spacer(Modifier.width(8.dp))
            ExpressiveTonalIconButton(onClick = onOpenSettings) {
                Icon(
                    DsIcons.SettingsOutlined,
                    contentDescription = stringResource(Res.string.settings_title),
                    tint = scheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
internal fun StartTaskBar(hostName: String, onClick: () -> Unit, compact: Boolean = false) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = scheme.surfaceBright,
        contentColor = scheme.onSurface,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = if (compact) 48.dp else 56.dp)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp),
        ) {
            Box(
                Modifier.size(40.dp).clip(CircleShape).background(scheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    DsIcons.Add,
                    contentDescription = null,
                    tint = scheme.onPrimaryContainer,
                    modifier = Modifier.size(22.dp),
                )
            }
            Text(
                stringResource(Res.string.ink_chat_start_task, hostName),
                style = MaterialTheme.typography.titleSmall,
                color = scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Icon(
                DsIcons.ArrowUpward,
                contentDescription = stringResource(Res.string.chat_composer_send),
                tint = scheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}