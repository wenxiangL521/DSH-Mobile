package com.labteto.dshmobile.ui.screens.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.labteto.dshmobile.R
import com.labteto.dshmobile.connection.AppSettings
import com.labteto.dshmobile.ui.screens.main.DictationChoices
import com.labteto.dshmobile.ui.screens.main.dictationLanguageLabel
import com.labteto.dshmobile.ui.voice.isKnownDictationChoice
import com.labteto.dshmobile.ui.voice.speechRecognitionAvailable

/** The dictation switch and its language, using the shared Settings rows and choice sheet. */
@Composable
internal fun DictationSettingsRows(settings: AppSettings, onSet: ((AppSettings) -> AppSettings) -> Unit) {
    val context = LocalContext.current
    val available = remember(context) { speechRecognitionAvailable(context) }
    val showLanguage = available && settings.dictationEnabled
    SettingsSwitchRow(
        title = stringResource(R.string.voice_setting_title),
        checked = available && settings.dictationEnabled,
        onCheckedChange = { onSet { it.copy(dictationEnabled = !it.dictationEnabled) } },
        supporting = stringResource(if (available) R.string.voice_setting_hint else R.string.voice_unavailable_hint),
        enabled = available,
        position = if (showLanguage) SettingsCardPosition.First else SettingsCardPosition.Single,
    )
    if (showLanguage) {
        DictationLanguageRow(settings.dictationLanguage.takeIf { isKnownDictationChoice(it) }) { choice ->
            onSet { it.copy(dictationLanguage = choice) }
        }
    }
}

@Composable
private fun DictationLanguageRow(current: String?, onSelect: (String?) -> Unit) {
    val labels = DictationChoices.associateWith { dictationLanguageLabel(it) }
    var open by rememberSaveable { mutableStateOf(false) }
    SettingsActionRow(
        title = stringResource(R.string.voice_language_title),
        supporting = labels[current].orEmpty(),
        onClick = { open = true },
        testTag = "settings-dictation-language",
        position = SettingsCardPosition.Last,
    )
    if (open) {
        SettingsOptionSheet(
            title = stringResource(R.string.voice_language_title),
            options = DictationChoices.map { choice ->
                val key = choice ?: "system"
                SettingsChoice(key = key, label = labels[choice].orEmpty(), testTag = "dictation-language-$key")
            },
            selectedKey = current ?: "system",
            onSelect = { key -> onSelect(if (key == "system") null else key) },
            onDismiss = { open = false },
            listTestTag = "dictation-language-list",
        )
    }
}
