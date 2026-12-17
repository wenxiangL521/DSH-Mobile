package com.labteto.dshmobile.ui.screens.settings

import androidx.annotation.StringRes
import com.labteto.dshmobile.R

/**
 * Settings information architecture (audit 3.4): one subsection of a Settings category.
 *
 * The [key] is stable for navigation and saved state; [titleRes] points at the section heading in
 * `strings_settings_ia.xml`. Pure Kotlin on purpose: no Compose state, no Android runtime. The order
 * of the enum entries is the order the Settings category pages display their sections in.
 */
enum class SettingsSection(
    val key: String,
    @StringRes val titleRes: Int,
) {
    CurrentHost("current_host", R.string.settings_section_current_host),
    AutoConnect("auto_connect", R.string.settings_section_auto_connect),
    BackgroundNotifications("background", R.string.settings_section_background),
    HarnessSettings("harness_settings", R.string.settings_section_harness_settings),
    Theme("theme", R.string.settings_section_theme),
    TextTouch("text_touch", R.string.settings_section_text_touch),
    Language("language", R.string.settings_section_language),
    ChatDisplay("chat_display", R.string.settings_section_chat_display),
    ModelsApiKeys("models_api_keys", R.string.settings_section_models_api_keys),
    DeepSeekAccount("deepseek_account", R.string.settings_section_deepseek_account),
    Balance("balance", R.string.settings_section_balance),
    TranslationDictation("translation_dictation", R.string.settings_section_translation_dictation),
    PluginsMarket("plugins_market", R.string.settings_section_plugins_market),
    Addons("addons", R.string.settings_section_addons),
    Automations("automations", R.string.settings_section_automations),
    BuiltInRuntime("builtin_runtime", R.string.settings_section_builtin_runtime),
    Projects("projects", R.string.settings_section_projects),
    Desktop("desktop", R.string.settings_section_desktop),
    Termux("termux", R.string.settings_section_termux),
    SessionData("session_data", R.string.settings_section_session_data),
    AppUpdates("app_updates", R.string.settings_section_app_updates),
    AboutVersion("about_version", R.string.settings_section_about_version),
    Support("support", R.string.settings_section_support);

    companion object {
        fun fromKey(key: String?): SettingsSection? = SettingsSection.entries.firstOrNull { it.key == key }
    }
}

/**
 * Settings information architecture (audit 3.4): the fixed seven top-level categories, in order.
 *
 * Each category carries a stable [key], its [titleRes] (a `settings_category_*` string in
 * `strings_settings_ia.xml`, present in all eleven locales) and its [sections] in display order.
 * The title resources deliberately live in their own file, never in `strings_harness_settings.xml`,
 * `strings_ui_addons.xml` or `strings_account.xml` whose tests require their own key prefixes.
 */
enum class SettingsCategory(
    val key: String,
    @StringRes val titleRes: Int,
    val sections: List<SettingsSection>,
) {
    ConnectionHosts(
        key = "connection_hosts",
        titleRes = R.string.settings_category_connection,
        sections = listOf(
            SettingsSection.CurrentHost,
            SettingsSection.AutoConnect,
            SettingsSection.BackgroundNotifications,
            SettingsSection.HarnessSettings,
        ),
    ),
    AppearanceInteraction(
        key = "appearance_interaction",
        titleRes = R.string.settings_category_appearance,
        sections = listOf(
            SettingsSection.Theme,
            SettingsSection.TextTouch,
            SettingsSection.Language,
            SettingsSection.ChatDisplay,
        ),
    ),
    ModelsVoice(
        key = "models_voice",
        titleRes = R.string.settings_category_models_voice,
        sections = listOf(
            SettingsSection.ModelsApiKeys,
            SettingsSection.DeepSeekAccount,
            SettingsSection.Balance,
            SettingsSection.TranslationDictation,
        ),
    ),
    ExtensionsTools(
        key = "extensions_tools",
        titleRes = R.string.settings_category_extensions,
        sections = listOf(
            SettingsSection.PluginsMarket,
            SettingsSection.Addons,
            SettingsSection.Automations,
        ),
    ),
    Runtime(
        key = "runtime",
        titleRes = R.string.settings_category_runtime,
        sections = listOf(
            SettingsSection.BuiltInRuntime,
            SettingsSection.Projects,
            SettingsSection.Desktop,
            SettingsSection.Termux,
        ),
    ),
    DataUpdates(
        key = "data_updates",
        titleRes = R.string.settings_category_data_updates,
        sections = listOf(
            SettingsSection.SessionData,
            SettingsSection.AppUpdates,
        ),
    ),
    AboutSupport(
        key = "about_support",
        titleRes = R.string.settings_category_about_support,
        sections = listOf(
            SettingsSection.AboutVersion,
            SettingsSection.Support,
        ),
    );

    companion object {
        fun fromKey(key: String?): SettingsCategory? = SettingsCategory.entries.firstOrNull { it.key == key }
    }
}

