package com.labteto.dshmobile.ui.screens.settings

import com.labteto.dshmobile.connection.AppSettings
import java.lang.reflect.Modifier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Locks the pure Settings IA model: fixed categories and sections, legacy entry redirects, and one
 * owning category for every persisted [AppSettings] field (audit 3.4, 3.5.2 and 3.6).
 */
class SettingsCategoryTest {

    @Test
    fun `there are seven categories in fixed order`() {
        assertEquals(7, SettingsCategory.entries.size)
        assertEquals(SettingsCategory.entries, SETTINGS_CATEGORIES)
        assertEquals(
            listOf(
                "ConnectionHosts",
                "AppearanceInteraction",
                "ModelsVoice",
                "ExtensionsTools",
                "Runtime",
                "DataUpdates",
                "AboutSupport",
            ),
            SETTINGS_CATEGORIES.map { it.name },
        )
        assertEquals(
            listOf(
                "connection_hosts",
                "appearance_interaction",
                "models_voice",
                "extensions_tools",
                "runtime",
                "data_updates",
                "about_support",
            ),
            SETTINGS_CATEGORIES.map { it.key },
        )
    }

    @Test
    fun `each category lists its sections in audit order`() {
        val expected = mapOf(
            SettingsCategory.ConnectionHosts to listOf(
                SettingsSection.CurrentHost,
                SettingsSection.AutoConnect,
                SettingsSection.BackgroundNotifications,
                SettingsSection.HarnessSettings,
            ),
            SettingsCategory.AppearanceInteraction to listOf(
                SettingsSection.Theme,
                SettingsSection.TextTouch,
                SettingsSection.Language,
                SettingsSection.ChatDisplay,
            ),
            SettingsCategory.ModelsVoice to listOf(
                SettingsSection.ModelsApiKeys,
                SettingsSection.DeepSeekAccount,
                SettingsSection.Balance,
                SettingsSection.TranslationDictation,
            ),
            SettingsCategory.ExtensionsTools to listOf(
                SettingsSection.PluginsMarket,
                SettingsSection.Addons,
                SettingsSection.Automations,
            ),
            SettingsCategory.Runtime to listOf(
                SettingsSection.BuiltInRuntime,
                SettingsSection.Projects,
                SettingsSection.Desktop,
                SettingsSection.Termux,
            ),
            SettingsCategory.DataUpdates to listOf(
                SettingsSection.SessionData,
                SettingsSection.AppUpdates,
            ),
            SettingsCategory.AboutSupport to listOf(
                SettingsSection.AboutVersion,
                SettingsSection.Support,
            ),
        )
        assertEquals(expected, SETTINGS_CATEGORIES.associate { it to it.sections })
        assertTrue(SETTINGS_CATEGORIES.all { it.sections.isNotEmpty() })
    }

    @Test
    fun `category and section titles are non zero, unique and cover every section once`() {
        val categoryTitles = SETTINGS_CATEGORIES.map { it.titleRes }
        assertTrue(categoryTitles.all { it != 0 })
        assertEquals(categoryTitles.size, categoryTitles.toSet().size)

        val categoryKeys = SETTINGS_CATEGORIES.map { it.key }
        assertTrue(categoryKeys.all { it.isNotBlank() })
        assertEquals(categoryKeys.size, categoryKeys.toSet().size)

        val listed = SETTINGS_CATEGORIES.flatMap { it.sections }
        assertTrue(listed.all { it.titleRes != 0 })
        assertEquals(listed.size, listed.map { it.titleRes }.toSet().size)
        assertEquals(listed.size, listed.map { it.key }.toSet().size)
        assertEquals(SettingsSection.entries.size, listed.size)
        assertEquals(SettingsSection.entries.toSet(), listed.toSet())

        // Keys and resource ids are unique even across categories and sections together.
        val allKeys = categoryKeys + listed.map { it.key }
        assertEquals(allKeys.size, allKeys.toSet().size)
        val allTitles = categoryTitles + listed.map { it.titleRes }
        assertEquals(allTitles.size, allTitles.toSet().size)
    }

