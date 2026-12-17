package com.labteto.dshmobile.ui.screens.settings

import androidx.annotation.StringRes
import com.labteto.dshmobile.R

/**
 * Settings information architecture: one subsection of a Settings category.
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
    SshHosts("ssh_hosts", R.string.settings_section_ssh_hosts),
    AutoConnect("auto_connect", R.string.settings_section_auto_connect),
    Background("background", R.string.settings_section_background),
    Notifications("notifications", R.string.settings_section_notifications),
    HarnessSettings("harness_settings", R.string.settings_section_harness_settings),
    Theme("theme", R.string.settings_section_theme),
    TextSize("text_size", R.string.settings_section_text_size),
    Haptics("haptics", R.string.settings_section_haptics),
    Language("language", R.string.settings_section_language),
    ChatDisplay("chat_display", R.string.settings_section_chat_display),
    Permissions("permissions", R.string.settings_section_permissions),
    WorkSteps("work_steps", R.string.settings_section_work_steps),
    ModelsApiKeys("models_api_keys", R.string.settings_section_models_api_keys),
    DeepSeekAccount("deepseek_account", R.string.settings_section_deepseek_account),
    Balance("balance", R.string.settings_section_balance),
    AutoTranslate("auto_translate", R.string.settings_section_auto_translate),
    Dictation("dictation", R.string.settings_section_dictation),
    PluginsMarket("plugins_market", R.string.settings_section_plugins_market),
    McpServers("mcp_servers", R.string.settings_section_mcp_servers),
    Addons("addons", R.string.settings_section_addons),
    Automations("automations", R.string.settings_section_automations),
    BuiltInRuntime("builtin_runtime", R.string.settings_section_builtin_runtime),
    Projects("projects", R.string.settings_section_projects),
    Desktop("desktop", R.string.settings_section_desktop),
    Termux("termux", R.string.settings_section_termux),
    SessionData("session_data", R.string.settings_section_session_data),
    AppUpdates("app_updates", R.string.settings_section_app_updates),
    AboutVersion("about_version", R.string.settings_section_about_version),
    Diagnostics("diagnostics", R.string.settings_section_diagnostics),
    Help("help", R.string.settings_section_help),
    Support("support", R.string.settings_section_support);

    companion object {
        fun fromKey(key: String?): SettingsSection? = SettingsSection.entries.firstOrNull { it.key == key }
    }
}

/**
 * The fixed Settings categories, in home order. The split groups connection, notifications,
 * appearance, general chat/language, models/account, voice/dictation, extensions, runtime,
 * data/updates and about/support.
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
            SettingsSection.SshHosts,
            SettingsSection.AutoConnect,
        ),
    ),
    Notifications(
        key = "notifications_background",
        titleRes = R.string.settings_category_notifications,
        sections = listOf(
            SettingsSection.Background,
            SettingsSection.Notifications,
        ),
    ),
    Appearance(
        key = "appearance",
        titleRes = R.string.settings_category_appearance,
        sections = listOf(
            SettingsSection.Theme,
            SettingsSection.TextSize,
            SettingsSection.Haptics,
            SettingsSection.WorkSteps,
        ),
    ),
    General(
        key = "general",
        titleRes = R.string.settings_category_general,
        sections = listOf(
            SettingsSection.Language,
            SettingsSection.ChatDisplay,
            SettingsSection.Permissions,
        ),
    ),
    ModelsAccount(
        key = "models_account",
        titleRes = R.string.settings_category_models_account,
        sections = listOf(
            SettingsSection.ModelsApiKeys,
            SettingsSection.DeepSeekAccount,
            SettingsSection.HarnessSettings,
            SettingsSection.Balance,
        ),
    ),
    Voice(
        key = "voice",
        titleRes = R.string.settings_category_voice,
        sections = listOf(
            SettingsSection.AutoTranslate,
            SettingsSection.Dictation,
        ),
    ),
    ExtensionsTools(
        key = "extensions_tools",
        titleRes = R.string.settings_category_extensions,
        sections = listOf(
            SettingsSection.PluginsMarket,
            SettingsSection.McpServers,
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
            SettingsSection.Diagnostics,
            SettingsSection.Help,
            SettingsSection.Support,
        ),
    );

    companion object {
        fun fromKey(key: String?): SettingsCategory? = SettingsCategory.entries.firstOrNull { it.key == key }
    }
}

/** All categories in their fixed home order. */
val SETTINGS_CATEGORIES = SettingsCategory.entries

/**
 * Old Settings cards, tabs and moved entries, kept so old destination keys or restored state still
 * land somewhere sensible after the category split.
 */