/** The seven categories in their fixed display order. */
val SETTINGS_CATEGORIES = SettingsCategory.entries

/**
 * Old Settings cards, tabs and moved entries, kept so old destination keys or restored state still
 * land somewhere sensible after the category split (audit 3.6).
 *
 * [category] is the primary destination and [section] the exact subsection that took the old entry.
 * Old cards that spanned more than one category are split into separate entries: [General] keeps
 * language in `AppearanceInteraction` while [Balance] goes to `ModelsVoice`; [Chat] keeps chat
 * display while [AutoTranslate] and [Dictation] go to `ModelsVoice`; [About] keeps version and
 * support while [Updates] goes to `DataUpdates`.
 *
 * Audit 3.6 destinations: [Archived] to `DataUpdates`; [Desktop], [Projects], [BuiltInRuntime],
 * [Termux] and the legacy `runtime` alias to `Runtime`; [Account] and [Models] to `ModelsVoice`;
 * [Harness] and [HarnessSettings] to `ConnectionHosts`; [Plugins], [Addons] and [Automations] to
 * `ExtensionsTools`; [Updates] to `DataUpdates`.
 */
enum class LegacySettingsEntry(
    val key: String,
    val category: SettingsCategory,
    val section: SettingsSection,
) {
    General("general", SettingsCategory.AppearanceInteraction, SettingsSection.Language),
    Language("language", SettingsCategory.AppearanceInteraction, SettingsSection.Language),
    Balance("balance", SettingsCategory.ModelsVoice, SettingsSection.Balance),
    Appearance("appearance", SettingsCategory.AppearanceInteraction, SettingsSection.Theme),
    Chat("chat", SettingsCategory.AppearanceInteraction, SettingsSection.ChatDisplay),
    AutoTranslate("autoTranslate", SettingsCategory.ModelsVoice, SettingsSection.TranslationDictation),
    Dictation("dictation", SettingsCategory.ModelsVoice, SettingsSection.TranslationDictation),
    Connection("connection", SettingsCategory.ConnectionHosts, SettingsSection.CurrentHost),
    AutoConnect("autoConnect", SettingsCategory.ConnectionHosts, SettingsSection.AutoConnect),
    Background("background", SettingsCategory.ConnectionHosts, SettingsSection.BackgroundNotifications),
    Notifications("notifications", SettingsCategory.ConnectionHosts, SettingsSection.BackgroundNotifications),
    Models("models", SettingsCategory.ModelsVoice, SettingsSection.ModelsApiKeys),
    Account("account", SettingsCategory.ModelsVoice, SettingsSection.DeepSeekAccount),
    Harness("harness", SettingsCategory.ConnectionHosts, SettingsSection.CurrentHost),
    HarnessSettings("harnessSettings", SettingsCategory.ConnectionHosts, SettingsSection.HarnessSettings),
    BuiltInRuntime("builtInRuntime", SettingsCategory.Runtime, SettingsSection.BuiltInRuntime),
    Runtime("runtime", SettingsCategory.Runtime, SettingsSection.BuiltInRuntime),
    Termux("termux", SettingsCategory.Runtime, SettingsSection.Termux),
    Projects("projects", SettingsCategory.Runtime, SettingsSection.Projects),
    Desktop("desktop", SettingsCategory.Runtime, SettingsSection.Desktop),
    Addons("addons", SettingsCategory.ExtensionsTools, SettingsSection.Addons),
    Plugins("plugins", SettingsCategory.ExtensionsTools, SettingsSection.PluginsMarket),
    Automations("automations", SettingsCategory.ExtensionsTools, SettingsSection.Automations),
    Data("data", SettingsCategory.DataUpdates, SettingsSection.SessionData),
    Archived("archived", SettingsCategory.DataUpdates, SettingsSection.SessionData),
    Updates("updates", SettingsCategory.DataUpdates, SettingsSection.AppUpdates),
    About("about", SettingsCategory.AboutSupport, SettingsSection.AboutVersion),
    Support("support", SettingsCategory.AboutSupport, SettingsSection.Support),
}

