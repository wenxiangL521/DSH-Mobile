package com.labteto.dshmobile.ui.screens.settings

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.AssistChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.labteto.dshmobile.R
import com.labteto.dshmobile.ui.components.HapticEngine
import com.labteto.dshmobile.ui.components.HapticEvent
import com.labteto.dshmobile.ui.components.HapticPlayer
import com.labteto.dshmobile.ui.components.HapticTier
import com.labteto.dshmobile.ui.components.LocalHapticPlatform
import com.labteto.dshmobile.ui.components.rememberHapticTicker
import com.labteto.dshmobile.ui.theme.HapticStrength
import com.labteto.dshmobile.ui.theme.LocalHapticStrength
import com.labteto.dshmobile.ui.theme.LocalHapticsEnabled
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

/**
 * Small bridge from the app's functional haptic platform to the few events this panel previews.
 * It uses the platform player directly so the settings page does not depend on the legacy UI
 * wrappers.
 */
private class SettingsHaptics(
    private val player: HapticPlayer,
    private val enabled: Boolean,
    private val strength: HapticStrength,
) {
    fun tap() = play(HapticEvent.Tap)
    fun toggle(on: Boolean) = play(if (on) HapticEvent.ToggleOn else HapticEvent.ToggleOff)
    fun confirm() = play(HapticEvent.Confirm)
    fun reject() = play(HapticEvent.Reject)
    fun attention() = play(HapticEvent.Attention)
    fun longPress() = play(HapticEvent.LongPress)

    private fun play(event: HapticEvent) {
        if (!enabled) return
        runCatching { player.play(event, strength, 1f) }
    }
}

@Composable
private fun rememberSettingsHaptics(): SettingsHaptics {
    val player = LocalHapticPlatform.current.rememberPlayer()
    val enabled = LocalHapticsEnabled.current
    val strength = LocalHapticStrength.current
    return remember(player, enabled, strength) { SettingsHaptics(player, enabled, strength) }
}

/**
 * What sits under the haptics switch: how strong the effects are, a row of chips that play each
 * effect so the choice can be felt straight away, and a small wheel that ticks like the app's
 * pickers. It also says why nothing may be felt when the phone has touch feedback off or has no
 * vibration motor.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun HapticsPanel(
    strength: HapticStrength,
    onStrength: (HapticStrength) -> Unit,
) {
    val context = LocalContext.current
    val haptics = rememberSettingsHaptics()
    val previewPlayer = LocalHapticPlatform.current.rememberPlayer()
    val engine = remember { HapticEngine.get(context) }
    // Read again on every return to the screen: the way to fix this is in the system settings.
    var touchFeedbackOn by remember { mutableStateOf(engine.systemTouchFeedbackOn()) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { touchFeedbackOn = engine.systemTouchFeedbackOn() }
    var switchOn by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        var strengthOpen by remember { mutableStateOf(false) }
        val strengthLabel = stringResource(
            when (strength) {
                HapticStrength.Light -> R.string.haptics_strength_light
                HapticStrength.Normal -> R.string.haptics_strength_normal
                HapticStrength.Strong -> R.string.haptics_strength_strong
            },
        )
        SettingsActionRow(
            title = stringResource(R.string.haptics_strength),
            supporting = strengthLabel,
            onClick = { strengthOpen = true },
            testTag = "settings-haptic-strength",
        )
        if (strengthOpen) {
            SettingsOptionSheet(
                title = stringResource(R.string.haptics_strength),
                options = HapticStrength.entries.map { option ->
                    SettingsChoice(
                        key = option.key,
                        label = stringResource(
                            when (option) {
                                HapticStrength.Light -> R.string.haptics_strength_light
                                HapticStrength.Normal -> R.string.haptics_strength_normal
                                HapticStrength.Strong -> R.string.haptics_strength_strong
                            },
                        ),
                    )
                },
                selectedKey = strength.key,
                onSelect = { key ->
                    val next = HapticStrength.of(key)
                    // The new strength, felt at once: the theme has not caught up with the change yet.
                    runCatching { previewPlayer.play(HapticEvent.Tap, next, 1f) }
                    onStrength(next)
                },
                onDismiss = { strengthOpen = false },
            )
        }

        SettingsFieldLabel(stringResource(R.string.haptics_try))
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            TryChip(stringResource(R.string.haptics_try_tap)) { haptics.tap() }
            TryChip(stringResource(R.string.haptics_try_switch)) {
                switchOn = !switchOn
                haptics.toggle(switchOn)
            }
            TryChip(stringResource(R.string.haptics_try_confirm)) { haptics.confirm() }
            TryChip(stringResource(R.string.haptics_try_reject)) { haptics.reject() }
            TryChip(stringResource(R.string.haptics_try_alert)) { haptics.attention() }
            TryChip(stringResource(R.string.haptics_try_hold)) { haptics.longPress() }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            PracticeWheel(Modifier.width(WheelWidth))
            Text(
                stringResource(R.string.haptics_wheel_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
        }

        SettingsHintText(
            stringResource(
                when (engine.tier) {
                    HapticTier.Primitives -> R.string.haptics_status_rich
                    HapticTier.Predefined -> R.string.haptics_status_standard
                    HapticTier.OneShot, HapticTier.ViewConstants -> R.string.haptics_status_basic
                    HapticTier.Silent -> R.string.haptics_status_none
                },
            ),
        )

        if (!touchFeedbackOn) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer,
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(stringResource(R.string.haptics_system_off), style = MaterialTheme.typography.bodyMedium)
                    TextButton(
                        onClick = {
                            runCatching { context.startActivity(Intent(Settings.ACTION_SOUND_SETTINGS)) }
                        },
                    ) {
                        Text(stringResource(R.string.haptics_system_open))
                    }
                }
            }
        }
    }
}

/** One effect to try. Plays nothing of its own on press: the effect is the whole point. */
@Composable
private fun TryChip(label: String, onClick: () -> Unit) {
    AssistChip(onClick = onClick, label = { Text(label) })
}

