package com.labteto.dshmobile.ui.screens.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.labteto.dshmobile.R
import com.labteto.dshmobile.connection.AppSettings
import com.labteto.dshmobile.ui.screens.main.DictationChoices
import com.labteto.dshmobile.ui.screens.main.dictationLanguageLabel
import com.labteto.dshmobile.ui.voice.isKnownDictationChoice
import com.labteto.dshmobile.ui.voice.speechRecognitionAvailable

/**
 * The dictation switch and its language, in Settings, Translation and dictation.
 *
 * On a phone with no speech recognition service the switch is off and cannot be turned on, and the
 * line under it says why: the microphone is not in the message box, and nothing here would bring
 * it.
 */
@Composable
internal fun DictationSettingsRows(settings: AppSettings, onSet: ((AppSettings) -> AppSettings) -> Unit) {
    val context = LocalContext.current
    val available = remember(context) { speechRecognitionAvailable(context) }
    SettingsSwitchRow(
        title = stringResource(R.string.voice_setting_title),
        checked = available && settings.dictationEnabled,
        onCheckedChange = { onSet { it.copy(dictationEnabled = !it.dictationEnabled) } },
        supporting = stringResource(if (available) R.string.voice_setting_hint else R.string.voice_unavailable_hint),
        enabled = available,
    )
    if (available && settings.dictationEnabled) {
        DictationLanguageRow(settings.dictationLanguage.takeIf { isKnownDictationChoice(it) }) { choice ->
            onSet { it.copy(dictationLanguage = choice) }
        }
    }
}

/** The language dictation listens for, as an M3 list row with a dropdown of the choices. */
@Composable
private fun DictationLanguageRow(current: String?, onSelect: (String?) -> Unit) {
    val labels = DictationChoices.associateWith { dictationLanguageLabel(it) }
    var expanded by remember { mutableStateOf(false) }
    ListItem(
        headlineContent = {
            Text(stringResource(R.string.voice_language_title), style = MaterialTheme.typography.bodyLarge)
        },
        trailingContent = {
            Box {
                OutlinedButton(
                    onClick = { expanded = true },
                    modifier = Modifier.widthIn(max = 200.dp),
                ) {
                    Text(
                        labels[current].orEmpty(),
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                    DictationChoices.forEach { choice ->
                        DropdownMenuItem(
                            text = { Text(labels[choice].orEmpty()) },
                            leadingIcon = if (choice == current) {
                                { Icon(Icons.Filled.Check, contentDescription = null) }
                            } else {
                                null
                            },
                            onClick = {
                                expanded = false
                                onSelect(choice)
                            },
                        )
                    }
                }
            }
        },
        modifier = Modifier.fillMaxWidth(),
    )
    SettingsDivider()
}
