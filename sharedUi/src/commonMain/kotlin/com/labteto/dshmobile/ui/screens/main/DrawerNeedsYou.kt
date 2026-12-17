package com.labteto.dshmobile.ui.screens.main

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.labteto.dshmobile.data.SessionRow
import com.labteto.dshmobile.shared.resources.Res
import com.labteto.dshmobile.shared.resources.chatlist_needs_action
import com.labteto.dshmobile.shared.resources.ux_b_collapsed
import com.labteto.dshmobile.shared.resources.ux_b_expanded
import com.labteto.dshmobile.ui.components.DsIcons
import com.labteto.dshmobile.ui.components.MascotMark
import com.labteto.dshmobile.ui.components.MascotState
import org.jetbrains.compose.resources.stringResource

/**
 * How tall a drawer must be, in dp at the normal text size, to keep its header and the needs-you card
 * in the column above the list.
 */
internal val ShortDrawerHeight = 500.dp

/**
 * Whether the drawer is too short to keep its header in the column above the list. A short drawer
 * pins only the brand row (the gear and the harness), makes the title row, the filters, the search field
 * and the needs-you card (as a [NeedsYouStrip], which opens the card on request) the list's own first
 * items, so they scroll away, and trims a few spacers.
 */
internal fun drawerIsShort(height: Dp, fontScale: Float): Boolean =
    height / fontScale.coerceAtLeast(1f) < ShortDrawerHeight

/**
 * The needs-you card of a drawer that is too short for it: one line of mascot, label and the
 * session's title, 48dp tall whatever the card would have held.
 */
@Composable
fun NeedsYouStrip(session: SessionRow, open: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val state = stringResource(if (open) Res.string.ux_b_expanded else Res.string.ux_b_collapsed)
    val rotation by animateFloatAsState(
        targetValue = if (open) 90f else 0f,
        animationSpec = tween(180),
        label = "needsYouStrip",
    )
    val shape = RoundedCornerShape(18.dp)
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = shape,
        color = scheme.surfaceBright,
        contentColor = scheme.onSurface,
        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.55f)),
    ) {
        Row(
            modifier = Modifier
                .clip(shape)
                .clickable(role = Role.Button, onClick = onToggle)
                .semantics(mergeDescendants = true) { stateDescription = state }
                .heightIn(min = 48.dp)
                .padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                Modifier.size(32.dp).clip(CircleShape).background(scheme.tertiaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                MascotMark(state = MascotState.NeedsYou, size = 20.dp)
            }
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(Res.string.chatlist_needs_action).uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.error,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    displaySessionTitle(session),
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(
                DsIcons.ChevronRight,
                contentDescription = null,
                tint = scheme.onSurfaceVariant,
                modifier = Modifier
                    .size(16.dp)
                    .graphicsLayer { rotationZ = rotation },
            )
        }
    }
}

/**
 * Lays [this] out and keeps it composed, but places nothing while [hidden]: it draws nothing, takes no
 * touch and is not in the accessibility tree, and keeps all of its state.
 */
internal fun Modifier.notPlacedWhen(hidden: Boolean): Modifier =
    if (!hidden) {
        this
    } else {
        layout { measurable, constraints ->
            val placeable = measurable.measure(constraints)
            layout(placeable.width, placeable.height) {}
        }
    }