    @Test
    fun `category and section keys resolve back to their entry`() {
        SETTINGS_CATEGORIES.forEach { assertEquals(it, SettingsCategory.fromKey(it.key)) }
        SettingsSection.entries.forEach { assertEquals(it, SettingsSection.fromKey(it.key)) }
        assertNull(SettingsCategory.fromKey("unknown"))
        assertNull(SettingsCategory.fromKey(null))
        assertNull(SettingsSection.fromKey("unknown"))
        assertNull(SettingsSection.fromKey(null))
    }

    @Test
    fun `every legacy entry maps into its category and has a unique key`() {
        val keys = LegacySettingsEntry.entries.map { it.key }
        assertTrue(keys.all { it.isNotBlank() })
        assertEquals(keys.size, keys.toSet().size)
        LegacySettingsEntry.entries.forEach { entry ->
            assertTrue(entry.category in SETTINGS_CATEGORIES)
            assertTrue(entry.section in entry.category.sections)
            assertEquals(entry.category, legacyTarget(entry))
        }
    }

    @Test
    fun `legacy entries follow the audit redirects`() {
        val expected = mapOf(
            LegacySettingsEntry.General to SettingsCategory.AppearanceInteraction,
            LegacySettingsEntry.Language to SettingsCategory.AppearanceInteraction,
            LegacySettingsEntry.Balance to SettingsCategory.ModelsVoice,
            LegacySettingsEntry.Appearance to SettingsCategory.AppearanceInteraction,
            LegacySettingsEntry.Chat to SettingsCategory.AppearanceInteraction,
            LegacySettingsEntry.AutoTranslate to SettingsCategory.ModelsVoice,
            LegacySettingsEntry.Dictation to SettingsCategory.ModelsVoice,
            LegacySettingsEntry.Connection to SettingsCategory.ConnectionHosts,
            LegacySettingsEntry.AutoConnect to SettingsCategory.ConnectionHosts,
            LegacySettingsEntry.Background to SettingsCategory.ConnectionHosts,
            LegacySettingsEntry.Notifications to SettingsCategory.ConnectionHosts,
            LegacySettingsEntry.Models to SettingsCategory.ModelsVoice,
            LegacySettingsEntry.Account to SettingsCategory.ModelsVoice,
            LegacySettingsEntry.Harness to SettingsCategory.ConnectionHosts,
            LegacySettingsEntry.HarnessSettings to SettingsCategory.ConnectionHosts,
            LegacySettingsEntry.BuiltInRuntime to SettingsCategory.Runtime,
            LegacySettingsEntry.Runtime to SettingsCategory.Runtime,
            LegacySettingsEntry.Termux to SettingsCategory.Runtime,
            LegacySettingsEntry.Projects to SettingsCategory.Runtime,
            LegacySettingsEntry.Desktop to SettingsCategory.Runtime,
            LegacySettingsEntry.Addons to SettingsCategory.ExtensionsTools,
            LegacySettingsEntry.Plugins to SettingsCategory.ExtensionsTools,
            LegacySettingsEntry.Automations to SettingsCategory.ExtensionsTools,
            LegacySettingsEntry.Data to SettingsCategory.DataUpdates,
            LegacySettingsEntry.Archived to SettingsCategory.DataUpdates,
            LegacySettingsEntry.Updates to SettingsCategory.DataUpdates,
            LegacySettingsEntry.About to SettingsCategory.AboutSupport,
            LegacySettingsEntry.Support to SettingsCategory.AboutSupport,
        )
        // Every legacy entry must have a destination, so a new one cannot be added without a test edit.
        assertEquals(LegacySettingsEntry.entries.toSet(), expected.keys)
        expected.forEach { (entry, category) ->
            assertEquals(entry.name, category, legacyTarget(entry))
        }
    }

