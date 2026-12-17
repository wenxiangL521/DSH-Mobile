package com.labteto.dshmobile.ui.screens.main

import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier

/**
 * Material 3 presentation for the shell's transient messages: the message state pair is kept as the
 * business plumbing (callers already hand it around), but it is drawn by the standard Material 3
 * [SnackbarHost] instead of a hand-built plate.
 */
@Composable
fun M3ToastHost(
    state: Pair<State<String?>, (String) -> Unit>,
    modifier: Modifier = Modifier,
) {
    val host = remember { SnackbarHostState() }
    val message = state.first.value
    LaunchedEffect(message) {
        if (message != null) {
            host.currentSnackbarData?.dismiss()
            host.showSnackbar(message = message, duration = SnackbarDuration.Short)
        }
    }
    SnackbarHost(hostState = host, modifier = modifier)
}
