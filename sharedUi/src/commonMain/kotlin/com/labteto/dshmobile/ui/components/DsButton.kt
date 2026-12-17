package com.labteto.dshmobile.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.labteto.dshmobile.ui.theme.DshTheme

/** Material 3 button variants: filled, filled secondary, filled tertiary, text, outlined and destructive. */
enum class DsButtonVariant { Primary, Info, Attention, Ghost, Outline, Danger }

/** Button sizes: [Normal], [Small] and [Large] (the full-width call to action). */
enum class DsButtonSize { Normal, Small, Large }

/** Material 3 button with press-scale and haptic feedback. */
@Composable
fun DsButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    variant: DsButtonVariant = DsButtonVariant.Primary,
    size: DsButtonSize = DsButtonSize.Normal,
    icon: ImageVector? = null,
    allowWrap: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    val haptics = rememberDsHaptics()
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.97f else 1f,
        label = "buttonScale",
    )
    val (fill, content) = when (variant) {
        DsButtonVariant.Primary -> colors.primary to colors.onPrimary
        DsButtonVariant.Info -> colors.secondary to colors.onSecondary
        DsButtonVariant.Attention -> colors.tertiary to colors.onTertiary
        DsButtonVariant.Ghost -> Color.Transparent to colors.onSurface
        DsButtonVariant.Outline -> Color.Transparent to colors.onSurface
        DsButtonVariant.Danger -> Color.Transparent to colors.error
    }
    val background = when {
        !enabled -> when (variant) {
            DsButtonVariant.Ghost, DsButtonVariant.Outline, DsButtonVariant.Danger -> Color.Transparent
            else -> fill.copy(alpha = 0.38f)
        }
        else -> fill
    }
    val contentColor = if (enabled) content else content.copy(alpha = 0.38f)
    val border = when (variant) {
        DsButtonVariant.Outline -> BorderStroke(1.dp, colors.outline)
        DsButtonVariant.Danger -> BorderStroke(1.dp, colors.error)
        else -> null
    }
    val height = when (size) {
        DsButtonSize.Normal -> 40.dp
        DsButtonSize.Small -> 32.dp
        DsButtonSize.Large -> 52.dp
    }
    val horizontalPadding = when (size) {
        DsButtonSize.Normal -> 16.dp
        DsButtonSize.Small -> 12.dp
        DsButtonSize.Large -> 20.dp
    }
    Surface(
        onClick = {
            haptics.tap()
            onClick()
        },
        modifier = modifier
            .handCursor(enabled)
            .then(if (allowWrap) Modifier.heightIn(min = height) else Modifier.height(height))
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            },
        enabled = enabled,
        shape = CircleShape,
        color = background,
        contentColor = contentColor,
        border = rememberFocusBorder(interaction) ?: border,
        interactionSource = interaction,
    ) {
        Row(
            modifier = if (allowWrap) Modifier.padding(horizontal = horizontalPadding, vertical = 8.dp)
            else Modifier.fillMaxHeight().padding(horizontal = horizontalPadding),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) {
                Icon(
                    icon,
                    contentDescription = null,
                    modifier = Modifier.size(if (size == DsButtonSize.Small) 15.dp else 18.dp),
                    tint = contentColor,
                )
                if (text.isNotEmpty()) Spacer(Modifier.width(8.dp))
            }
            if (text.isNotEmpty()) {
                Text(
                    text,
                    style = if (size == DsButtonSize.Large) MaterialTheme.typography.titleMedium else MaterialTheme.typography.labelLarge,
                    color = contentColor,
                    maxLines = if (allowWrap) Int.MAX_VALUE else 1,
                )
            }
        }
    }
}

@Preview
@Composable
private fun DsButtonPreview() {
    DshTheme(customization = com.labteto.dshmobile.ui.theme.ThemeCustomization.Default.copy(preference = com.labteto.dshmobile.ui.theme.ThemePreference.DARK)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            DsButton("Primary", {}, icon = DsIcons.Check)
            DsButton("Info", {}, variant = DsButtonVariant.Info)
            DsButton("Ghost", {}, variant = DsButtonVariant.Ghost)
            DsButton("Outline", {}, variant = DsButtonVariant.Outline)
            DsButton("Danger", {}, variant = DsButtonVariant.Danger)
            DsButton("Disabled", {}, enabled = false)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DsButton("Small", {}, size = DsButtonSize.Small)
                DsButton("Large", {}, size = DsButtonSize.Large)
            }
        }
    }
}