    @Test
    fun `moved legacy entries land on the exact subsection`() {
        assertEquals(SettingsSection.ModelsApiKeys, LegacySettingsEntry.Models.section)
        assertEquals(SettingsSection.DeepSeekAccount, LegacySettingsEntry.Account.section)
        assertEquals(SettingsSection.HarnessSettings, LegacySettingsEntry.HarnessSettings.section)
        assertEquals(SettingsSection.SessionData, LegacySettingsEntry.Archived.section)
        assertEquals(SettingsSection.SessionData, LegacySettingsEntry.Data.section)
        assertEquals(SettingsSection.AppUpdates, LegacySettingsEntry.Updates.section)
        assertEquals(SettingsSection.Support, LegacySettingsEntry.Support.section)
        assertEquals(SettingsSection.AboutVersion, LegacySettingsEntry.About.section)
        assertEquals(SettingsSection.Desktop, LegacySettingsEntry.Desktop.section)
        assertEquals(SettingsSection.Projects, LegacySettingsEntry.Projects.section)
        assertEquals(SettingsSection.BuiltInRuntime, LegacySettingsEntry.Runtime.section)
        assertEquals(SettingsSection.BuiltInRuntime, LegacySettingsEntry.BuiltInRuntime.section)
        assertEquals(SettingsSection.Termux, LegacySettingsEntry.Termux.section)
        assertEquals(SettingsSection.Addons, LegacySettingsEntry.Addons.section)
        assertEquals(SettingsSection.PluginsMarket, LegacySettingsEntry.Plugins.section)
        assertEquals(SettingsSection.Automations, LegacySettingsEntry.Automations.section)
        assertEquals(SettingsSection.TranslationDictation, LegacySettingsEntry.AutoTranslate.section)
        assertEquals(SettingsSection.TranslationDictation, LegacySettingsEntry.Dictation.section)
    }

    @Test
    fun `old destination keys parse in camel case and snake case`() {
        assertEquals(LegacySettingsEntry.Archived, legacyEntryOf("archived"))
        assertEquals(LegacySettingsEntry.HarnessSettings, legacyEntryOf("harnessSettings"))
        assertEquals(LegacySettingsEntry.HarnessSettings, legacyEntryOf("harness_settings"))
        assertEquals(LegacySettingsEntry.AutoConnect, legacyEntryOf("auto_connect"))
        assertEquals(LegacySettingsEntry.BuiltInRuntime, legacyEntryOf("built_in_runtime"))
        assertEquals(LegacySettingsEntry.Runtime, legacyEntryOf("runtime"))
        assertNull(legacyEntryOf(null))
        assertNull(legacyEntryOf(""))
        assertNull(legacyEntryOf("not_a_settings_entry"))
    }

    private val persistedFields: Set<String>
        get() = AppSettings::class.java.declaredFields
            .filterNot { Modifier.isStatic(it.modifiers) || it.isSynthetic }
            .map { it.name }
            .filterNot { it.contains('$') }
            .toSet()

    @Test
    fun `all 32 persisted app settings fields have one owner`() {
        val fields = persistedFields
        assertEquals(32, fields.size)
        val names = AppSettingsFieldCategory.assignments.map { it.first }
        assertEquals(32, names.size)
        assertEquals(32, names.toSet().size)
        assertEquals(fields, names.toSet())
        assertEquals(fields, AppSettingsFieldCategory.byField.keys)
        fields.forEach { field ->
            val owner = AppSettingsFieldCategory.categoryOf(field)
            assertNotNull("$field has no owning category", owner)
            assertEquals(owner, AppSettingsFieldCategory.byField.getValue(field))
        }
        assertNull(AppSettingsFieldCategory.categoryOf("notAField"))
    }

    @Test
    fun `field ownership follows audit 3_5_2`() {
        val expected = mapOf(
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
        assertEquals(32, expected.size)
        assertEquals(expected, AppSettingsFieldCategory.byField)
        expected.forEach { (field, category) ->
            assertEquals(field, category, AppSettingsFieldCategory.categoryOf(field))
        }
    }
}
