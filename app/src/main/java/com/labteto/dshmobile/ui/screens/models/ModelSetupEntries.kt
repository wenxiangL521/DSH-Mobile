@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.labteto.dshmobile.ui.screens.models

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.labteto.dshmobile.R
import com.labteto.dshmobile.core.usage.ModelSetupProblem
import com.labteto.dshmobile.models.ModelReadiness
import com.labteto.dshmobile.models.ModelSetupMonitor
import com.labteto.dshmobile.models.ModelsRequest
import com.labteto.dshmobile.ui.components.rememberDsHaptics
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

/** Hands the entry points their one dependency. */
@HiltViewModel
class ModelSetupViewModel @Inject constructor(val monitor: ModelSetupMonitor) : ViewModel()

/**
 * The end of the built-in harness set-up and its Connect card: whether the harness on this phone
 * can answer yet, read from the harness itself, with the way to the Models screen when it cannot.
 * Asked again each time the harness comes up signed in; nothing is shown while it is not.
 */
@Composable
fun BuiltInModelsHint(port: Int, signedIn: Boolean, modifier: Modifier = Modifier, viewModel: ModelSetupViewModel = hiltViewModel()) {
    val monitor = viewModel.monitor
    val known by monitor.builtIn.collectAsStateWithLifecycle()
    LaunchedEffect(port, signedIn) { if (signedIn) monitor.probeBuiltIn(port) }
    val readiness = if (signedIn) known[port] ?: ModelReadiness.Unknown else ModelReadiness.Unknown

    AnimatedVisibility(
        visible = signedIn,
        enter = fadeIn() + expandVertically(),
        exit = fadeOut() + shrinkVertically(),
        modifier = modifier,
    ) {
        AnimatedContent(
            targetState = readiness,
            transitionSpec = { fadeIn() togetherWith fadeOut() using SizeTransform(clip = false) },
            label = "builtInModels",
        ) { shown ->
            when (shown) {
                ModelReadiness.Ready -> Text(
                    stringResource(R.string.models_hint_ready),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
                )
                ModelReadiness.NoneUsable -> SetupPlate(stringResource(R.string.models_hint_none), warning = true) { monitor.open(ModelsRequest.BuiltIn(port)) }
                ModelReadiness.Unknown -> SetupPlate(stringResource(R.string.models_hint_unknown), warning = false) { monitor.open(ModelsRequest.BuiltIn(port)) }
            }
        }
    }
}

/**
 * In the chat: a calm bar above the conversation when the last turn failed for want of a key (from
 * its failure code), or when the connected harness has no provider that can answer. One button to
 * the Models screen.
 */
@Composable
fun ChatModelSetupNotice(problem: ModelSetupProblem?, viewModel: ModelSetupViewModel = hiltViewModel()) {
    val monitor = viewModel.monitor
    val readiness by monitor.connected.collectAsStateWithLifecycle()
    LaunchedEffect(problem) { if (problem != null) monitor.refreshConnected() }
    val text = when (problem) {
        ModelSetupProblem.MissingKey -> stringResource(R.string.models_chat_missing_key)
        ModelSetupProblem.InvalidKey -> stringResource(R.string.models_chat_invalid_key)
        ModelSetupProblem.SignIn -> stringResource(R.string.models_chat_sign_in)
        ModelSetupProblem.NoProvider -> stringResource(R.string.models_chat_no_provider)
        null -> if (readiness == ModelReadiness.NoneUsable) stringResource(R.string.models_chat_none_ready) else null
    }
    AnimatedVisibility(
        visible = text != null,
        enter = fadeIn() + expandVertically(),
        exit = fadeOut() + shrinkVertically(),
    ) {
        var last by remember { mutableStateOf("") }
        if (text != null) last = text
        SetupNotice(last, onOpen = { monitor.open(ModelsRequest.Connected) })
    }
}

/** The most of the screen's height the notice may take in its full form before it folds to one line. */
internal const val SETUP_NOTICE_MAX_SHARE = 0.2f

/**
 * Whether the notice, which would be [fullHeightDp] tall with its words wrapped and its button below
 * them, takes more of a [screenHeightDp] tall screen than [SETUP_NOTICE_MAX_SHARE] and so is shown
 * folded. A screen of unknown height never folds it.
 */
internal fun setupNoticeIsCompact(fullHeightDp: Float, screenHeightDp: Float): Boolean =
    screenHeightDp > 0f && fullHeightDp > screenHeightDp * SETUP_NOTICE_MAX_SHARE

