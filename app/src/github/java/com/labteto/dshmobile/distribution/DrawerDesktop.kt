package com.labteto.dshmobile.distribution

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import com.labteto.dshmobile.R
import com.labteto.dshmobile.desktop.DesktopOverlayState
import com.labteto.dshmobile.ui.screens.main.DrawerDesktop

/** The drawer's Desktop entry: GitHub builds have the viewer, Google Play does not. */
@Composable
fun rememberDrawerDesktop(): DrawerDesktop? {
    val label = stringResource(R.string.desktop_title)
    return remember(label) {
        DrawerDesktop(label = label, onOpen = { DesktopOverlayState.requestOpen() })
    }
}
