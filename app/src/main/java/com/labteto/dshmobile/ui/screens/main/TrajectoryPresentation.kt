package com.labteto.dshmobile.ui.screens.main

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import com.labteto.dshmobile.core.session.TimeKind

internal fun timingPercent(ms: Long, total: Long): Int {
    if (total <= 0L || ms <= 0L) return 0
    return ((ms * 100 + total / 2) / total).toInt().coerceIn(1, 100)
}

internal fun shellToolTitle(toolName: String): String? = when (toolName.lowercase()) {
    "pwsh" -> "PowerShell"
    "bash" -> "Bash"
    else -> null
}

/** Material 3 role colours for each timing slice; neighbours alternate light/dark (≥3:1). */
internal fun timingFill(kind: TimeKind, colors: ColorScheme): Color = when (kind) {
    TimeKind.FIRST_TOKEN_WAIT -> colors.primary
    TimeKind.GENERATING -> colors.secondaryContainer
    TimeKind.MODEL -> colors.tertiary
    TimeKind.APPROVAL_WAIT -> colors.outlineVariant
    TimeKind.TOOLS -> colors.onSurface
    TimeKind.OTHER -> colors.primaryContainer
}
