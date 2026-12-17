package com.labteto.dshmobile.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Surface
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier

/** Not checked on a device: the page has only been drawn on the simulator. */
@Composable
internal actual fun FullScreenPage(
    onDismissRequest: () -> Unit,
    visibleState: MutableTransitionState<Boolean>?,
    onWindowReady: (() -> Unit)?,
    content: @Composable ColumnScope.() -> Unit,
) {
    DsWindow(onDismissRequest = onDismissRequest, dimBehind = false) { insets ->
        if (onWindowReady != null) {
            val ready by rememberUpdatedState(onWindowReady)
            // The dialog draws in the app's own window: one frame and it is on screen.
            LaunchedEffect(Unit) {
                withFrameNanos { }
                ready()
            }
        }
        val page: @Composable () -> Unit = {
            Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surfaceContainer) {
                Column(Modifier.fillMaxSize().windowInsetsPadding(insets), content = content)
            }
        }
        if (visibleState == null) {
            page()
        } else {
            AnimatedVisibility(
                visibleState = visibleState,
                modifier = Modifier.fillMaxSize(),
                enter = fadeIn(),
                exit = fadeOut(),
            ) { page() }
        }
    }
}