@Composable
private fun SetupNotice(text: String, onOpen: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val haptics = rememberDsHaptics()
    val textStyle = MaterialTheme.typography.bodySmall
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val screenHeightDp = LocalConfiguration.current.screenHeightDp.toFloat()
    // Not saved: this file is on the key path, where nothing goes into a saved-state bundle.
    var open by remember(text) { mutableStateOf(false) }
    Surface(
        color = scheme.tertiaryContainer,
        contentColor = scheme.onTertiaryContainer,
        shape = RoundedCornerShape(22.dp),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val barWidth = maxWidth
            val iconSlot = 32.dp + 10.dp
            val textWidth = barWidth - 16.dp * 2 - iconSlot
            val fullHeight = with(density) {
                val words = measurer.measure(text, textStyle, constraints = Constraints(maxWidth = textWidth.roundToPx().coerceAtLeast(0))).size.height.toDp()
                words + 48.dp + 8.dp * 3
            }
            val folded = setupNoticeIsCompact(fullHeight.value, screenHeightDp)
            val button: @Composable (Modifier) -> Unit = { modifier ->
                FilledTonalButton(
                    onClick = {
                        haptics.tap()
                        onOpen()
                    },
                    shape = RoundedCornerShape(22.dp),
                    modifier = modifier.heightIn(min = 40.dp),
                ) {
                    Text(stringResource(R.string.models_open), style = MaterialTheme.typography.titleSmall)
                }
            }
            if (!folded || open) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        Modifier.then(if (folded) Modifier.clickable(role = Role.Button) { open = false } else Modifier),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Surface(shape = CircleShape, color = scheme.surfaceContainerLowest, contentColor = scheme.onTertiaryContainer, modifier = Modifier.size(32.dp)) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Filled.Warning, contentDescription = null, tint = scheme.onTertiaryContainer, modifier = Modifier.size(18.dp))
                            }
                        }
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text,
                            style = textStyle,
                            color = scheme.onTertiaryContainer,
                            modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
                        )
                    }
                    button(Modifier)
                }
            } else {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clickable(role = Role.Button) { open = true },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Filled.Warning, contentDescription = null, tint = scheme.onTertiaryContainer, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text,
                            style = textStyle,
                            color = scheme.onTertiaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
                        )
                        Icon(Icons.Filled.KeyboardArrowDown, contentDescription = null, tint = scheme.onTertiaryContainer, modifier = Modifier.size(16.dp))
                    }
                    button(Modifier.widthIn(max = barWidth * 0.45f))
                }
            }
        }
    }
}

/** The Settings row: what the connected harness can answer with, and the way in. */
@Composable
fun ModelsSettingsRow(viewModel: ModelSetupViewModel = hiltViewModel()) {
    val monitor = viewModel.monitor
    val readiness by monitor.connected.collectAsStateWithLifecycle()
    val scheme = MaterialTheme.colorScheme
    val haptics = rememberDsHaptics()
    LaunchedEffect(Unit) { monitor.refreshConnected() }
    ListItem(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(role = Role.Button) {
                haptics.tap()
                monitor.open(ModelsRequest.Connected)
            },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        headlineContent = {
            Text(
                stringResource(R.string.models_keys_title),
                style = MaterialTheme.typography.bodyLarge,
                color = scheme.onSurface,
            )
        },
        supportingContent = when (readiness) {
            ModelReadiness.Ready -> {
                { Text(stringResource(R.string.models_status_ready), style = MaterialTheme.typography.bodySmall, color = scheme.primary) }
            }
            ModelReadiness.NoneUsable -> {
                { Text(stringResource(R.string.models_settings_none), style = MaterialTheme.typography.bodySmall, color = scheme.tertiary) }
            }
            ModelReadiness.Unknown -> null
        },
        trailingContent = {
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = scheme.onSurfaceVariant,
            )
        },
    )
}

/** In the model picker, when it has nothing to offer: why, and the way to fix it. */
@Composable
fun ModelsPickerEntry(onOpened: () -> Unit = {}, viewModel: ModelSetupViewModel = hiltViewModel()) {
    val monitor = viewModel.monitor
    SetupPlate(stringResource(R.string.models_picker_none), warning = true) {
        onOpened()
        monitor.open(ModelsRequest.Connected)
    }
}

/** A sentence and the "Set up models" button, in one plate. */
@Composable
private fun SetupPlate(text: String, warning: Boolean, onOpen: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val haptics = rememberDsHaptics()
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (warning) scheme.tertiaryContainer else scheme.surfaceContainerLow,
            contentColor = if (warning) scheme.onTertiaryContainer else scheme.onSurface,
        ),
    ) {
        Column(
            Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text,
                style = MaterialTheme.typography.bodySmall,
                color = if (warning) scheme.onTertiaryContainer else scheme.onSurfaceVariant,
            )
            if (warning) {
                Button(
                    onClick = {
                        haptics.tap()
                        onOpen()
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(stringResource(R.string.models_open))
                }
            } else {
                OutlinedButton(
                    onClick = {
                        haptics.tap()
                        onOpen()
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(stringResource(R.string.models_open))
                }
            }
        }
    }
}

/**
 * The one place the Models screen is drawn, at the app root above every route, so it stays open
 * across the switch from the Connect screen to the chat when a connection opens underneath it.
 */
@Composable
fun ModelsScreenHost(viewModel: ModelSetupViewModel = hiltViewModel()) {
    val monitor = viewModel.monitor
    val request by monitor.request.collectAsStateWithLifecycle()
    val shown = request ?: return
    // Keyed on the request: a new request is a new page with a fresh read.
    androidx.compose.runtime.key(shown) {
        ModelsScreen(
            target = {
                when (shown) {
                    ModelsRequest.Connected -> monitor.connectedTarget()
                    is ModelsRequest.BuiltIn -> monitor.builtInTarget(shown.port)
                }
            },
            onClose = monitor::closed,
            onChanged = monitor::changed,
        )
    }
}
