@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.labteto.dshmobile.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.labteto.dshmobile.R
import com.labteto.dshmobile.connection.ConnectionPhase
import com.labteto.dshmobile.ui.components.AndroidHapticPlatform
import com.labteto.dshmobile.ui.components.LocalAttachmentImage
import com.labteto.dshmobile.ui.components.TranscriptAttachmentImage
import com.labteto.dshmobile.ui.screens.main.LocalReasoningContent
import com.labteto.dshmobile.ui.screens.main.M3ToastHost
import com.labteto.dshmobile.ui.screens.main.TranscriptReasoningContent
import com.labteto.dshmobile.ui.components.MascotMark
import com.labteto.dshmobile.ui.components.MascotState
import com.labteto.dshmobile.ui.components.rememberDsToast
import com.labteto.dshmobile.ui.screens.connect.ConnectScreen
import com.labteto.dshmobile.ui.screens.connect.ConnectViewModel
import com.labteto.dshmobile.ui.adaptive.CaptionBarStyle
import com.labteto.dshmobile.ui.adaptive.FormPane
import com.labteto.dshmobile.ui.addons.LocalUiAddonsHost
import com.labteto.dshmobile.ui.addons.rememberUiAddonsHost
import com.labteto.dshmobile.ui.components.LocalSpeechSpeaker
import com.labteto.dshmobile.ui.voice.rememberAndroidSpeechSpeaker
import com.labteto.dshmobile.ui.screens.main.MainScreen
import com.labteto.dshmobile.ui.screens.pair.PairScreen
import com.labteto.dshmobile.ui.screens.settings.SettingsScreen
import com.labteto.dshmobile.ui.theme.DshTheme
import com.labteto.dshmobile.ui.theme.FontSizeOption
import com.labteto.dshmobile.ui.theme.HapticStrength
import com.labteto.dshmobile.ui.theme.ThemeCustomization
import com.labteto.dshmobile.ui.theme.ThemePreference
import com.labteto.dshmobile.ui.theme.isDarkTheme
import com.labteto.dshmobile.distribution.BuiltInOverlays
import com.labteto.dshmobile.distribution.UpdatesHost
import kotlinx.coroutines.delay

