package com.labteto.dshmobile.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** An icon button that opens a dropdown menu, built on the shared Material 3 icon button and menu. */
@Composable
fun DsIconMenu(
    icon: ImageVector,
    contentDescription: String,
    items: List<MenuItem>,
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    iconSize: Dp = 20.dp,
    bordered: Boolean = false,
    selected: Boolean = false,
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier) {
        DsIconButton(
            icon = icon,
            contentDescription = contentDescription,
            onClick = { expanded = true },
            tint = tint,
            iconSize = iconSize,
            bordered = bordered,
            selected = selected,
        )
        DsMenuPopup(expanded = expanded, onDismiss = { expanded = false }, items = items)
    }
}
