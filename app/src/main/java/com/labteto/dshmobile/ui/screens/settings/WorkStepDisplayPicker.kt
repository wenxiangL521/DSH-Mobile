package com.labteto.dshmobile.ui.screens.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import com.labteto.dshmobile.R
import com.labteto.dshmobile.connection.WorkStepDisplay

/**
 * The four work-step levels as a radio list, each with a line saying what it changes.
 */
@Composable
internal fun WorkStepDisplayPicker(selected: WorkStepDisplay, onSelect: (WorkStepDisplay) -> Unit) {
    SettingsFieldLabel(stringResource(R.string.settings_work_steps))
    Column(Modifier.fillMaxWidth().selectableGroup()) {
        WorkStepDisplay.entries.forEach { level ->
            ListItem(
                headlineContent = {
                    Text(stringResource(levelTitle(level)), style = MaterialTheme.typography.bodyLarge)
                },
                supportingContent = {
                    Text(
                        stringResource(levelHint(level)),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
                leadingContent = {
                    RadioButton(selected = level == selected, onClick = null)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .selectable(selected = level == selected, role = Role.RadioButton) {
                        onSelect(level)
                    },
            )
        }
    }
    SettingsHintText(stringResource(R.string.settings_work_steps_hint))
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