/** Application root: theme + locale-aware shell, connect vs. main routing. */
@Composable
fun AppRoot(viewModel: AppViewModel = hiltViewModel()) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val connection by viewModel.connectionState.collectAsStateWithLifecycle()
    // Hoisted to the root so launch auto-connect starts even when the first frame is the chat
    // (a returning install) instead of the Connect screen being composed.
    val connectViewModel: ConnectViewModel = hiltViewModel()
    val connectState by connectViewModel.state.collectAsStateWithLifecycle()

    val customization = remember(
        settings.themePreference,
        settings.fontSize,
        settings.hapticsEnabled,
        settings.hapticStrength,
    ) {
        ThemeCustomization(
            preference = ThemePreference.of(settings.themePreference),
            fontSize = FontSizeOption.of(settings.fontSize),
            haptics = settings.hapticsEnabled,
            hapticStrength = HapticStrength.of(settings.hapticStrength),
        )
    }

    val sessionStore = rememberProcessSessionStore()
    val speechSpeaker = rememberAndroidSpeechSpeaker()

    CompositionLocalProvider(
        LocalSessionStore provides sessionStore,
        LocalAttachmentImage provides TranscriptAttachmentImage,
        LocalReasoningContent provides TranscriptReasoningContent,
        LocalSpeechSpeaker provides speechSpeaker,
    ) {
        DshTheme(
            customization = customization,
            hapticPlatform = AndroidHapticPlatform,
        ) {
            val surface = MaterialTheme.colorScheme.surface
            CaptionBarStyle(dark = isDarkTheme(customization), background = surface)
            val toast = rememberDsToast()
            var showSettings by rememberSaveable { mutableStateOf(false) }
            var showPair by rememberSaveable { mutableStateOf(false) }
            var pairUrl by rememberSaveable { mutableStateOf<String?>(null) }
            val startupMain = connectState.startupMain &&
                connection.phase != ConnectionPhase.RECONNECTING &&
                connection.failure == null &&
                connectState.failure == null
            val route = rootRouteOf(
                connection.phase,
                connection.hasConnected,
                showSettings = showSettings,
                showPair = showPair,
                startupMain = startupMain,
            )

            var splashTimerDone by rememberSaveable { mutableStateOf(false) }
            LaunchedEffect(Unit) {
                delay(720)
                splashTimerDone = true
            }
            // Also hold the splash for the one settings read that decides whether this launch opens
            // on the chat or on Connect, so the first route never paints underneath it.
            val splashVisible = !splashTimerDone || !connectState.startupLoaded

            val uiAddons = rememberUiAddonsHost()
            CompositionLocalProvider(LocalUiAddonsHost provides uiAddons) {
                UpdatesHost(toast = toast.second, showSettings = showSettings) {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.surface,
                    ) {
                        Box(Modifier.fillMaxSize()) {
                            if (connectState.startupLoaded) {
                                AnimatedContent(
                                    targetState = route,
                                    transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(180)) },
                                    label = "rootRoute",
                                ) { current ->
                                    when (current) {
                                        RootRoute.Settings -> FormPane { SettingsScreen(onClose = { showSettings = false }) }
                                        RootRoute.Pair -> FormPane { PairScreen(onClose = { showPair = false }, prefillUrl = pairUrl) }
                                        RootRoute.Main -> MainScreen(onOpenSettings = { showSettings = true })
                                        RootRoute.Connect -> FormPane {
                                            ConnectScreen(
                                                onOpenSettings = { showSettings = true },
                                                onPair = { url ->
                                                    pairUrl = url
                                                    showPair = true
                                                },
                                                viewModel = connectViewModel,
                                            )
                                        }
                                    }
                                }
                            }
                            AnimatedVisibility(
                                visible = splashVisible,
                                enter = fadeIn(tween(120)),
                                exit = fadeOut(tween(420)),
                            ) {
                                InkSplash(
                                    status = when (connection.phase) {
                                        ConnectionPhase.RECONNECTING -> connection.host?.name
                                            ?.let { stringResource(R.string.splash_reconnecting, it) }
                                        ConnectionPhase.CONNECTING -> connection.host?.name
                                            ?.let { stringResource(R.string.splash_connecting, it) }
                                        else -> null
                                    },
                                )
                            }
                            M3ToastHost(
                                toast,
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .fillMaxWidth(),
                            )
                        }
                    }

                    BuiltInOverlays()
                    com.labteto.dshmobile.ui.screens.models.ModelsScreenHost()
                }
            }
        }
    }
}

/** The launch screen: brand mark, wordmark, tagline and a standard Material 3 progress bar. */
@Composable
private fun InkSplash(status: String?) {
    val scheme = MaterialTheme.colorScheme
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    val entrance by animateFloatAsState(
        targetValue = if (shown) 1f else 0f,
        animationSpec = tween(320),
        label = "splashEntrance",
    )
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = scheme.surface,
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 40.dp)
                    .graphicsLayer {
                        alpha = entrance
                        translationY = (1f - entrance) * 12.dp.toPx()
                    },
            ) {
                MascotMark(size = 96.dp, state = MascotState.Working)
                Spacer(Modifier.height(24.dp))
                Text(
                    "DSH Mobile",
                    style = MaterialTheme.typography.headlineMedium,
                    color = scheme.onSurface,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    stringResource(R.string.splash_tagline),
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
            Column(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 48.dp, vertical = 56.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                LinearWavyProgressIndicator(
                    modifier = Modifier.width(220.dp),
                    color = scheme.primary,
                    trackColor = scheme.surfaceContainerHighest,
                )
                if (status != null) {
                    Text(
                        status,
                        style = MaterialTheme.typography.labelMedium,
                        color = scheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}
