package com.labteto.dshmobile.ui.screens.settings

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.labteto.dshmobile.R

/** One searchable settings destination; [section] null opens the category itself. */
internal data class SettingsSearchEntry(
    val label: String,
    val categoryTitle: String,
    val category: SettingsCategory,
    val section: SettingsSection?,
)

private data class SettingsSearchExtra(
    @StringRes val labelRes: Int,
    val category: SettingsCategory,
    val section: SettingsSection,
)

private val SettingsSearchExtras: List<SettingsSearchExtra> = listOf(
    SettingsSearchExtra(R.string.settings_connection_status, SettingsCategory.ConnectionHosts, SettingsSection.CurrentHost),
    SettingsSearchExtra(R.string.settings_connection_host, SettingsCategory.ConnectionHosts, SettingsSection.CurrentHost),
    SettingsSearchExtra(R.string.settings_connection_disconnect, SettingsCategory.ConnectionHosts, SettingsSection.CurrentHost),
    SettingsSearchExtra(R.string.connect_auto_last, SettingsCategory.ConnectionHosts, SettingsSection.AutoConnect),
    SettingsSearchExtra(R.string.runtime_switch_auto_start, SettingsCategory.ConnectionHosts, SettingsSection.AutoConnect),
    SettingsSearchExtra(R.string.settings_background, SettingsCategory.Notifications, SettingsSection.Background),
    SettingsSearchExtra(R.string.settings_notifications_turn, SettingsCategory.Notifications, SettingsSection.Notifications),
    SettingsSearchExtra(R.string.settings_notifications_goal, SettingsCategory.Notifications, SettingsSection.Notifications),
    SettingsSearchExtra(R.string.settings_notifications_approvals, SettingsCategory.Notifications, SettingsSection.Notifications),
    SettingsSearchExtra(R.string.settings_notifications_questions, SettingsCategory.Notifications, SettingsSection.Notifications),
    SettingsSearchExtra(R.string.settings_notifications_action, SettingsCategory.Notifications, SettingsSection.Notifications),
    SettingsSearchExtra(R.string.settings_appearance, SettingsCategory.Appearance, SettingsSection.Theme),
    SettingsSearchExtra(R.string.appearance_reset, SettingsCategory.Appearance, SettingsSection.Theme),
    SettingsSearchExtra(R.string.appearance_text_size, SettingsCategory.Appearance, SettingsSection.TextSize),
    SettingsSearchExtra(R.string.appearance_haptics, SettingsCategory.Appearance, SettingsSection.Haptics),
    SettingsSearchExtra(R.string.haptics_strength, SettingsCategory.Appearance, SettingsSection.Haptics),
    SettingsSearchExtra(R.string.settings_work_steps, SettingsCategory.Appearance, SettingsSection.WorkSteps),
    SettingsSearchExtra(R.string.settings_language, SettingsCategory.General, SettingsSection.Language),
    SettingsSearchExtra(R.string.settings_follow_streaming, SettingsCategory.General, SettingsSection.ChatDisplay),
    SettingsSearchExtra(R.string.settings_default_delivery_mode, SettingsCategory.General, SettingsSection.ChatDisplay),
    SettingsSearchExtra(R.string.settings_permission_notifications, SettingsCategory.General, SettingsSection.Permissions),
    SettingsSearchExtra(R.string.settings_permission_microphone, SettingsCategory.General, SettingsSection.Permissions),
    SettingsSearchExtra(R.string.settings_permission_background, SettingsCategory.General, SettingsSection.Permissions),
    SettingsSearchExtra(R.string.settings_permission_termux, SettingsCategory.General, SettingsSection.Permissions),
    SettingsSearchExtra(R.string.models_title, SettingsCategory.ModelsAccount, SettingsSection.ModelsApiKeys),
    SettingsSearchExtra(R.string.models_reasoning_effort, SettingsCategory.ModelsAccount, SettingsSection.ModelsApiKeys),
    SettingsSearchExtra(R.string.balance_currency_title, SettingsCategory.ModelsAccount, SettingsSection.Balance),
    SettingsSearchExtra(R.string.settings_auto_translate_reasoning, SettingsCategory.Voice, SettingsSection.AutoTranslate),
    SettingsSearchExtra(R.string.voice_setting_title, SettingsCategory.Voice, SettingsSection.Dictation),
    SettingsSearchExtra(R.string.voice_language_title, SettingsCategory.Voice, SettingsSection.Dictation),
    SettingsSearchExtra(R.string.ux_a_manage_plugins, SettingsCategory.ExtensionsTools, SettingsSection.PluginsMarket),
    SettingsSearchExtra(R.string.harness_automations, SettingsCategory.ExtensionsTools, SettingsSection.Automations),
    SettingsSearchExtra(R.string.settings_archived_page_title, SettingsCategory.DataUpdates, SettingsSection.SessionData),
    SettingsSearchExtra(R.string.settings_forget_hosts, SettingsCategory.DataUpdates, SettingsSection.SessionData),
    SettingsSearchExtra(R.string.settings_clear_last_sessions, SettingsCategory.DataUpdates, SettingsSection.SessionData),
)

/**
 * Builds the localized search index: every category, every visible section, plus common row labels.
 * Composable because labels come from string resources in the active language.
 */
@Composable
internal fun settingsSearchEntries(isSectionVisible: (SettingsSection) -> Boolean): List<SettingsSearchEntry> {
    val entries = ArrayList<SettingsSearchEntry>()
    SETTINGS_CATEGORIES.forEach { category ->
        val categoryTitle = stringResource(category.titleRes)
        entries.add(SettingsSearchEntry(categoryTitle, categoryTitle, category, null))
        category.sections.forEach { section ->
            if (isSectionVisible(section)) {
                entries.add(
                    SettingsSearchEntry(
                        label = stringResource(section.titleRes),
                        categoryTitle = categoryTitle,
                        category = category,
                        section = section,
                    ),
                )
            }
        }
    }
    SettingsSearchExtras.forEach { extra ->
        if (isSectionVisible(extra.section)) {
            entries.add(
                SettingsSearchEntry(
                    label = stringResource(extra.labelRes),
                    categoryTitle = stringResource(extra.category.titleRes),
                    category = extra.category,
                    section = extra.section,
                ),
            )
        }
    }
    return entries.distinctBy { listOf(it.label, it.category.key, it.section?.key) }
}