/** The category a legacy Settings entry now lands in. */
fun legacyTarget(entry: LegacySettingsEntry): SettingsCategory = entry.category

/**
 * Finds an old destination key, accepting both camelCase and snake_case spellings
 * (`harnessSettings` / `harness_settings`, `autoConnect` / `auto_connect`). Returns null for a
 * missing or unknown key so callers can fall back to the category home.
 */
fun legacyEntryOf(key: String?): LegacySettingsEntry? {
    val wanted = key?.filter { it.isLetterOrDigit() }?.lowercase().orEmpty()
    if (wanted.isEmpty()) return null
    return LegacySettingsEntry.entries.firstOrNull { entry ->
        entry.key.filter { it.isLetterOrDigit() }.lowercase() == wanted
    }
}

/**
 * Which Settings category owns each persisted [com.labteto.dshmobile.connection.AppSettings] field
 * (audit 3.5.2). All 32 fields have exactly one owner; the assignments list preserves the order of
 * the data class and the test checks it against the class's declared fields.
 *
 * Four fields stay where they are rather than gaining a new Settings control, but still have an
 * owning category so none is lost: `connectMode` is chosen on the Connect screen; `knownPorts` is
 * internal connection-port memory; `dismissedUpdate` is internal update-dismissal bookkeeping;
 * `dictationNoticeSeen` is internal one-time dictation notice state.
 */
object AppSettingsFieldCategory {
    val assignments: List<Pair<String, SettingsCategory>> = listOf(
        "autoConnectLast" to SettingsCategory.ConnectionHosts,
        "autoConnectLan" to SettingsCategory.ConnectionHosts,
        "autoConnectLoopback" to SettingsCategory.ConnectionHosts,
        "autoStartLoopbackHarness" to SettingsCategory.ConnectionHosts,
        "autoStartBuiltInHarness" to SettingsCategory.ConnectionHosts,
        "autoConnectRelay" to SettingsCategory.ConnectionHosts,
        "keepConnectedInBackground" to SettingsCategory.ConnectionHosts,
        "notifyTurnComplete" to SettingsCategory.ConnectionHosts,
        "notifyGoal" to SettingsCategory.ConnectionHosts,
        "notifyNeedsAction" to SettingsCategory.ConnectionHosts,
        "connectMode" to SettingsCategory.ConnectionHosts,
        "themePreference" to SettingsCategory.AppearanceInteraction,
        "themeAccent" to SettingsCategory.AppearanceInteraction,
        "themeCustomAccent" to SettingsCategory.AppearanceInteraction,
        "amoledBlack" to SettingsCategory.AppearanceInteraction,
        "fontSize" to SettingsCategory.AppearanceInteraction,
        "hapticsEnabled" to SettingsCategory.AppearanceInteraction,
        "hapticStrength" to SettingsCategory.AppearanceInteraction,
        "localeOverride" to SettingsCategory.AppearanceInteraction,
        "knownPorts" to SettingsCategory.ConnectionHosts,
        "updateCheckEnabled" to SettingsCategory.DataUpdates,
        "updateNotifyEnabled" to SettingsCategory.DataUpdates,
        "dismissedUpdate" to SettingsCategory.DataUpdates,
        "followStreamingReply" to SettingsCategory.AppearanceInteraction,
        "defaultDeliveryMode" to SettingsCategory.AppearanceInteraction,
        "workStepDisplay" to SettingsCategory.AppearanceInteraction,
        "autoTranslateReasoning" to SettingsCategory.ModelsVoice,
        "showUiAddons" to SettingsCategory.ExtensionsTools,
        "dictationEnabled" to SettingsCategory.ModelsVoice,
        "dictationLanguage" to SettingsCategory.ModelsVoice,
        "dictationNoticeSeen" to SettingsCategory.ModelsVoice,
        "balanceCurrency" to SettingsCategory.ModelsVoice,
    )

    /** Field name to owning category, in declaration order. */
    val byField: Map<String, SettingsCategory> = assignments.toMap()

    /** The category that owns [fieldName], or null when no persistence field has that name. */
    fun categoryOf(fieldName: String): SettingsCategory? = byField[fieldName]
}
