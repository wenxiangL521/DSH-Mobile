@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
)

package com.labteto.dshmobile.ui.screens.main

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.labteto.dshmobile.connection.ConnectionPhase
import com.labteto.dshmobile.shared.resources.Res
import com.labteto.dshmobile.shared.resources.common_offline
import com.labteto.dshmobile.shared.resources.settings_title
import com.labteto.dshmobile.ui.components.DsIcons
import com.labteto.dshmobile.ui.components.MascotMark
import com.labteto.dshmobile.ui.components.MascotState
import org.jetbrains.compose.resources.stringResource

/** The minimum touch target, as Material 3 defines it. */
internal val ShellTouchTarget = 48.dp

/** How wide the harness pill may grow. */
internal val HarnessPillMaxWidth = 168.dp

/** What the pill draws around its label: 12dp of padding a side, a 7dp dot and the 6dp gaps (and the caret's 14dp when it opens Settings). */
internal val HarnessPillPadding = 12.dp
internal val HarnessPillDot = 7.dp
internal val HarnessPillGap = 6.dp
internal val HarnessPillCaret = 14.dp

/** The mascot beside the wordmark. */
internal val BrandMark = 30.dp

/** A tonal icon button in the M3 Expressive shape language, shared by the shell chrome. */
@Composable
internal fun ExpressiveTonalIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerHighest,
    contentColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    content: @Composable () -> Unit,
) {
    FilledTonalIconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier,
        shapes = IconButtonDefaults.shapes(
            shape = IconButtonDefaults.smallRoundShape,
            pressedShape = IconButtonDefaults.smallPressedShape,
        ),
        colors = IconButtonDefaults.filledTonalIconButtonColors(
            containerColor = containerColor,
            contentColor = contentColor,
        ),
    ) { content() }
}

/**
 * One expressive pill chip/button: a tonal capsule drawn inside a full 48dp touch target, with a
 * rounded ripple, press scale and optional selected semantics for filter pills.
 */
@Composable
internal fun ExpressivePill(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean? = null,
    enabled: Boolean = true,
    role: Role = Role.Button,
    containerColor: Color = MaterialTheme.colorScheme.surfaceBright,
    contentColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    borderColor: Color? = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
    leadingIcon: (@Composable () -> Unit)? = null,
    content: @Composable RowScope.() -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.96f else 1f,
        animationSpec = tween(120),
        label = "pillPressScale",
    )
    val shape = CircleShape
    val clickModifier = if (selected != null) {
        Modifier.selectable(
            selected = selected,
            interactionSource = interaction,
            indication = LocalIndication.current,
            enabled = enabled,
            role = role,
            onClick = onClick,
        )
    } else {
        Modifier.clickable(
            interactionSource = interaction,
            indication = LocalIndication.current,
            enabled = enabled,
            role = role,
            onClick = onClick,
        )
    }
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .then(clickModifier),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = shape,
            color = containerColor,
            contentColor = contentColor,
            border = borderColor?.let { BorderStroke(1.dp, it) },
        ) {
            Row(
                modifier = Modifier.heightIn(min = 36.dp).padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                leadingIcon?.invoke()
                content()
            }
        }
    }
}

/**
 * How wide the harness pill wants to be for a label that measures [label] wide: the label plus
 * everything drawn around it, never more than [HarnessPillMaxWidth] and never less than a touch target.
 */
internal fun harnessPillNaturalWidth(label: Dp, hasCaret: Boolean): Dp {
    val caret = if (hasCaret) HarnessPillGap + HarnessPillCaret else 0.dp
    val wanted = HarnessPillPadding * 2 + HarnessPillDot + HarnessPillGap + label + caret
    return wanted.coerceIn(ShellTouchTarget, HarnessPillMaxWidth)
}

/**
 * Whether the "DSH" wordmark has room on the brand row beside the mascot, the harness pill (at
 * [pill]) and the Settings action ([actionWidth], 0 when there is none), with [gap] between them.
 *
 * The wordmark is the first thing to give way: the mascot already names the app, the pill carries
 * the host's name and its state, and the gear is the only way into Settings from here.
 */
internal fun brandShowsWordmark(rowWidth: Dp, wordmark: Dp, pill: Dp, gap: Dp, actionWidth: Dp): Boolean {
    val action = if (actionWidth > 0.dp) gap + actionWidth else 0.dp
    return BrandMark + gap + wordmark + gap + pill + action <= rowWidth
}

/** The harness pill's words: the host's name, or "Offline" when it is not connected. */
@Composable
internal fun harnessPillLabel(name: String, phase: ConnectionPhase): String =
    if (phase == ConnectionPhase.DISCONNECTED) stringResource(Res.string.common_offline) else name

