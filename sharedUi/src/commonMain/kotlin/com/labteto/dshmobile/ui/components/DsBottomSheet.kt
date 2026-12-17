package com.labteto.dshmobile.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.labteto.dshmobile.shared.resources.Res
import com.labteto.dshmobile.shared.resources.common_close
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

/**
 * Closes the enclosing [DsBottomSheet] the way a swipe does — the sheet slides away — and only then
 * runs the action it was given. Outside a sheet it runs the action straight away.
 */
val LocalDsSheetHide = compositionLocalOf<(then: () -> Unit) -> Unit> { { then -> then() } }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StatusBarClearance(state: SheetState) {
    val density = LocalDensity.current
    val barPx = WindowInsets.systemBars.getTop(density)
    Spacer(
        Modifier.layout { _, _ ->
            val top = try {
                state.requireOffset()
            } catch (_: IllegalStateException) {
                Float.POSITIVE_INFINITY
            }
            val covered = if (top.isFinite()) (barPx - top).roundToInt().coerceAtLeast(0) else 0
            layout(0, covered) {}
        },
    )
}

/** Test tag of the close button every titled [DsBottomSheet] draws at the end of its title row. */
const val DS_SHEET_CLOSE_TAG = "ds-sheet-close"

/**
 * The app's Material 3 modal bottom sheet: surfaceContainerLow, extra-large top corners, a short
 * grabber, and a close button at the end of every titled header row. [trailing] holds an optional
 * action beside the title; the close button always follows it at the row's end.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun DsBottomSheet(
    title: String?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val haptics = rememberDsHaptics()
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val hide = remember(state, scope) {
        var hiding = false
        val request: (() -> Unit) -> Unit = { then ->
            if (!hiding) {
                hiding = true
                scope.launch { state.hide() }.invokeOnCompletion { then() }
            }
        }
        request
    }
    ModalBottomSheet(
        onDismissRequest = {
            haptics.tap()
            onDismiss()
        },
        sheetState = state,
        modifier = modifier,
        shape = MaterialTheme.shapes.extraLarge,
        containerColor = colors.surfaceContainerLow,
        scrimColor = colors.scrim.copy(alpha = 0.32f),
        dragHandle = null,
        contentWindowInsets = {
            WindowInsets.systemBars.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
                .union(WindowInsets.ime)
        },
    ) {
        StatusBarClearance(state)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .dismissOnEscape { hide { onDismiss() } }
                .dismissOnBackKey { hide { onDismiss() } }
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                Spacer(
                    Modifier
                        .fillMaxWidth(0.12f)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(colors.outlineVariant),
                )
            }
            if (title != null) {
                Row(
                    Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(title, style = MaterialTheme.typography.titleLargeEmphasized, color = colors.onSurface, modifier = Modifier.fillMaxWidth())
                        if (subtitle != null) {
                            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                        }
                    }
                    trailing?.invoke()
                    FilledTonalIconButton(
                        onClick = { hide { onDismiss() } },
                        modifier = Modifier.testTag(DS_SHEET_CLOSE_TAG),
                    ) {
                        Icon(DsIcons.Close, contentDescription = stringResource(Res.string.common_close))
                    }
                }
            }
            CompositionLocalProvider(LocalDsSheetHide provides hide) { content() }
            Spacer(Modifier.height(12.dp))
        }
    }
}
