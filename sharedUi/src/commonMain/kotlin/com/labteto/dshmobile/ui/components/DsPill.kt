package com.labteto.dshmobile.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.labteto.dshmobile.ui.theme.DshTheme

/** A compact Material 3 label: a badge at rest or a filter chip when it takes an [onClick]. */
@Composable
fun DsPill(
    text: String,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    warn: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val haptics = rememberDsHaptics()
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.97f else 1f,
        label = "pillScale",
    )
    val tappable = onClick != null
    val shape = if (tappable) CircleShape else MaterialTheme.shapes.small
    val background = when {
        warn -> colors.tertiaryContainer
        selected -> colors.primaryContainer
        tappable -> colors.surfaceContainerLow
        else -> colors.surfaceContainerHigh
    }
    val contentColor = when {
        warn -> colors.onTertiaryContainer
        selected -> colors.onPrimaryContainer
        else -> colors.onSurfaceVariant
    }
    Surface(
        onClick = {
            haptics.tap()
            onClick?.invoke()
        },
        modifier = modifier
            .handCursor(tappable)
            .then(
                if (tappable) {
                    Modifier.minimumInteractiveComponentSize().heightIn(min = 32.dp)
                } else {
                    Modifier.height(24.dp)
                },
            )
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            },
        enabled = tappable,
        shape = shape,
        color = background,
        contentColor = contentColor,
        border = rememberFocusBorder(interactionSource) ?: when {
            warn -> BorderStroke(1.dp, colors.tertiary)
            selected -> BorderStroke(1.dp, colors.primary)
            tappable -> BorderStroke(1.dp, colors.outlineVariant)
            else -> null
        },
        interactionSource = interactionSource,
    ) {
        Box(
            modifier = Modifier.padding(horizontal = if (tappable) 14.dp else 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text,
                style = if (tappable) MaterialTheme.typography.labelLarge else MaterialTheme.typography.labelSmall,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Preview(showBackground = true, widthDp = 360)
@Composable
private fun DsPillPreview() {
    DshTheme(customization = com.labteto.dshmobile.ui.theme.ThemeCustomization.Default.copy(preference = com.labteto.dshmobile.ui.theme.ThemePreference.DARK)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DsPill("Badge")
                DsPill("Warn", warn = true)
                DsPill("Selected", selected = true)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DsPill("All 5", onClick = {})
                DsPill("Needs you 1", warn = true, onClick = {})
                DsPill("Archived", onClick = {})
            }
        }
    }
}