/**
 * The top row of the drawer: the mascot and "DSH", the connected harness, and the Settings gear.
 *
 * The gear is laid out before anything else, so it keeps its 48dp target at the row's end whatever the
 * pane's width and the text size are. The pill takes whatever is left and shortens its label with an
 * ellipsis, and the wordmark drops out first when it would squeeze the pill ([brandShowsWordmark]).
 *
 * [onPill] and [onSettings] are null where the platform has no Settings to open: the pill then only
 * reports, and there is no gear.
 */
@Composable
fun DrawerBrandRow(
    hostName: String,
    phase: ConnectionPhase,
    onPill: (() -> Unit)?,
    onSettings: (() -> Unit)?,
    modifier: Modifier = Modifier,
    pinControl: (@Composable () -> Unit)? = null,
    /** False draws the wordmark alone: the drawer's status row already names the harness. */
    showHarness: Boolean = true,
) {
    val scheme = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    val wordmarkStyle = typography.titleLargeEmphasized
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val label = harnessPillLabel(hostName, phase)
    val wordmarkStart = 2.dp
    val gap = 4.dp
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val showWordmark = if (!showHarness) true else remember(maxWidth, label, onPill != null, onSettings != null, pinControl != null, density.density, density.fontScale, measurer) {
            fun widthOf(text: String, style: TextStyle): Dp = with(density) {
                measurer.measure(text, style, softWrap = false, maxLines = 1).size.width.toDp()
            }
            val pinnedAction = if (pinControl != null) gap + ShellTouchTarget else 0.dp
            brandShowsWordmark(
                rowWidth = maxWidth,
                wordmark = widthOf("DSH", wordmarkStyle) + wordmarkStart,
                pill = harnessPillNaturalWidth(widthOf(label, typography.labelLarge), hasCaret = onPill != null),
                gap = gap,
                actionWidth = pinnedAction + (if (onSettings != null) ShellTouchTarget else 0.dp),
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(gap),
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(gap),
            ) {
                MascotMark(state = MascotState.Idle, size = BrandMark)
                if (showWordmark) {
                    Text(
                        "DSH",
                        style = wordmarkStyle,
                        color = scheme.onSurface,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(start = wordmarkStart),
                    )
                }
                // The pill is pushed to the end of what is left and shrinks to it.
                if (showHarness) {
                    Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                        HarnessPill(name = hostName, phase = phase, onClick = onPill)
                    }
                } else {
                    Spacer(Modifier.weight(1f))
                }
            }
            pinControl?.invoke()
            if (onSettings != null) {
                ExpressiveTonalIconButton(onClick = onSettings) {
                    Icon(
                        DsIcons.SettingsOutlined,
                        contentDescription = stringResource(Res.string.settings_title),
                        tint = scheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/** The harness status pill: a tonal Material 3 surface with the connection dot, host label and caret. */
@Composable
internal fun HarnessPill(name: String, phase: ConnectionPhase, onClick: (() -> Unit)?) {
    val scheme = MaterialTheme.colorScheme
    val dot = when (phase) {
        ConnectionPhase.CONNECTED -> scheme.primary
        ConnectionPhase.CONNECTING, ConnectionPhase.RECONNECTING -> scheme.tertiary
        ConnectionPhase.DISCONNECTED -> scheme.outline
    }
    val label = harnessPillLabel(name, phase)
    val content: @Composable () -> Unit = {
        Row(
            modifier = Modifier.padding(horizontal = HarnessPillPadding, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(HarnessPillGap),
        ) {
            Box(
                Modifier
                    .size(HarnessPillDot)
                    .clip(CircleShape)
                    .then(Modifier.background(dot)),
            )
            Text(
                label,
                style = MaterialTheme.typography.labelLarge,
                color = scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (onClick != null) {
                Icon(
                    DsIcons.KeyboardArrowDown,
                    contentDescription = null,
                    tint = scheme.onSurfaceVariant,
                    modifier = Modifier.size(HarnessPillCaret),
                )
            }
        }
    }
    if (onClick != null) {
        Surface(
            onClick = onClick,
            modifier = Modifier
                .widthIn(max = HarnessPillMaxWidth)
                .minimumInteractiveComponentSize(),
            shape = CircleShape,
            color = scheme.surfaceBright,
            contentColor = scheme.onSurface,
            border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.55f)),
        ) { content() }
    } else {
        Surface(
            modifier = Modifier
                .widthIn(max = HarnessPillMaxWidth)
                .heightIn(min = 40.dp),
            shape = CircleShape,
            color = scheme.surfaceBright,
            contentColor = scheme.onSurface,
            border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.55f)),
        ) { content() }
    }
}
