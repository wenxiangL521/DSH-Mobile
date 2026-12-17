package com.labteto.dshmobile.ui.screens.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import com.labteto.dshmobile.R
import com.labteto.dshmobile.connection.WorkStepDisplay

/** The four work-step levels, chosen from a unified Settings option sheet. */
@Composable
internal fun WorkStepDisplayPicker(selected: WorkStepDisplay, onSelect: (WorkStepDisplay) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    SettingsActionRow(
        title = stringResource(R.string.settings_work_steps),
        supporting = stringResource(levelTitle(selected)),
        onClick = { open = true },
        testTag = "settings-work-steps",
    )
    if (open) {
        SettingsOptionSheet(
            title = stringResource(R.string.settings_work_steps),
            hint = stringResource(R.string.settings_work_steps_hint),
            options = WorkStepDisplay.entries.map { level ->
                SettingsChoice(
                    key = level.key,
                    label = stringResource(levelTitle(level)),
                    supporting = stringResource(levelHint(level)),
                    testTag = "settings-work-steps-${level.key}",
                )
            },
            selectedKey = selected.key,
            onSelect = { key -> onSelect(WorkStepDisplay.of(key)) },
            onDismiss = { open = false },
        )
    }
}

private fun levelTitle(level: WorkStepDisplay): Int = when (level) {
    WorkStepDisplay.Compact -> R.string.work_steps_compact
    WorkStepDisplay.Standard -> R.string.work_steps_standard
    WorkStepDisplay.Detailed -> R.string.work_steps_detailed
    WorkStepDisplay.Verbose -> R.string.work_steps_verbose
}

private fun levelHint(level: WorkStepDisplay): Int = when (level) {
    WorkStepDisplay.Compact -> R.string.work_steps_compact_hint
    WorkStepDisplay.Standard -> R.string.work_steps_standard_hint
    WorkStepDisplay.Detailed -> R.string.work_steps_detailed_hint
    WorkStepDisplay.Verbose -> R.string.work_steps_verbose_hint
}