private val RowHeight = 40.dp
private val WheelWidth = 96.dp
private const val WheelItems = 60

/**
 * A wheel of numbers that ticks like the app's pickers: one light tick for each row that passes
 * the middle, throttled and lighter when flung, and a firmer one where it comes to rest.
 */
@Composable
private fun PracticeWheel(modifier: Modifier = Modifier) {
    val ticker = rememberHapticTicker()
    val state = rememberLazyListState(initialFirstVisibleItemIndex = 12)
    val rowPx = with(LocalDensity.current) { RowHeight.toPx() }
    val center by remember { derivedStateOf { state.firstVisibleItemIndex + if (state.firstVisibleItemScrollOffset > rowPx / 2f) 1 else 0 } }
    val description = stringResource(R.string.haptics_wheel_description)
    val container = MaterialTheme.colorScheme.surfaceContainerHigh
    val plate = MaterialTheme.colorScheme.secondaryContainer
    val textColor = MaterialTheme.colorScheme.onSurface
    val shape = MaterialTheme.shapes.medium
    val plateShape = MaterialTheme.shapes.small

    LaunchedEffect(state, ticker) {
        var moved = false
        launch {
            // The first value is where the wheel starts, not a tick.
            snapshotFlow { center }.drop(1).collect {
                moved = true
                ticker.cross()
            }
        }
        snapshotFlow { state.isScrollInProgress }.collect { scrolling ->
            if (!scrolling && moved) {
                moved = false
                ticker.settle()
            }
        }
    }

    Box(
        modifier = modifier
            .height(RowHeight * 3)
            .clip(shape)
            .background(container)
            .semantics {
                contentDescription = description
                stateDescription = center.toString()
            },
        contentAlignment = Alignment.Center,
    ) {
        // The middle row's plate: what the numbers stop on.
        Box(
            Modifier
                .fillMaxWidth()
                .height(RowHeight)
                .padding(horizontal = 6.dp)
                .clip(plateShape)
                .background(plate),
        )
        LazyColumn(
            state = state,
            flingBehavior = rememberSnapFlingBehavior(lazyListState = state),
            contentPadding = PaddingValues(vertical = RowHeight),
            modifier = Modifier.fillMaxWidth(),
        ) {
            items((0 until WheelItems).toList()) { index ->
                val distance = kotlin.math.abs(index - center)
                Box(Modifier.fillMaxWidth().height(RowHeight), contentAlignment = Alignment.Center) {
                    Text(
                        index.toString().padStart(2, '0'),
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                        color = textColor,
                        modifier = Modifier.alpha(
                            when (distance) {
                                0 -> 1f
                                1 -> 0.45f
                                else -> 0.2f
                            },
                        ),
                    )
                }
            }
        }
    }
}