enum class LegacySettingsEntry(
    val key: String,
    val category: SettingsCategory,
    val section: SettingsSection,
) {
    General("general", SettingsCategory.General, SettingsSection.Language),
    Language("language", SettingsCategory.General, SettingsSection.Language),
    Balance("balance", SettingsCategory.ModelsAccount, SettingsSection.Balance),
    Appearance("appearance", SettingsCategory.Appearance, SettingsSection.Theme),
    Chat("chat", SettingsCategory.General, SettingsSection.ChatDisplay),
    AutoTranslate("autoTranslate", SettingsCategory.Voice, SettingsSection.AutoTranslate),
    Dictation("dictation", SettingsCategory.Voice, SettingsSection.Dictation),
    Connection("connection", SettingsCategory.ConnectionHosts, SettingsSection.CurrentHost),
    AutoConnect("autoConnect", SettingsCategory.ConnectionHosts, SettingsSection.AutoConnect),
    Background("background", SettingsCategory.Notifications, SettingsSection.Background),
    Notifications("notifications", SettingsCategory.Notifications, SettingsSection.Notifications),
    Models("models", SettingsCategory.ModelsAccount, SettingsSection.ModelsApiKeys),
    Account("account", SettingsCategory.ModelsAccount, SettingsSection.DeepSeekAccount),
    Harness("harness", SettingsCategory.ConnectionHosts, SettingsSection.CurrentHost),
    HarnessSettings("harnessSettings", SettingsCategory.ModelsAccount, SettingsSection.HarnessSettings),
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
 * Finds an old destination key, accepting both camelCase and snake_case spellings. Returns null for
 * a missing or unknown key so callers can fall back to the category home.
 */
fun legacyEntryOf(key: String?): LegacySettingsEntry? {
    val wanted = key?.filter { it.isLetterOrDigit() }?.lowercase().orEmpty()
    if (wanted.isEmpty()) return null
    return LegacySettingsEntry.entries.firstOrNull { entry ->
        entry.key.filter { it.isLetterOrDigit() }.lowercase() == wanted
    }
}

/**
 * Which Settings category owns each persisted AppSettings field. All 33 fields have exactly one
 * owner; the assignments list preserves the order of the data class and the test checks it
 * against the class's declared fields.
 */
object AppSettingsFieldCategory {
    val assignments: List<Pair<String, SettingsCategory>> = listOf(
        "autoConnectLast" to SettingsCategory.ConnectionHosts,
        "autoConnectLan" to SettingsCategory.ConnectionHosts,
        "autoConnectLoopback" to SettingsCategory.ConnectionHosts,
        "autoStartLoopbackHarness" to SettingsCategory.ConnectionHosts,
        "autoStartBuiltInHarness" to SettingsCategory.ConnectionHosts,
        "autoConnectRelay" to SettingsCategory.ConnectionHosts,
        "keepConnectedInBackground" to SettingsCategory.Notifications,
        "notifyTurnComplete" to SettingsCategory.Notifications,
        "notifyGoal" to SettingsCategory.Notifications,
        "notifyApprovals" to SettingsCategory.Notifications,
        "notifyQuestions" to SettingsCategory.Notifications,
        "connectMode" to SettingsCategory.ConnectionHosts,
        "themePreference" to SettingsCategory.Appearance,
        "themeAccent" to SettingsCategory.Appearance,
        "themeCustomAccent" to SettingsCategory.Appearance,
        "amoledBlack" to SettingsCategory.Appearance,
        "fontSize" to SettingsCategory.Appearance,
        "hapticsEnabled" to SettingsCategory.Appearance,
        "hapticStrength" to SettingsCategory.Appearance,
        "localeOverride" to SettingsCategory.General,
        "knownPorts" to SettingsCategory.ConnectionHosts,
        "updateCheckEnabled" to SettingsCategory.DataUpdates,
        "updateNotifyEnabled" to SettingsCategory.DataUpdates,
        "dismissedUpdate" to SettingsCategory.DataUpdates,
        "followStreamingReply" to SettingsCategory.General,
        "defaultDeliveryMode" to SettingsCategory.General,
        "workStepDisplay" to SettingsCategory.Appearance,
        "autoTranslateReasoning" to SettingsCategory.Voice,
        "showUiAddons" to SettingsCategory.ExtensionsTools,
        "dictationEnabled" to SettingsCategory.Voice,
        "dictationLanguage" to SettingsCategory.Voice,
        "dictationNoticeSeen" to SettingsCategory.Voice,
        "balanceCurrency" to SettingsCategory.ModelsAccount,
    )

    /** Field name to owning category, in declaration order. */
    val byField: Map<String, SettingsCategory> = assignments.toMap()

    /** The category that owns [fieldName], or null when no persistence field has that name. */
    fun categoryOf(fieldName: String): SettingsCategory? = byField[fieldName]
}
