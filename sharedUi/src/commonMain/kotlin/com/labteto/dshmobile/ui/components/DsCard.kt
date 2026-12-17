package com.labteto.dshmobile.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.unit.dp

/**
 * A grouped Material 3 surface: medium shape, surfaceContainerLow fill and outlineVariant border.
 *
 * A card that can be pressed answers with its own fill under its content: while the card's
 * [onClick], or whatever [pressSource] watches, is pressed, the whole card moves to
 * surfaceContainerHigh. [pressSource] is for a card whose taps live inside it (a row that opens
 * next to a switch) so pressing any of them lights the card as one thing. While the source has
 * keyboard focus the border becomes the primary focus border.
 */
@Composable
fun DsCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    verticalArrangement: Arrangement.Vertical = Arrangement.spacedBy(8.dp),
    contentPadding: PaddingValues = PaddingValues(16.dp),
    pressSource: InteractionSource? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val haptics = rememberDsHaptics()
    val interaction = remember { MutableInteractionSource() }
    val watched = pressSource ?: interaction
    val interactive = onClick != null || pressSource != null
    val pressed by watched.collectIsPressedAsState()
    val fill by animateColorAsState(
        targetValue = if (interactive && pressed) colors.surfaceContainerHigh else colors.surfaceContainerLowest,
        label = "cardFill",
    )
    val focusBorder = if (interactive) rememberFocusBorder(watched) else null
    val shape = MaterialTheme.shapes.medium
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .drawBehind { drawRect(fill) }
            .then(if (focusBorder != null) Modifier.border(focusBorder, shape) else Modifier)
            .then(
                if (onClick != null) {
                    Modifier.clickable(interactionSource = interaction, indication = null) {
                        haptics.tap()
                        onClick()
                    }
                } else {
                    Modifier
                },
            )
            .padding(contentPadding),
        verticalArrangement = verticalArrangement,
        content = content,
    )
}
