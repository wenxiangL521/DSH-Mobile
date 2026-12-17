package com.labteto.dshmobile.ui.screens.main

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.labteto.dshmobile.shared.resources.Res
import com.labteto.dshmobile.shared.resources.ink_chat_sessions
import org.jetbrains.compose.resources.stringResource

// Connection control: padding, dot, two gaps and chevron; host text can ellipsize.
internal val TreeConnectionChromeWidth = (24 + 7 + 12 + 14).dp

@Composable
fun treeContentMinimumWidth(): androidx.compose.ui.unit.Dp {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val typography = MaterialTheme.typography
    val sampleWidth = with(density) {
        measurer.measure("MM…", style = typography.titleMedium, maxLines = 1).size.width.toDp() +
            measurer.measure("99 min", style = typography.labelSmall, maxLines = 1).size.width.toDp()
    }
    val header = TreeConnectionChromeWidth + 48.dp * 2 + 8.dp * 2
    val titleHeader = with(density) {
        measurer.measure(stringResource(Res.string.ink_chat_sessions), style = typography.headlineSmall, maxLines = 1)
            .size.width.toDp()
    } + 48.dp * 4 // Three actions plus flexible space before the filter row.
    val row = 32.dp + 8.dp * 2 + 48.dp + 30.dp + sampleWidth
    return maxOf(header, titleHeader, row) + 16.dp * 2
}
