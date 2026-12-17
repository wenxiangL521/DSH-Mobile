package com.labteto.dshmobile.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Material 3 icon button with a guaranteed 48dp touch target. Bare buttons are circular with no
 * chrome at rest; [bordered] buttons are a 48dp rounded-square twin of an outlined field.
 */
@Composable
fun DsIconButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    iconSize: Dp = 20.dp,
    fill: Boolean = false,
    bordered: Boolean = false,
    selected: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    val haptics = rememberDsHaptics()
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val isHovered by interactionSource.collectIsHoveredAsState()
    val focusBorder = rememberFocusBorder(interactionSource)

    val scale by animateFloatAsState(
        targetValue = if (isPressed && enabled) 0.97f else 1f,
        label = "iconButtonScale",
    )

    val rest = when {
        bordered -> colors.surfaceContainerLow
        fill -> colors.surfaceContainerHigh
        else -> Color.Transparent
    }
    val background = when {
        !enabled -> rest
        isPressed -> colors.onSurface.copy(alpha = 0.12f)
        isHovered -> colors.onSurface.copy(alpha = 0.08f)
        else -> rest
    }
    val glyph = if (selected) colors.primary else tint

    Surface(
        onClick = {
            haptics.tap()
            onClick()
        },
        modifier = modifier
            .size(48.dp)
            .handCursor(enabled)
            .semantics { role = Role.Button },
        enabled = enabled,
        color = background,
        shape = if (bordered) MaterialTheme.shapes.medium else CircleShape,
        border = focusBorder ?: if (bordered) BorderStroke(1.dp, if (selected) colors.primary else colors.outlineVariant) else null,
        interactionSource = interactionSource,
    ) {
        HoverTooltip(contentDescription, interactionSource) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = contentDescription,
                    tint = if (enabled) glyph else glyph.copy(alpha = 0.4f),
                    modifier = Modifier
                        .requiredSize(iconSize)
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                        },
                )
            }
        }
    }
}
